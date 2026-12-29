package com.valency.octoprobe.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.roundToInt
import kotlin.math.pow

/**
 * 按 M3 的 tonal palette 规则，从一个种子色生成完整配色。
 *
 * tone 映射严格按 Material color system：
 * - 浅色：primary 40 / onPrimary 100 / container 90 / onContainer 10；
 *   surface 98，container 100/96/94/92/90；outline 50，variant 80。
 * - 深色：primary 80 / onPrimary 20 / container 30 / onContainer 90；
 *   surface 6，container 4/10/12/17/22；outline 60，variant 30。
 *
 * 与官方 HCT 的差异只在色彩空间（OKLCH 代替 CAM16）。另外刻意做了彩度收敛：
 * M3 色调盘在 tone 两端彩度会下降，若一直用种子彩度，深色 container（tone 30）
 * 会变成整块荧光深色、浅色 container（tone 90）会过于粉彩。这里按角色乘系数，
 * 让它更接近 Material 那种克制、低饱和的观感。
 */
object SeedScheme {

    private const val LIGHT = false
    private const val DARK = true

    private fun smoothstep01(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    /** 彩度权重：0 = 纯灰，1 = 完整彩色；在 OKLCH 彩度 0..0.03 之间平滑过渡。 */
    private fun chromaWeight(c: Float): Float = smoothstep01(c / 0.03f)
    /** w=0 返回纯灰端点，w=1 返回原彩色端点，避免浮点误差改动正常配色。 */
    private fun mix(a: Float, b: Float, w: Float): Float = when {
        w <= 0f -> a
        w >= 1f -> b
        else -> a + (b - a) * w
    }
    fun light(seed: Color): ColorScheme = build(seed, LIGHT)

    fun dark(seed: Color): ColorScheme = build(seed, DARK)

    /**
     * 环上“还没有结果”的状态色。
     * 取主色色相，再按种子彩度连续收敛到灰阶；它是配色体系里的中性角色，
     * 近灰时接近中性，正常彩色时才保留低彩度轨道。
     */
    fun track(seedColor: Color, dark: Boolean): Color {
        val s = seedColor.toOklch()
        val w = chromaWeight(s.c)
        val neutralTone = if (dark) 52 else (30f + s.l * 90f).roundToInt().coerceIn(30, 90)
        val coloredTone = if (dark) 52 else 74
        val tone = mix(neutralTone.toFloat(), coloredTone.toFloat(), w).roundToInt()
        val c = mix(0f, if (dark) 0.030f else 0.026f, w)
        return Palette(s.h, c).color(tone, 1f)
    }
    private fun build(seedColor: Color, dark: Boolean): ColorScheme {
        val seed = seedColor.toOklch()
        val h = seed.h
        // 不用“灰/彩”阈值：按彩度连续收敛到灰阶，避免调色盘上相邻两点出现深棕跳变。
        val w = chromaWeight(seed.c)
        val coloredC = seed.c.coerceIn(0.04f, 0.24f)
        val c = coloredC * w
        // 五条盘：中性盘几乎不带色，neutral-variant 主要给描边
        val primary = Palette(h, c)
        val secondary = Palette(h, c * 0.34f)
        val tertiary = Palette((h + 60f) % 360f, c * 0.85f)
        // 文本/描边用的中性盘保持低彩度；surface 单独一条更浓的盘，
        // 否则 tone 100 会直接变纯白，卡片和画布都会显得发淡。
        val neutral = Palette(h, mix(0f, (coloredC * 0.015f).coerceIn(0.002f, 0.006f), w))
        val surfaceBase = Palette(h, mix(0f, (coloredC * 0.075f).coerceIn(0.006f, 0.026f), w))
        val nv = Palette(h, mix(0f, (coloredC * 0.05f).coerceIn(0.005f, 0.016f), w))
        fun p(tone: Int, f: Float) = primary.color(tone, f)
        fun s(tone: Int, f: Float) = secondary.color(tone, f)
        fun t(tone: Int, f: Float) = tertiary.color(tone, f)

        // 种子明度不直接铺到大面积 surface 上（会破坏层级和对比度），
        // 只让它在强调色 tone 上产生可感知的深浅变化。
        val shift = ((seed.l - 0.5f) * 40f).roundToInt()
        // 强调色明度在“灰阶端点”和“彩色端点”之间连续插值；
        // 白/浅灰更浅，黑色保持深强调，正常彩色仍按原来的窄区间微调。
        val neutralPrimaryTone = (30f + seed.l * 90f).coerceIn(30f, 88f)
        val coloredPrimaryTone = (40 + shift).toFloat().coerceIn(30f, 52f)
        val basePrimaryTone = mix(neutralPrimaryTone, coloredPrimaryTone, w)
        // 浅色种子在浅色模式下不再被压到 tone 52：明度越高，越向 hero 附近的 84 靠。
        // 纯灰/近灰仍走原来的灰阶端点；正常中深彩色不受影响。
        val paleWeight = if (seed.c > 0.002f) {
            smoothstep01((seed.l - 0.82f) / 0.16f)
        } else {
            0f
        }
        val paleTone = neutralPrimaryTone.coerceAtMost(84f)
        val lightPrimaryTone = mix(basePrimaryTone, paleTone, paleWeight).roundToInt()
        val darkPrimaryTone = (80 + shift).coerceIn(72, 88)
        val lightOnPrimary = if (lightPrimaryTone >= 50) Color(0xFF1B1B1F) else Color.White
        fun n(tone: Int) = neutral.color(tone, 1f)
        fun sf(tone: Int) = surfaceBase.color(tone, 1f)
        fun v(tone: Int, f: Float = 1f) = nv.color(tone, f)

        return if (!dark) {
            lightColorScheme(
                primary = p(lightPrimaryTone, 0.92f), onPrimary = lightOnPrimary,
                primaryContainer = p(90, 0.46f), onPrimaryContainer = p(10, 0.28f),
                inversePrimary = p(80, 0.60f),
                secondary = s(40, 0.95f), onSecondary = s(100, 0f),
                secondaryContainer = s(90, 0.52f), onSecondaryContainer = s(10, 0.30f),
                tertiary = t(40, 0.92f), onTertiary = t(100, 0f),
                tertiaryContainer = t(90, 0.46f), onTertiaryContainer = t(10, 0.28f),
                // 特殊色：固定，不跟主色走
                error = Color(0xFFB3261E), onError = Color.White,
                errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
                background = sf(98), onBackground = n(10),
                surface = sf(98), onSurface = n(10),
                surfaceVariant = v(90, 0.7f), onSurfaceVariant = v(30, 0.9f),
                surfaceTint = p(40, 0.92f),
                inverseSurface = n(20), inverseOnSurface = n(95),
                surfaceDim = sf(87), surfaceBright = sf(98),
                // 100 会强制成纯白，卡片降到 99 才能带一点主色倾向
                surfaceContainerLowest = sf(98),
                surfaceContainerLow = sf(96),
                surfaceContainer = sf(94),
                surfaceContainerHigh = sf(92),
                surfaceContainerHighest = sf(90),
                outline = v(50, 0.9f), outlineVariant = v(80, 0.7f),
                scrim = Color.Black,
                primaryFixed = p(90, 0.46f), primaryFixedDim = p(80, 0.60f),
                onPrimaryFixed = p(10, 0.28f), onPrimaryFixedVariant = p(30, 0.45f),
                secondaryFixed = s(90, 0.52f), secondaryFixedDim = s(80, 0.60f),
                onSecondaryFixed = s(10, 0.30f), onSecondaryFixedVariant = s(30, 0.48f),
                tertiaryFixed = t(90, 0.46f), tertiaryFixedDim = t(80, 0.60f),
                onTertiaryFixed = t(10, 0.28f), onTertiaryFixedVariant = t(30, 0.45f),
            )
        } else {
            darkColorScheme(
                // 深色里 tone 30 是大面积底色，彩度压得比浅色更狠
                primary = p(darkPrimaryTone, 0.58f), onPrimary = p(20, 0.20f),
                primaryContainer = p(30, 0.52f), onPrimaryContainer = p(90, 0.60f),
                inversePrimary = p(40, 0.85f),
                secondary = s(80, 0.62f), onSecondary = s(20, 0.22f),
                secondaryContainer = s(30, 0.55f), onSecondaryContainer = s(90, 0.62f),
                tertiary = t(80, 0.58f), onTertiary = t(20, 0.20f),
                tertiaryContainer = t(30, 0.52f), onTertiaryContainer = t(90, 0.60f),
                error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
                errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
                background = sf(6), onBackground = n(90),
                surface = sf(6), onSurface = n(90),
                surfaceVariant = v(30, 0.7f), onSurfaceVariant = v(80, 0.85f),
                surfaceTint = p(80, 0.58f),
                inverseSurface = n(90), inverseOnSurface = n(20),
                surfaceDim = sf(6), surfaceBright = sf(24),
                surfaceContainerLowest = sf(4),
                surfaceContainerLow = sf(10),
                surfaceContainer = sf(12),
                surfaceContainerHigh = sf(17),
                surfaceContainerHighest = sf(22),
                outline = v(60, 0.9f), outlineVariant = v(30, 0.75f),
                scrim = Color.Black,
                primaryFixed = p(90, 0.46f), primaryFixedDim = p(80, 0.58f),
                onPrimaryFixed = p(10, 0.28f), onPrimaryFixedVariant = p(30, 0.45f),
                secondaryFixed = s(90, 0.52f), secondaryFixedDim = s(80, 0.58f),
                onSecondaryFixed = s(10, 0.30f), onSecondaryFixedVariant = s(30, 0.48f),
                tertiaryFixed = t(90, 0.46f), tertiaryFixedDim = t(80, 0.58f),
                onTertiaryFixed = t(10, 0.28f), onTertiaryFixedVariant = t(30, 0.45f),
            )
        }
    }

    /** 一条色调盘：固定色相与基准彩度，按 tone 取色，可再乘角色系数。 */
    private class Palette(private val h: Float, private val c: Float) {
        fun color(tone: Int, factor: Float): Color {
            val l = toneToOklabL(tone.toFloat())
            var chroma = c * factor
            repeat(24) {
                val rgb = Oklch(l, chroma, h).toColorOrNull()
                if (rgb != null) return rgb
                chroma *= 0.88f
            }
            return Oklch(l, 0f, h).toColor()
        }
    }

    /** CIE L* → OKLab 的 L（用相对亮度 Y 做桥）。 */
    private fun toneToOklabL(tone: Float): Float {
        val y = if (tone > 8f) {
            ((tone + 16f) / 116f).pow(3)
        } else {
            tone / 903.2963f
        }
        return cbrt(y.toDouble()).toFloat()
    }

    private data class Oklch(val l: Float, val c: Float, val h: Float)

    private fun Color.toOklch(): Oklch {
        val r = red.toLinear()
        val g = green.toLinear()
        val b = blue.toLinear()
        val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
        val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
        val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b
        val l_ = cbrt(l.toDouble()).toFloat()
        val m_ = cbrt(m.toDouble()).toFloat()
        val s_ = cbrt(s.toDouble()).toFloat()
        val okL = 0.2104542553f * l_ + 0.7936177850f * m_ - 0.0040720468f * s_
        val okA = 1.9779984951f * l_ - 2.4285922050f * m_ + 0.4505937099f * s_
        val okB = 0.0259040371f * l_ + 0.7827717662f * m_ - 0.8086757660f * s_
        val hue = Math.toDegrees(kotlin.math.atan2(okB, okA).toDouble()).toFloat()
            .let { if (it < 0f) it + 360f else it }
        return Oklch(okL, kotlin.math.hypot(okA, okB), hue)
    }

    private fun Oklch.toColorOrNull(): Color? = toLinearRgb()?.let { (r, g, b) ->
        if (r < -0.0005f || r > 1.0005f || g < -0.0005f || g > 1.0005f || b < -0.0005f || b > 1.0005f) {
            null
        } else {
            Color(
                red = r.coerceIn(0f, 1f).toSrgb(),
                green = g.coerceIn(0f, 1f).toSrgb(),
                blue = b.coerceIn(0f, 1f).toSrgb(),
                alpha = 1f,
            )
        }
    }

    private fun Oklch.toColor(): Color = toLinearRgb()?.let { (r, g, b) ->
        Color(
            red = r.coerceIn(0f, 1f).toSrgb(),
            green = g.coerceIn(0f, 1f).toSrgb(),
            blue = b.coerceIn(0f, 1f).toSrgb(),
            alpha = 1f,
        )
    } ?: Color.Gray

    private fun Oklch.toLinearRgb(): Triple<Float, Float, Float>? {
        val rad = Math.toRadians(h.toDouble())
        val a = (c * kotlin.math.cos(rad)).toFloat()
        val b = (c * kotlin.math.sin(rad)).toFloat()
        val l_ = l + 0.3963377774f * a + 0.2158037573f * b
        val m_ = l - 0.1055613458f * a - 0.0638541728f * b
        val s_ = l - 0.0894841775f * a - 1.2914855480f * b
        val l3 = l_ * l_ * l_
        val m3 = m_ * m_ * m_
        val s3 = s_ * s_ * s_
        val r = 4.0767416621f * l3 - 3.3077115913f * m3 + 0.2309699292f * s3
        val g = -1.2684380046f * l3 + 2.6097574011f * m3 - 0.3413193965f * s3
        val bb = -0.0041960863f * l3 - 0.7034186147f * m3 + 1.7076147010f * s3
        return Triple(r, g, bb)
    }

    private fun Float.toLinear(): Float =
        if (this <= 0.04045f) this / 12.92f else ((this + 0.055f) / 1.055f).pow(2.4f)

    private fun Float.toSrgb(): Float =
        if (this <= 0.0031308f) this * 12.92f else 1.055f * this.pow(1f / 2.4f) - 0.055f
}