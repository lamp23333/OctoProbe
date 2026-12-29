package com.valency.octoprobe.ui

import androidx.compose.animation.core.Animatable

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 按压形变用到的两档圆角（来自 M3 的 token，主题没有改过 Shapes，与 MaterialTheme.shapes 等价）：
 * - [CornerRestLarge] = FabBaselineTokens.ContainerShape（CornerLarge，16dp），FAB 静息形状
 * - [CornerPressedSmall] = ButtonSmallTokens.PressedContainerShape（CornerSmall，8dp），按钮按下形状
 */
val CornerRestLarge = 16.dp
val CornerPressedSmall = 8.dp

/**
 * 按压时圆角半径收敛的 Shape（和分页栏按钮组同一套形变规则：
 * 静息 = shapes.large（16dp），按下 = shapes.small（8dp））。
 *
 * 实现要点：动画值只在 createOutline 里读，也就是**绘制期**读快照状态，
 * 每帧只失效绘制图层，不触发重组、也不重建 Surface。M3 自家的
 * rememberAnimatedShape 用的就是这一招。
 *
 * 曲线复用 MaterialTheme.motionScheme.fastSpatialSpec —— 和 ToggleButton
 * 按下形变用的是同一条 spring，所以手感与按钮组一致。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberPressMorphShape(
    restCorner: Dp,
    pressedCorner: Dp,
    pressed: Boolean,
): Shape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val corner = remember { Animatable(restCorner.value) }
    LaunchedEffect(pressed, restCorner, pressedCorner, spec) {
        corner.animateTo(if (pressed) pressedCorner.value else restCorner.value, spec)
    }
    return remember(corner) {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density,
            ): Outline {
                val r = with(density) { corner.value.dp.toPx() }
                return Outline.Rounded(
                    Rect(Offset.Zero, size).let { rect ->
                        androidx.compose.ui.geometry.RoundRect(rect, CornerRadius(r))
                    }
                )
            }
        }
    }
}
