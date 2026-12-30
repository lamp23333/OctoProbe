package com.valency.octoprobe.ui

import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import com.valency.octoprobe.state.ProbeSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.toPath
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.Morph
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import android.os.Build
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import android.view.MotionEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.valency.octoprobe.R
import com.valency.octoprobe.ThemeTransition
import com.valency.octoprobe.data.GitHubSites
import com.valency.octoprobe.state.AppLanguage
import com.valency.octoprobe.state.AppSettings
import com.valency.octoprobe.state.ThemeMode
import com.valency.octoprobe.util.Haptics

/** 设置里的二级页面。 */
enum class SettingsPage { INTERVAL, CONCURRENCY, TIMEOUT, THEME, LANGUAGE, ACCENT, ABOUT, API }

private val BlockGap = 2.dp
private val BigCorner = 24.dp
private val SmallCorner = 5.dp

/** 块形状：组内首尾外角大、相邻内角小（竖着的 connected button group）。 */
private fun blockShape(index: Int, count: Int): Shape {
    val top = if (index == 0) BigCorner else SmallCorner
    val bottom = if (index == count - 1) BigCorner else SmallCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenPage: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val json = ProbeSnapshot.readJson(context)
                val out = context.contentResolver.openOutputStream(uri) ?: error("no stream")
                out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.isSuccess
            Toast.makeText(
                context,
                if (ok) R.string.export_done else R.string.export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    SettingsScaffold(title = stringResource(R.string.settings_title), onBack = onBack) { collapse ->
        SectionLabel(stringResource(R.string.section_check), collapseTop = collapse)
        Blocks(count = 4) { i, shape ->
            when (i) {
                0 -> SwitchBlock(
                    shape = shape,
                    title = stringResource(R.string.set_auto_title),
                    desc = stringResource(R.string.set_auto_desc),
                    checked = AppSettings.autoRefresh,
                    onChange = {
                        Haptics.tick(context)
                        AppSettings.updateAutoRefresh(it)
                    },
                )
                1 -> NavBlock(shape, stringResource(R.string.set_interval), intervalLabel(AppSettings.intervalSec)) {
                    Haptics.tick(context); onOpenPage(SettingsPage.INTERVAL)
                }
                2 -> NavBlock(shape, stringResource(R.string.set_concurrency), "${AppSettings.concurrency}") {
                    Haptics.tick(context); onOpenPage(SettingsPage.CONCURRENCY)
                }
                else -> NavBlock(shape, stringResource(R.string.set_timeout), stringResource(R.string.unit_seconds, AppSettings.timeoutSec)) {
                    Haptics.tick(context); onOpenPage(SettingsPage.TIMEOUT)
                }
            }
        }

        SectionLabel(stringResource(R.string.section_appearance))
        Blocks(count = 5) { i, shape ->
            when (i) {
                0 -> NavBlock(shape, stringResource(R.string.set_accent), if (AppSettings.dynamicColor) stringResource(R.string.set_dynamic) else accentLabel(AppSettings.primarySeed)) {
                    Haptics.tick(context); onOpenPage(SettingsPage.ACCENT)
                }
                1 -> NavBlock(shape, stringResource(R.string.set_theme), themeLabel(AppSettings.themeMode)) {
                    Haptics.tick(context); onOpenPage(SettingsPage.THEME)
                }
                2 -> NavBlock(shape, stringResource(R.string.set_language), appLanguageLabel(AppSettings.language)) {
                    Haptics.tick(context); onOpenPage(SettingsPage.LANGUAGE)
                }
                3 -> SwitchBlock(
                    shape = shape,
                    title = stringResource(R.string.set_strip_title),
                    desc = stringResource(R.string.set_strip_desc),
                    checked = AppSettings.showStageStrip,
                    onChange = {
                        Haptics.tick(context)
                        AppSettings.updateShowStageStrip(it)
                    },
                )
                else -> SwitchBlock(
                    shape = shape,
                    title = stringResource(R.string.set_haptic_title),
                    desc = stringResource(R.string.set_haptic_desc),
                    checked = AppSettings.hapticEnabled,
                    onChange = {
                        AppSettings.updateHaptic(it)
                        Haptics.tick(context)
                    },
                )
            }
        }

        SectionLabel(stringResource(R.string.section_data))
        Blocks(count = 2) { i, shape ->
            when (i) {
                0 -> NavBlock(shape, stringResource(R.string.set_export_title), "") {
                    Haptics.tick(context)
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                    exportLauncher.launch("octoprobe-$stamp.json")
                }
                else -> NavBlock(
                    shape,
                    stringResource(R.string.set_api_title),
                    stringResource(if (AppSettings.apiEnabled) R.string.set_api_on else R.string.set_api_off),
                ) {
                    Haptics.tick(context)
                    onOpenPage(SettingsPage.API)
                }
            }
        }
        SectionLabel(stringResource(R.string.section_about))
        Blocks(count = 1) { _, shape ->
            NavBlock(shape, stringResource(R.string.set_about_octo), "") { onOpenPage(SettingsPage.ABOUT) }
        }

        Spacer(Modifier.height(32.dp))
    }
}

/** 二级设置页：一组 radio 选项。 */
@Composable
fun SettingsSubPage(page: SettingsPage, onBack: () -> Unit) {
    val context = LocalContext.current
    if (page == SettingsPage.ACCENT) {
        AccentPage(onBack)
        return
    }
    if (page == SettingsPage.ABOUT) {
        AboutPage(onBack)
        return
    }
    if (page == SettingsPage.API) {
        ApiPage(onBack)
        return
    }
    val title: String
    val options: List<Pair<Any, String>>
    val current: Any
    val apply: (Any) -> Unit
    when (page) {
        SettingsPage.INTERVAL -> {
            title = stringResource(R.string.set_interval)
            options = listOf(5, 15, 30, 60, 300).map {
                it as Any to intervalLabel(it)
            }
            current = AppSettings.intervalSec
            apply = { AppSettings.updateInterval(it as Int) }
        }
        SettingsPage.CONCURRENCY -> {
            title = stringResource(R.string.set_concurrency)
            options = listOf(2, 4, 8, 12).map { it as Any to stringResource(R.string.unit_parallel, it) }
            current = AppSettings.concurrency
            apply = { AppSettings.updateConcurrency(it as Int) }
        }
        SettingsPage.TIMEOUT -> {
            title = stringResource(R.string.set_timeout)
            options = listOf(3, 6, 10).map { it as Any to stringResource(R.string.unit_seconds, it) }
            current = AppSettings.timeoutSec
            apply = { AppSettings.updateTimeout(it as Int) }
        }
        SettingsPage.ACCENT -> {
            title = stringResource(R.string.set_accent)
            options = emptyList()
            current = 0
            apply = {}
        }
        SettingsPage.THEME -> {
            title = stringResource(R.string.set_theme)
            options = listOf(
                ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK,
            ).map { it as Any to themeLabel(it) }
            current = AppSettings.themeMode
            apply = {
                val mode = it as ThemeMode
                val act = context as? com.valency.octoprobe.MainActivity
                // 只有明暗真的变了才需要重建（比如系统浅色下从“跟随系统”切到“浅色”就不用）
                val needRebuild = act != null && act.darkForMode(mode) != act.currentDarkNow()
                if (act != null && needRebuild) {
                    // 先抓旧界面快照，拿到后再改主题并重建，重建后用淡出掩盖跳变
                    ThemeTransition.withSnapshot(act) { AppSettings.updateTheme(mode) }
                } else {
                    AppSettings.updateTheme(mode)
                }
            }
        }
        SettingsPage.LANGUAGE -> {
            title = stringResource(R.string.set_language)
            options = AppLanguage.entries.map { it as Any to appLanguageLabel(it) }
            current = AppSettings.language
            apply = { lang ->
                val act = context as? com.valency.octoprobe.MainActivity
                if (act != null) act.applyLanguage(lang as AppLanguage)
                else AppSettings.updateLanguage(lang as AppLanguage)
            }
        }
        SettingsPage.ABOUT -> error("AboutPage returns before reaching here")
        SettingsPage.API -> error("ApiPage returns before reaching here")
    }
    SettingsScaffold(title = title, onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        Blocks(count = options.size) { i, shape ->
            val (value, label) = options[i]
            RadioBlock(
                shape = shape,
                label = label,
                selected = value == current,
                onClick = {
                    Haptics.tick(context)
                    apply(value)
                    // 主题页选完停留在这里（要能继续看到当前选中的是哪项）；其余页选完自动返回
                    if (page != SettingsPage.THEME) onBack()
                },
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
internal fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    scrollEnabled: Boolean = true,
    /** 顶栏常驻：标题固定为收起态、不随滚动折叠（关于页用）。 */
    fixedHeader: Boolean = false,
    /** 内容撑满剩余高度且不滚动：内部才可以用 weight / 底部对齐（关于页用）。 */
    fillHeight: Boolean = false,
    content: @Composable (Float) -> Unit,
) {
    val scrollState = rememberScrollState()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapsePx = with(LocalDensity.current) { 76.dp.toPx() }
    val liftPx = with(LocalDensity.current) { 24.dp.toPx() }
    val collapseState = remember(scrollState, fixedHeader, collapsePx) {
        derivedStateOf {
            if (fixedHeader) 1f else (scrollState.value / collapsePx).coerceIn(0f, 1f)
        }
    }
    val collapse = collapseState.value
    // 顶栏背景高斯模糊：把内容录进 GraphicsLayer，在顶栏高度内重放并加 BlurEffect
    val contentLayer = rememberGraphicsLayer()
    val headerTint = MaterialTheme.colorScheme.surfaceContainer
    val headerLight = headerTint.luminance() > 0.5f
    val blurPx = with(LocalDensity.current) { 22.dp.toPx() }
    val canBlur = Build.VERSION.SDK_INT >= 31
    val halfBlurPx = blurPx / 1.41421356f
    val blurEffect = remember(halfBlurPx) { BlurEffect(halfBlurPx, halfBlurPx, TileMode.Decal) }
    val secondLayer = rememberGraphicsLayer()
    val blurMarginPx = blurPx * 3f
    val headerBottomPx = with(LocalDensity.current) { (topInset + 64.dp).toPx() }
    val blurActive = canBlur && collapse > 0.001f

    // 与主页同一套吸附：只在部分收起时按位置归位，完全收起后不再自动动
    if (!fixedHeader) LaunchedEffect(scrollState.isScrollInProgress) {
        if (!scrollState.isScrollInProgress) {
            val off = scrollState.value.toFloat()
            if (off > 0f && off < collapsePx - 1f) {
                val target = if (off > collapsePx / 2f) collapsePx.toInt() else 0
                scrollState.animateScrollTo(target, tween(220, easing = FastOutSlowInEasing))
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (canBlur) {
                Box(
                    Modifier
                        .size(1.dp)
                        .graphicsLayer { renderEffect = blurEffect }
                        .graphicsLayer { renderEffect = blurEffect }
                        .background(headerTint),
                )
            }
            val headSpace = topInset + if (fixedHeader) 84.dp else 152.dp
            if (fillHeight) {
                // 不滚动：直接把顶栏占位当 padding，内容高度 = 剩余高度
                Column(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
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
                        }
                        .graphicsLayer { translationY = -collapse * liftPx }
                        .padding(top = headSpace),
                ) {
                    content(collapse)
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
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
                        }
                        // 不再额外 translationY 上提内容（222 做法）：上提量已并入 collapsePx=76dp，
                        // 避免收起后内容被多顶一截、第一项被顶栏盖住。
                        .verticalScroll(scrollState, enabled = scrollEnabled),
                ) {
                    // 给展开态的标题留出空间；滚动时内容从顶栏下方穿过
                    Spacer(Modifier.height(headSpace))
                    content(collapse)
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

            CircleIconButton(
                onClick = onBack,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                size = 40.dp,
                iconSize = 24.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = topInset + 8.dp),
            )

            // 字重保持 SemiBold 不变，只改字号和位置
            val titleSize = lerp(34.sp, 22.sp, collapse)
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = GoogleSansRounded,
                    fontSize = titleSize,
                    lineHeight = (titleSize.value * 1.25f).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = lerp(24.dp, 76.dp, collapse),
                        top = topInset + lerp(88.dp, 13.dp, collapse),
                    ),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, collapseTop: Float = 0f) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = 28.dp,
            top = lerp(22.dp, 10.dp, collapseTop),
            bottom = 8.dp,
        ),
    )
}

@Composable
private fun Blocks(count: Int, content: @Composable (Int, Shape) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(BlockGap),
    ) {
        for (i in 0 until count) content(i, blockShape(i, count))
    }
}

@Composable
private fun BlockSurface(shape: Shape, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = cardSurfaceColor(), modifier = Modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Surface(shape = shape, color = cardSurfaceColor(), modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SwitchBlock(
    shape: Shape,
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    BlockSurface(shape) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            OctoSwitch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun NavBlock(shape: Shape, title: String, value: String, onClick: () -> Unit) {
    BlockSurface(shape, onClick) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoBlock(shape: Shape, key: String, value: String) {
    BlockSurface(shape) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(key, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 指向外部网页的行：右侧是“打开外链”箭头，而不是页内跳转的小箭头。 */
@Composable
private fun LinkBlock(shape: Shape, title: String, onClick: () -> Unit) {
    BlockSurface(shape, onClick) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RadioBlock(shape: Shape, label: String, selected: Boolean, onClick: () -> Unit) {
    BlockSurface(shape, onClick) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun intervalLabel(sec: Int): String = when (sec) {
    300 -> stringResource(R.string.interval_5min)
    else -> stringResource(R.string.unit_seconds, sec)
}

@Composable
private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
    ThemeMode.DARK -> stringResource(R.string.theme_dark)
}
@Composable
private fun appLanguageLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.SYSTEM -> stringResource(R.string.theme_system)
    AppLanguage.ZH_HANS -> stringResource(R.string.language_native_zh_hans)
    AppLanguage.ENGLISH -> stringResource(R.string.language_native_en)
    AppLanguage.JAPANESE -> stringResource(R.string.language_native_ja)
    AppLanguage.ZH_HANT_TW -> stringResource(R.string.language_native_zh_hant)
}


private data class AccentPreset(@StringRes val nameRes: Int, val argb: Long)

private val AccentPresets = listOf(
    AccentPreset(R.string.accent_indigo, 0xFF4F46E5L),
    AccentPreset(R.string.accent_blue, 0xFF2563EBL),
    AccentPreset(R.string.accent_sky, 0xFF0EA5E9L),
    AccentPreset(R.string.accent_cyan, 0xFF0E7490L),
    AccentPreset(R.string.accent_teal, 0xFF0D9488L),
    AccentPreset(R.string.accent_green, 0xFF15803DL),
    AccentPreset(R.string.accent_lime, 0xFF4D7C0FL),
    AccentPreset(R.string.accent_yellow, 0xFFCA8A04L),
    AccentPreset(R.string.accent_amber, 0xFFB45309L),
    AccentPreset(R.string.accent_orange, 0xFFEA580CL),
    AccentPreset(R.string.accent_red, 0xFFDC2626L),
    AccentPreset(R.string.accent_rose, 0xFFDB2777L),
    AccentPreset(R.string.accent_purple, 0xFF7C3AEDL),
    AccentPreset(R.string.accent_slate, 0xFF64748BL),
    AccentPreset(R.string.accent_ink, 0xFF1F2937L),
)

@Composable
private fun accentLabel(argb: Long): String {
    val preset = AccentPresets.firstOrNull { it.argb == argb }
    return if (preset != null) stringResource(preset.nameRes)
    else stringResource(R.string.accent_custom, argb and 0xFFFFFF)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val seedArgb = AppSettings.primarySeed.toInt()

    val hsv = remember {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(seedArgb, arr)
        arr
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    var paletteDragging by remember { mutableStateOf(false) }


    // 拖动期间绝不回写状态；抬手后种子已经是最终色，再同步一次即可。
    LaunchedEffect(seedArgb, paletteDragging) {
        if (!paletteDragging) {
            val arr = FloatArray(3)
            android.graphics.Color.colorToHSV(seedArgb, arr)
            // 纯黑/纯白/纯灰没有有效色相，colorToHSV 会返回 0（红）。
            // 这种情况保留当前色相，避免色相条突然跳回红色。
            if (arr[1] > 0.0001f) hue = arr[0]
            sat = arr[1]
            value = arr[2]
        }
    }

    // 关键：用本次触摸算出的 h/s/v 直接生成颜色，不读取可能过期的 state。
    fun writeColor(h: Float, s: Float, v: Float): Long {
        val argb = android.graphics.Color.HSVToColor(
            floatArrayOf(h, s, v),
        ).toLong() and 0xFFFFFFFFL
        AppSettings.updatePrimarySeed(argb, persist = false)
        return argb
    }

    // 手指在调色盘上时临时关掉页面滚动，避免纵向拖动被外层 scroll 抢走；
    // 抬手后恢复，页面其余区域仍可正常滚动。
    SettingsScaffold(
        title = stringResource(R.string.set_accent),
        onBack = onBack,
        scrollEnabled = !paletteDragging,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp),
            ) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp)),
                ) {
                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    paletteDragging = true
                                    fun update(p: Offset) {
                                        val s = (p.x / w).coerceIn(0f, 1f)
                                        val v = (1f - p.y / h).coerceIn(0f, 1f)
                                        sat = s
                                        value = v
                                        writeColor(hue, s, v)
                                    }
                                    update(down.position)
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (!change.pressed) break
                                        update(change.position)
                                        change.consume()
                                    }
                                    paletteDragging = false
                                    AppSettings.persistPrimarySeed()
                                }
                            },
                    ) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                listOf(Color.White, Color.hsv(hue, 1f, 1f)),
                            ),
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black),
                            ),
                        )
                        val px = sat * size.width
                        val py = (1f - value) * size.height
                        drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(px, py))
                        drawCircle(
                            Color.hsv(hue, sat, value),
                            radius = 7.dp.toPx(),
                            center = Offset(px, py),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                // 用 Slider 的 track 槽自己画彩虹色相条：默认 track 是 primary 单色，
                // 那就不是“色相条”了；自绘渐变才能保住原本的彩虹。thumb 仍用 M3 自带的。
                val hueState = remember { SliderState(hue, 0, 0f..360f) }
                LaunchedEffect(hue) {
                    if (hueState.value != hue) hueState.value = hue
                }
                Slider(
                    state = hueState,
                    onValueChange = {
                        hue = it
                        writeColor(it, sat, value)
                    },
                    onValueChangeFinished = { AppSettings.persistPrimarySeed() },
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                    track = { st ->
                        val range = st.trackRange
                        val frac = ((st.value - range.start) /
                            (range.endInclusive - range.start)).coerceIn(0f, 1f)
                        // 按 M3 SliderDefaults.Track 的形状自绘（16dp 细条 / 圆头 / thumb 两侧 6dp 空隙），
                        // 只把单色换成色相渐变 —— 保住 MD3E 的样子，同时又是「色相条」。
                        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                            val corner = size.height / 2f
                            val thumbW = 4.dp.toPx()
                            val gap = 6.dp.toPx()
                            val valueX = size.width * frac
                            val activeEnd = valueX - thumbW / 2f - gap
                            val inactiveStart = valueX + thumbW / 2f + gap
                            val rainbow = Brush.horizontalGradient(
                                (0..6).map { i -> Color.hsv(i * 60f, 1f, 1f) },
                                startX = 0f,
                                endX = size.width,
                            )
                            // 官方 Track：外端是圆头（cornerSize = 高度的一半），
                            // 贴 thumb 的内端只有 TrackInsideCornerSize = 2dp（偏直的）。
                            val inside = 2.dp.toPx()
                            fun seg(x0: Float, x1: Float, leftR: Float, rightR: Float) {
                                val w = x1 - x0
                                if (w <= 0f) return
                                val lr = leftR.coerceAtMost(w / 2f)
                                val rr = rightR.coerceAtMost(w / 2f)
                                val path = Path().apply {
                                    addRoundRect(
                                        RoundRect(
                                            Rect(x0, 0f, x1, size.height),
                                            topLeft = CornerRadius(lr, lr),
                                            topRight = CornerRadius(rr, rr),
                                            bottomLeft = CornerRadius(lr, lr),
                                            bottomRight = CornerRadius(rr, rr),
                                        ),
                                    )
                                }
                                drawPath(path, brush = rainbow)
                            }
                            seg(0f, activeEnd, corner, inside)
                            seg(inactiveStart, size.width, inside, corner)
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(seedArgb)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "#%06X".format(seedArgb and 0xFFFFFF),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.accent_pick),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            BlockSurface(blockShape(0, 1)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_dynamic), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.accent_dynamic_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OctoSwitch(checked = AppSettings.dynamicColor, onCheckedChange = {
                        Haptics.tick(context)
                        AppSettings.updateDynamicColor(it)
                    })
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.accent_preset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            // 预设色块：5 列、等比缩小；外角大圆角 / 内角小圆角（和设置页列表同一套规则）
            val presetRows = AccentPresets.chunked(5)
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(BlockGap),
            ) {
                presetRows.forEachIndexed { r, row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BlockGap),
                    ) {
                        row.forEachIndexed { c, preset ->
                            val firstRow = r == 0
                            val lastRow = r == presetRows.lastIndex
                            val firstCol = c == 0
                            val lastCol = c == row.lastIndex
                            PresetSwatch(
                                preset = preset,
                                selected = AppSettings.primarySeed == preset.argb,
                                onClick = {
                                    Haptics.tick(context)
                                    AppSettings.updatePrimarySeed(preset.argb)
                                },
                                bigTL = firstRow && firstCol,
                                bigTR = firstRow && lastCol,
                                bigBL = lastRow && firstCol,
                                bigBR = lastRow && lastCol,
                                modifier = Modifier.weight(1f).aspectRatio(1f),
                            )
                        }
                        repeat(5 - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}


/**
 * 预设色块的状态：未选中 = 方块（MaterialShapes.Square）；
 * 选中时先变圆（Square→Circle），再变成 12 瓣花（Circle→Cookie12Sided）并从中心旋转冒出。
 */
private val swatchSquareToCircle = Morph(MaterialShapes.Square, MaterialShapes.Circle)
private val swatchCircleToCookie = Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided)

@Composable
private fun PresetSwatch(
    preset: AccentPreset,
    selected: Boolean,
    onClick: () -> Unit,
    bigTL: Boolean,
    bigTR: Boolean,
    bigBL: Boolean,
    bigBR: Boolean,
    modifier: Modifier = Modifier,
) {
    val rounding = remember { Animatable(0f) }
    val flower = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        if (selected) {
            // 弹性只放在“方块变圆”这一段，三段显式关键帧：
            // 0 -> 1  : 方块变圆
            // 1 -> -0.5: 圆角回缩一截（比未选中时更方）
            // -0.5 -> 1: 回弹成正圆
            // 花形与变圆同时进行。
            launch {
                rounding.animateTo(1f, tween(130, easing = FastOutSlowInEasing))
                rounding.animateTo(0.85f, tween(140, easing = FastOutSlowInEasing))
                rounding.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
            }
            launch {
                flower.animateTo(1f, spring(dampingRatio = 1f, stiffness = 420f))
            }
        } else {
            launch { flower.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
            launch { rounding.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
        }
    }
    val color = Color(preset.argb)
    // 原生 Material clickable 涟漪：涟漪被 clip 到色块轮廓内。
    // 花形与文字画在点击层之上的第二层，所以涟漪不会盖到花（原生 ripple 不能挖洞）。
    val tForClip = rounding.value.coerceIn(0f, 1f)
    val shapeForClip = RoundedCornerShape(
        topStart = (if (bigTL) BigCorner else SmallCorner).let { it + (32.dp - it) * tForClip },
        topEnd = (if (bigTR) BigCorner else SmallCorner).let { it + (32.dp - it) * tForClip },
        bottomEnd = (if (bigBR) BigCorner else SmallCorner).let { it + (32.dp - it) * tForClip },
        bottomStart = (if (bigBL) BigCorner else SmallCorner).let { it + (32.dp - it) * tForClip },
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        // 第一层：彩色底形 + 原生 clickable 涟漪（clip 到色块形状）
        Box(
            Modifier.matchParentSize().clip(shapeForClip).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val rv = rounding.value
                val h = size.height
                val big = BigCorner.toPx()
                val small = SmallCorner.toPx()
                // 阶段①：圆角插值——从“外角大 / 内角小”的方块变成正圆
                // t=0 方块 / t=1 正圆；回缩过冲时 t 回到 0.85（只缩一点，四角同向单调变化）
                val t = rv.coerceIn(0f, 1f)
                val sTL = if (bigTL) big else small
                val sTR = if (bigTR) big else small
                val sBL = if (bigBL) big else small
                val sBR = if (bigBR) big else small
                fun rOf(s: Float): Float = s + (h / 2f - s) * t
                val rTL = rOf(sTL)
                val rTR = rOf(sTR)
                val rBL = rOf(sBL)
                val rBR = rOf(sBR)
                val base = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(0f, 0f, size.width, h),
                            topLeft = CornerRadius(rTL, rTL),
                            topRight = CornerRadius(rTR, rTR),
                            bottomRight = CornerRadius(rBR, rBR),
                            bottomLeft = CornerRadius(rBL, rBL),
                        ),
                    )
                }
                drawPath(base, color)
            }
        }
        // 第二层：花形（画在涟漪之上，不被涟漪覆盖）
        Canvas(Modifier.matchParentSize()) {
            val f = flower.value
            if (f > 0.001f) {
                val path = Path()
                swatchCircleToCookie.toPath(1f, path)
                path.transform(Matrix().apply { scale(size.width, size.height) })
                val bb = path.getBounds()
                path.translate(
                    Offset(
                        size.width / 2f - bb.center.x,
                        size.height / 2f - bb.center.y,
                    ),
                )
                val sc = 0.62f * (0.15f + 0.85f * f)
                withTransform({
                    rotate(degrees = -110f * (1f - f), pivot = center)
                    scale(scaleX = sc, scaleY = sc, pivot = center)
                }) {
                    drawPath(
                        path,
                        androidx.compose.ui.graphics.lerp(Color.White, color, 0.12f),
                    )
                }
            }
        }
        Text(
            stringResource(preset.nameRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) color
                else if (color.luminance() > 0.45f) Color.Black else Color.White,
        )
    }
}

