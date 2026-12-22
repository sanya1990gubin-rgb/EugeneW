package com.example.features.effects

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

data class FavoriteFlyEvent(
    val id: Long = System.nanoTime(),
    val originInRoot: Offset,
    val targetInRoot: Offset,
    val snapshot: Bitmap?,
    val favicon: Bitmap?,
    val domain: String,
    val title: String,
    val includeWindowFly: Boolean,
)

/**
 * Полноэкранная анимация волны-вспышки от кнопки избранного до краёв экрана,
 * за которой окно с сайтом по дуге перелетает прямо в кнопку недавних вкладок.
 */
@Composable
fun FavoriteWaveFlyOverlay(
    event: FavoriteFlyEvent?,
    onLandingBounce: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (event == null) return

    val density = LocalDensity.current
    val waveProgress = remember(event.id) { Animatable(0f) }
    val flyProgress = remember(event.id) { Animatable(0f) }
    val waveColor = MaterialTheme.colorScheme.onSurface
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLowest

    LaunchedEffect(event.id) {
        val waveJob = launch {
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            )
        }
        if (event.includeWindowFly) {
            delay(130L)
            flyProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 560,
                    easing = CubicBezierEasing(0.32f, 0.0f, 0.22f, 1.0f),
                ),
            )
            onLandingBounce()
            delay(60L)
        } else {
            waveJob.join()
        }
        onFinished()
    }

    val snapshotImage = remember(event.snapshot) {
        event.snapshot?.takeIf { !it.isRecycled }?.let {
            try { it.asImageBitmap() } catch (_: Exception) { null }
        }
    }
    val faviconImage = remember(event.favicon) {
        event.favicon?.takeIf { !it.isRecycled }?.let {
            try { it.asImageBitmap() } catch (_: Exception) { null }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }

        // 1. Окно сайта, которое перелетает по дуге в кнопку недавних
        if (event.includeWindowFly) {
            val f = flyProgress.value
            val startCx = wPx / 2f
            val startCy = hPx / 2f
            val endCx = if (event.targetInRoot != Offset.Zero) event.targetInRoot.x else wPx - with(density) { 80.dp.toPx() }
            val endCy = if (event.targetInRoot != Offset.Zero) event.targetInRoot.y else hPx - with(density) { 46.dp.toPx() }

            // Контрольная точка дуги (чуть вверх и вбок для живого полёта)
            val ctrlX = (startCx + endCx) / 2f + with(density) { 42.dp.toPx() }
            val ctrlY = minOf(startCy, endCy) - with(density) { 64.dp.toPx() }

            val inv = 1f - f
            val curCx = inv * inv * startCx + 2f * inv * f * ctrlX + f * f * endCx
            val curCy = inv * inv * startCy + 2f * inv * f * ctrlY + f * f * endCy

            val flyScale = (1f - 0.91f * f).coerceAtLeast(0.08f)
            val flyAlpha = when {
                f < 0.78f -> 1f
                else -> (1f - (f - 0.78f) / 0.22f).coerceIn(0f, 1f)
            }
            val tiltZ = -6f * f * (1f - f) * 4f
            val cornerRadius = (36f * f).dp

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = curCx - startCx
                        translationY = curCy - startCy
                        scaleX = flyScale
                        scaleY = flyScale
                        rotationZ = tiltZ
                        alpha = flyAlpha
                    }
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(cardBg),
                contentAlignment = Alignment.Center,
            ) {
                if (snapshotImage != null) {
                    Image(
                        bitmap = snapshotImage,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(waveColor.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (faviconImage != null) {
                                Image(
                                    bitmap = faviconImage,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = waveColor.copy(alpha = 0.85f),
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        if (event.domain.isNotBlank()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = event.domain,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = waveColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 2. Волна-вспышка от точной позиции кнопки избранного до краёв экрана
        val wp = waveProgress.value
        if (wp < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val origin = if (event.originInRoot != Offset.Zero) {
                    event.originInRoot
                } else {
                    Offset(size.width * 0.82f, size.height * 0.62f)
                }
                val maxR = hypot(size.width, size.height) * 1.12f
                val radius = maxR * wp
                val flashAlpha = (1f - wp) * (1f - wp) * 0.28f
                val ringAlpha = (1f - wp) * 0.45f

                // Мягкая вспышка-заливка от центра волны
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            waveColor.copy(alpha = flashAlpha * 0.65f),
                            waveColor.copy(alpha = flashAlpha),
                            Color.Transparent,
                        ),
                        center = origin,
                        radius = radius.coerceAtLeast(1f),
                    ),
                    radius = radius.coerceAtLeast(1f),
                    center = origin,
                )

                // Чёткий гребень волны, бегущий к краям экрана
                drawCircle(
                    color = waveColor.copy(alpha = ringAlpha),
                    radius = radius.coerceAtLeast(1f),
                    center = origin,
                    style = Stroke(width = (3f + (1f - wp) * 18f) * density.density),
                )
            }
        }
    }
}
