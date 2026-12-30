/*
 * 越界回弹参考 Mochi Compose 的 OffsetOverscrollEffect（Apache-2.0）重写：
 * https://github.com/feice11/mochi-compose
 * 其原始设计改编自 Nevodev/Cresto、Kyant、Nevoit（Apache-2.0）。
 */
package com.valency.octoprobe.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sign

/**
 * 越界回弹的参数。默认值取 Mochi Compose 的 MochiOverscrollSpec：
 * rubberBand 0.65 / stiffness 150 / dampingRatio 1（临界阻尼，无过冲）。
 */
@Immutable
data class BounceOverscrollSpec(
    /** 指数阻力系数，越小越难拉动 */
    val rubberBand: Float = 0.65f,
    /** 回弹弹簧刚度 */
    val stiffness: Float = 150f,
    /** 回弹弹簧阻尼比，1f = 临界阻尼，不振荡 */
    val dampingRatio: Float = 1f,
)

/**
 * 在子树里提供橡皮筋越界回弹：所有标准滚动容器（LazyColumn / verticalScroll …）
 * 自动接入，不用逐个改。
 */
@Composable
fun ProvideBounceOverscroll(
    spec: BounceOverscrollSpec = BounceOverscrollSpec(),
    content: @Composable () -> Unit,
) {
    // 首帧预热要按真实帧时长积分：窗口的 Display 给出当前刷新率（拿不到就按 60Hz 兜底）
    val view = LocalView.current
    val factory = remember(spec, view) {
        BounceOverscrollFactory(spec) { view.display?.refreshRate ?: 60f }
    }
    CompositionLocalProvider(LocalOverscrollFactory provides factory, content = content)
}

class BounceOverscrollFactory(
    private val spec: BounceOverscrollSpec = BounceOverscrollSpec(),
    private val refreshRate: () -> Float = { 60f },
) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = BounceOverscrollEffect(spec, refreshRate)

    override fun equals(other: Any?): Boolean =
        other is BounceOverscrollFactory && other.spec == spec

    override fun hashCode(): Int = spec.hashCode()
}

/**
 * 局部滚动区域用：滚到尽头时只在自己内部回弹，不带动外面的页面。
 * 写在滚动修饰符前面，并把同一个 effect 传给滚动容器。
 */
fun Modifier.bounceContainedScroll(effect: BounceOverscrollEffect): Modifier {
    effect.contained = true
    return nestedScroll(effect.containment)
}

/**
 * 越界阻力曲线：可见位移按指数饱和，永远不会超过一屏。
 *
 * visible(x) = sign(x) · d · (1 − e^(−|x·c/d|))
 *
 * x = 累计原始越界量（px），d = 容器在当前轴上的视口尺寸，c = [BounceOverscrollSpec.rubberBand]。
 */
private fun visibleFor(rawPx: Float, viewportPx: Float, c: Float): Float {
    if (rawPx == 0f || viewportPx <= 0f) return 0f
    val visible = viewportPx * (1f - exp(-abs(rawPx) * c / viewportPx))
    if (abs(visible) < 0.05f) return 0f
    return if (rawPx > 0f) visible else -visible
}

/** [visibleFor] 的反函数：由可见位移反解累计原始越界量（反向拖拽 1:1 收回时用）。 */
private fun rawFor(visiblePx: Float, viewportPx: Float, c: Float): Float {
    if (visiblePx == 0f || viewportPx <= 0f) return 0f
    val ratio = (abs(visiblePx) / viewportPx).coerceIn(0f, 0.999f)
    val raw = -viewportPx / c * ln(1f - ratio)
    return if (visiblePx > 0f) raw else -raw
}

