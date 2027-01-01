package com.example.features.browser

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Ультра-минималистичный шнур обновления в правом верхнем углу с матовым блюром.
 * - Исключает любые случайные перезагрузки при листании страницы.
 * - 100% отложенная отрисовка в draw/layout фазе (0 рекомпозиций на кадр, стабильные 120fps).
 * - Тонкая монохромная нить + матовая стеклянная капсула с нативным Gaussian Blur.
 */
@Stable
class PullCordState {
    val cordLengthPx = Animatable(0f)
    val swayXPx = Animatable(0f)
    val flashAlpha = Animatable(0f)
    val shutterDarkAlpha = Animatable(0f)
    val readyRipple = Animatable(0f)
    val pageRecoilScale = Animatable(1f)

    var isDropped by mutableStateOf(false)
    var isPulling by mutableStateOf(false)
    var isFlashing by mutableStateOf(false)
    var thresholdReached by mutableStateOf(false)
    var interactionVersion by mutableIntStateOf(0)

    fun bumpInteraction() {
        interactionVersion += 1
    }

    suspend fun retract() {
        isDropped = false
        isPulling = false
        thresholdReached = false
        readyRipple.snapTo(0f)
        swayXPx.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 260f),
        )
        cordLengthPx.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        )
    }

    suspend fun triggerFlashReload(
        animMode: AnimationMode,
        onRefresh: () -> Unit,
    ) {
        isFlashing = true
        isPulling = false
        isDropped = false
        thresholdReached = false
        readyRipple.snapTo(0f)

        if (animMode == AnimationMode.OFF) {
            onRefresh()
            cordLengthPx.snapTo(0f)
            swayXPx.snapTo(0f)
            flashAlpha.snapTo(0f)
            shutterDarkAlpha.snapTo(0f)
            pageRecoilScale.snapTo(1f)
            isFlashing = false
            return
        }

        try {
            val shutterPeak = if (animMode == AnimationMode.CALM) 0.10f else 0.18f
            val flashPeak = if (animMode == AnimationMode.CALM) 0.80f else 0.96f

            shutterDarkAlpha.snapTo(0f)
            shutterDarkAlpha.animateTo(shutterPeak, tween(durationMillis = 42, easing = FastOutLinearInEasing))
            pageRecoilScale.snapTo(0.985f)

            flashAlpha.animateTo(flashPeak, tween(durationMillis = 62, easing = FastOutLinearInEasing))
            shutterDarkAlpha.snapTo(0f)
            cordLengthPx.snapTo(0f)
            swayXPx.snapTo(0f)
            onRefresh()

            delay(if (animMode == AnimationMode.CALM) 48L else 62L)

            flashAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = if (animMode == AnimationMode.CALM) 240 else 360,
                    easing = LinearOutSlowInEasing,
                ),
            )
            pageRecoilScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 300f),
            )
        } finally {
            flashAlpha.snapTo(0f)
            shutterDarkAlpha.snapTo(0f)
            pageRecoilScale.snapTo(1f)
            isFlashing = false
        }
    }
}

