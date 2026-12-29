package com.valency.octoprobe.ui
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.mutableFloatStateOf

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.graphics.shapes.Morph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.valency.octoprobe.net.Probe
import com.valency.octoprobe.net.Status
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** M3 Expressive spatial spring：位移/尺寸，轻微过冲。 */

/** M3 Expressive effects spring：颜色/透明度，临界阻尼。 */

/** 按压反馈。 */

fun statusLabel(status: Status): String = when (status) {
    Status.OK -> "正常"
    Status.SLOW -> "偏慢"
    Status.ERROR -> "响应异常"
    Status.DOWN -> "不可达"
    Status.CHECKING -> "检测中"
    Status.UNKNOWN -> "未检测"
}

@Composable
fun statusColor(status: Status): Color {
    val p = statusPalette()
    return when (status) {
        // 语义色：绿 / 琥珀 / 紫 / 红（深色下自动换提亮版本）
        Status.OK -> p[0]
        Status.SLOW -> p[1]
        Status.ERROR -> p[2]
        Status.DOWN -> p[3]
        Status.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
        Status.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
}

/**
 * 状态徽标：圆形底 + 实心圆点，保持克制。
 * 检测中直接放原生 LoadingIndicator，不再自绘。
 */
@Composable
fun StatusBadge(status: Status, size: Int = 40) {
    val accent = statusColor(status)
    val bg by animateColorAsState(
            accent.copy(alpha = 0.14f),
            MaterialTheme.motionScheme.defaultEffectsSpec<Color>(),
            label = "badgeBg",
        )

    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (status == Status.CHECKING) {
            // 规范：一组项目同时加载时只用一个总指示器，行内只做呼吸点
            val breath = rememberInfiniteTransition(label = "breath")
            val dotAlpha by breath.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "dotAlpha",
            )
            Box(
                Modifier
                    .size((size * 0.34f).dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(accent),
            )
        } else {
            Box(
                Modifier
                    .size((size * 0.34f).dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

/**
 * 阶段条（ghcJ 版）：
 * - 检测中：四段灰色、等宽
 * - 出结果：宽度按 DNS/TCP/TLS/HTTP 耗时比例，颜色变回各自的阶段色
 * - 两个方向都有 420ms 过渡（重新检测也会平滑回灰等宽）
 */
@Composable
fun StageStrip(probe: Probe, modifier: Modifier = Modifier) {
    val values = listOf(probe.dnsMs ?: 0L, probe.tcpMs ?: 0L, probe.tlsMs ?: 0L, probe.httpMs ?: 0L)
    val colors = listOf(
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.outline,
    )
    val labels = listOf("DNS", "TCP", "TLS", "HTTP")
    val spec = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = 0.001f,
    )
    val measured = probe.status != Status.CHECKING && probe.status != Status.UNKNOWN

    // 目标份额：检测中四段等宽；出结果后按耗时归一化，0 耗时段份额为 0。
    // 直接对“最终份额”做一条弹簧，不再先动画原始耗时、再套一层归一化动画。
    val targetShares: List<Float> = if (!measured) {
        List(4) { 0.25f }
    } else {
        val active = values.indices.filter { values[it] > 0L }
        val sum = active.sumOf { values[it].toDouble() }.toFloat()
        List(4) { i ->
            if (i in active && sum > 0.001f) values[i] / sum else 0f
        }
    }
    val s0 by animateFloatAsState(targetShares[0], spec, label = "s0")
    val s1 by animateFloatAsState(targetShares[1], spec, label = "s1")
    val s2 by animateFloatAsState(targetShares[2], spec, label = "s2")
    val s3 by animateFloatAsState(targetShares[3], spec, label = "s3")
    val sharesAnimated = listOf(s0, s1, s2, s3)

    // 0 = 全灰等宽（检测中），1 = 彩色按耗时比例（已出结果）
    val phase by animateFloatAsState(
        targetValue = if (measured) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "stripPhase",
    )
    val grayColor = MaterialTheme.colorScheme.outlineVariant
    val tint = colors.mapIndexed { i, c ->
        androidx.compose.ui.graphics.lerp(grayColor, c, phase)
    }

    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(3.dp)) {
            val sum = sharesAnimated.sum()
            if (sum <= 0.0001f) return@Canvas
            val gapPx = 4.dp.toPx()
            // 缝隙算在每段自己的槽位里：段归零时槽位和它后面的缝隙一起收掉，
            // 不再单独动画一个“缝隙数量”，也就不会和宽度动画错拍。
            val last = sharesAnimated.indexOfLast { it > 0.0005f }
            var x = 0f
            sharesAnimated.forEachIndexed { i, n ->
                if (n <= 0.0005f) return@forEachIndexed
                val slot = size.width * (n / sum)
                val w = if (i == last) slot else (slot - gapPx).coerceAtLeast(0f)
                drawRoundRect(
                    color = tint[i],
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                x += slot
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            sharesAnimated.forEachIndexed { i, n ->
                if (n <= 0.0005f) return@forEachIndexed
                Text(
                    labels[i],
                    style = MaterialTheme.typography.labelSmall,
                    color = tint[i],
                    modifier = Modifier.weight(n.coerceAtLeast(0.0001f)),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun CircleIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    containerColor: Color = if (MaterialTheme.colorScheme.surfaceContainer.luminance() > 0.5f)
        Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.04f),
) {
    // 圆形底色与点击/涟漪范围同尺寸，并由 Shape 裁切
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(size).clip(CircleShape),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
/**
 * Skeleton loader（transitions 规范里的标准模式）：
 * 首次加载时用脉冲占位，内容就绪再淡入，稳定布局、降低“空屏”感。
 */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val bar = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cardSurfaceColor(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bar.copy(alpha = pulse * 0.6f)),
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .height(12.dp)
                        .fillMaxWidth(0.55f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bar.copy(alpha = pulse * 0.6f)),
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .height(10.dp)
                        .fillMaxWidth(0.35f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(bar.copy(alpha = pulse * 0.4f)),
                )
            }
        }
    }
}

/** 卡片外壳：Surface 自绘（ghcJ 版）：纯白 + outlineVariant 1dp + 2dp 阴影。 */
@Composable
fun CardSurface(
    modifier: Modifier = Modifier,
    shapeRadius: Int = 12,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    CardSurfaceFx(modifier = modifier, radius = shapeRadius.toFloat(), onClick = onClick, content = content)
}

/** 圆角可传小数，方便展开时做半径补间。 */
@Composable
fun CardSurfaceFx(
    modifier: Modifier = Modifier,
    radius: Float = 16f,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = cardSurfaceColor(),
            modifier = modifier.fillMaxWidth(),
        ) { content() }
    } else {
        Surface(
            shape = shape,
            color = cardSurfaceColor(),
            modifier = modifier.fillMaxWidth(),
        ) { content() }
    }
}
/** 分组标题：左标题 + 右侧数量。 */
@Composable
fun SectionHeader(text: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 统计小块：色点 + 数字 + 标签。 */
@Composable
fun StatTile(
    label: String,
    value: Int,
    color: Color,
    emphasized: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(6.dp))
                Text(
                    "$value",
                    style = if (emphasized) MaterialTheme.typography.titleMediumEmphasized
                    else MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 迷你趋势线。 */
@Composable
fun Sparkline(values: List<Long>, modifier: Modifier = Modifier, color: Color) {
    if (values.size < 2) return
    Canvas(modifier.fillMaxWidth().height(28.dp)) {
        val max = values.max().coerceAtLeast(1L).toFloat()
        val step = size.width / (values.size - 1)
        var prevX = 0f
        var prevY = size.height - (values[0] / max) * size.height
        for (i in 1 until values.size) {
            val x = i * step
            val y = size.height - (values[i] / max) * size.height
            drawLine(
                color = color,
                start = Offset(prevX, prevY),
                end = Offset(x, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            prevX = x
            prevY = y
        }
    }
}

private const val ROT_MS = 4666

/** 与 ghcJ 反编译出的常量一致：morph = spring(1, 200, 0.1)；步进旋转 = spring(1, 200)。 */
private val MorphSpec: SpringSpec<Float> = spring(
    dampingRatio = 1f,
    stiffness = 200f,
    visibilityThreshold = 0.1f,
)
private val StepRotationSpec: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 200f)
// 每个形状的变形时长与停顿；停顿设 0 = 连续变形，不出现“卡一下”
private const val SEG_MS = 500f
private const val DWELL_MS = 0f
private const val SEG_DELAY = 650L

/**
 * 形状变形加载器：参数照搬 material3 1.5.0 的 LoadingIndicatorImpl。
 * 旋转 tween(4666ms) 线性 360°/圈；morph spring(0.6,200) 但阻尼改 1.0（去掉回抽）；
 * 每段 650ms 后 +90° 步进旋转，跑完切下一个形状。
 */
@Composable
fun MorphSpinner(modifier: Modifier = Modifier, color: Color) {
    val polygons = remember { LoadingIndicatorDefaults.IndeterminateIndicatorPolygons }
    val morphs = remember(polygons) {
        polygons.indices.map { i -> Morph(polygons[i], polygons[(i + 1) % polygons.size]) }
    }
    val bounds = remember(morphs) {
        if (morphs.isEmpty()) {
            null
        } else {
            var l = Float.MAX_VALUE
            var t = Float.MAX_VALUE
            var r = -Float.MAX_VALUE
            var b = -Float.MAX_VALUE
            morphs.forEach { m ->
                listOf(m.toPath(0f).getBounds(), m.toPath(1f).getBounds()).forEach { rc ->
                    l = minOf(l, rc.left)
                    t = minOf(t, rc.top)
                    r = maxOf(r, rc.right)
                    b = maxOf(b, rc.bottom)
                }
            }
            Rect(l, t, r, b)
        }
    }

    // 与 ghcJ 一致：旋转用 Animatable 连续自转，形状与 90° 步进各用一条 spring
    val rotation = remember { Animatable(0f) }
    val stepRotation = remember { Animatable(0f) }
    val morphT = remember { Animatable(0f) }
    var seg by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        launch {
            rotation.animateTo(360f, infiniteRepeatable(tween(4666, easing = LinearEasing)))
        }
        while (true) {
            kotlinx.coroutines.coroutineScope {
                // 旧版是并行的：变形一启动，90° 步进旋转同时开始
                val morphJob = async { morphT.animateTo(1f, MorphSpec) }
                launch { stepRotation.animateTo(stepRotation.value + 90f, StepRotationSpec) }
                delay(650)
                morphJob.await()
            }
            seg = (seg + 1) % morphs.size
            morphT.snapTo(0f)
        }
    }

    Canvas(modifier) {
        val box = bounds ?: return@Canvas
        if (morphs.isEmpty()) return@Canvas
        val path = morphs[seg].toPath(morphT.value.coerceIn(0f, 1f))
        val side = maxOf(box.width, box.height).coerceAtLeast(0.0001f)
        val radius = minOf(size.width, size.height) / 2f
        withTransform({
            translate(size.width / 2f, size.height / 2f)
            // 连续自转 + 每段结束再以 spring 转 90°
            rotate(rotation.value + stepRotation.value, pivot = Offset.Zero)
            scale(radius * 2f / side, radius * 2f / side, pivot = Offset.Zero)
            translate(-box.center.x, -box.center.y)
        }) {
            drawPath(path, color)
        }
    }
}
