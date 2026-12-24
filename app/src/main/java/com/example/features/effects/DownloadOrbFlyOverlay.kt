package com.example.features.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

data class DownloadOrbFlyEvent(
    val id: Long = System.nanoTime(),
    val originInRoot: Offset,
    val targetInRoot: Offset,
)

/**
 * Glowing white orb launched from the exact button tap position on a website.
 * Moves slowly out of the tap site, accelerates rapidly along a curved arc,
 * and strikes the 3-dots / downloads icon with an impulse vector.
 */
@Composable
fun DownloadOrbFlyOverlay(
    event: DownloadOrbFlyEvent?,
    onImpact: (impactDirection: Offset) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (event == null) return

    val density = LocalDensity.current
    val progress = remember(event.id) { Animatable(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }

        val start = remember(event.id, wPx, hPx) {
            if (event.originInRoot != Offset.Zero) {
                Offset(
                    x = event.originInRoot.x.coerceIn(12f, (wPx - 12f).coerceAtLeast(12f)),
                    y = event.originInRoot.y.coerceIn(12f, (hPx - 12f).coerceAtLeast(12f)),
                )
            } else {
                Offset(wPx * 0.5f, hPx * 0.45f)
            }
        }
        val end = remember(event.id, wPx, hPx) {
            if (event.targetInRoot != Offset.Zero) {
                event.targetInRoot
            } else {
                Offset(wPx - with(density) { 44.dp.toPx() }, hPx - with(density) { 44.dp.toPx() })
            }
        }
        val ctrl = remember(start, end) {
            val midX = (start.x + end.x) * 0.5f
            val midY = (start.y + end.y) * 0.5f
            val dx = end.x - start.x
            val lift = with(density) { 68.dp.toPx() }
            val sideOffset = (if (dx >= 0f) -1f else 1f) * with(density) { 26.dp.toPx() }
            Offset(midX + sideOffset, (midY - lift).coerceAtLeast(24f))
        }

        // Compute normalized final arrival direction so the icon recoils away from the hit
        val impactDir = remember(ctrl, end) {
            val tx = end.x - ctrl.x
            val ty = end.y - ctrl.y
            val len = hypot(tx, ty).coerceAtLeast(1f)
            Offset(tx / len, ty / len)
        }

        LaunchedEffect(event.id) {
            progress.snapTo(0f)
            // Dramatic slow launch -> fast accelerating strike
            progress.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 680,
                    easing = CubicBezierEasing(0.76f, 0.0f, 0.96f, 0.32f),
                ),
            )
            onImpact(impactDir)
            onFinished()
        }

        val t = progress.value
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun pointAt(u: Float): Offset {
                val inv = 1f - u
                return Offset(
                    x = inv * inv * start.x + 2f * inv * u * ctrl.x + u * u * end.x,
                    y = inv * inv * start.y + 2f * inv * u * ctrl.y + u * u * end.y,
                )
            }

            val current = pointAt(t)

            // Soft launch halo at the tapped download button
            if (t < 0.38f) {
                val lp = (t / 0.38f).coerceIn(0f, 1f)
                val ringR = (10f + lp * 28f) * density.density
                drawCircle(
                    color = Color.White.copy(alpha = (1f - lp) * 0.55f),
                    radius = ringR,
                    center = start,
                    style = Stroke(width = (2.5f * (1f - lp) + 0.5f) * density.density),
                )
            }

            // Luminous curved motion trail behind the accelerating orb
            if (t > 0.02f) {
                val tailStartU = (t - (0.04f + t * 0.24f)).coerceAtLeast(0f)
                val steps = 14
                val trailPath = Path()
                val p0 = pointAt(tailStartU)
                trailPath.moveTo(p0.x, p0.y)
                for (i in 1..steps) {
                    val u = tailStartU + (t - tailStartU) * (i.toFloat() / steps)
                    val pt = pointAt(u)
                    trailPath.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = trailPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0f),
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.72f),
                        ),
                        start = p0,
                        end = current,
                    ),
                    style = Stroke(
                        width = (4.5f + t * 3.5f) * density.density,
                        cap = StrokeCap.Round,
                    ),
                )
            }

            // Outer glowing white aura
            val glowRadius = (18f + t * 10f) * density.density
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0f),
                    ),
                    center = current,
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = current,
            )

            // Crisp luminous white core
            val coreRadius = (5.2f + (1f - (t - 0.4f).coerceAtLeast(0f)) * 2.2f) * density.density
            drawCircle(
                color = Color.White,
                radius = coreRadius,
                center = current,
            )
        }
    }
}
