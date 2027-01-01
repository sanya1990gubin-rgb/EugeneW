package com.example.features.browser

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Единое состояние анимации возвращения назад/вперёд в стиле Google Pixel (Predictive Back).
 * Работает как от системного жеста Predictive Back (Android 13+), так и от свайпа от краёв экрана.
 */
@Stable
class PixelBackState {
    val progress = Animatable(0f)
    var edge by mutableIntStateOf(0) // 0 = левый край, 1 = правый край
    var isForward by mutableStateOf(false)
    var anchorY by mutableFloatStateOf(0f)
    var isSystemGesture by mutableStateOf(false)
    var thresholdReached by mutableStateOf(false)

    suspend fun snapProgress(
        value: Float,
        edge: Int,
        isForward: Boolean,
        anchorY: Float,
        isSystemGesture: Boolean,
        thresholdReached: Boolean,
    ) {
        this.edge = edge
        this.isForward = isForward
        if (anchorY > 0f) this.anchorY = anchorY
        this.isSystemGesture = isSystemGesture
        this.thresholdReached = thresholdReached
        progress.snapTo(value.coerceIn(0f, 1.25f))
    }

    suspend fun animateCancel() {
        thresholdReached = false
        progress.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
        )
        isSystemGesture = false
        isForward = false
    }

    suspend fun animateCommit(onCommit: () -> Unit) {
        thresholdReached = true
        progress.animateTo(
            targetValue = 1.18f,
            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        )
        onCommit()
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
        thresholdReached = false
        isSystemGesture = false
        isForward = false
    }
}

/**
 * Монохромный задний план за сжимающейся карточкой страницы во время свайпа назад в стиле Pixel.
 */
@Composable
fun PixelBackBackdrop(
    state: PixelBackState,
    modifier: Modifier = Modifier,
) {
    val p = state.progress.value
    if (p <= 0.004f) return
    val clamped = p.coerceIn(0f, 1f)
    val align = if (state.edge == 0) Alignment.CenterStart else Alignment.CenterEnd

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier
                .align(align)
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    alpha = (clamped * 1.15f).coerceIn(0f, 0.9f)
                    val s = 0.84f + 0.16f * clamped
                    scaleX = s
                    scaleY = s
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.thresholdReached) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isForward) {
                        Icons.AutoMirrored.Rounded.ArrowForward
                    } else {
                        Icons.AutoMirrored.Rounded.ArrowBack
                    },
                    contentDescription = null,
                    tint = if (state.thresholdReached) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = if (state.isForward) "Вперёд" else "Назад",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Монохромная плавающая пилюля Google Pixel у края экрана со стрелкой возврата/перехода.
 */
@Composable
fun PixelEdgeBackIndicator(
    state: PixelBackState,
    modifier: Modifier = Modifier,
) {
    val p = state.progress.value
    if (p <= 0.015f || state.isSystemGesture) return

    val density = LocalDensity.current
    val t = p.coerceIn(0f, 1.15f)
    val visualT = t.coerceIn(0f, 1f)
    val isLeft = state.edge == 0
    val committed = state.thresholdReached

    val pillBg by animateColorAsState(
        targetValue = if (committed) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(130),
        label = "pixel_pill_bg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (committed) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(130),
        label = "pixel_pill_fg",
    )

    val pillWidthDp = (28f + 22f * visualT).dp
    val pillHeightDp = (52f - 6f * visualT).dp
    val slideOffsetPx = with(density) { (10.dp + 18.dp * visualT).toPx() }
    val halfHeightPx = with(density) { (pillHeightDp / 2f).toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        val anchorY = if (state.anchorY > 1f) state.anchorY else with(density) { 360.dp.toPx() }
        Surface(
            shape = RoundedCornerShape(50),
            color = pillBg,
            shadowElevation = (4f + 6f * visualT).dp,
            modifier = Modifier
                .align(if (isLeft) Alignment.TopStart else Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = (if (isLeft) slideOffsetPx else -slideOffsetPx).roundToInt(),
                        y = (anchorY - halfHeightPx).roundToInt().coerceAtLeast(0),
                    )
                }
                .size(width = pillWidthDp, height = pillHeightDp)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (committed) 0f else 0.5f),
                    shape = RoundedCornerShape(50),
                )
                .graphicsLayer {
                    val popScale = if (committed) 1.06f else (0.86f + 0.14f * visualT)
                    scaleX = popScale
                    scaleY = popScale
                    alpha = (visualT * 1.4f).coerceIn(0f, 1f)
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state.isForward) {
                        Icons.AutoMirrored.Rounded.ArrowForward
                    } else {
                        Icons.AutoMirrored.Rounded.ArrowBack
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            val arrowScale = 0.65f + 0.35f * visualT
                            scaleX = arrowScale
                            scaleY = arrowScale
                            alpha = ((visualT - 0.1f) / 0.5f).coerceIn(0f, 1f)
                        },
                )
            }
        }
    }
}
