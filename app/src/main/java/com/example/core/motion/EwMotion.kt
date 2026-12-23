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
        dampingRatio = 0.62f,
        stiffness = 360f,
    )

    val SpatialHeightSpringDp: SpringSpec<Dp> = spring(
        dampingRatio = 0.64f,
        stiffness = 310f,
    )

    val SpatialSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.64f,
        stiffness = 350f,
    )

    val TactilePressSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.44f,
        stiffness = 620f,
    )

    val GentleSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMediumLow,
    )

    val BounceSpringFloat: SpringSpec<Float> = spring(
        dampingRatio = 0.36f,
        stiffness = 400f,
    )

    val SheetEnterSpring = spring<androidx.compose.ui.unit.IntOffset>(
        dampingRatio = 0.62f,
        stiffness = 340f,
    )

    val PullMorphOpenSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.60f,
        stiffness = 300f,
    )

    val PullMorphCloseSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.74f,
        stiffness = 440f,
    )
}

/**
 * Мягкое пружинное увеличение элемента при нажатии с плавным возвратом при отпускании.
 */
fun Modifier.ewPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 1.07f,
    enabled: Boolean = true,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val effectiveScale = if (pressedScale < 1f) {
        (1f + (1f - pressedScale) * 0.65f).coerceIn(1.04f, 1.12f)
    } else {
        pressedScale
    }
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) effectiveScale else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "ew_press_scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Удобная обёртка клика с тактильным пружинным увеличением.
 */
@Composable
fun Modifier.ewBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 1.07f,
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