@Composable
fun PullCordRefreshOverlay(
    enabled: Boolean,
    state: PullCordState,
    hapticsEnabled: Boolean,
    onRefresh: () -> Unit,
    snapshotBackdrop: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val animMode = LocalEffectiveAnimationMode.current
    val blurEnabled = LocalBlurEnabled.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val cordCd = stringResource(R.string.pull_cord_refresh_cd)

    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val flashColor = Color.White

    val anchorInsetPx = with(density) { 28.dp.toPx() }
    val restLengthPx = with(density) { 96.dp.toPx() }
    val commitLengthPx = with(density) { 182.dp.toPx() }
    val maxLengthPx = with(density) { 270.dp.toPx() }
    val dropTriggerPx = with(density) { 14.dp.toPx() }
    val retractThresholdPx = with(density) { 64.dp.toPx() }
    val handleSizeDp = 38.dp
    val handleRadiusPx = with(density) { (handleSizeDp / 2).toPx() }
    val handleTouchSizeDp = 72.dp
    val handleTouchHalfPx = with(density) { (handleTouchSizeDp / 2).toPx() }
    val maxSwayPx = with(density) { 44.dp.toPx() }

    val useFrostedBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur

    val tickHaptic: () -> Unit = {
        if (currentHaptics) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    val commitHaptic: () -> Unit = {
        if (currentHaptics) {
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(code)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled && (state.isDropped || state.cordLengthPx.value > 1f)) {
            state.retract()
        }
    }

    LaunchedEffect(state.isDropped, state.isPulling, state.isFlashing, state.interactionVersion) {
        if (state.isDropped && !state.isPulling && !state.isFlashing) {
            delay(6000L)
            if (state.isDropped && !state.isPulling && !state.isFlashing) {
                state.retract()
            }
        }
    }

    LaunchedEffect(state.thresholdReached, animMode) {
        if (state.thresholdReached && animMode != AnimationMode.OFF) {
            state.readyRipple.snapTo(0f)
            state.readyRipple.animateTo(1f, tween(durationMillis = 420, easing = LinearOutSlowInEasing))
        } else if (!state.thresholdReached) {
            state.readyRipple.snapTo(0f)
        }
    }

    val handleRelease: (Boolean) -> Unit = { startedFromCorner ->
        val len = state.cordLengthPx.value
        val sway = state.swayXPx.value
        state.isPulling = false
        state.bumpInteraction()

        when {
            len >= commitLengthPx && !state.isFlashing -> {
                commitHaptic()
                scope.launch {
                    launch {
                        state.swayXPx.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 400f))
                    }
                    state.triggerFlashReload(animMode = animMode, onRefresh = currentOnRefresh)
                }
            }
            !startedFromCorner && len < retractThresholdPx -> {
                tickHaptic()
                state.thresholdReached = false
                scope.launch { state.retract() }
            }
            startedFromCorner && len < dropTriggerPx -> {
                state.thresholdReached = false
                scope.launch { state.retract() }
            }
            else -> {
                val wasAlreadyDropped = state.isDropped
                state.isDropped = true
                state.thresholdReached = false
                if (!wasAlreadyDropped) tickHaptic()
                val bounceSway = (sway * -0.36f).coerceIn(-maxSwayPx, maxSwayPx)
                scope.launch {
                    launch {
                        state.cordLengthPx.animateTo(
                            targetValue = restLengthPx,
                            animationSpec = spring(
                                dampingRatio = if (wasAlreadyDropped) 0.62f else 0.56f,
                                stiffness = if (wasAlreadyDropped) 240f else 200f,
                            ),
                        )
                    }
                    launch {
                        state.swayXPx.animateTo(
                            targetValue = bounceSway,
                            animationSpec = spring(dampingRatio = 0.58f, stiffness = 220f),
                        )
                        state.swayXPx.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.48f, stiffness = 150f),
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val anchorX = containerWidthPx - anchorInsetPx
        val filamentPath = remember { Path() }
        val arrowPath = remember { Path() }

        // Перехват тапа вне шнура (активен только пока шнур опущен — листание никогда не блокируется)
        if (enabled && state.isDropped && !state.isPulling && !state.isFlashing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures {
                            state.bumpInteraction()
                            scope.launch { state.retract() }
                        }
                    },
            )
        }

        // Тонкая минималистичная нить + матовый ореол (читает Animatable строго в фазе draw — 0 рекомпозиций!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cordLen = state.cordLengthPx.value
            val visibility = (cordLen / (restLengthPx * 0.5f)).coerceIn(0f, 1f)
            if (visibility <= 0.005f) return@Canvas

            val pullFraction = ((cordLen - restLengthPx) / (commitLengthPx - restLengthPx))
                .coerceIn(0f, 1.35f)
            val sway = state.swayXPx.value
            val rippleP = state.readyRipple.value
            val isReady = state.thresholdReached

            val anchor = Offset(anchorX, 0f)
            val handleCenter = Offset(
                x = (anchorX + sway).coerceIn(handleRadiusPx + 10f, size.width - handleRadiusPx - 10f),
                y = cordLen,
            )
            val controlPoint = Offset(
                x = anchor.x + sway * 0.38f,
                y = cordLen * 0.48f,
            )
            val filamentEnd = Offset(
                x = handleCenter.x,
                y = (handleCenter.y - handleRadiusPx).coerceAtLeast(0f),
            )

            // Мягкая воздушная дымка в углу для чистого контраста
            val mistR = (cordLen + 96f).coerceAtLeast(110f)
            val mistCenter = Offset(anchorX, (cordLen * 0.32f).coerceAtLeast(20f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isDark) Color.Black else ink).copy(alpha = (if (isDark) 0.24f else 0.075f) * visibility),
                        Color.Transparent,
                    ),
                    center = mistCenter,
                    radius = mistR,
                ),
                center = mistCenter,
                radius = mistR,
            )

            // Минималистичная тонкая нить (hairline filament + мягкий светлый контур для читаемости на любом фоне)
            filamentPath.reset()
            filamentPath.moveTo(anchor.x, anchor.y)
            filamentPath.quadraticTo(controlPoint.x, controlPoint.y, filamentEnd.x, filamentEnd.y)

            drawPath(
                path = filamentPath,
                color = surface.copy(alpha = 0.55f * visibility),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = filamentPath,
                color = ink.copy(alpha = (0.48f + 0.32f * pullFraction.coerceIn(0f, 1f)) * visibility),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Крошечная точка крепления в углу
            drawCircle(
                color = ink.copy(alpha = 0.65f * visibility),
                radius = 2.6.dp.toPx() * visibility,
                center = Offset(anchorX, 2.dp.toPx()),
            )

            // Кольцо-импульс готовности вспышки
            if (rippleP > 0.01f && rippleP < 0.99f) {
                drawCircle(
                    color = ink.copy(alpha = (1f - rippleP) * 0.36f),
                    radius = handleRadiusPx * (1.12f + rippleP * 1.85f),
                    center = handleCenter,
                    style = Stroke(width = 1.6.dp.toPx() * (1f - rippleP * 0.55f)),
                )
            }
            if (isReady) {
                drawCircle(
                    color = ink.copy(alpha = 0.16f),
                    radius = handleRadiusPx * (1.36f + (pullFraction - 1f).coerceAtLeast(0f) * 0.38f),
                    center = handleCenter,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
        }

        // Матовая размытая стеклянная капсула-ручка (100% graphicsLayer + offset lambda — 0 рекомпозиций!)
        Box(
            modifier = Modifier
                .offset {
                    val cordLen = state.cordLengthPx.value
                    val sway = state.swayXPx.value
                    val cx = (anchorX + sway).coerceIn(handleRadiusPx + 10f, (containerWidthPx - handleRadiusPx - 10f).coerceAtLeast(handleRadiusPx + 10f))
                    IntOffset((cx - handleRadiusPx).roundToInt(), (cordLen - handleRadiusPx).roundToInt())
                }
                .size(handleSizeDp)
                .graphicsLayer {
                    val cordLen = state.cordLengthPx.value
                    val visibility = (cordLen / (restLengthPx * 0.5f)).coerceIn(0f, 1f)
                    val pullFraction = ((cordLen - restLengthPx) / (commitLengthPx - restLengthPx)).coerceIn(0f, 1.35f)
                    val readyBoost = if (state.thresholdReached) 1.08f else (1f + pullFraction * 0.05f)
                    alpha = visibility
                    scaleX = (0.72f + 0.28f * visibility) * readyBoost
                    scaleY = (0.72f + 0.28f * visibility) * readyBoost
                    shadowElevation = if (visibility > 0.05f) 8.dp.toPx() * visibility else 0f
                    shape = CircleShape
                    clip = true
                },
            contentAlignment = Alignment.Center,
        ) {
            // Реальный матовый Gaussian Blur фона за стеклянной капсулой через NaturalBlurSurface
            NaturalBlurSurface(
                shape = CircleShape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = when {
                    state.thresholdReached -> ink.copy(alpha = 0.94f)
                    useFrostedBlur && isDark -> surface.copy(alpha = 0.44f)
                    useFrostedBlur -> surface.copy(alpha = 0.56f)
                    isDark -> surface.copy(alpha = 0.88f)
                    else -> surface.copy(alpha = 0.92f)
                },
                blurEnabledOverride = useFrostedBlur && !state.thresholdReached,
                snapshotBackdrop = snapshotBackdrop,
                modifier = Modifier.fillMaxSize(),
            ) {}
            // Внутренний деликатный блик/ободок матового стекла + иконка обновления
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        brush = if (state.thresholdReached) {
                            Brush.radialGradient(listOf(ink.copy(alpha = 0.0f), ink.copy(alpha = 0.0f)))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isDark) 0.16f else 0.48f),
                                    Color.Transparent,
                                ),
                            )
                        },
                    )
                    .border(
                        width = 0.9.dp,
                        color = if (state.thresholdReached) {
                            ink.copy(alpha = 0.92f)
                        } else {
                            ink.copy(alpha = if (isDark) 0.28f else 0.18f)
                        },
                        shape = CircleShape,
                    ),
            )
            // Иконка внутри, вращающаяся строго в draw-фазе от натяжения
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cordLen = state.cordLengthPx.value
                val visibility = (cordLen / (restLengthPx * 0.5f)).coerceIn(0f, 1f)
                if (visibility <= 0.01f) return@Canvas
                val pullFraction = ((cordLen - restLengthPx) / (commitLengthPx - restLengthPx))
                    .coerceIn(0f, 1.35f)
                val glyphColor = if (state.thresholdReached) surface else ink
                drawMinimalRefreshGlyph(
                    path = arrowPath,
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.minDimension * 0.22f,
                    rotationDeg = pullFraction * 220f + if (state.thresholdReached) 35f else 0f,
                    color = glyphColor.copy(alpha = (0.78f + 0.22f * pullFraction.coerceIn(0f, 1f)) * visibility),
                    strokeWidthPx = 1.65.dp.toPx(),
                )
            }
        }

        // Невидимая зона свайпа строго в правом верхнем углу (0 конфликтов со скроллом!)
        if (enabled && !state.isFlashing) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(width = 76.dp, height = 68.dp)
                    .testTag("pull_cord_corner_zone")
                    .pointerInput(restLengthPx, commitLengthPx, maxLengthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downId = down.id
                            val startPos = down.position
                            var engaged = false
                            var prevPos = startPos

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == downId } ?: break
                                if (!change.pressed) {
                                    if (engaged) handleRelease(true)
                                    break
                                }
                                val dx = change.position.x - startPos.x
                                val dy = change.position.y - startPos.y
                                val stepDx = change.position.x - prevPos.x
                                prevPos = change.position

                                if (!engaged) {
                                    if (dy > 12f && dy > abs(dx) * 0.65f) {
                                        engaged = true
                                        state.isPulling = true
                                        state.bumpInteraction()
                                        tickHaptic()
                                        scope.launch {
                                            state.cordLengthPx.stop()
                                            state.swayXPx.stop()
                                        }
                                    } else if (hypot(dx, dy) > 48f && dy < 6f) {
                                        break
                                    }
                                }

                                if (engaged) {
                                    change.consume()
                                    val targetLen = computeElasticLength(dy + 22f, commitLengthPx, maxLengthPx)
                                    val targetSway = (state.swayXPx.value + stepDx * 0.50f).coerceIn(-maxSwayPx, maxSwayPx)
                                    val reachedNow = targetLen >= commitLengthPx
                                    if (reachedNow != state.thresholdReached) {
                                        state.thresholdReached = reachedNow
                                        if (reachedNow) commitHaptic() else tickHaptic()
                                    }
                                    scope.launch {
                                        state.cordLengthPx.snapTo(targetLen)
                                        state.swayXPx.snapTo(targetSway)
                                    }
                                }
                            }
                        }
                    },
            )
        }

        // Удобная зона захвата за матовую капсулу (72dp >= 48dp touch target)
        if (enabled && state.isDropped && !state.isFlashing) {
            Box(
                modifier = Modifier
                    .offset {
                        val handleOffsetX = (anchorX + state.swayXPx.value - handleTouchHalfPx)
                            .coerceIn(0f, (containerWidthPx - handleTouchHalfPx * 2f).coerceAtLeast(0f))
                        val handleOffsetY = (state.cordLengthPx.value - handleTouchHalfPx).coerceAtLeast(0f)
                        IntOffset(handleOffsetX.roundToInt(), handleOffsetY.roundToInt())
                    }
                    .size(handleTouchSizeDp)
                    .semantics { contentDescription = cordCd }
                    .testTag("pull_cord_handle")
                    .pointerInput(restLengthPx, commitLengthPx, maxLengthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val downId = down.id
                            val startY = state.cordLengthPx.value
                            val downPos = down.position
                            var prevX = down.position.x
                            var dragged = false

                            state.isPulling = true
                            state.bumpInteraction()
                            tickHaptic()
                            scope.launch {
                                state.cordLengthPx.stop()
                                state.swayXPx.stop()
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == downId } ?: break
                                if (!change.pressed) {
                                    if (!dragged) {
                                        state.isPulling = false
                                        scope.launch {
                                            state.cordLengthPx.animateTo(
                                                targetValue = restLengthPx + with(density) { 22.dp.toPx() },
                                                animationSpec = spring(dampingRatio = 0.68f, stiffness = 380f),
                                            )
                                            state.cordLengthPx.animateTo(
                                                targetValue = restLengthPx,
                                                animationSpec = spring(dampingRatio = 0.56f, stiffness = 210f),
                                            )
                                        }
                                    } else {
                                        handleRelease(false)
                                    }
                                    break
                                }
                                change.consume()
                                val totalDy = change.position.y - downPos.y
                                val stepDx = change.position.x - prevX
                                prevX = change.position.x
                                if (abs(totalDy) > 6f || abs(change.position.x - downPos.x) > 8f) {
                                    dragged = true
                                }
                                val rawLen = (startY + totalDy).coerceAtLeast(0f)
                                val targetLen = computeElasticLength(rawLen, commitLengthPx, maxLengthPx)
                                val targetSway = (state.swayXPx.value + stepDx * 0.55f).coerceIn(-maxSwayPx, maxSwayPx)
                                val reachedNow = targetLen >= commitLengthPx
                                if (reachedNow != state.thresholdReached) {
                                    state.thresholdReached = reachedNow
                                    if (reachedNow) commitHaptic() else tickHaptic()
                                }
                                scope.launch {
                                    state.cordLengthPx.snapTo(targetLen)
                                    state.swayXPx.snapTo(targetSway)
                                }
                            }
                        }
                    },
            )
        }

        // Контрастная вспышка (читает alpha строго в draw-фазе — 0 рекомпозиций!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("pull_cord_flash_overlay"),
        ) {
            val shutterA = state.shutterDarkAlpha.value
            if (shutterA > 0.005f) {
                drawRect(Color.Black.copy(alpha = shutterA))
            }
            val flashA = state.flashAlpha.value
            if (flashA > 0.005f) {
                drawRect(flashColor.copy(alpha = flashA))
            }
        }
    }
}

