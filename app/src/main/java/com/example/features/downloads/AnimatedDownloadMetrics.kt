package com.example.features.downloads

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.DownloadFormatters
import com.example.core.data.DownloadProgressState
import com.example.core.motion.EwMotion
import com.example.ui.theme.EwShapes
import kotlin.math.ceil

/**
 * Animated rounded progress bar with smooth fill interpolation,
 * moving shimmer highlight while running, and a glowing leading edge dot.
 */
@Composable
fun AnimatedDownloadProgressBar(
    progressFraction: Float,
    isRunning: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp,
) {
    val isIndeterminate = progressFraction < 0f
    val targetProgress = if (isIndeterminate) 0f else progressFraction.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = EwMotion.standardTween(440),
        label = "dl_bar_progress",
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val pausedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val highlightColor = Color.White.copy(alpha = if (isRunning) 0.55f else 0f)

    val activeStart by animateColorAsState(
        targetValue = if (isPaused) pausedColor else primaryColor,
        animationSpec = EwMotion.standardTween(280),
        label = "dl_bar_start_color",
    )
    val activeEnd by animateColorAsState(
        targetValue = if (isPaused) pausedColor.copy(alpha = 0.8f) else tertiaryColor,
        animationSpec = EwMotion.standardTween(280),
        label = "dl_bar_end_color",
    )

    val shouldAnimateWave = isRunning || isIndeterminate
    val shimmerPhase: Float
    val wavePhase: Float
    if (shouldAnimateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "dl_bar_shimmer_tx")
        val s by infiniteTransition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EwMotion.SmoothWave),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dl_bar_shimmer_phase",
        )
        val w by infiniteTransition.animateFloat(
            initialValue = -0.4f,
            targetValue = 1.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1450, easing = EwMotion.EmphasizedDecel),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dl_bar_wave_phase",
        )
        shimmerPhase = s
        wavePhase = w
    } else {
        shimmerPhase = 0f
        wavePhase = 0f
    }

    Canvas(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2)),
    ) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(h / 2f, h / 2f)

        // Track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = radius,
        )

        if (isIndeterminate) {
            // Two soft overlapping travelling bars when total size is unknown
            val segW = w * (if (isRunning) 0.34f else 0.28f)
            val segX = (wavePhase * w).coerceIn(-segW, w)
            val startX = segX.coerceAtLeast(0f)
            val endX = (segX + segW).coerceAtMost(w)
            if (endX > startX) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            activeStart.copy(alpha = 0.2f),
                            activeEnd,
                            activeStart,
                            activeStart.copy(alpha = 0.2f),
                        ),
                        startX = segX,
                        endX = segX + segW,
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(endX - startX, h),
                    cornerRadius = radius,
                )
            }
            if (isRunning) {
                val trailPhase = ((wavePhase + 0.55f) % 1.6f) - 0.4f
                val tW = w * 0.18f
                val tX = trailPhase * w
                val ts = tX.coerceAtLeast(0f)
                val te = (tX + tW).coerceAtMost(w)
                if (te > ts) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                activeStart.copy(alpha = 0f),
                                activeStart.copy(alpha = 0.55f),
                                activeStart.copy(alpha = 0f),
                            ),
                            startX = tX,
                            endX = tX + tW,
                        ),
                        topLeft = Offset(ts, 0f),
                        size = Size(te - ts, h),
                        cornerRadius = radius,
                    )
                }
            }
        } else {
            val fillW = (w * animatedProgress).coerceIn(0f, w)
            if (fillW > 0f) {
                // Gradient fill
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(activeStart, activeEnd),
                        startX = 0f,
                        endX = w.coerceAtLeast(1f),
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillW, h),
                    cornerRadius = radius,
                )

                // Shimmer sweep clipped to the filled portion
                if (isRunning && fillW > h) {
                    val glintW = (fillW * 0.42f).coerceAtLeast(h * 3f)
                    val glintCenter = shimmerPhase * fillW
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                highlightColor,
                                Color.Transparent,
                            ),
                            startX = glintCenter - glintW / 2f,
                            endX = glintCenter + glintW / 2f,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fillW, h),
                        cornerRadius = radius,
                    )
                }

                // Glowing leading tip dot while actively downloading
                if (isRunning && animatedProgress in 0.02f..0.99f) {
                    val dotCenter = Offset(x = (fillW - h * 0.45f).coerceAtLeast(h / 2f), y = h / 2f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = h * 0.34f,
                        center = dotCenter,
                    )
                }
            }
        }
    }
}