class BounceOverscrollEffect(
    private val spec: BounceOverscrollSpec = BounceOverscrollSpec(),
    private val refreshRate: () -> Float = { 60f },
) : OverscrollEffect {

    /** 视口高度（px），节点每次测量后回填；为 0 表示还没量过，此时全部直通。 */
    private var viewportHeight = 0f

    /**
     * 动画的唯一状态量：累计原始越界量（px）。正 = 内容被往下拉（顶部越界）。
     *
     * 弹簧直接在这个「原始位移」空间里跑，而不是在可见位移空间：
     * 传入的速度本身就是原始像素速度，两边单位天然一致，抬手时不需要再换算斜率。
     * 可见位移由 [shownPx] 从它实时算出来（指数压缩）。
     */
    private var rawPx by mutableFloatStateOf(0f)

    /** 当前屏幕上的可见位移（px）。 */
    private fun shownPx(): Float = visibleFor(rawPx, viewportHeight, spec.rubberBand)

    /**
     * 回弹弹簧跑在自己的 scope 里，而不是直接挂在 scrollable 的 fling 协程上：
     * 这样「回弹还没走完就又来一次拖动」时能在收到第一个拖动增量的那一帧立刻把弹簧掐停，
     * 拉伸停在当前值、新拖动直接从这里接着算。
     *
     * 注意 dispatcher 用 AndroidUiDispatcher.Main 而不是 Dispatchers.Main：
     * animate() 要 MonotonicFrameClock，普通 Main 调度器里没有，会直接抛
     * “A MonotonicFrameClock is not available in this CoroutineContext”。
     */
    private val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private var springJob: Job? = null

    /** 滚轮（离散滚动）正在进行：滚轮不拉橡皮筋，直接交给内容。 */
    private var wheelActive = false

    /** 弹簧过零后剩下的那一小段越界量，下一次拖动时补进内容滚动。 */
    private var pendingScrollPx = 0f

    /** [bounceContainedScroll] 用：内层滚动/惯性中吃掉外层不该收到的剩余。 */
    internal var contained = false
    private var scrolling = false
    private var flinging = false
    private var heldScroll = Offset.Zero
    private var heldFling = Velocity.Zero

    internal val containment: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (scrolling) heldScroll += available
            return available
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (flinging) heldFling += available
            return available
        }
    }

    private val bounceNode = BounceNode()

    override val node: DelegatableNode get() = bounceNode

    /**
     * 恒定 false：回弹期间新点按直接交给列表子项，不会被当成"停滚手势"吃掉。
     */
    override val isInProgress: Boolean get() = false

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // 横向位移、还没量到尺寸：一律直通。
        // 注：本版 Compose 里 NestedScrollSource.Wheel 与 UserInput/Drag 同值（都是 1），
        // 不能靠它区分鼠标滚轮；改由 PointerEventType.Scroll 跟踪（见 BounceNode.onPointerEvent）。
        if (viewportHeight <= 0f || delta.x != 0f) {
            return performScroll(delta)
        }

        // 弹簧过零时欠下的那一小段位移，不管这次来的是拖动还是惯性，都先补进内容滚动
        var remaining = delta.y
        if (pendingScrollPx != 0f) {
            remaining += pendingScrollPx
            pendingScrollPx = 0f
        }
        if (delta.y == 0f && remaining == 0f) {
            return performScroll(delta)
        }

        // 惯性滑行的位移不累计成拉伸：撞到边界后剩下的速度在 applyToFling 里拉起弹簧，
        // 否则一次快速甩动会把 raw 累到几万像素，橡皮筋直接拉满整屏。
        if (source == NestedScrollSource.Fling) {
            val consumed = scrollContained(performScroll, Offset(0f, remaining))
            // 返回的消耗量不能超过传进来的 delta（补进去的 pending 是上一轮欠下的位移）
            return Offset(consumed.x, consumed.y.coerceIn(-abs(delta.y), abs(delta.y)))
        }

        // 上一轮回弹还没走完就又来拖动了：先掐停弹簧，接住当前的拉伸再继续
        springJob?.cancel()
        springJob = null

        // 离散滚轮：不拉橡皮筋，只滚内容
        if (wheelActive) {
            val wheelConsumed = scrollContained(performScroll, Offset(0f, remaining))
            return Offset(wheelConsumed.x, wheelConsumed.y)
        }

        var consumedByOverscroll = 0f

        // 1) 已经越界、这次位移往回走：先按屏幕上的可见位移 1:1 收回
        val vis = shownPx()
        if (vis != 0f && remaining * vis < 0f) {
            val dir = if (remaining > 0f) 1f else -1f
            val relax = minOf(abs(remaining), abs(vis))
            rawPx = rawFor(vis - sign(vis) * relax, viewportHeight, spec.rubberBand)
            consumedByOverscroll += relax
            remaining -= dir * relax
            if (abs(remaining) < 0.001f) remaining = 0f
        }

        // 2) 剩下的交给内容滚动
        val scrollConsumed = scrollContained(performScroll, Offset(0f, remaining))
        val leftover = remaining - scrollConsumed.y

        // 3) 还剩下的位移变成越界拉伸
        if (leftover != 0f) {
            val continuing = rawPx != 0f && leftover * shownPx() > 0f
            if (continuing || abs(leftover) >= 0.5f) {
                // 半像素以内的舍入误差不拉起回弹（列表还能滚时的抖动不该抖出橡皮筋）
                rawPx += leftover
            }
            consumedByOverscroll += leftover
        }
        return Offset(scrollConsumed.x, scrollConsumed.y + consumedByOverscroll)
    }

    private fun scrollContained(performScroll: (Offset) -> Offset, delta: Offset): Offset {
        scrolling = true
        heldScroll = Offset.Zero
        val consumed = try {
            performScroll(delta)
        } finally {
            scrolling = false
        }
        return consumed - heldScroll
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val flingContained: suspend (Velocity) -> Velocity = { v ->
            flinging = true
            heldFling = Velocity.Zero
            val consumed = try {
                performFling(v)
            } finally {
                flinging = false
            }
            consumed - heldFling
        }
        if (viewportHeight <= 0f) {
            flingContained(velocity)
            return
        }
        var v = if (velocity.y.isFinite()) velocity.y else 0f

        // 滚轮：不走惯性，只把已有的拉伸弹回
        if (wheelActive) {
            flingContained(Velocity.Zero)
            if (rawPx != 0f) awaitSpring(0f)
            return
        }

        if (rawPx != 0f) {
            if (v * rawPx < 0f) {
                // 已经越界、这次是往回甩：弹簧先把拉伸往 0 追。
                // 中途穿过 0 就地掐停，把过零时的速度和剩下那一小段越界量交还给内容滚动；
                // 没穿过 0 就说明惯性不够，全部由弹簧吃掉。
                val crossedVelocity = awaitSpring(v, stopOnZeroCross = true)
                v = crossedVelocity ?: 0f
            } else {
                // 往外甩 / 没速度：内容无可滚，速度整个交给弹簧（原始空间里继续往外再弹回）
                val springVelocity = v
                v = 0f
                awaitSpring(springVelocity)
            }
        }

        if (v != 0f) {
            val consumed = flingContained(Velocity(velocity.x, v)).y
            val leftover = v - consumed
            if (abs(leftover) >= 0.5f) {
                awaitSpring(leftover)
            }
        }
        if (rawPx != 0f) awaitSpring(0f)
    }

    /**
     * 等一条弹簧跑完；外层取消时把弹簧也停掉并继续往外抛。
     *
     * @param stopOnZeroCross true 时若弹簧把 raw 推过 0 就掐停，返回过零时的速度（没有过零返回 null），
     * 并把过零后多走的那点越界量留到下一次拖动补进内容滚动。
     */
    private suspend fun awaitSpring(velocity: Float, stopOnZeroCross: Boolean = false): Float? {
        var crossedVelocity: Float? = null
        val startRaw = rawPx
        val job = scope.launch {
            // 从边界被甩出去（起点是 0 但带速度）：按一帧的弹簧解析解先走一帧，
            // 让撞边/甩动的那一帧就有位移，不至于干等一个 vsync。
            if (!stopOnZeroCross && startRaw == 0f && velocity != 0f) rawPx = firstFrameValue(velocity)

            val springSpec = spring(
                dampingRatio = spec.dampingRatio,
                stiffness = spec.stiffness,
                visibilityThreshold = 0.5f,
            )
            if (stopOnZeroCross) {
                var overshoot = 0f
                AnimationState(startRaw, velocity).animateTo(0f, springSpec) {
                    if (startRaw != 0f && value * startRaw <= 0f) {
                        crossedVelocity = this.velocity
                        overshoot = value
                        cancelAnimation()
                    } else {
                        rawPx = value
                    }
                }
                if (crossedVelocity != null) {
                    pendingScrollPx += overshoot
                    rawPx = 0f
                } else {
                    rawPx = 0f
                }
            } else {
                animate(
                    initialValue = rawPx,
                    targetValue = 0f,
                    initialVelocity = velocity,
                    animationSpec = springSpec,
                ) { value, _ -> rawPx = value }
                rawPx = 0f
            }
        }
        springJob = job
        try {
            job.join()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            job.cancel()
        }
        if (springJob === job) springJob = null
        return crossedVelocity
    }

    /** 弹簧从 0、初速 [velocity] 出发时，一帧之后的值（按当前刷新率算帧时长）。 */
    private fun firstFrameValue(velocity: Float): Float {
        val hz = runCatching { refreshRate() }.getOrDefault(60f).coerceIn(20f, 480f)
        val frameNanos = (1_000_000_000.0 / hz).toLong()
        val value = spring<Float>(
            dampingRatio = spec.dampingRatio,
            stiffness = spec.stiffness,
            visibilityThreshold = 0.5f,
        ).vectorize(Float.VectorConverter).getValueFromNanos(
            frameNanos,
            AnimationVector(0f),
            AnimationVector(0f),
            AnimationVector(velocity),
        ).value
        return if (value.isFinite()) value else 0f
    }

    /**
     * 用 placeWithLayer 平移内容（RenderNode 层，移动的是图层而不是逐帧重排）；
     * 只有越界位移非零时才挂层，静止与正常滚动零图层开销。
     */
    private inner class BounceNode : Modifier.Node(), LayoutModifierNode, PointerInputModifierNode {
        override fun onDetach() {
            springJob?.cancel()
            springJob = null
        }

        override fun sharePointerInputWithSiblings(): Boolean = true

        override fun onCancelPointerInput() {}

        override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
            if (pass != PointerEventPass.Initial) return
            when {
                pointerEvent.type == PointerEventType.Scroll -> wheelActive = true
                pointerEvent.type == PointerEventType.Press || pointerEvent.type == PointerEventType.Move ->
                    if (pointerEvent.changes.any { it.pressed }) wheelActive = false
            }
        }

        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val placeable = measurable.measure(constraints)
            viewportHeight = placeable.height.toFloat()
            return layout(placeable.width, placeable.height) {
                val offset = shownPx()
                if (offset == 0f) {
                    placeable.place(0, 0)
                } else {
                    placeable.placeWithLayer(0, 0) {
                        shape = RectangleShape
                        translationY = offset
                    }
                }
            }
        }
    }

}