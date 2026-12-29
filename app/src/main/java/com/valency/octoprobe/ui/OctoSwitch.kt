/*
 * 复制自 androidx.compose.material3.Switch（androidx.compose.material3:material3-android:1.5.0-rc01，
 * 与工程依赖的版本完全一致；Apache-2.0）。目的是拿回库里的实现来改，而不是自己重画一个。
 *
 * 与库内的差异只有【两处，且都在"按下放大"这一件事上】：
 *   ① sizeAnim.animateTo(size, if (isPressed) SnapSpec else animationSpec)
 *      → sizeAnim.animateTo(size, animationSpec)
 *      原本按下时用 SnapSpec 直接跳变（没有过程），改成走同一个 fastSpatial spring。
 *   ② 首次测量时就建好 sizeAnim（库里是 update() 里建）。
 *      否则"开关第一次被按下"那次测量里 sizeAnim 还是 null，animateTo 拿到 null，
 *      放大动画压根不会启动。
 *
 * 其余全部保持库内原样：轨道/拇指尺寸与偏移、垂直居中（因此必然同心）、
 * 拇指涟漪（bounded=false, radius=StateLayerSize/2）、toggleable 语义、配色 token、
 * 松手回弹的 spring、以及"按下时位置转换仍为 SnapSpec"。
 *
 * 与原实现的其它差异仅限"不可见部分"：
 *   - SwitchColors 的取色在本文件内按同样的 token 复刻（库里的访问器是 internal），
 *     只覆盖默认配色，不提供自定义 colors 入口；
 *   - 未搬 thumbContent（图标位），本工程未使用；
 *   - LocalRippleThemeConfiguration 的 InsetRing 分支未搬（默认主题不走该分支）。
 */
package com.valency.octoprobe.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// 与 SwitchTokens 一一对应（1.5.0-rc01）
private val SwitchWidth = 52.dp // TrackWidth
private val SwitchHeight = 32.dp // TrackHeight
private val ThumbDiameter = 24.dp // SelectedHandleWidth
private val UncheckedThumbDiameter = 16.dp // UnselectedHandleWidth
private val PressedHandleWidth = 28.dp // PressedHandleWidth
private val TrackOutlineWidth = 2.dp
private val StateLayerSize = 40.dp
private val ThumbPadding = (SwitchHeight - ThumbDiameter) / 2
private val SnapSpec = SnapSpec<Float>()

/**
 * 与 material3 的 Switch 同款开关，唯一行为差异：按下时的拇指放大也会有动画。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OctoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    @Suppress("NAME_SHADOWING")
    val interactionSource = interactionSource ?: remember { MutableInteractionSource() }

    val toggleableModifier =
        if (onCheckedChange != null) {
            Modifier.minimumInteractiveComponentSize()
                .toggleable(
                    value = checked,
                    onValueChange = onCheckedChange,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                )
        } else {
            Modifier
        }

    val colors = switchColors(enabled = enabled, checked = checked)

    Box(
        modifier
            .then(toggleableModifier)
            .wrapContentSize(Alignment.Center)
            .requiredSize(SwitchWidth, SwitchHeight)
            .border(TrackOutlineWidth, colors.border, CircleShape)
            .background(colors.track, CircleShape),
    ) {
        Box(
            modifier =
                Modifier.align(Alignment.CenterStart)
                    .then(
                        ThumbElement(
                            interactionSource = interactionSource,
                            checked = checked,
                            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        ),
                    )
                    .indication(
                        interactionSource = interactionSource,
                        indication =
                            ripple(
                                bounded = false,
                                radius = StateLayerSize / 2,
                            ),
                    )
                    .background(colors.thumb, CircleShape),
        )
    }
}

/** 默认配色的复刻（等价于 SwitchDefaults.colors() 的 token 取值）。 */
private class SwitchColors(val thumb: Color, val track: Color, val border: Color)

@Composable
private fun switchColors(enabled: Boolean, checked: Boolean): SwitchColors {
    val cs = MaterialTheme.colorScheme
    return when {
        checked && enabled -> SwitchColors(cs.onPrimary, cs.primary, Color.Transparent)
        checked ->
            SwitchColors(
                cs.surface.copy(alpha = 0.38f).compositeOver(cs.surface),
                cs.onSurface.copy(alpha = 0.12f).compositeOver(cs.surface),
                Color.Transparent,
            )
        enabled -> SwitchColors(cs.outline, cs.surfaceContainerHighest, cs.outline)
        else ->
            SwitchColors(
                cs.onSurface.copy(alpha = 0.38f).compositeOver(cs.surface),
                cs.surfaceContainerHighest.copy(alpha = 0.12f).compositeOver(cs.surface),
                cs.onSurface.copy(alpha = 0.12f).compositeOver(cs.surface),
            )
    }
}

