package com.example.features.effects

import android.graphics.Bitmap
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.motion.EwMotion
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

private val MonochromePinchLogoFilter: ColorFilter by lazy {
    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
}

@Stable
class PinchSaveState {
    val liveProgress = Animatable(0f)
    val liveTiltZ = Animatable(0f)
    var isPinching by mutableStateOf(false)
    var thresholdReached by mutableStateOf(false)
    var lastTiltZ by mutableFloatStateOf(0f)

    suspend fun settleBack() {
        isPinching = false
        thresholdReached = false
        coroutineScope {
            launch {
                liveTiltZ.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f),
                )
            }
            launch {
                liveProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 320f),
                )
            }
        }
    }

    suspend fun snapReset() {
        isPinching = false
        thresholdReached = false
        liveProgress.snapTo(0f)
        liveTiltZ.snapTo(0f)
    }
}

data class PinchToPlusFlyEvent(
    val id: Long = System.nanoTime(),
    val snapshot: Bitmap?,
    val favicon: Bitmap?,
    val domain: String,
    val title: String,
    val targetInRoot: Offset,
    val initialTiltZ: Float = -3.5f,
    val initialScale: Float = 0.86f,
    val initialCornerDp: Float = 28f,
)

/**
 * Нативный перехватчик 4-пальцевого свайпа-щипка (3 сверху + 1 снизу внутрь)
 * поверх WebView через MainActivity.dispatchTouchEvent.
 * WebView вызывает requestDisallowInterceptTouchEvent(true) и глушит Compose pointerInput,
 * поэтому перехват сырых MotionEvent на уровне Activity гарантирует 100% работу на любом сайте.
 */
class FourFingerPinchInterceptor {
    @Volatile var enabled: Boolean = false
    @Volatile var hapticsEnabled: Boolean = true
    var state: PinchSaveState? = null
    var viewProvider: (() -> android.view.View?)? = null
    var scope: kotlinx.coroutines.CoroutineScope? = null
    var onCommit: ((tiltZ: Float) -> Unit)? = null
    var density: Float = 1f
    var screenWidthPx: Float = 1080f

    private var tracking = false
    private var engaged = false
    private var committed = false
    private var cancelledChildren = false
    private var swallowingUntilAllUp = false

    private var initialSpan = 0f
    private var initialAvgDist = 0f
    private var initialTopX = 0f
    private var initialBottomX = 0f
    private var lastTilt = 0f

    fun reset() {
        tracking = false
        engaged = false
        committed = false
        cancelledChildren = false
        swallowingUntilAllUp = false
        initialSpan = 0f
        initialAvgDist = 0f
        lastTilt = 0f
    }

