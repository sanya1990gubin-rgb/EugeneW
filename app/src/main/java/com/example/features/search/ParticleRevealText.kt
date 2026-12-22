package com.example.features.search

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class TextParticle(
    val startXFraction: Float,
    val startYOffsetPx: Float,
    val targetXFraction: Float,
    val targetYFraction: Float,
    val curveAmpPx: Float,
    val radiusDp: Float,
    val delayFraction: Float,
    val seed: Float,
)

/**
 * Минималистичная анимация появления текста из частиц, слетающихся со стороны нижней кнопки.
 * Без неона и визуального шума — строго в монохромной палитре текущей темы.
 */
@Composable
fun ParticleRevealText(
    text: String,
    animate: Boolean,
    triggerKey: Any,
    modifier: Modifier = Modifier,
) {
    val progress = remember(triggerKey) { Animatable(if (animate) 0f else 1f) }
    val particleColor = MaterialTheme.colorScheme.onSurface

    val particles = remember(text) {
        val rng = Random(text.hashCode() xor 0x5EED42)
        List(38) { idx ->
            val targetX = 0.08f + (idx.toFloat() / 37f) * 0.84f + (rng.nextFloat() - 0.5f) * 0.05f
            val targetY = 0.25f + rng.nextFloat() * 0.50f
            TextParticle(
                // Частицы вылетают компактным потоком со стороны нижней кнопки "+" (снизу по центру)
                startXFraction = 0.44f + rng.nextFloat() * 0.12f,
                startYOffsetPx = 110f + rng.nextFloat() * 90f,
                targetXFraction = targetX.coerceIn(0.05f, 0.95f),
                targetYFraction = targetY,
                curveAmpPx = (rng.nextFloat() - 0.5f) * 58f,
                radiusDp = 1.4f + rng.nextFloat() * 1.9f,
                delayFraction = rng.nextFloat() * 0.28f,
                seed = rng.nextFloat() * PI.toFloat() * 2f,
            )
        }
    }

    LaunchedEffect(triggerKey, animate) {
        if (animate) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            )
        } else {
            progress.snapTo(1f)
        }
    }

    val p = progress.value
    val textAlpha = ((p - 0.42f) / 0.46f).coerceIn(0f, 1f)
    val textScale = 0.92f + 0.08f * textAlpha
    val textLiftPx = (1f - textAlpha) * 14f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (animate && p < 0.98f) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            ) {
                val w = size.width
                val h = size.height
                for (pt in particles) {
                    val localT = ((p - pt.delayFraction) / (1f - pt.delayFraction)).coerceIn(0f, 1f)
                    if (localT <= 0.005f) continue
                    val eased = 1f - (1f - localT) * (1f - localT) * (1f - localT)
                    val sx = w * pt.startXFraction
                    val sy = h + pt.startYOffsetPx
                    val tx = w * pt.targetXFraction
                    val ty = h * pt.targetYFraction

                    val arc = sin(localT * PI).toFloat()
                    val cx = sx + (tx - sx) * eased + pt.curveAmpPx * arc * sin(pt.seed + localT * 3f)
                    val cy = sy + (ty - sy) * eased - arc * 16f

                    val alpha = when {
                        localT < 0.18f -> localT / 0.18f
                        localT > 0.72f -> (1f - localT) / 0.28f
                        else -> 1f
                    }.coerceIn(0f, 1f) * 0.78f

                    val radiusPx = (pt.radiusDp * density) * (1.1f - localT * 0.45f)
                    drawCircle(
                        color = particleColor.copy(alpha = alpha),
                        radius = radiusPx,
                        center = Offset(cx, cy),
                    )
                }
            }
        }

        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                alpha = textAlpha
                scaleX = textScale
                scaleY = textScale
                translationY = textLiftPx
            },
        )
    }
}
