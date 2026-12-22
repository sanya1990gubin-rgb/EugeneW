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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.motion.EwMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Первый экран запуска EugeneW brauzer:
 * минималистичный холст с интерактивным логотипом EW по центру.
 * Поддерживает мягкое появление, еле заметное дыхание в покое,
 * перетаскивание с наклоном и пружинным возвратом, squash-and-stretch нажатие
 * и вращение с подпрыгиванием по двойному тапу с системной виброотдачей.
 */
@Composable
fun InteractiveLogoCanvas(
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isDark = NaturalBlurDefaults.isSurfaceDark()

    val entranceProgress = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val squashX = remember { Animatable(1f) }
    val squashY = remember { Animatable(1f) }
    val hopY = remember { Animatable(0f) }
    val spinAngle = remember { Animatable(0f) }

    var isDragging by remember { mutableStateOf(false) }
    var dragTilt by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = EwMotion.SpatialSpringFloat,
        )
    }

    val idleTransition = rememberInfiniteTransition(label = "ew_logo_idle")
    val idleFloatPx by idleTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ew_logo_idle_float",
    )

    val idleActiveWeight by animateFloatAsState(
        targetValue = if (isDragging) 0f else 1f,
        animationSpec = EwMotion.GentleSpringFloat,
        label = "ew_logo_idle_weight",
    )

    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.09f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "ew_logo_drag_scale",
    )

    val animatedTilt by animateFloatAsState(
        targetValue = if (isDragging) dragTilt else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ew_logo_drag_tilt",
    )

    val wordmarkAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.14f else 0.48f,
        animationSpec = EwMotion.GentleSpringFloat,
        label = "ew_wordmark_alpha",
    )

    val wordmarkShiftY by animateFloatAsState(
        targetValue = if (isDragging) 10f else 0f,
        animationSpec = EwMotion.SpatialSpringFloat,
        label = "ew_wordmark_shift",
    )

    val logoCd = stringResource(R.string.logo_content_description)
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        val logoWidth = (maxWidth * 0.48f).coerceIn(148.dp, 224.dp)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 52.dp),
        ) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = offsetX.value.roundToInt(),
                            y = (offsetY.value + hopY.value + idleFloatPx * idleActiveWeight).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        val entranceScale = 0.88f + 0.12f * entranceProgress.value
                        alpha = entranceProgress.value.coerceIn(0f, 1f)
                        scaleX = entranceScale * dragScale * squashX.value
                        scaleY = entranceScale * dragScale * squashY.value
                        rotationZ = animatedTilt + spinAngle.value
                    }
                    .semantics {
                        contentDescription = logoCd
                        role = Role.Image
                    }
                    .testTag("interactive_ew_logo")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.CONFIRM
                                } else {
                                    HapticFeedbackConstants.VIRTUAL_KEY
                                }
                                view.performHapticFeedback(haptic)
                                scope.launch {
                                    launch {
                                        squashX.snapTo(1.08f)
                                        squashX.animateTo(1f, EwMotion.BounceSpringFloat)
                                    }
                                    launch {
                                        squashY.snapTo(0.86f)
                                        squashY.animateTo(1f, EwMotion.BounceSpringFloat)
                                    }
                                }
                            },
                            onDoubleTap = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                scope.launch {
                                    launch {
                                        val next = spinAngle.value + 360f
                                        spinAngle.animateTo(
                                            targetValue = next,
                                            animationSpec = spring(
                                                dampingRatio = 0.62f,
                                                stiffness = Spring.StiffnessVeryLow,
                                            ),
                                        )
                                    }
                                    launch {
                                        hopY.snapTo(-34f)
                                        hopY.animateTo(0f, EwMotion.BounceSpringFloat)
                                    }
                                }
                            },
                            onLongPress = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                scope.launch {
                                    launch {
                                        squashX.snapTo(1.18f)
                                        squashX.animateTo(1f, EwMotion.BounceSpringFloat)
                                    }
                                    launch {
                                        squashY.snapTo(1.18f)
                                        squashY.animateTo(1f, EwMotion.BounceSpringFloat)
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                val startHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.GESTURE_START
                                } else {
                                    HapticFeedbackConstants.KEYBOARD_TAP
                                }
                                view.performHapticFeedback(startHaptic)
                            },
                            onDragCancel = {
                                isDragging = false
                                dragTilt = 0f
                                scope.launch {
                                    launch {
                                        offsetX.animateTo(0f, EwMotion.SpatialSpringFloat)
                                    }
                                    launch {
                                        offsetY.animateTo(0f, EwMotion.SpatialSpringFloat)
                                    }
                                }
                            },
                            onDragEnd = {
                                isDragging = false
                                dragTilt = 0f
                                val endHaptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.GESTURE_END
                                } else {
                                    HapticFeedbackConstants.CLOCK_TICK
                                }
                                view.performHapticFeedback(endHaptic)
                                scope.launch {
                                    launch {
                                        offsetX.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow))
                                    }
                                    launch {
                                        offsetY.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow))
                                    }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragTilt = (dragAmount.x * 0.45f).coerceIn(-12f, 12f)
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount.x)
                                    offsetY.snapTo(offsetY.value + dragAmount.y)
                                }
                            },
                        )
                    },
            ) {
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = logoCd,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .width(logoWidth)
                        .aspectRatio(964f / 560f),
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.6.sp),
                color = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = wordmarkAlpha * entranceProgress.value,
                ),
                modifier = Modifier.graphicsLayer {
                    translationY = wordmarkShiftY + (1f - entranceProgress.value) * 14f
                },
            )
        }
    }
}