    /**
     * @return true, если событие перехвачено жестом 4+ пальцев и не должно идти дальше в WebView/Compose.
     */
    fun onDispatchTouchEvent(
        ev: android.view.MotionEvent,
        sendCancelToChildren: (android.view.MotionEvent) -> Unit,
    ): Boolean {
        val action = ev.actionMasked
        val currentState = state

        if (swallowingUntilAllUp) {
            if (action == android.view.MotionEvent.ACTION_UP ||
                action == android.view.MotionEvent.ACTION_CANCEL
            ) {
                reset()
            }
            return true
        }

        if (action == android.view.MotionEvent.ACTION_UP ||
            action == android.view.MotionEvent.ACTION_CANCEL
        ) {
            val wasIntercepting = engaged || cancelledChildren
            if (engaged && !committed && currentState != null) {
                finishOrCancel(currentState)
            }
            reset()
            return wasIntercepting
        }

        val count = ev.pointerCount
        // Мгновенно глушим зум/скролл при > 3 касаниях (4+ пальца), даже до начала сведения внутрь
        if (count > 3) {
            if (!cancelledChildren) {
                cancelledChildren = true
                val cancelEv = android.view.MotionEvent.obtain(
                    ev.downTime,
                    ev.eventTime,
                    android.view.MotionEvent.ACTION_CANCEL,
                    ev.x,
                    ev.y,
                    0,
                )
                try {
                    sendCancelToChildren(cancelEv)
                } finally {
                    cancelEv.recycle()
                }
            }

            if (!enabled || currentState == null) {
                swallowingUntilAllUp = true
                return true
            }

            val ptsY = FloatArray(count)
            val ptsX = FloatArray(count)
            var sumX = 0f
            var sumY = 0f
            for (i in 0 until count) {
                val x = ev.getX(i)
                val y = ev.getY(i)
                ptsX[i] = x
                ptsY[i] = y
                sumX += x
                sumY += y
            }
            val cx = sumX / count
            val cy = sumY / count
            var distSum = 0f
            for (i in 0 until count) {
                distSum += hypot(ptsX[i] - cx, ptsY[i] - cy)
            }
            val avgDist = distSum / count

            val indices = Array(count) { it }
            indices.sortBy { ptsY[it] }
            val topCount = (count - 1).coerceAtLeast(1)
            var topAvgY = 0f
            var topAvgX = 0f
            for (i in 0 until topCount) {
                topAvgY += ptsY[indices[i]]
                topAvgX += ptsX[indices[i]]
            }
            topAvgY /= topCount
            topAvgX /= topCount
            val bottomIdx = indices[count - 1]
            val bottomY = ptsY[bottomIdx]
            val bottomX = ptsX[bottomIdx]
            val span = (bottomY - topAvgY).coerceAtLeast(0f)

            val minSpanPx = 40f * density
            val minAvgDistPx = 28f * density
            val engageDeltaPx = 6f * density
            val commitDeltaPx = 90f * density

            if (!tracking || (action == android.view.MotionEvent.ACTION_POINTER_DOWN && !engaged)) {
                if (span >= minSpanPx || avgDist >= minAvgDistPx) {
                    tracking = true
                    initialSpan = span
                    initialAvgDist = avgDist
                    initialTopX = topAvgX
                    initialBottomX = bottomX
                }
                return true
            }

            if (action == android.view.MotionEvent.ACTION_MOVE) {
                val spanContracted = (initialSpan - span).coerceAtLeast(0f)
                val radialContracted = (initialAvgDist - avgDist).coerceAtLeast(0f)
                val contracted = maxOf(radialContracted, spanContracted * 0.72f)

                if (!engaged) {
                    if (contracted < engageDeltaPx) {
                        return true
                    }
                    engaged = true
                    currentState.isPinching = true
                    currentState.thresholdReached = false
                }

                val progress = (contracted / commitDeltaPx).coerceIn(0f, 1.15f)
                val relX = ((bottomX - initialBottomX) - (topAvgX - initialTopX)) /
                    (screenWidthPx.coerceAtLeast(1f) * 0.42f)
                val tilt = (relX * 4.8f).coerceIn(-5.5f, 5.5f)
                val gentleBaseTilt = if (abs(tilt) < 0.7f) -2.4f * progress.coerceIn(0f, 1f) else tilt
                lastTilt = gentleBaseTilt
                currentState.lastTiltZ = gentleBaseTilt

                scope?.launch {
                    currentState.liveProgress.snapTo(progress)
                    currentState.liveTiltZ.snapTo(gentleBaseTilt)
                }

                val crossed = progress >= 0.54f
                if (crossed && !currentState.thresholdReached) {
                    currentState.thresholdReached = true
                    if (hapticsEnabled) {
                        viewProvider?.invoke()?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                } else if (!crossed && currentState.thresholdReached) {
                    currentState.thresholdReached = false
                }

                if (progress >= 0.88f) {
                    commitPinch(currentState)
                    swallowingUntilAllUp = true
                }
                return true
            }

            if (action == android.view.MotionEvent.ACTION_POINTER_UP) {
                if (count - 1 < 4) {
                    if (engaged && !committed) {
                        finishOrCancel(currentState)
                    }
                    swallowingUntilAllUp = true
                }
                return true
            }
            return true
        } else {
            if (cancelledChildren || engaged) {
                if (engaged && !committed && currentState != null) {
                    finishOrCancel(currentState)
                }
                swallowingUntilAllUp = true
                return true
            }
            if (tracking) {
                reset()
            }
            return false
        }
    }

    private fun finishOrCancel(currentState: PinchSaveState) {
        val reached = currentState.thresholdReached || currentState.liveProgress.value >= 0.52f
        if (reached) {
            commitPinch(currentState)
        } else {
            scope?.launch { currentState.settleBack() }
        }
    }

    private fun commitPinch(currentState: PinchSaveState) {
        if (committed) return
        committed = true
        currentState.isPinching = false
        currentState.thresholdReached = false
        if (hapticsEnabled) {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            viewProvider?.invoke()?.performHapticFeedback(code)
        }
        onCommit?.invoke(lastTilt)
    }
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun easeOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return 1f - (1f - c).pow(3f)
}

private fun easeInOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).pow(3f) / 2f
}

