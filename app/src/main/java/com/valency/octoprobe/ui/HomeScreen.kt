package com.valency.octoprobe.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ripple
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import android.os.Build
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.res.stringResource
import com.valency.octoprobe.R
import com.valency.octoprobe.data.GitHubSites
import com.valency.octoprobe.data.Site
import com.valency.octoprobe.net.Probe
import com.valency.octoprobe.net.ProbeError
import com.valency.octoprobe.net.Status
import com.valency.octoprobe.state.CheckerViewModel
import com.valency.octoprobe.state.AppSettings
import kotlin.math.PI
import com.valency.octoprobe.state.Filter
import com.valency.octoprobe.util.Haptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection

data class Stats(
    val ok: Int,
    val slow: Int,
    val warn: Int,
    val down: Int,
    val total: Int,
    val done: Int,
)

private val RingEase = CubicBezierEasing(0.25f, 0f, 0.1f, 1f)

/**
 * 规范要求：进度很低时活动指示器应呈现为一个圆点，而不是完全不可见。
 * 0 仍为 0（表示“没有”），非 0 但很小时抬到 1% 让圆点可见。
 */
private fun dotFloor(value: Float): Float =
    if (value <= 0f) 0f else value.coerceAtLeast(0.01f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit = {},
    vm: CheckerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val probes = vm.probes
    val all = GitHubSites.all

    val stats = remember(probes, vm.roundDone) {
        val values = probes.values
        Stats(
            ok = values.count { it.status == Status.OK },
            slow = values.count { it.status == Status.SLOW },
            warn = values.count { it.status == Status.ERROR },
            down = values.count { it.status == Status.DOWN },
            total = all.size,
            done = vm.roundDone,
        )
    }

    val visible = remember(probes, vm.filter) {
        when (vm.filter) {
            Filter.ALL -> all
            Filter.PROBLEM -> all.filter {
                probes[it.host]?.status in listOf(Status.SLOW, Status.ERROR, Status.DOWN)
            }.sortedBy {
                when (probes[it.host]?.status) {
                    Status.DOWN -> 0
                    Status.ERROR -> 1
                    else -> 2
                }
            }
            Filter.STABLE -> all.filter { probes[it.host]?.status == Status.OK }
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapseDp = 76.dp
    val collapsePx = with(androidx.compose.ui.platform.LocalDensity.current) { collapseDp.toPx() }
    val deadZonePx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    val collapseState = remember(listState, collapsePx) {
        derivedStateOf {
            val offset = if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                collapsePx
            }
            (offset / collapsePx).coerceIn(0f, 1f)
        }
    }
    val collapse = collapseState.value
    // 顶栏背景高斯模糊（API31+）：把列表内容录进 GraphicsLayer，顶栏高度内重放+BlurEffect
    val contentLayer = rememberGraphicsLayer()
    val headerTint = MaterialTheme.colorScheme.surfaceContainer
    val headerLight = headerTint.luminance() > 0.5f
    val blurPx = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }
    val canBlur = Build.VERSION.SDK_INT >= 31
    val halfBlurPx = blurPx / 1.41421356f
    val blurEffect = remember(halfBlurPx) { BlurEffect(halfBlurPx, halfBlurPx, TileMode.Decal) }
    val secondLayer = rememberGraphicsLayer()
    val blurMarginPx = blurPx * 3f
    val headerBottomPx = with(androidx.compose.ui.platform.LocalDensity.current) { (topInset + 64.dp).toPx() }
    val blurActive = canBlur && collapse > 0.001f
    // 只在「部分收起」时按位置吸附

    // 只在「部分收起」时按位置吸附（上=展开、下=收起）；完全收起后不再自动动
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex == 0) {
            val off = listState.firstVisibleItemScrollOffset.toFloat()
            if (off > 0f && off < collapsePx - 1f) {
                val target = if (off > collapsePx / 2f) collapsePx else 0f
                listState.animateScrollBy(target - off, tween(220, easing = FastOutSlowInEasing))
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(canvasColor()),
    ) {
        if (canBlur) {
            Box(
                Modifier
                    .size(1.dp)
                    .graphicsLayer { renderEffect = blurEffect }
                    .graphicsLayer { renderEffect = blurEffect }
                    .background(headerTint),
            )
        }
        // 越界回弹由根部的 ProvideBounceOverscroll 统一提供
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().drawWithContent {
                if (blurActive) {
                    contentLayer.renderEffect = blurEffect
                    contentLayer.record(
                                    size = IntSize(size.width.roundToInt(), (headerBottomPx + blurMarginPx).roundToInt()),
                                ) { this@drawWithContent.drawContent() }
                    secondLayer.renderEffect = blurEffect
                                secondLayer.record(
                                    size = IntSize(size.width.roundToInt(), (headerBottomPx + blurMarginPx).roundToInt()),
                                ) { drawLayer(contentLayer) }
                                clipRect(bottom = headerBottomPx) { drawLayer(secondLayer) }
                    clipRect(top = headerBottomPx) { this@drawWithContent.drawContent() }
                } else {
                    this@drawWithContent.drawContent()
                }
            },
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInset + 152.dp,
                bottom = 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("hero") { HeroCard(stats, vm) }

            item("filters") {
                Box(Modifier.padding(top = 14.dp, bottom = 2.dp)) {
                    FilterBar(current = vm.filter, stats = stats, total = all.size) { vm.selectFilter(it) }
                }
            }

            if (vm.filter == Filter.ALL) {
                GitHubSites.categories.forEach { category ->
                    val group = visible.filter { it.category == category }
                    if (group.isNotEmpty()) {
                        item("sec_${category.name}") { SectionHeader(stringResource(category.labelRes), group.size) }
                        items(group, key = { it.host }) { site ->
                            SiteRow(site, probes[site.host])
                        }
                    }
                }
            } else {
                if (visible.isEmpty()) {
                    item("empty") { EmptyHint() }
                }
                items(visible, key = { it.host }) { site ->
                    SiteRow(site, probes[site.host])
                }
            }
        }

        // 顶栏底：随折叠淡入 + 高斯模糊（API31+）；低版本退回半透明底色
        Box(
            Modifier
                .fillMaxWidth()
                .height(topInset + 64.dp)
                .clipToBounds()
                .drawBehind {
                    if (collapse > 0.001f) {
                        if (!canBlur) {
                            drawRect(headerTint.copy(alpha = collapse * 0.86f))
                        }
                    }
                },
        )

        // 唯一的一个标题元素：位置、字号随折叠变化；字重与设置页标题严格一致（SemiBold）
        val titleSize = lerp(34.sp, 22.sp, collapse)
        Column(
            Modifier.padding(
                start = 24.dp,
                top = topInset + lerp(88.dp, 13.dp, collapse),
            ),
        ) {
            Text(
                text = "OctoProbe",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = GoogleSansRounded,
                    fontSize = titleSize,
                    lineHeight = (titleSize.value * 1.25f).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 副标题已删除，但占位高度保留，保证折叠曲线的位移量不变
            Spacer(Modifier.height(18.dp))
        }

        CircleIconButton(
            onClick = onOpenSettings,
            icon = Icons.Filled.Settings,
            contentDescription = stringResource(R.string.action_settings),
            size = 40.dp,
            iconSize = 24.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topInset + 8.dp, end = 24.dp),
        )
        // 刷新按钮：强调色；按下时圆角半径收敛，规则与分页栏按钮组一致（large 16dp → small 8dp）
        val fabInteraction = remember { MutableInteractionSource() }
        val fabPressed by fabInteraction.collectIsPressedAsState()
        val fabShape = rememberPressMorphShape(
            restCorner = CornerRestLarge,
            pressedCorner = CornerPressedSmall,
            pressed = fabPressed,
        )
        FloatingActionButton(
            onClick = {
                Haptics.tick(context, strong = true)
                vm.launchRun()
            },
            shape = fabShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            interactionSource = fabInteraction,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp),
        ) {
            val running = vm.running
            val spin = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(running) {
                if (running) {
                    // 点击瞬间加速旋转，边转边过渡到 loader
                    spin.animateTo(
                        spin.value + 540f,
                        tween(420, easing = androidx.compose.animation.core.FastOutLinearInEasing),
                    )
                } else {
                    // 结束后从 loader 回到图标：转到下一个 360° 整数倍再停，方向始终一致
                    val target = kotlin.math.ceil(spin.value / 360f) * 360f
                    spin.animateTo(
                        target,
                        tween(620, easing = androidx.compose.animation.core.LinearOutSlowInEasing),
                    )
                }
            }
            Crossfade(targetState = running, animationSpec = tween(320), label = "fabContent") { busy ->
                if (busy) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        MorphSpinner(Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                    }
                } else {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        modifier = Modifier.graphicsLayer { rotationZ = spin.value },
                    )
                }
            }
        }
    }
}