private data class ThumbElement(
    val interactionSource: InteractionSource,
    val checked: Boolean,
    val animationSpec: FiniteAnimationSpec<Float>,
) : ModifierNodeElement<ThumbNode>() {
    override fun create() = ThumbNode(interactionSource, checked, animationSpec)

    override fun update(node: ThumbNode) {
        node.interactionSource = interactionSource
        if (node.checked != checked) {
            node.invalidateMeasurement()
        }
        node.checked = checked
        node.animationSpec = animationSpec
        node.update()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "switchThumb"
        properties["interactionSource"] = interactionSource
        properties["checked"] = checked
        properties["animationSpec"] = animationSpec
    }
}

private class ThumbNode(
    var interactionSource: InteractionSource,
    var checked: Boolean,
    var animationSpec: FiniteAnimationSpec<Float>,
) : Modifier.Node(), LayoutModifierNode {
    override val shouldAutoInvalidate: Boolean
        get() = false

    private var isPressed = false
    private var offsetAnim: Animatable<Float, AnimationVector1D>? = null
    private var sizeAnim: Animatable<Float, AnimationVector1D>? = null
    private var initialOffset: Float = Float.NaN
    private var initialSize: Float = Float.NaN

    override fun onAttach() {
        coroutineScope.launch {
            var pressCount = 0
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release -> pressCount--
                    is PressInteraction.Cancel -> pressCount--
                }
                val pressed = pressCount > 0
                if (isPressed != pressed) {
                    isPressed = pressed
                    invalidateMeasurement()
                }
            }
        }
    }

    override fun onReset() {
        super.onReset()
        offsetAnim = null
        sizeAnim = null
        initialSize = Float.NaN
        initialOffset = Float.NaN
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val hasContent =
            measurable.maxIntrinsicHeight(constraints.maxWidth) != 0 &&
                measurable.maxIntrinsicWidth(constraints.maxHeight) != 0
        val size =
            when {
                isPressed -> PressedHandleWidth
                hasContent || checked -> ThumbDiameter
                else -> UncheckedThumbDiameter
            }.toPx()

        // ★改动②：首次测量就把 sizeAnim 建好。
        // 库里的做法是在 update()（重组时）才建，于是"开关第一次被按下"那次测量里
        // sizeAnim 还是 null，animateTo 拿到的是 null → 放大动画根本不会启动。
        if (sizeAnim == null) sizeAnim = Animatable(size)
        val actualSize = sizeAnim!!.value.toInt()
        val placeable = measurable.measure(Constraints.fixed(actualSize, actualSize))

        val thumbPaddingStart = (SwitchHeight - size.toDp()) / 2f
        val minBound = thumbPaddingStart.toPx()
        val thumbPathLength = (SwitchWidth - ThumbDiameter) - ThumbPadding
        val maxBound = thumbPathLength.toPx()
        val offset =
            when {
                isPressed && checked -> maxBound - TrackOutlineWidth.toPx()
                isPressed && !checked -> TrackOutlineWidth.toPx()
                checked -> maxBound
                else -> minBound
            }

        if (sizeAnim?.targetValue != size) {
            coroutineScope.launch {
                // ★改动①：按下时也走 animationSpec（原为 SnapSpec），让放大有过程
                sizeAnim?.animateTo(size, animationSpec)
            }
        }
        if (offsetAnim?.targetValue != offset) {
            coroutineScope.launch {
                offsetAnim?.animateTo(offset, if (isPressed) SnapSpec else animationSpec)
            }
        }

        if (initialSize.isNaN() && initialOffset.isNaN()) {
            initialSize = size
            initialOffset = offset
        }

        // ★改动③：按“圆心”摆放而不是按“左边缘”。
        // 库里的 offset 是“目标尺寸拇指的左边缘”，按下时它会 snap 到 2dp（贴住轨道边），
        // 尺寸跳变时看不出来；但尺寸一旦逐帧动画，左边缘不动就会变成“贴着左边撑开”。
        // 这里改成：圆心 = offset + 目标半径（该值在按下前后不变），
        // 于是放大时圆心固定、左右对称外扩；非按下态 actualSize == size，结果与库内完全一致。
        val placeX = ((offsetAnim?.value ?: offset) + size / 2f - actualSize / 2f).toInt()

        return layout(actualSize, actualSize) {
            placeable.placeRelative(placeX, 0)
        }
    }

    fun update() {
        if (sizeAnim == null && !initialSize.isNaN()) {
            sizeAnim = Animatable(initialSize)
        }
        if (offsetAnim == null && !initialOffset.isNaN()) offsetAnim = Animatable(initialOffset)
    }
}
