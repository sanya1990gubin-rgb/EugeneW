package com.example.core.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Единая фирменная пружина волнового вылета кнопок (как в меню «три точки»).
 */
val EwMenuWaveSpring = spring<Float>(
    dampingRatio = 0.56f,
    stiffness = 360f,
)

/**
 * Волновое пружинное появление строки/блока снизу вверх (0 рекомпозиций на кадр):
 * элемент с `bottomOrder = 0` вылетает первым (ближе к нижней кнопке),
 * остальные подтягиваются вверх с аккуратным сдвигом `38ms`.
 */
@Composable
fun EwWaveRevealRow(
    bottomOrder: Int,
    animationsEnabled: Boolean = true,
    replayKey: Any? = Unit,
    isActive: Boolean = true,
    stepDelayMs: Long = 38L,
    riseDp: Float = 26f,
    minScale: Float = 0.80f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(if (animationsEnabled && isActive) 0f else if (!animationsEnabled) 1f else 0f) }
    val risePx = with(LocalDensity.current) { riseDp.dp.toPx() }

    LaunchedEffect(animationsEnabled, replayKey, isActive) {
        if (!animationsEnabled) {
            progress.snapTo(1f)
        } else if (!isActive) {
            progress.snapTo(0f)
        } else {
            progress.snapTo(0f)
            if (bottomOrder > 0 && stepDelayMs > 0L) {
                delay(bottomOrder * stepDelayMs)
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = EwMenuWaveSpring,
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                val s = minScale + (1f - minScale) * p
                scaleX = s
                scaleY = s
                translationY = (1f - p) * risePx
                alpha = p.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
    ) {
        content()
    }
}
