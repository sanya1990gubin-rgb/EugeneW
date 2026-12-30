package com.example.features.browser

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlin.math.abs
import kotlin.math.exp

/**
 * #7 Обновление страницы сеткой точек:
 * - Когда пользователь тянет страницу вниз на самом верху (`pullFraction` 0..1+),
 *   горизонтальная сетка точек натягивается вниз как струна.
 * - После отпускания (`isRefreshing = true`) по связям бежит световой импульс,
 *   пока сайт загружается.
 */
@Composable
fun DotGridPullRefreshOverlay(
    pullFraction: Float,
    isRefreshing: Boolean,
    accentColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val active = pullFraction > 0.02f || isRefreshing
    if (!active) return

    val animMode = LocalEffectiveAnimationMode.current
    val pulsePhase = if (isRefreshing && animMode != AnimationMode.OFF) {
        val infinite = rememberInfiniteTransition(label = "dot_grid_refresh_pulse")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (animMode == AnimationMode.CALM) 1250 else 860,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dot_grid_pulse_phase",
        )
        p
    } else {
        0.5f
    }

    val clampedPull = pullFraction.coerceIn(0f, 1.3f)
    val visualHeightDp = if (isRefreshing) 54.dp else (14.dp + 54.dp * clampedPull.coerceAtMost(1.1f))

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(visualHeightDp),
    ) {
        val cols = 9
        val padX = size.width * 0.12f
        val spanW = (size.width - padX * 2f).coerceAtLeast(1f)
        val topY = size.height * 0.28f
        val sagMax = if (isRefreshing) size.height * 0.20f else size.height * 0.52f * clampedPull.coerceAtMost(1.15f)

        val xs = FloatArray(cols)
        val ys = FloatArray(cols)
        for (i in 0 until cols) {
            val t = i.toFloat() / (cols - 1)
            xs[i] = padX + spanW * t
            val bell = 1f - abs(t - 0.5f) * 2f
            val arch = bell * bell * (3f - 2f * bell)
            ys[i] = topY + sagMax * arch
        }

        // Натянутые связи между точками
        for (i in 0 until cols - 1) {
            val tMid = (i + 0.5f) / (cols - 1)
            val pulseBoost = if (isRefreshing) {
                val dist = abs(tMid - pulsePhase)
                exp(-dist * dist * 42f)
            } else {
                0f
            }
            val lineAlpha = (0.20f + 0.42f * clampedPull.coerceAtMost(1f) + 0.55f * pulseBoost).coerceIn(0f, 0.95f)
            val lineColor = if (pulseBoost > 0.18f || clampedPull >= 1f) accentColor else dotColor
            drawLine(
                color = lineColor.copy(alpha = lineAlpha),
                start = Offset(xs[i], ys[i]),
                end = Offset(xs[i + 1], ys[i + 1]),
                strokeWidth = 2.4f + 2.2f * pulseBoost + 1.1f * clampedPull.coerceAtMost(1f),
                cap = StrokeCap.Round,
            )
        }

        // Узловые точки
        for (i in 0 until cols) {
            val t = i.toFloat() / (cols - 1)
            val pulseBoost = if (isRefreshing) {
                val dist = abs(t - pulsePhase)
                exp(-dist * dist * 48f)
            } else {
                0f
            }
            val radius = 5.5f + 5.5f * pulseBoost + if (clampedPull >= 1f) 1.5f else 0f
            val col = if (pulseBoost > 0.2f || clampedPull >= 1f) accentColor else dotColor
            if (pulseBoost > 0.12f) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.26f * pulseBoost),
                    radius = radius * 2.1f,
                    center = Offset(xs[i], ys[i]),
                )
            }
            drawCircle(
                color = col.copy(alpha = (0.42f + 0.55f * maxOf(clampedPull.coerceAtMost(1f), pulseBoost)).coerceIn(0f, 1f)),
                radius = radius,
                center = Offset(xs[i], ys[i]),
            )
        }
    }
}
