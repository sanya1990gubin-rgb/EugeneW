package com.example.features.browser

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.motion.EwMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Menu button icon that smoothly morphs from the standard 3 dots ([Icons.Rounded.MoreHoriz])
 * into an animated Download indicator with shimmering orbiting dots and a circular progress arc
 * whenever at least one download is active.
 */
@Composable
fun MenuDownloadMorphIcon(
    hasActiveDownloads: Boolean,
    downloadProgress: Float,
    contentDescription: String,
    iconSize: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary

    AnimatedContent(
        targetState = hasActiveDownloads,
        transitionSpec = {
            (fadeIn(EwMotion.enterTween(220)) + scaleIn(initialScale = 0.62f, animationSpec = EwMotion.overshootTween(280)))
                .togetherWith(fadeOut(EwMotion.exitTween(150)) + scaleOut(targetScale = 0.65f, animationSpec = EwMotion.exitTween(160)))
        },
        label = "menu_download_morph",
        modifier = modifier,
    ) { downloading ->
        if (!downloading) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = contentDescription,
                tint = onSurface,
                modifier = Modifier.size(iconSize),
            )
        } else {
            val transition = rememberInfiniteTransition(label = "download_dots_orbit")
            val orbitAngle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1900, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "orbit_angle",
            )
            val shimmerPhase by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2f * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = EwMotion.SmoothWave),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "shimmer_phase",
            )
            val animatedProgress by animateFloatAsState(
                targetValue = downloadProgress.coerceIn(0f, 1f),
                animationSpec = EwMotion.standardTween(300),
                label = "download_arc_progress",
            )

            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(34.dp)) {
                    val stroke = 2.dp.toPx()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val arcRadius = (size.minDimension - stroke) / 2f - 2.dp.toPx()

                    // Subtle background ring
                    drawCircle(
                        color = onSurface.copy(alpha = 0.14f),
                        radius = arcRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = stroke),
                    )

                    // Circular progress arc (or rotating sweep while indeterminate)
                    if (downloadProgress >= 0f) {
                        drawArc(
                            color = onSurface,
                            startAngle = -90f,
                            sweepAngle = (animatedProgress * 360f).coerceAtLeast(18f),
                            useCenter = false,
                            topLeft = Offset(cx - arcRadius, cy - arcRadius),
                            size = Size(arcRadius * 2f, arcRadius * 2f),
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    } else {
                        drawArc(
                            color = onSurface,
                            startAngle = orbitAngle - 90f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(cx - arcRadius, cy - arcRadius),
                            size = Size(arcRadius * 2f, arcRadius * 2f),
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }

                    // Three shimmering constellation dots orbiting softly around the download icon
                    val dotOrbitRadius = arcRadius + 1.5.dp.toPx()
                    for (i in 0 until 3) {
                        val angleRad = ((orbitAngle + i * 120f) * PI / 180.0).toFloat()
                        val twinkle = 0.5f + 0.5f * sin(shimmerPhase + i * 2.1f)
                        val dotX = cx + cos(angleRad) * dotOrbitRadius
                        val dotY = cy + sin(angleRad) * dotOrbitRadius
                        val dotR = (1.1f + twinkle * 0.9f) * density
                        drawCircle(
                            color = accent.copy(alpha = 0.35f + twinkle * 0.6f),
                            radius = dotR,
                            center = Offset(dotX, dotY),
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = contentDescription,
                    tint = onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
