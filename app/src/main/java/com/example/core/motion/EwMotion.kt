package com.example.core.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp

/**
 * Единые пружины и микро-анимации Material 3 Expressive для всего приложения.
 * Все кривые мягкие, живые и без визуального шума.
 */
object EwMotion {
    val SpatialSpringDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.78f,
        stiffness = 380f,
    )

    val SpatialHeightSpringDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.80f,
        stiffness = 320f,
    )

    val SpatialSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.80f,
        stiffness = 360f,
    )

    val TactilePressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.56f,
        stiffness = 650f,
    )

    val GentleSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    val BounceSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.42f,
        stiffness = 420f,
    )

    val SheetEnterSpring = spring<androidx.compose.ui.unit.IntOffset>(
        dampingRatio = 0.80f,
        stiffness = 360f,
    )

    val PullMorphOpenSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.76f,
        stiffness = 320f,
    )

    val PullMorphCloseSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 460f,
    )
}

/**
 * Мягкое пружинное сжатие элемента при нажатии (без лишних эффектов).
 */
fun Modifier.ewPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
    enabled: Boolean = true,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "ew_press_scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Удобная обёртка клика с тактильным пружинным сжатием.
 */
@Composable
fun Modifier.ewBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    indication: androidx.compose.foundation.Indication? = null,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .ewPressScale(
            interactionSource = interactionSource,
            pressedScale = pressedScale,
            enabled = enabled,
        )
        .clickable(
            interactionSource = interactionSource,
            indication = indication,
            enabled = enabled,
            onClick = onClick,
        )
}