private fun computeElasticLength(
    raw: Float,
    commitLengthPx: Float,
    maxLengthPx: Float,
): Float {
    if (raw <= commitLengthPx) return raw.coerceAtLeast(0f)
    val over = raw - commitLengthPx
    val room = (maxLengthPx - commitLengthPx).coerceAtLeast(1f)
    val damped = room * (1f - 1f / (1f + over / (room * 1.15f)))
    return commitLengthPx + damped
}

private fun DrawScope.drawMinimalRefreshGlyph(
    path: Path,
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    color: Color,
    strokeWidthPx: Float,
) {
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    val startAngle = -75f + rotationDeg
    val sweepAngle = 272f
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
    )
    val tipRad = ((startAngle + sweepAngle) * PI / 180.0).toFloat()
    val tipX = center.x + cos(tipRad) * radius
    val tipY = center.y + sin(tipRad) * radius
    val tanX = -sin(tipRad)
    val tanY = cos(tipRad)
    val outX = cos(tipRad)
    val outY = sin(tipRad)
    val head = radius * 0.44f
    path.reset()
    path.moveTo(tipX - tanX * head + outX * head * 0.56f, tipY - tanY * head + outY * head * 0.56f)
    path.lineTo(tipX, tipY)
    path.lineTo(tipX - tanX * head - outX * head * 0.56f, tipY - tanY * head - outY * head * 0.56f)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
