package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * #6 Жидкий «назад/вперёд»:
 * от левого/правого края тянется органическая капля (кривые Безье),
 * внутри проявляется стрелка; на пороге капля отрывается с лёгкой вибрацией и выполняет переход.
 */
@Composable
fun LiquidEdgeGestureOverlay(
    canGoBack: Boolean,
    canGoForward: Boolean,
    enabled: Boolean,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    pixelBackState: PixelBackState? = null,
    modifier: Modifier = Modifier,
) {
    if (!enabled || (!canGoBack && !canGoForward)) return

    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val animMode = LocalEffectiveAnimationMode.current
    val state = pixelBackState ?: remember { PixelBackState() }

    val thresholdPx = with(density) { 82.dp.toPx() }
    val maxReachPx = with(density) { 128.dp.toPx() }
    val edgeHitWidth = 22.dp

    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnForward by rememberUpdatedState(onForward)

    val triggerHaptic = {
        if (hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Левый край — «Назад» в стиле Google Pixel
        if (canGoBack) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(edgeHitWidth)
                    .pointerInput(Unit) {
                        var crossed = false
                        var dragPx = 0f
                        var anchorY = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { startPos ->
                                dragPx = 0f
                                anchorY = startPos.y
                                crossed = false
                            },
                            onDragEnd = {
                                if (dragPx >= thresholdPx) {
                                    triggerHaptic()
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            state.animateCommit { currentOnBack() }
                                        } else {
                                            currentOnBack()
                                            state.progress.snapTo(0f)
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            state.animateCancel()
                                        } else {
                                            state.progress.snapTo(0f)
                                        }
                                    }
                                }
                                dragPx = 0f
                            },
                            onDragCancel = {
                                dragPx = 0f
                                scope.launch { state.animateCancel() }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount > 0f || dragPx > 0f) {
                                    change.consume()
                                    dragPx = (dragPx + dragAmount * 0.92f).coerceIn(0f, maxReachPx)
                                    val p = (dragPx / thresholdPx).coerceIn(0f, 1.25f)
                                    if (!crossed && p >= 1f) {
                                        crossed = true
                                        triggerHaptic()
                                    } else if (crossed && p < 0.88f) {
                                        crossed = false
                                    }
                                    scope.launch {
                                        state.snapProgress(
                                            value = p,
                                            edge = 0,
                                            isForward = false,
                                            anchorY = anchorY,
                                            isSystemGesture = false,
                                            thresholdReached = crossed,
                                        )
                                    }
                                }
                            },
                        )
                    },
            )
        }

        // Правый край — «Вперёд» в стиле Google Pixel
        if (canGoForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 72.dp)
                    .width(edgeHitWidth)
                    .pointerInput(Unit) {
                        var crossed = false
                        var dragPx = 0f
                        var anchorY = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { startPos ->
                                dragPx = 0f
                                anchorY = startPos.y
                                crossed = false
                            },
                            onDragEnd = {
                                if (dragPx >= thresholdPx) {
                                    triggerHaptic()
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            state.animateCommit { currentOnForward() }
                                        } else {
                                            currentOnForward()
                                            state.progress.snapTo(0f)
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            state.animateCancel()
                                        } else {
                                            state.progress.snapTo(0f)
                                        }
                                    }
                                }
                                dragPx = 0f
                            },
                            onDragCancel = {
                                dragPx = 0f
                                scope.launch { state.animateCancel() }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount < 0f || dragPx > 0f) {
                                    change.consume()
                                    dragPx = (dragPx - dragAmount * 0.92f).coerceIn(0f, maxReachPx)
                                    val p = (dragPx / thresholdPx).coerceIn(0f, 1.25f)
                                    if (!crossed && p >= 1f) {
                                        crossed = true
                                        triggerHaptic()
                                    } else if (crossed && p < 0.88f) {
                                        crossed = false
                                    }
                                    scope.launch {
                                        state.snapProgress(
                                            value = p,
                                            edge = 1,
                                            isForward = true,
                                            anchorY = anchorY,
                                            isSystemGesture = false,
                                            thresholdReached = crossed,
                                        )
                                    }
                                }
                            },
                        )
                    },
            )
        }

        PixelEdgeBackIndicator(state = state)
    }
}
