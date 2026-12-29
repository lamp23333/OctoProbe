package com.valency.octoprobe.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.detectTapGestures
import com.valency.octoprobe.state.AppSettings
import com.valency.octoprobe.util.SpringHaptic
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 按住蓄力、松手弹射的弹簧式按压反馈。
 *
 * 物理模型用的是标准阻尼谐振子（和 Compose 的 spring 同一套力学）：
 *   c = 2ζ√(k·m)                       ζ 阻尼比，k 刚度，m 取 1
 *   a = (−k(x − target) − c·v) / m
 *   v += a·dt,  x += v·dt
 *
 * 两处“非线性”：
 * 1. 蓄力随按住时长**指数饱和**（先快后慢，像弹簧越压越难再压）：charge = 1 − e^(−t/τ)
 * 2. 松手时刚度、阻尼比、初速度都由 charge 决定 —— 蓄力越多，弹得越快、振荡越多、过得越狠。
 */
class SpringPressState internal constructor() {
    /** 当前缩放值，直接喂给 graphicsLayer。 */
    var scale by mutableFloatStateOf(1f)
        private set

    internal var value = 1f
    internal var velocity = 0f
    internal var pressing = false
    internal var pressStartNanos = 0L
    internal var stiffness = BASE_STIFFNESS
    internal var dampingRatio = BASE_DAMPING
    internal var pendingKick = 0f

    /** 由 springPress(...) 绑定的触感通道；为 null 表示不发震动。 */
    var haptic: SpringHaptic? = null

    /** 蓄力曲线：指数饱和，并给一个保底值，保证轻点也有明显反馈。 */
    internal fun charge(holdMs: Long): Float {
        val x = holdMs.coerceAtLeast(0L) / CHARGE_TAU_MS
        val raw = 1f - exp(-x)
        return MIN_CHARGE + (1f - MIN_CHARGE) * raw
    }

    fun press() {
        pressing = true
        pressStartNanos = System.nanoTime()
        pendingKick = 0f
        haptic?.begin()
    }

    fun release() {
        if (!pressing) return
        val holdMs = (System.nanoTime() - pressStartNanos) / 1_000_000L
        val c = charge(holdMs)
        // 蓄力越大：刚度越高（回弹更快）、阻尼越低（振荡更多）、初速度越大（起手更猛）
        stiffness = BASE_STIFFNESS + 240f * c
        dampingRatio = BASE_DAMPING - 0.26f * c
        pendingKick = 0.8f + 14.0f * c
        pressing = false
        // 震动用的就是这一组物理参数：节拍与时值由弹簧自己算出来
        haptic?.release(stiffness, dampingRatio, pendingKick, 1f - MAX_SHRINK * c)
    }

    fun cancel() {
        haptic?.cancel()
        pressing = false
        pendingKick = 0f
        stiffness = BASE_STIFFNESS
        dampingRatio = BASE_DAMPING
    }

    internal fun step(dt: Float, nowNanos: Long) {
        if (pressing) {
            val holdMs = (nowNanos - pressStartNanos) / 1_000_000L
            if (holdMs > MAX_HOLD_MS) {
                // 兜底：抬起事件万一丢了（滚动抢占/系统介入），不能永远停在蓄力态
                release()
                return
            }
            // 跟手蓄力：值直接按时间曲线推进，速度清零（不做弹性滞后，手指压多少就缩多少）
            val c = charge(holdMs)
            value = 1f - MAX_SHRINK * c
            velocity = 0f
            haptic?.chargePulse(c)
        } else {
            if (pendingKick != 0f) {
                velocity += pendingKick
                pendingKick = 0f
            }
            val k = stiffness
            val cd = dampingRatio * 2f * sqrt(k)
            val a = -k * (value - 1f) - cd * velocity
            velocity += a * dt
            value += velocity * dt
            if (abs(value - 1f) < SETTLE_X && abs(velocity) < SETTLE_V) {
                value = 1f
                velocity = 0f
            }
        }
        scale = value
    }

    companion object {
        private const val BASE_STIFFNESS = 320f
        private const val BASE_DAMPING = 0.52f
        private const val MAX_SHRINK = 0.22f
        private const val MIN_CHARGE = 0.32f
        private const val CHARGE_TAU_MS = 280f
        private const val SETTLE_X = 0.0015f
        private const val SETTLE_V = 0.02f
        private const val MAX_HOLD_MS = 2500L
    }
}

@Composable
fun rememberSpringPressState(): SpringPressState {
    val state = remember { SpringPressState() }
    LaunchedEffect(state) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                last = now
                state.step(dt, now)
            }
        }
    }
    return state
}

/** 把按压手势 + 缩放接到任意内容上（无涟漪，反馈只来自缩放本身）。 */
@Composable
fun Modifier.springPress(state: SpringPressState, onPress: () -> Unit = {}): Modifier {
    val context = LocalContext.current
    val hapticOn = AppSettings.hapticEnabled
    val haptic = remember(context, hapticOn) {
        if (hapticOn) SpringHaptic.obtain(context) else null
    }
    SideEffect {
        state.haptic = haptic
        haptic?.trace("sideEffect bound")
        if (haptic == null) {
            runCatching {
                java.io.File(context.filesDir, "octohaptic.log")
                    .appendText("${System.currentTimeMillis()} sideEffect NULL (hapticOn=$hapticOn)\n")
            }
        }
    }
    return this
        .graphicsLayer {
            scaleX = state.scale
            scaleY = state.scale
        }
        .pointerInput(state) {
            // 用官方的 press/抬起判定：tryAwaitRelease 能区分“正常抬起”与“被取消”
            detectTapGestures(
                onPress = {
                    state.press()
                    onPress()
                    if (tryAwaitRelease()) state.release() else state.cancel()
                },
            )
        }
}
