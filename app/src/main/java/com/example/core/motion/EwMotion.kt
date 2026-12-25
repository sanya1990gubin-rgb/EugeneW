package com.example.core.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.ui.unit.IntOffset

/**
 * Единые пружины, кривые скорости (CubicBezierEasing) и микро-анимации
 * Material 3 Expressive для всего приложения.
 * Все переходы используют нелинейные графики ускорения/торможения —
 * быстрый отзывчивый старт, мягкое инерционное замедление и живой характер.
 */
object EwMotion {
    // --- Графики скорости (Easing curves) ---

    /** Выразительное замедление: стремительный старт, долгое шёлковое торможение (появление меню, диалогов, карточек). */
    val EmphasizedDecel: Easing = CubicBezierEasing(0.05f, 0.70f, 0.10f, 1.0f)

    /** Выразительное ускорение: уверенный разгон на уход (закрытие диалогов, удаление вкладок). */
    val EmphasizedAccel: Easing = CubicBezierEasing(0.30f, 0.0f, 0.80f, 0.15f)

    /** Асимметричная базовая кривая: живой переход между состояниями, вкладками и цветами. */
    val EmphasizedStandard: Easing = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)

    /** Лёгкий перелёт (overshoot): иконки подтверждения, галочки разрешений, кнопки, бейджи. */
    val ExpressiveOvershoot: Easing = CubicBezierEasing(0.34f, 1.38f, 0.64f, 1.0f)

    /** Резкий бросок с плавным доездом: свайп вверх при закрытии вкладок. */
    val SwipeLaunch: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    /** Органическая волна: пульсации маяков, индикаторы ожидания, мерцание (вместо линейного хода). */
    val SmoothWave: Easing = CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f)

    /** Медленный разгон -> быстрый удар: полёт светящихся частиц и орбов. */
    val ImpactAccel: Easing = CubicBezierEasing(0.76f, 0.0f, 0.96f, 0.32f)

    /** Мягкое затухание линий созвездия и таймеров отсчёта. */
    val DotDecay: Easing = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)

    // --- Готовые спецификации Tween с графиками скорости ---

    fun <T> enterTween(durationMillis: Int = 260, delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = EmphasizedDecel)

    fun <T> exitTween(durationMillis: Int = 180, delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = EmphasizedAccel)

    fun <T> standardTween(durationMillis: Int = 240, delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = EmphasizedStandard)

    fun <T> overshootTween(durationMillis: Int = 340, delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = ExpressiveOvershoot)

    fun <T> pulseTween(durationMillis: Int = 1500, delayMillis: Int = 0): TweenSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = SmoothWave)

    // --- Пружины ---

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

    val SheetEnterSpring = spring<IntOffset>(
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

    // --- Готовые переходы появления/скрытия ---

    fun dialogEnter(): EnterTransition =
        fadeIn(animationSpec = enterTween(240)) +
            scaleIn(initialScale = 0.90f, animationSpec = enterTween(300)) +
            slideInVertically(initialOffsetY = { it / 18 }, animationSpec = enterTween(300))

    fun dialogExit(): ExitTransition =
        fadeOut(animationSpec = exitTween(170)) +
            scaleOut(targetScale = 0.93f, animationSpec = exitTween(190)) +
            slideOutVertically(targetOffsetY = { it / 28 }, animationSpec = exitTween(190))
}

/**
 * Мягкое пружинное изменение масштаба элемента при нажатии с живым возвратом.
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
 * Тактильное нажатие с лёгким «вдавливанием» внутрь (идеально для крупных кнопок и карточек).
 */
fun Modifier.ewTactilePress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "ew_tactile_press_scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Удобная обёртка клика с тактильным пружинным откликом.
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