/**
 * 分页栏（ghcJ 版）：三段独立胶囊，段间留缝。
 * 按下 / 选中时做形状 + 长度变形（Android 16 任务栏那种手感）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilterBar(current: Filter, stats: Stats, total: Int, onSelect: (Filter) -> Unit) {
    val entries = listOf(
        Filter.ALL to stringResource(R.string.filter_all, total),
        Filter.PROBLEM to stringResource(R.string.filter_problem, stats.slow + stats.warn + stats.down),
        Filter.STABLE to stringResource(R.string.filter_stable, stats.ok),
    )
    // 未选中段的底色来自 ToggleButtonDefaults 的 surfaceContainer（= 页面画布）。
    // 只在这一个子树里把 surfaceContainer 提到 surfaceContainerLow，
    // 让它比背景浅一档，组件自身的按压/选中动画一行不动。
    androidx.compose.material3.MaterialTheme(
        colorScheme = androidx.compose.material3.MaterialTheme.colorScheme.copy(
            surfaceContainer = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
    androidx.compose.material3.ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth(),
    ) {
        entries.forEach { (filter, label) ->
            toggleableItem(
                checked = current == filter,
                label = label,
                onCheckedChange = { onSelect(filter) },
            )
        }
    }
    }
}

@Composable
private fun HeroCard(stats: Stats, vm: CheckerViewModel) {
    val total = stats.total.coerceAtLeast(1)
    val normalRatio = (vm.roundOk + vm.roundSlow).toFloat() / total
    val badRatio = (stats.warn + stats.down).toFloat() / total

    val animNormal by animateFloatAsState(
        targetValue = normalRatio,
        animationSpec = tween(durationMillis = 760, easing = RingEase),
        label = "ringNormal",
    )
    val animBad by animateFloatAsState(
        targetValue = badRatio,
        animationSpec = tween(durationMillis = 760, easing = RingEase),
        label = "ringBad",
    )

    val timeText = remember(vm.lastRunAt) {
        if (vm.lastRunAt == 0L) "—" else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(vm.lastRunAt))
    }

    val ringColor = MaterialTheme.colorScheme.primary
    // 环的四段颜色与右侧统计块的圆点配色完全一致，且深色下自动提亮
    val palette = statusPalette()
    val okColor = palette[0]
    val slowColor = palette[1]
    val errorColor = palette[2]
    val downColor = palette[3]
    val trackColor = MaterialTheme.colorScheme.secondaryContainer

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val totalF = stats.total.coerceAtLeast(1).toFloat()
                // 环走“本轮进度”：即使卡片保留上一轮结果，环也要显示检测中的灰段
                val okF by animateFloatAsState(
                    vm.roundOk / totalF,
                    spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.00001f,
                    ),
                    label = "ringOk",
                )
                val slowF by animateFloatAsState(
                    vm.roundSlow / totalF,
                    spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.00001f,
                    ),
                    label = "ringSlow",
                )
                val errorF by animateFloatAsState(
                    vm.roundWarn / totalF,
                    spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.00001f,
                    ),
                    label = "ringError",
                )
                val downF by animateFloatAsState(
                    vm.roundDown / totalF,
                    spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.001f,
                    ),
                    label = "ringBad",
                )
                // 灰段取补数：保证任何时刻一圈都被填满，不会在补间期间留空洞
                val darkNow = LocalDarkTheme.current
                val seedNow = Color(AppSettings.primarySeed)
                // 只调 Hero 环自己：从 hero 底色往文字方向压一点，
                // 得到“比 hero 稍浓”的同色轨道；不改全局强调色。
                val heroColor = MaterialTheme.colorScheme.primaryContainer
                val pendingColor = remember(heroColor, darkNow) {
                    val target = if (darkNow) Color.White else Color.Black
                    lerp(heroColor, target, 0.10f)
                }
                // 用本轮目标计数判断，而不是等动画值跨过阈值，避免中途再改目标造成“顿一下”
                val targetActiveCount = listOf(
                    vm.roundOk, vm.roundSlow, vm.roundWarn, vm.roundDown,
                    (stats.total - vm.roundOk - vm.roundSlow - vm.roundWarn - vm.roundDown).coerceAtLeast(0),
                ).count { it > 0 }
                // 只剩一种颜色：缝隙、端点收圆与弧长共用同一条 spring，一次性收口
                val seam by animateFloatAsState(
                    targetValue = if (targetActiveCount <= 1) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "ringSeam",
                )

                Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                    // ghcJ 版观感：一圈三段（紫=正常/偏慢，红=异常/不可达，灰=未出结果）
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        val inset = stroke / 2f
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val radiusPx = arcSize.width / 2f
                        // 圆头端点向外溢出 stroke/2，换算成角度后从弧长里扣掉
                        val capDeg = (stroke / 2f) / radiusPx * (180f / Math.PI.toFloat())
                        val visualGapDeg = 15f * 360f / (2f * Math.PI.toFloat() * radiusPx)
                        val gapDeg = visualGapDeg.coerceAtMost(24f)
                        // 最小可见弧长：占比再小也留这么长，避免细条直接消失
                        val minDeg = 9f

                        // 每条 = 一个站点的角度，30 个站点 => 12°/格；段边界永远落在整格上
                        val slots = stats.total.coerceAtLeast(1).toFloat()
                        val itemDeg = 360f / slots
                        val minSweep = 2.5f
                        data class Arc(val frac: Float, val color: Color, val isPending: Boolean = false)
                        val arcs = listOf(
                            Arc(okF.coerceAtLeast(0f), okColor),
                            Arc(slowF.coerceAtLeast(0f), slowColor),
                            Arc(errorF.coerceAtLeast(0f), errorColor),
                            Arc(downF.coerceAtLeast(0f), downColor),
                            Arc((1f - okF - slowF - errorF - downF).coerceAtLeast(0f), pendingColor, isPending = true),
                        )
                        val drawnCount = listOf(
                            okF, slowF, errorF, downF,
                            (1f - okF - slowF - errorF - downF).coerceAtLeast(0f),
                        ).count { it * 360f > 0.01f }
                        var cursor = -90f
                        arcs.forEach { arc ->
                            val nominal = arc.frac * 360f
                            if (nominal > 0.01f) {
                                if (drawnCount <= 1 && nominal > 359.5f && seam > 0.995f) {
                                    drawArc(
                                        color = arc.color,
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                                    )
                                    cursor += nominal
                                    return@forEach
                                }
                                // 缝隙以边界为中心；圆头端点始终保留，缝合时只收缝隙
                                val gapNow = gapDeg * (1f - seam)
                                val capNow = capDeg
                                // 彩色条：缝宽固定不变，宁可条变短（短到放不下圆头就退化成圆点、再淡出），
                                // 也不为了凑出一条细线去压窄缝宽——否则不同长度的条之间间距不相等。
                                // 灰段是补数占位，保留原来的「缝最多让到刚好留一条细线」的行为。
                                val gapHere = if (arc.isPending) {
                                    gapNow.coerceAtMost(
                                        (nominal - capNow * 2f - minSweep * (1f - seam)).coerceAtLeast(0f),
                                    )
                                } else {
                                    gapNow
                                }
                                val sweep = nominal - gapHere - capNow * 2f
                                val fade = if (arc.isPending) {
                                    (nominal / (capNow * 2f + gapNow).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                                } else {
                                    // 彩色条：sweep>0 时 fade=1；退化成圆点后随剩余长度线性降到 0，
                                    // 这样条长趋近 0 时仍是原来的「缩短→圆点→淡出」消失过程
                                    ((nominal - gapHere) / (capNow * 2f).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                                }
                                val startA = cursor + gapHere / 2f + capNow
                                // 一条 Stroke 直接带圆头端点：单个绘制几何，不存在两层叠加
                                // sweep 为 0 时 drawArc 不一定能画出圆点，统一走圆点分支
                                if (sweep > 0.05f) {
                                    drawArc(
                                        color = arc.color.copy(alpha = fade),
                                        startAngle = startA,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                                    )
                                } else {
                                    val local = if (arc.isPending) nominal - gapNow else nominal - gapHere
                                    val drawDot = if (arc.isPending) sweep > -0.01f && local > 0.01f else local > 0.01f
                                    if (drawDot) {
                                        val ang = cursor + nominal / 2f
                                        val rad = Math.toRadians(ang.toDouble())
                                        drawCircle(
                                            color = arc.color.copy(alpha = fade),
                                            radius = stroke / 2f,
                                            center = Offset(
                                                size.width / 2f + radiusPx * Math.cos(rad).toFloat(),
                                                size.height / 2f + radiusPx * Math.sin(rad).toFloat(),
                                            ),
                                        )
                                    }
                                }
                            }
                            cursor += nominal
                        }
                    }

                    Crossfade(targetState = vm.running, animationSpec = tween(200), label = "ringCenter") { running ->
                        Column(
                            modifier = Modifier.height(62.dp).width(92.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (running) {
                                // ghcJ 版观感：contained 容器 + 自研 MorphSpinner（官方参数、去掉回抽）
                                Surface(
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = Color.White.copy(alpha = 0.22f),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        MorphSpinner(
                                            Modifier.size(24.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    "${(normalRatio * 100).toInt()}%",
                                    style = MaterialTheme.typography.displaySmallEmphasized.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    stringResource(R.string.stat_ok),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(18.dp))

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.stat_ok), vm.roundOk, StatusOk, false, Modifier.weight(1f))
                        StatTile(stringResource(R.string.stat_slow), vm.roundSlow, StatusSlow, false, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(stringResource(R.string.stat_error), vm.roundWarn, StatusError, false, Modifier.weight(1f))
                        StatTile(stringResource(R.string.stat_down), vm.roundDown, StatusDown, false, Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (vm.running) stringResource(R.string.hero_checking, stats.done, stats.total)
                    else stringResource(R.string.hero_round, vm.round, vm.lastRoundMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.hero_updated, timeText),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.62f),
                )
            }
        }
    }
}

private val BackOut = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

@Composable
private fun SiteRow(site: Site, probe: Probe?) {
    var expanded by remember { mutableStateOf(false) }
    val status = probe?.status ?: Status.UNKNOWN
    val accent = statusColor(status)

    val radius by animateFloatAsState(
        targetValue = if (expanded) 22f else 16f,
        animationSpec = tween(
            260,
            
            easing = FastOutSlowInEasing,
        ),
        label = "rowRadius",
    )

    // 整卡可点：原生涟漪跟着卡片尺寸一起长大，展开之后也能覆盖到新区域
    CardSurfaceFx(radius = radius, onClick = { expanded = !expanded }) {
        Column {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(site.titleRes),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        site.host,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    when (status) {
                        Status.OK, Status.SLOW -> "${probe?.totalMs ?: 0} ms"
                        Status.CHECKING, Status.UNKNOWN -> "—"
                        Status.ERROR -> "HTTP ${probe?.code ?: "?"}"
                        else -> stringResource(R.string.err_timeout)
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                    ),
                    color = accent,
                    maxLines = 1,
                )
            }

            // 收起状态贴卡片底边；展开时内容往下长，阶段条不跟着下边界跑
            if (AppSettings.showStageStrip) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    StageStrip(probe ?: Probe(site.host))
                }
            }

            AnimatedVisibility(
                visible = expanded,
                // 统一用 tween：不再出现“有时回弹、有时不回弹”
                enter = expandVertically(
                    animationSpec = tween(300, easing = BackOut),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = tween(160)),
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStat("DNS", "${probe?.dnsMs ?: 0} ms", Modifier.weight(1f))
                        MiniStat("TCP", "${probe?.tcpMs ?: 0} ms", Modifier.weight(1f))
                        MiniStat("TLS", "${probe?.tlsMs ?: 0} ms", Modifier.weight(1f))
                        MiniStat("HTTP", "${probe?.httpMs ?: 0} ms", Modifier.weight(1f))
                    }
                    if (!probe?.ip.isNullOrBlank()) {
                        Text(
                            stringResource(R.string.row_ip, probe?.ip ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val errText = when (probe?.errorKind) {
                        ProbeError.DNS -> stringResource(R.string.err_dns)
                        ProbeError.TIMEOUT -> stringResource(R.string.err_timeout)
                        ProbeError.TLS -> stringResource(R.string.err_tls)
                        ProbeError.REFUSED -> stringResource(R.string.err_refused)
                        else -> probe?.error
                    }
                    if (!errText.isNullOrBlank()) {
                        Text(
                            stringResource(R.string.row_error, errText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        stringResource(site.noteRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Sparkline(probe?.history ?: emptyList(), color = accent)
                }
            }
        }
    }
}

@Composable
private fun EmptyHint() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 空状态：花形底（M3 Expressive 形状语言）+ 列表图标
        val emptyBlob = remember {
            flowerPolygon(petals = 8, inner = 0.78f, phase = (PI / 8).toFloat(), rounding = 0.32f)
        }
        ExpressiveBlob(
            shapeA = emptyBlob,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(100.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.List,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.empty_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