/**
 * Бесшовный 120 FPS морфинг сохранения сайта:
 * 1) Весь экран с точного положения под 4 пальцами плавно превращается в круглый монохромный логотип сайта.
 * 2) Круглый логотип мягко по дуге выравнивается и втягивается прямо в кнопку «+» без рывков.
 * 3) Кнопка «+» принимает логотип пружинным импульсом и одиночным кольцом волны.
 */
@Composable
fun PinchToPlusFlyOverlay(
    event: PinchToPlusFlyEvent?,
    onLandingBounce: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (event == null) return

    val density = LocalDensity.current
    val animMode = LocalEffectiveAnimationMode.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLowest

    val progress = remember(event.id) { Animatable(0f) }
    val beaconProgress = remember(event.id) { Animatable(0f) }
    val beaconBounce = remember(event.id) { Animatable(1f) }
    val impactHalo = remember(event.id) { Animatable(0f) }

    LaunchedEffect(event.id, animMode) {
        if (animMode == AnimationMode.OFF) {
            onLandingBounce()
            onFinished()
            return@LaunchedEffect
        }
        try {
            launch {
                delay(40L)
                beaconProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                )
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 740, easing = { it }),
            )
            onLandingBounce()
            launch {
                impactHalo.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 380, easing = EwMotion.EmphasizedDecel),
                )
            }
            beaconBounce.snapTo(1.22f)
            beaconBounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = 360f),
            )
            delay(170L)
            beaconProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing),
            )
        } finally {
            onFinished()
        }
    }

    val snapshotImage: ImageBitmap? = remember(event.snapshot) {
        event.snapshot?.takeIf { !it.isRecycled }?.let {
            try { it.asImageBitmap() } catch (_: Exception) { null }
        }
    }
    val faviconImage: ImageBitmap? = remember(event.favicon) {
        event.favicon?.takeIf { !it.isRecycled }?.let {
            try { it.asImageBitmap() } catch (_: Exception) { null }
        }
    }
    val monogram = remember(event.domain, event.title) {
        (event.domain.ifBlank { event.title }).firstOrNull()?.uppercaseChar()?.toString() ?: "•"
    }

    val beaconTint = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
    }

    val clipPath = remember { Path() }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val startCx = wPx / 2f
        val startCy = hPx / 2f
        val defaultTargetX = wPx / 2f
        val defaultTargetY = hPx - with(density) { 39.dp.toPx() }
        val endCx = if (event.targetInRoot != Offset.Zero) event.targetInRoot.x else defaultTargetX
        val endCy = if (event.targetInRoot != Offset.Zero) event.targetInRoot.y else defaultTargetY

        val startW = wPx * event.initialScale.coerceIn(0.6f, 1f)
        val startH = hPx * event.initialScale.coerceIn(0.6f, 1f)
        val startCornerPx = with(density) { event.initialCornerDp.dp.toPx() }
        val circleLogoPx = with(density) { 80.dp.toPx() }
        val endDropPx = with(density) { 26.dp.toPx() }
        val endOffsetX = with(density) { if (event.initialTiltZ < 0f) -18.dp.toPx() else 18.dp.toPx() }

        // 1. Мягкая затемняющая вуаль — скрывает мгновенный сброс живой страницы позади морфинга
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = progress.value
                    val fadeIn = smoothStep(0f, 0.14f, t)
                    val fadeOut = 1f - smoothStep(0.68f, 0.98f, t)
                    alpha = fadeIn * fadeOut * (if (isDark) 0.50f else 0.30f)
                }
                .background(Color.Black),
        )

        // 2. Целевая кнопка «+» снизу (чистый монохромный блюр без стеклянной рамки)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset(y = (-10).dp)
                .graphicsLayer {
                    val bp = beaconProgress.value
                    val b = beaconBounce.value
                    translationY = (1f - bp) * with(density) { 48.dp.toPx() }
                    scaleX = (0.76f + 0.24f * bp) * b
                    scaleY = (0.76f + 0.24f * bp) * (2f - b).coerceIn(0.84f, 1.18f)
                    alpha = bp.coerceIn(0f, 1f)
                },
            contentAlignment = Alignment.Center,
        ) {
            NaturalBlurSurface(
                shape = RoundedCornerShape(29.dp),
                elevation = NaturalBlurElevation.Primary,
                tintColor = beaconTint,
                blurRadiusOverride = 12.dp,
                modifier = Modifier
                    .width(88.dp)
                    .height(58.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        // 3. Единый GPU-морфинг: прямоугольник экрана → идеальный круг 80dp → плавный полёт в «+»
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = progress.value
            val morphToCircle = easeOutCubic(smoothStep(0f, 0.50f, t))
            val glideToPlus = easeInOutCubic(smoothStep(0.36f, 0.96f, t))
            val absorbFade = 1f - smoothStep(0.84f, 0.99f, t)

            val curW = lerp(lerp(startW, circleLogoPx, morphToCircle), endDropPx, glideToPlus)
            val curH = lerp(lerp(startH, circleLogoPx, morphToCircle), endDropPx, glideToPlus)
            val circleRadius = minOf(curW, curH) / 2f
            val curCorner = lerp(startCornerPx, circleRadius, morphToCircle)

            // Мягкая дуга к кнопке «+» без резких скачков вверх
            val inv = 1f - glideToPlus
            val ctrlX = lerp(startCx, endCx, 0.5f) + endOffsetX * (1f - glideToPlus)
            val ctrlY = lerp(startCy, endCy, 0.42f)
            val cx = inv * inv * startCx + 2f * inv * glideToPlus * ctrlX + glideToPlus * glideToPlus * endCx
            val cy = inv * inv * startCy + 2f * inv * glideToPlus * ctrlY + glideToPlus * glideToPlus * endCy

            val baseTilt = if (abs(event.initialTiltZ) < 0.8f) -3.4f else event.initialTiltZ.coerceIn(-6f, 6f)
            val rotation = baseTilt * (1f - glideToPlus)

            if (absorbFade > 0.01f && curW > 1f && curH > 1f) {
                val left = cx - curW / 2f
                val top = cy - curH / 2f

                // Одиночная мягкая волна поглощения в точке приземления
                val hp = impactHalo.value
                if (hp > 0.01f && hp < 0.99f) {
                    val haloR = with(density) { (24f + 72f * hp).dp.toPx() }
                    drawCircle(
                        color = onSurface.copy(alpha = (1f - hp) * (1f - hp) * 0.36f),
                        radius = haloR,
                        center = Offset(endCx, endCy),
                        style = Stroke(width = (1.5f + (1f - hp) * 5f) * density.density),
                    )
                }

                withTransform({
                    rotate(degrees = rotation, pivot = Offset(cx, cy))
                }) {
                    clipPath.reset()
                    clipPath.addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = left,
                            top = top,
                            right = left + curW,
                            bottom = top + curH,
                            cornerRadius = CornerRadius(curCorner, curCorner),
                        ),
                    )
                    clipPath(clipPath) {
                        // Монохромная подложка круглого логотипа
                        drawRect(
                            color = cardBg.copy(alpha = absorbFade),
                            topLeft = Offset(left, top),
                            size = Size(curW, curH),
                        )

                        // Скриншот страницы мягко растворяется в круглый логотип сайта
                        val shotAlpha = (1f - smoothStep(0.30f, 0.58f, t)) * absorbFade
                        if (snapshotImage != null && shotAlpha > 0.01f) {
                            val imgW = snapshotImage.width.toFloat().coerceAtLeast(1f)
                            val imgH = snapshotImage.height.toFloat().coerceAtLeast(1f)
                            val scale = maxOf(curW / imgW, curH / imgH)
                            val drawW = imgW * scale
                            val drawH = imgH * scale
                            val drawLeft = cx - drawW / 2f
                            val drawTop = cy - drawH / 2f
                            drawImage(
                                image = snapshotImage,
                                dstOffset = IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                                alpha = shotAlpha,
                            )
                        }

                        // Лёгкий световой блик в момент превращения страницы в сферу
                        val sheenAlpha = smoothStep(0.05f, 0.35f, t) * (1f - smoothStep(0.50f, 0.85f, t)) * 0.16f
                        if (sheenAlpha > 0.005f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                                    startY = top,
                                    endY = top + curH * 0.65f,
                                ),
                                topLeft = Offset(left, top),
                                size = Size(curW, curH),
                            )
                        }
                    }
                }
            }

            // Кольцо импульса прямо из центра «+» при поглощении логотипа
            val hp = impactHalo.value
            if (hp > 0.01f && hp < 0.99f && absorbFade <= 0.01f) {
                val haloR = with(density) { (24f + 72f * hp).dp.toPx() }
                drawCircle(
                    color = onSurface.copy(alpha = (1f - hp) * (1f - hp) * 0.36f),
                    radius = haloR,
                    center = Offset(endCx, endCy),
                    style = Stroke(width = (1.5f + (1f - hp) * 5f) * density.density),
                )
            }
        }

        // 4. Круглый монохромный логотип сайта, проявляющийся точно внутри морфирующейся сферы
        val t = progress.value
        val morphToCircle = easeOutCubic(smoothStep(0f, 0.50f, t))
        val glideToPlus = easeInOutCubic(smoothStep(0.36f, 0.96f, t))
        val logoFadeIn = smoothStep(0.30f, 0.54f, t)
        val absorbFade = 1f - smoothStep(0.82f, 0.98f, t)
        val logoAlpha = logoFadeIn * absorbFade

        if (logoAlpha > 0.01f) {
            val inv = 1f - glideToPlus
            val ctrlX = lerp(startCx, endCx, 0.5f) + endOffsetX * (1f - glideToPlus)
            val ctrlY = lerp(startCy, endCy, 0.42f)
            val cx = inv * inv * startCx + 2f * inv * glideToPlus * ctrlX + glideToPlus * glideToPlus * endCx
            val cy = inv * inv * startCy + 2f * inv * glideToPlus * ctrlY + glideToPlus * glideToPlus * endCy
            val curD = lerp(lerp(circleLogoPx * 1.18f, circleLogoPx, morphToCircle), endDropPx, glideToPlus)
            val logoScale = (curD / circleLogoPx).coerceIn(0.25f, 1.35f)
            val baseTilt = if (abs(event.initialTiltZ) < 0.8f) -3.4f else event.initialTiltZ.coerceIn(-6f, 6f)
            val rotation = baseTilt * (1f - glideToPlus)

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (cx - with(density) { 40.dp.toPx() }).roundToInt(),
                            (cy - with(density) { 40.dp.toPx() }).roundToInt(),
                        )
                    }
                    .size(80.dp)
                    .graphicsLayer {
                        scaleX = logoScale
                        scaleY = logoScale
                        rotationZ = rotation
                        alpha = logoAlpha
                    }
                    .clip(CircleShape)
                    .background(onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    faviconImage != null -> {
                        Image(
                            bitmap = faviconImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            colorFilter = MonochromePinchLogoFilter,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape),
                        )
                    }
                    monogram == "•" -> {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = onSurface,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    else -> {
                        Text(
                            text = monogram,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
                            ),
                            color = onSurface,
                        )
                    }
                }
            }
        }
    }
}
