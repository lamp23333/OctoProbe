package com.valency.octoprobe.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import com.valency.octoprobe.R
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.os.Build

private val Indigo = Color(0xFF4F46E5)
private val IndigoLight = Color(0xFFB7B2FF)
private val Teal = Color(0xFF0F766E)
private val TealLight = Color(0xFF6FD8C8)
private val Magenta = Color(0xFFB4237A)
private val Amber = Color(0xFFD97706)

// 浅色：偏深的语义色（白底上 4.5:1 左右）
val StatusOk = Color(0xFF2E9E6B)
val StatusSlow = Color(0xFFD98324)
val StatusError = Color(0xFF9A6BD8)
val StatusDown = Color(0xFFCD3B3B)

// 深色：同色相提亮，保证在 #111014 上仍有 ~6:1
val StatusOkDark = Color(0xFF5FD39B)
val StatusSlowDark = Color(0xFFF2B45A)
val StatusErrorDark = Color(0xFFC4A0FF)
val StatusDownDark = Color(0xFFFF8A80)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E1FF),
    onPrimaryContainer = Color(0xFF16114F),
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9F2EA),
    onSecondaryContainer = Color(0xFF04211D),
    tertiary = Magenta,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9EC),
    onTertiaryContainer = Color(0xFF3B0026),
    error = Color(0xFFB3261E),
    onError = Color.White,
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE6E1EC),
    onSurfaceVariant = Color(0xFF48454E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFEBF5),
    surfaceContainerHigh = Color(0xFFE9E5F0),
    surfaceContainerHighest = Color(0xFFE3DFEA),
    outline = Color(0xFF7A757F),
    outlineVariant = Color(0xFFCBC5D0),
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF241C6E),
    primaryContainer = Color(0xFF2B2560),
    onPrimaryContainer = Color(0xFFE7E2FF),
    secondary = TealLight,
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF0B5149),
    onSecondaryContainer = Color(0xFFC9F2EA),
    tertiary = Color(0xFFFFA9D0),
    onTertiary = Color(0xFF5C1139),
    tertiaryContainer = Color(0xFF822154),
    onTertiaryContainer = Color(0xFFFFD9EC),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF0F0E13),
    onBackground = Color(0xFFE8E4EF),
    surface = Color(0xFF0F0E13),
    onSurface = Color(0xFFE8E4EF),
    surfaceVariant = Color(0xFF48454E),
    onSurfaceVariant = Color(0xFFCAC4CF),
    surfaceContainerLowest = Color(0xFF14121A),
    surfaceContainerLow = Color(0xFF1A1720),
    surfaceContainer = Color(0xFF1F1C26),
    surfaceContainerHigh = Color(0xFF272433),
    surfaceContainerHighest = Color(0xFF322E3D),
    outline = Color(0xFF9A94A6),
    outlineVariant = Color(0xFF474254),
)

/** 主题是否处于深色。设置页里手动切换时也走这里，保证 canvas/card 跟随。 */
val LocalDarkTheme = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Google Sans Flex（官方 OFL 版，拉丁 + 常用符号 541 字形，只有 wght 轴 100–900）。
 * 中文按缺字回退到系统字体。通过 FontVariation 把同一份字体实例映射到不同字重。
 */
private val googleSansInstances: Array<Font> = (400..720 step 10).map { w ->
    Font(
        resId = R.font.google_sans,
        weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)),
    )
}.toTypedArray()

/** wght 轴按 10 一档注册：文本传入任意字重时取最近实例，观感接近无极。 */
val GoogleSans: FontFamily = FontFamily(*googleSansInstances)
/** 标题专用：Google Sans Flex Rounded（官方圆头家族，同样只带 wght 轴）。 */
private val googleSansRoundedInstances: Array<Font> = (400..720 step 10).map { w ->
    Font(
        resId = R.font.google_sans_rounded,
        weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)),
    )
}.toTypedArray()
val GoogleSansRounded: FontFamily = FontFamily(*googleSansRoundedInstances)

private fun Typography.withFamily(f: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun OctoProbeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val typography = remember { Typography().withFamily(GoogleSans) }
    val seed = androidx.compose.ui.graphics.Color(com.valency.octoprobe.state.AppSettings.primarySeed)
    val context = LocalContext.current
    val dynamic = com.valency.octoprobe.state.AppSettings.dynamicColor
    val scheme = remember(seed, darkTheme, dynamic, context) {
        if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (darkTheme) SeedScheme.dark(seed) else SeedScheme.light(seed)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = typography,
            motionScheme = MotionScheme.expressive(),
        ) {
            // 根节点不是 Surface 时，Compose 的内容色默认是黑；这里显式兜底
            androidx.compose.runtime.CompositionLocalProvider(
                LocalContentColor provides scheme.onBackground,
            ) { content() }
        }
    }
}

/** 卡片底色：纯白（旧版 ghcJ 的观感：白卡浮在淡紫布上）。 */
@Composable
fun cardSurfaceColor(): Color = if (LocalDarkTheme.current) {
    // 深色下卡片要比画布「亮」才浮得起来：#1F1C26 画布 / #272433 卡片
    MaterialTheme.colorScheme.surfaceContainerHigh
} else {
    MaterialTheme.colorScheme.surfaceContainerLowest
}

/** 深色下更柔和的语义色（供环与统计块共用）。 */
@Composable
fun statusPalette(): List<Color> = if (LocalDarkTheme.current) {
    listOf(StatusOkDark, StatusSlowDark, StatusErrorDark, StatusDownDark)
} else {
    listOf(StatusOk, StatusSlow, StatusError, StatusDown)
}

/** outlined card 的描边色（cards/specs：Outline variant）。 */
@Composable
fun cardOutlineColor(): Color = MaterialTheme.colorScheme.outlineVariant

/** 画布底色：surfaceContainer（比卡片深一档，让卡片浮起来）。 */
@Composable
fun canvasColor(): Color = MaterialTheme.colorScheme.surfaceContainer