/** 数据接口用法页：端点、命令示例与开关状态。 */
@Composable
private fun ApiPage(onBack: () -> Unit) {
    val auth = ProbeSnapshot.AUTHORITY
    val context = LocalContext.current
    SettingsScaffold(title = stringResource(R.string.api_usage_title), onBack = onBack) { _ ->
        // 开关内置在本页最上方，下面直接接端点、命令示例与提示
        Blocks(count = 1) { _, shape ->
            SwitchBlock(
                shape = shape,
                title = stringResource(R.string.set_api_title),
                desc = stringResource(R.string.set_api_desc),
                checked = AppSettings.apiEnabled,
                onChange = {
                    Haptics.tick(context)
                    AppSettings.updateApiEnabled(it)
                },
            )
        }
        SectionLabel(stringResource(R.string.api_usage_section_endpoints))
        Blocks(count = 4) { i, shape ->
            when (i) {
                0 -> TextBlock(shape, "content://$auth/probes", stringResource(R.string.api_desc_probes))
                1 -> TextBlock(shape, "content://$auth/probes/{host}", stringResource(R.string.api_desc_probe))
                2 -> TextBlock(shape, "content://$auth/meta", stringResource(R.string.api_desc_meta))
                else -> TextBlock(shape, "content://$auth/json", stringResource(R.string.api_desc_json))
            }
        }
        SectionLabel(stringResource(R.string.api_usage_section_cmd))
        Blocks(count = 3) { i, shape ->
            when (i) {
                0 -> TextBlock(shape, stringResource(R.string.api_cmd_query), "")
                1 -> TextBlock(shape, stringResource(R.string.api_cmd_query_host), "")
                else -> TextBlock(shape, stringResource(R.string.api_cmd_meta), "")
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** 标题 + 可选说明的文本块（接口地址、命令这类不该塞进 NavBlock 的长文本）。 */
@Composable
private fun TextBlock(shape: Shape, title: String, body: String) {
    BlockSurface(shape) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (body.isNotEmpty()) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 关于页：独立一级界面。顶栏常驻（fixedHeader），标题始终收起，不跟随滚动折叠。 */
@Composable
internal fun AboutPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }
    val debuggable = remember {
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    SettingsScaffold(title = stringResource(R.string.section_about), onBack = onBack, fixedHeader = true, fillHeight = true) {
        Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 按住蓄力、松手弹射：真实阻尼谐振子，蓄力随按住时长指数饱和
            val darkBars = LocalDarkTheme.current
            val logoPress = rememberSpringPressState()
            Image(
                painter = painterResource(
                    if (darkBars) R.drawable.ic_logo_dark else R.drawable.ic_logo_light,
                ),
                contentDescription = null,
                modifier = Modifier
                    .size(144.dp)
                    .springPress(logoPress),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                "OctoProbe",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }


        Blocks(count = 4) { i, shape ->
            when (i) {
                0 -> InfoBlock(shape, stringResource(R.string.about_version), if (debuggable) "$version (debug)" else version)
                1 -> InfoBlock(shape, stringResource(R.string.about_package), context.packageName)
                2 -> InfoBlock(shape, stringResource(R.string.about_sites), stringResource(R.string.about_sites_count, GitHubSites.all.size))
                3 -> LinkBlock(shape, stringResource(R.string.about_repo)) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/lamp23333/OctoProbe"),
                            ),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            stringResource(R.string.about_credit),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        }
    }
}
