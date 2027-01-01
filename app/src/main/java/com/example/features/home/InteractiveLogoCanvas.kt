package com.example.features.home

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import kotlin.math.abs
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.motion.EwMotion
import com.example.core.sensors.rememberDeviceTiltHolder
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Первый экран запуска EugeneW brauzer:
 * минималистичный холст с интерактивным логотипом EW по центру.
 * Слой жестов зафиксирован на месте (без сдвига координат под пальцем),
 * поэтому перетаскивание синхронно следует за пальцем 1:1 без задержек и рывков.
 */
@Composable
fun InteractiveLogoCanvas(
    showBackgroundDots: Boolean = true,
    animationsEnabled: Boolean = true,
    gyroPerspectiveEnabled: Boolean = true,
    isBackgroundPaused: Boolean = false,
    applySystemBarInsets: Boolean = true,
    onLogoTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val currentOnLogoTap by rememberUpdatedState(onLogoTap)
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val tiltState = rememberDeviceTiltHolder(enabled = gyroPerspectiveEnabled && animationsEnabled && !isBackgroundPaused)

    val entranceProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val squashX = remember { Animatable(1f) }
    val squashY = remember { Animatable(1f) }
    val hopY = remember { Animatable(0f) }
    val spinAngle = remember { Animatable(0f) }
    var spinTurns by remember { mutableIntStateOf(0) }

    // Синхронное смещение во время драга (0-кадровая задержка) + плавный пружинный возврат
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val returnX = remember { Animatable(0f) }
    val returnY = remember { Animatable(0f) }

    var isDragging by remember { mutableStateOf(false) }
    var dragTilt by remember { mutableFloatStateOf(0f) }

    val logoCollider = remember { LogoColliderState() }
    var bgOriginX by remember { mutableFloatStateOf(0f) }
    var bgOriginY by remember { mutableFloatStateOf(0f) }
    var logoBaseCenterX by remember { mutableFloatStateOf(0f) }
    var logoBaseCenterY by remember { mutableFloatStateOf(0f) }
    var logoBaseHalfW by remember { mutableFloatStateOf(0f) }
    var logoBaseHalfH by remember { mutableFloatStateOf(0f) }

    // Плавные, бархатистые пружины логотипа (отклик мгновенный, но движение мягкое и текучее)
    val logoEntranceSpring = remember {
        spring<Float>(dampingRatio = 0.78f, stiffness = 135f)
    }
    val logoSquashPressSpring = remember {
        spring<Float>(dampingRatio = 0.68f, stiffness = 230f)
    }
    val logoSquashReleaseSpring = remember {
        spring<Float>(dampingRatio = 0.56f, stiffness = 155f)
    }
    val logoReturnSpring = remember {
        spring<Float>(dampingRatio = 0.72f, stiffness = 112f)
    }
    val logoSpinSpring = remember {
        spring<Float>(dampingRatio = 0.76f, stiffness = 78f)
    }
    val logoHopSpring = remember {
        spring<Float>(dampingRatio = 0.66f, stiffness = 130f)
    }
    val logoScaleSpring = remember {
        spring<Float>(dampingRatio = 0.74f, stiffness = 175f)
    }
    val logoTiltSpring = remember {
        spring<Float>(dampingRatio = 0.76f, stiffness = 132f)
    }
    val logoSoftSpring = remember {
        spring<Float>(dampingRatio = 0.84f, stiffness = 140f)
    }

    LaunchedEffect(animationsEnabled) {
        if (!animationsEnabled) {
            entranceProgress.snapTo(1f)
            squashX.snapTo(1f)
            squashY.snapTo(1f)
            hopY.snapTo(0f)
        } else {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = logoEntranceSpring,
            )
        }
    }

    val runIdleFloat = animationsEnabled && !isBackgroundPaused && !isDragging
    val idleFloatPx = if (runIdleFloat) {
        val idleTransition = rememberInfiniteTransition(label = "ew_logo_idle")
        val value by idleTransition.animateFloat(
            initialValue = -7f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ew_logo_idle_float",
        )
        value
    } else {
        0f
    }

    val idleActiveWeight by animateFloatAsState(
        targetValue = if (isDragging || !animationsEnabled) 0f else 1f,
        animationSpec = logoSoftSpring,
        label = "ew_logo_idle_weight",
    )

    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.07f else 1f,
        animationSpec = logoScaleSpring,
        label = "ew_logo_drag_scale",
    )

    val animatedTilt by animateFloatAsState(
        targetValue = if (isDragging) dragTilt else 0f,
        animationSpec = logoTiltSpring,
        label = "ew_logo_drag_tilt",
    )

    val wordmarkAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.14f else 0.48f,
        animationSpec = logoSoftSpring,
        label = "ew_wordmark_alpha",
    )

    val wordmarkShiftY by animateFloatAsState(
        targetValue = if (isDragging) 10f else 0f,
        animationSpec = logoSoftSpring,
        label = "ew_wordmark_shift",
    )

    val logoCd = stringResource(R.string.logo_content_description)
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo

    val releaseToCenter: () -> Unit = {
        val startX = dragX
        val startY = dragY
        isDragging = false
        dragTilt = 0f
        dragX = 0f
        dragY = 0f
        scope.launch {
            launch {
                returnX.snapTo(startX)
                returnX.animateTo(
                    targetValue = 0f,
                    animationSpec = logoReturnSpring,
                )
            }
            launch {
                returnY.snapTo(startY)
                returnY.animateTo(
                    targetValue = 0f,
                    animationSpec = logoReturnSpring,
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                bgOriginX = p.x
                bgOriginY = p.y
            },
        contentAlignment = Alignment.Center,
    ) {
        if (showBackgroundDots && animationsEnabled) {
            val degToRad = (PI / 180.0).toFloat()
            ConstellationNetworkBackground(
                logoCollider = logoCollider,
                isPaused = isBackgroundPaused,
                gyroTiltXProvider = if (gyroPerspectiveEnabled) {
                    { sin(tiltState.rollDeg * degToRad).coerceIn(-1f, 1f) }
                } else {
                    null
                },
                gyroTiltYProvider = if (gyroPerspectiveEnabled) {
                    { sin(tiltState.pitchDeg * degToRad).coerceIn(-1f, 1f) }
                } else {
                    null
                },
                onLogoImpact = {
                    if (animationsEnabled && !isDragging && !squashX.isRunning) {
                        scope.launch {
                            launch {
                                squashX.animateTo(1.028f, logoSquashPressSpring)
                                squashX.animateTo(1f, logoSquashReleaseSpring)
                            }
                            launch {
                                squashY.animateTo(0.972f, logoSquashPressSpring)
                                squashY.animateTo(1f, logoSquashReleaseSpring)
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val logoWidth = (maxWidth * 0.48f).coerceAtMost(224.dp).coerceAtLeast(72.dp)
        val isCompactPane = !applySystemBarInsets && (maxHeight < 280.dp || maxWidth < 280.dp)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .then(
                    if (applySystemBarInsets) {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(bottom = 52.dp)
                    } else {
                        Modifier.padding(bottom = if (isCompactPane) 8.dp else 18.dp)
                    },
                ),
        ) {
            // Неподвижный приёмник жестов — координаты pointerInput никогда не «убегают» под пальцем
            Box(
                modifier = Modifier
                    .width(logoWidth)
                    .aspectRatio(964f / 560f)
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        logoBaseCenterX = b.center.x - bgOriginX
                        logoBaseCenterY = b.center.y - bgOriginY
                        logoBaseHalfW = b.width * 0.44f
                        logoBaseHalfH = b.height * 0.42f
                    }
                    .semantics {
                        contentDescription = logoCd
                        role = Role.Image
                    }
                    .testTag("interactive_ew_logo")
                    .pointerInput(Unit) {
                        var lastTapUpMillis = 0L
                        val doubleTapWindowMs = 280L
                        val longPressMs = 420L
                        val touchSlop = viewConfiguration.touchSlop

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val downId = down.id

                            // Мгновенное прожатие логотипа на 0-м кадре касания (без ожидания doubleTapTimeout)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (animationsEnabled) {
                                scope.launch {
                                    launch {
                                        squashX.animateTo(1.08f, logoSquashPressSpring)
                                    }
                                    launch {
                                        squashY.animateTo(0.86f, logoSquashPressSpring)
                                    }
                                }
                            }

                            var released = false
                            var moved = false
                            var releaseTimeMillis = down.uptimeMillis

                            val timeoutResult = withTimeoutOrNull(longPressMs) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == downId } ?: break
                                    if (!change.pressed) {
                                        released = true
                                        releaseTimeMillis = change.uptimeMillis
                                        break
                                    }
                                    val dx = change.position.x - downPos.x
                                    val dy = change.position.y - downPos.y
                                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                        moved = true
                                        break
                                    }
                                }
                            }

                            when {
                                moved -> {
                                    scope.launch {
                                        launch { squashX.animateTo(1f, logoSquashReleaseSpring) }
                                        launch { squashY.animateTo(1f, logoSquashReleaseSpring) }
                                    }
                                }
                                timeoutResult == null -> {
                                    // Удержание
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    lastTapUpMillis = 0L
                                    scope.launch {
                                        launch {
                                            squashX.animateTo(1.16f, logoSquashPressSpring)
                                            squashX.animateTo(1f, logoSquashReleaseSpring)
                                        }
                                        launch {
                                            squashY.animateTo(1.16f, logoSquashPressSpring)
                                            squashY.animateTo(1f, logoSquashReleaseSpring)
                                        }
                                    }
                                    // Дожидаемся отпускания пальца
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == downId } ?: break
                                        if (!change.pressed) break
                                    }
                                }
                                released -> {
                                    currentOnLogoTap()
                                    val isDoubleTap = (releaseTimeMillis - lastTapUpMillis) in 1..doubleTapWindowMs
                                    if (isDoubleTap) {
                                        lastTapUpMillis = 0L
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (animationsEnabled) {
                                            spinTurns += 1
                                            val targetAngle = spinTurns * 360f
                                            scope.launch {
                                                launch { squashX.animateTo(1f, logoSquashReleaseSpring) }
                                                launch { squashY.animateTo(1f, logoSquashReleaseSpring) }
                                                launch {
                                                    spinAngle.animateTo(
                                                        targetValue = targetAngle,
                                                        animationSpec = logoSpinSpring,
                                                    )
                                                }
                                                launch {
                                                    hopY.animateTo(-36f, logoHopSpring)
                                                    hopY.animateTo(0f, logoHopSpring)
                                                }
                                            }
                                        }
                                    } else {
                                        lastTapUpMillis = releaseTimeMillis
                                        val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            HapticFeedbackConstants.CONFIRM
                                        } else {
                                            HapticFeedbackConstants.VIRTUAL_KEY
                                        }
                                        view.performHapticFeedback(haptic)
                                        scope.launch {
                                            launch { squashX.animateTo(1f, logoSquashReleaseSpring) }
                                            launch { squashY.animateTo(1f, logoSquashReleaseSpring) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                // Если логотип ещё возвращался по пружине — подхватываем ровно с текущей позиции
                                dragX = returnX.value
                                dragY = returnY.value
                                scope.launch {
                                    returnX.stop()
                                    returnY.stop()
                                }
                                isDragging = true
                                val startHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.GESTURE_START
                                } else {
                                    HapticFeedbackConstants.KEYBOARD_TAP
                                }
                                view.performHapticFeedback(startHaptic)
                            },
                            onDragCancel = { releaseToCenter() },
                            onDragEnd = {
                                val endHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.GESTURE_END
                                } else {
                                    HapticFeedbackConstants.CLOCK_TICK
                                }
                                view.performHapticFeedback(endHaptic)
                                releaseToCenter()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                // Синхронное обновление без coroutine-задержки: логотип идёт 1:1 за пальцем
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                                dragTilt = (dragAmount.x * 0.28f).coerceIn(-9f, 9f)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = logoCd,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val currentX = if (isDragging) dragX else returnX.value
                            val currentY = if (isDragging) dragY else returnY.value
                            val effectiveFloat = if (animationsEnabled) idleFloatPx * idleActiveWeight else 0f
                            val effectiveY = currentY + (if (animationsEnabled) hopY.value else 0f) + effectiveFloat
                            val entranceScale = if (animationsEnabled) 0.88f + 0.12f * entranceProgress.value else 1f
                            val effScaleX = entranceScale * (if (animationsEnabled) dragScale * squashX.value else 1f)
                            val effScaleY = entranceScale * (if (animationsEnabled) dragScale * squashY.value else 1f)
                            val degToRad = (PI / 180.0).toFloat()
                            // Пропорциональная 1:1 компенсация всех 3 осей:
                            // при повороте телефона вправо от пользователя логотип поворачивается обратно влево,
                            // вверх — вниз, при крене экрана влево (CCW) — поворачивается вправо (CW), всегда смотря на человека.
                            val gyroTwist = if (animationsEnabled && gyroPerspectiveEnabled) tiltState.twistDeg else 0f
                            val effRot = (if (animationsEnabled) animatedTilt + spinAngle.value else 0f) + gyroTwist

                            // Параллакс глубины: логотип парит перед плоскостью экрана (сдвиг противоположен фону)
                            val gyroShiftMaxPx = with(density) { 16.dp.toPx() }
                            val gyroXShift = if (animationsEnabled && gyroPerspectiveEnabled) {
                                -sin(tiltState.rollDeg * degToRad) * gyroShiftMaxPx
                            } else {
                                0f
                            }
                            val gyroYShift = if (animationsEnabled && gyroPerspectiveEnabled) {
                                -sin(tiltState.pitchDeg * degToRad) * gyroShiftMaxPx
                            } else {
                                0f
                            }
                            val rotY = if (animationsEnabled && gyroPerspectiveEnabled) -tiltState.rollDeg else 0f
                            val rotX = if (animationsEnabled && gyroPerspectiveEnabled) tiltState.pitchDeg else 0f

                            cameraDistance = 14f * density.density
                            rotationX = rotX
                            rotationY = rotY
                            translationX = currentX + gyroXShift
                            translationY = effectiveY + gyroYShift
                            alpha = if (animationsEnabled) entranceProgress.value.coerceIn(0f, 1f) else 1f
                            scaleX = effScaleX
                            scaleY = effScaleY
                            rotationZ = effRot

                            // Синхронизируем физический коллайдер логотипа с точным положением на текущем кадре
                            logoCollider.centerX = logoBaseCenterX + currentX + gyroXShift
                            logoCollider.centerY = logoBaseCenterY + effectiveY + gyroYShift
                            logoCollider.halfWidth = logoBaseHalfW * effScaleX
                            logoCollider.halfHeight = logoBaseHalfH * effScaleY
                            logoCollider.rotationDeg = effRot
                        },
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.6.sp),
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = wordmarkAlpha * (if (animationsEnabled) entranceProgress.value else 1f),
                ),
                modifier = Modifier.graphicsLayer {
                    val degToRad = (PI / 180.0).toFloat()
                    val wordParallaxMaxPx = with(density) { 6.dp.toPx() }
                    val wordParallaxX = if (animationsEnabled && gyroPerspectiveEnabled) {
                        -sin(tiltState.rollDeg * degToRad) * wordParallaxMaxPx
                    } else {
                        0f
                    }
                    val wordParallaxY = if (animationsEnabled && gyroPerspectiveEnabled) {
                        -sin(tiltState.pitchDeg * degToRad) * wordParallaxMaxPx
                    } else {
                        0f
                    }
                    cameraDistance = 14f * density.density
                    rotationX = if (animationsEnabled && gyroPerspectiveEnabled) tiltState.pitchDeg * 0.45f else 0f
                    rotationY = if (animationsEnabled && gyroPerspectiveEnabled) -tiltState.rollDeg * 0.45f else 0f
                    translationX = wordParallaxX
                    translationY = wordmarkShiftY + wordParallaxY +
                        (if (animationsEnabled) (1f - entranceProgress.value) * 14f else 0f)
                },
            )
        }
    }
}
