package com.valency.octoprobe.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Cubic
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * n 瓣花形多边形（内外半径交替）。
 *
 * phase 是瓣的相位：两个形状取不同相位时，Morph 插值自然表现为「旋转着变形」。
 * 走的 androidx.graphics.shapes（与 M3 Expressive 的形状语言同一套库）。
 */
fun flowerPolygon(
    petals: Int,
    outer: Float = 1f,
    inner: Float = 0.76f,
    phase: Float = 0f,
    rounding: Float = 0.3f,
): RoundedPolygon {
    val n = petals * 2
    val pts = FloatArray(n * 2)
    for (i in 0 until n) {
        val r = if (i % 2 == 0) outer else inner
        val a = phase + i * (2.0 * PI / n)
        pts[i * 2] = (cos(a) * r).toFloat()
        pts[i * 2 + 1] = (sin(a) * r).toFloat()
    }
    return RoundedPolygon(pts, CornerRounding(rounding))
}

private fun DrawScope.drawPolygonCubics(cubics: List<Cubic>, color: Color, inset: Float = 0.98f) {
    val scale = min(size.width, size.height) / 2f * inset
    val cx = size.width / 2f
    val cy = size.height / 2f
    val path = android.graphics.Path()
    var first = true
    for (c in cubics) {
        val ax = cx + c.anchor0X * scale
        val ay = cy + c.anchor0Y * scale
        if (first) {
            path.moveTo(ax, ay)
            first = false
        } else {
            path.lineTo(ax, ay)
        }
        path.cubicTo(
            cx + c.control0X * scale,
            cy + c.control0Y * scale,
            cx + c.control1X * scale,
            cy + c.control1Y * scale,
            cx + c.anchor1X * scale,
            cy + c.anchor1Y * scale,
        )
    }
    path.close()
    drawPath(path.asComposePath(), color)
}

/**
 * 花形底片：progress 在 shapeA 与 shapeB 之间插值（0 = A，1 = B）。
 * 传 shapeB = null 就是静态形状。
 */
@Composable
fun ExpressiveBlob(
    shapeA: RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
    shapeB: RoundedPolygon? = null,
    progress: Float = 0f,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val morph = remember(shapeA, shapeB) {
        if (shapeB == null || shapeB === shapeA) null else Morph(shapeA, shapeB)
    }
    Box(
        modifier.drawBehind {
            val cubics = morph?.asCubics(progress.coerceIn(0f, 1f)) ?: shapeA.cubics
            drawPolygonCubics(cubics, color)
        },
    ) { content() }
}