/**
 * Animated numeric/status text using tabular numerals so widths stay steady during updates.
 */
@Composable
fun AnimatedMetricTicker(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(EwMotion.enterTween(190)) + slideInVertically(EwMotion.enterTween(230)) { h -> h / 3 }) togetherWith
                (fadeOut(EwMotion.exitTween(130)) + slideOutVertically(EwMotion.exitTween(170)) { h -> -h / 3 })
        },
        label = "dl_metric_ticker",
        modifier = modifier,
    ) { value ->
        Text(
            text = value,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compact tinted pill displaying a speed or ETA metric with animated icon/value transitions.
 */
@Composable
fun DownloadTelemetryPill(
    icon: ImageVector,
    text: String,
    tint: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val animTint by animateColorAsState(
        targetValue = tint,
        animationSpec = EwMotion.standardTween(240),
        label = "dl_pill_tint",
    )
    val animBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = EwMotion.standardTween(240),
        label = "dl_pill_bg",
    )
    Row(
        modifier = modifier
            .clip(EwShapes.Pill)
            .background(animBg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animTint,
            modifier = Modifier.size(12.dp),
        )
        AnimatedMetricTicker(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = animTint,
        )
    }
}

/**
 * Circular status icon with an animated perimeter progress ring and gentle pulse while downloading.
 */
@Composable
fun DownloadStatusBadge(
    progressState: DownloadProgressState?,
    modifier: Modifier = Modifier,
) {
    val isRunning = progressState?.isRunning == true
    val isPaused = progressState?.isPaused == true
    val isSuccess = progressState?.isSuccess == true
    val isFailed = progressState?.isFailed == true

    val statusIcon = when {
        isRunning -> Icons.Rounded.Download
        isPaused -> Icons.Rounded.Pause
        isSuccess -> Icons.Rounded.CheckCircle
        isFailed -> Icons.Rounded.ErrorOutline
        else -> Icons.Rounded.InsertDriveFile
    }
    val targetTint = when {
        isRunning -> MaterialTheme.colorScheme.primary
        isPaused -> MaterialTheme.colorScheme.onSurfaceVariant
        isSuccess -> MaterialTheme.colorScheme.primary
        isFailed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = EwMotion.standardTween(250),
        label = "dl_badge_tint",
    )

    val animatedFraction by animateFloatAsState(
        targetValue = if (progressState != null && progressState.progressFraction >= 0f) {
            progressState.progressFraction
        } else {
            0f
        },
        animationSpec = EwMotion.standardTween(420),
        label = "dl_badge_arc",
    )

    val pulseScale: Float
    val spinAngle: Float
    if (isRunning) {
        val infiniteTransition = rememberInfiniteTransition(label = "dl_badge_pulse_tx")
        val p by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = EwMotion.pulseTween(920),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dl_badge_pulse",
        )
        val a by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dl_badge_spin",
        )
        pulseScale = p
        spinAngle = a
    } else {
        pulseScale = 1f
        spinAngle = 0f
    }

    Box(
        modifier = modifier
            .size(38.dp)
            .graphicsLayer {
                val s = if (isRunning) pulseScale else 1f
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.12f)),
        )
        if (isRunning || isPaused) {
            Canvas(modifier = Modifier.size(36.dp)) {
                val strokeWidth = 2.5.dp.toPx()
                drawArc(
                    color = tint.copy(alpha = 0.18f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                if (progressState != null && progressState.progressFraction >= 0f) {
                    drawArc(
                        color = tint,
                        startAngle = -90f,
                        sweepAngle = (animatedFraction * 360f).coerceAtLeast(8f),
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                } else if (isRunning) {
                    drawArc(
                        color = tint,
                        startAngle = spinAngle - 90f,
                        sweepAngle = 105f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
        }
        AnimatedContent(
            targetState = statusIcon,
            transitionSpec = {
                (fadeIn(EwMotion.enterTween(180)) + scaleIn(EwMotion.overshootTween(280), initialScale = 0.62f)) togetherWith
                    (fadeOut(EwMotion.exitTween(130)) + scaleOut(EwMotion.exitTween(140), targetScale = 0.65f))
            },
            label = "dl_badge_icon",
        ) { icon ->
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Aggregate live banner shown at the top of the downloads menu whenever one or more files
 * are actively downloading or paused.
 */
@Composable
fun ActiveDownloadsSummaryCard(
    activeStates: List<DownloadProgressState>,
    modifier: Modifier = Modifier,
) {
    val runningStates = activeStates.filter { it.isRunning }
    val anyRunning = runningStates.isNotEmpty()
    val knownTotal = activeStates.sumOf { if (it.totalBytes > 0L) it.totalBytes else 0L }
    val knownDone = activeStates.sumOf { if (it.totalBytes > 0L) it.bytesDownloaded else 0L }
    val aggregateFraction = if (knownTotal > 0L) {
        (knownDone.toFloat() / knownTotal.toFloat()).coerceIn(0f, 1f)
    } else {
        -1f
    }
    val totalSpeed = runningStates.sumOf { it.speedBytesPerSec }
    val aggregateEtaSeconds = if (anyRunning && knownTotal > 0L && knownDone < knownTotal && totalSpeed > 100L) {
        ceil((knownTotal - knownDone).toDouble() / totalSpeed.toDouble()).toLong().coerceAtLeast(1L)
    } else {
        -1L
    }
    val targetPercent = if (aggregateFraction >= 0f) (aggregateFraction * 100f).toInt() else -1
    val animatedPercent by animateIntAsState(
        targetValue = targetPercent.coerceAtLeast(0),
        animationSpec = EwMotion.standardTween(380),
        label = "dl_summary_pct",
    )

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(EwShapes.Card)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.14f),
                        tertiary.copy(alpha = 0.10f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                color = primary.copy(alpha = 0.18f),
                shape = EwShapes.Card,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = if (anyRunning) Icons.Rounded.Download else Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.download_active_summary, activeStates.size),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (aggregateFraction >= 0f) {
                Text(
                    text = "$animatedPercent%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedDownloadProgressBar(
            progressFraction = aggregateFraction,
            isRunning = anyRunning,
            isPaused = !anyRunning,
            height = 7.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val sizeSummary = if (knownTotal > 0L) {
                "${DownloadFormatters.formatBytes(knownDone)} / ${DownloadFormatters.formatBytes(knownTotal)}"
            } else {
                val allDone = activeStates.sumOf { it.bytesDownloaded }
                DownloadFormatters.formatBytes(allDone)
            }
            Text(
                text = sizeSummary,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (anyRunning) {
                    val speedText = if (totalSpeed > 0L) {
                        DownloadFormatters.formatSpeed(totalSpeed)
                    } else {
                        stringResource(R.string.download_speed_calculating)
                    }
                    DownloadTelemetryPill(
                        icon = Icons.Rounded.Speed,
                        text = speedText,
                        tint = primary,
                        containerColor = primary.copy(alpha = 0.12f),
                    )
                    val etaText = if (aggregateEtaSeconds > 0L) {
                        DownloadFormatters.formatEta(aggregateEtaSeconds)
                    } else {
                        stringResource(R.string.download_eta_unknown)
                    }
                    DownloadTelemetryPill(
                        icon = Icons.Rounded.Schedule,
                        text = etaText,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    )
                } else {
                    DownloadTelemetryPill(
                        icon = Icons.Rounded.Pause,
                        text = stringResource(R.string.download_status_paused),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    )
                }
            }
        }
    }
}
