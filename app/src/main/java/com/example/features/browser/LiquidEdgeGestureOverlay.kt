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
    modifier: Modifier = Modifier,
) {
    if (!enabled || (!canGoBack && !canGoForward)) return

    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val animMode = LocalEffectiveAnimationMode.current

    val thresholdPx = with(density) { 82.dp.toPx() }
    val maxReachPx = with(density) { 108.dp.toPx() }
    val edgeHitWidth = 20.dp

    val leftPull = remember { Animatable(0f) }
    val rightPull = remember { Animatable(0f) }
    var leftAnchorY by remember { mutableFloatStateOf(400f) }
    var rightAnchorY by remember { mutableFloatStateOf(400f) }
    var leftDetached by remember { mutableStateOf(false) }
    var rightDetached by remember { mutableStateOf(false) }

    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnForward by rememberUpdatedState(onForward)
    val blobPath = remember { Path() }

    val triggerHaptic = {
        if (hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Левый край — «Назад»
        if (canGoBack) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(edgeHitWidth)
                    .pointerInput(Unit) {
                        var crossed = false
                        detectHorizontalDragGestures(
                            onDragStart = { startPos ->
                                leftAnchorY = startPos.y
                                leftDetached = false
                                crossed = false
                            },
                            onDragEnd = {
                                val pulled = leftPull.value
                                if (pulled >= thresholdPx) {
                                    leftDetached = true
                                    triggerHaptic()
                                    currentOnBack()
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            leftPull.animateTo(thresholdPx * 1.18f, tween(90))
                                            leftPull.animateTo(0f, tween(190))
                                        } else {
                                            leftPull.snapTo(0f)
                                        }
                                        leftDetached = false
                                    }
                                } else {
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            leftPull.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        } else {
                                            leftPull.snapTo(0f)
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { leftPull.animateTo(0f, spring(0.7f, 400f)) }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount > 0f || leftPull.value > 0f) {
                                    change.consume()
                                    val next = (leftPull.value + dragAmount * 0.85f).coerceIn(0f, maxReachPx)
                                    if (!crossed && next >= thresholdPx) {
                                        crossed = true
                                        triggerHaptic()
                                    } else if (crossed && next < thresholdPx * 0.9f) {
                                        crossed = false
                                    }
                                    scope.launch { leftPull.snapTo(next) }
                                }
                            },
                        )
                    },
            )
        }

        // Правый край — «Вперёд»
        if (canGoForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(edgeHitWidth)
                    .pointerInput(Unit) {
                        var crossed = false
                        detectHorizontalDragGestures(
                            onDragStart = { startPos ->
                                rightAnchorY = startPos.y
                                rightDetached = false
                                crossed = false
                            },
                            onDragEnd = {
                                val pulled = rightPull.value
                                if (pulled >= thresholdPx) {
                                    rightDetached = true
                                    triggerHaptic()
                                    currentOnForward()
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            rightPull.animateTo(thresholdPx * 1.18f, tween(90))
                                            rightPull.animateTo(0f, tween(190))
                                        } else {
                                            rightPull.snapTo(0f)
                                        }
                                        rightDetached = false
                                    }
                                } else {
                                    scope.launch {
                                        if (animMode != AnimationMode.OFF) {
                                            rightPull.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                        } else {
                                            rightPull.snapTo(0f)
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { rightPull.animateTo(0f, spring(0.7f, 400f)) }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (dragAmount < 0f || rightPull.value > 0f) {
                                    change.consume()
                                    val next = (rightPull.value - dragAmount * 0.85f).coerceIn(0f, maxReachPx)
                                    if (!crossed && next >= thresholdPx) {
                                        crossed = true
                                        triggerHaptic()
                                    } else if (crossed && next < thresholdPx * 0.9f) {
                                        crossed = false
                                    }
                                    scope.launch { rightPull.snapTo(next) }
                                }
                            },
                        )
                    },
            )
        }

        // Отрисовка жидкой капли слева/справа
        val lVal = leftPull.value
        val rVal = rightPull.value
        if (lVal > 1f || rVal > 1f) {
            val baseSurface = MaterialTheme.colorScheme.surfaceContainerHigh
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (lVal > 1f) {
                    val t = (lVal / thresholdPx).coerceIn(0f, 1.3f)
                    val spreadY = with(density) { (44.dp + 38.dp * t.coerceAtMost(1f)).toPx() }
                    val bulbRadius = with(density) { (18.dp + 12.dp * t.coerceAtMost(1f)).toPx() }
                    val cy = leftAnchorY.coerceIn(spreadY, size.height - spreadY)
                    val color = if (t >= 1f) accentColor else baseSurface

                    if (leftDetached) {
                        drawCircle(color = accentColor.copy(alpha = 0.92f), radius = bulbRadius * 0.9f, center = androidx.compose.ui.geometry.Offset(lVal * 0.72f, cy))
                    } else {
                        blobPath.reset()
                        blobPath.moveTo(0f, cy - spreadY)
                        blobPath.cubicTo(
                            0f,
                            cy - spreadY * 0.52f,
                            lVal,
                            cy - bulbRadius * 1.15f,
                            lVal,
                            cy,
                        )
                        blobPath.cubicTo(
                            lVal,
                            cy + bulbRadius * 1.15f,
                            0f,
                            cy + spreadY * 0.52f,
                            0f,
                            cy + spreadY,
                        )
                        blobPath.close()
                        drawPath(blobPath, color = color.copy(alpha = 0.88f))
                    }
                }
                if (rVal > 1f) {
                    val w = size.width
                    val t = (rVal / thresholdPx).coerceIn(0f, 1.3f)
                    val spreadY = with(density) { (44.dp + 38.dp * t.coerceAtMost(1f)).toPx() }
                    val bulbRadius = with(density) { (18.dp + 12.dp * t.coerceAtMost(1f)).toPx() }
                    val cy = rightAnchorY.coerceIn(spreadY, size.height - spreadY)
                    val color = if (t >= 1f) accentColor else baseSurface

                    if (rightDetached) {
                        drawCircle(color = accentColor.copy(alpha = 0.92f), radius = bulbRadius * 0.9f, center = androidx.compose.ui.geometry.Offset(w - rVal * 0.72f, cy))
                    } else {
                        blobPath.reset()
                        blobPath.moveTo(w, cy - spreadY)
                        blobPath.cubicTo(
                            w,
                            cy - spreadY * 0.52f,
                            w - rVal,
                            cy - bulbRadius * 1.15f,
                            w - rVal,
                            cy,
                        )
                        blobPath.cubicTo(
                            w - rVal,
                            cy + bulbRadius * 1.15f,
                            w,
                            cy + spreadY * 0.52f,
                            w,
                            cy + spreadY,
                        )
                        blobPath.close()
                        drawPath(blobPath, color = color.copy(alpha = 0.88f))
                    }
                }
            }

            if (lVal > 14f) {
                val t = (lVal / thresholdPx).coerceIn(0f, 1f)
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = if (t >= 1f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (lVal * 0.42f - with(density) { 12.dp.toPx() }).roundToInt(),
                                y = (leftAnchorY - with(density) { 12.dp.toPx() }).roundToInt(),
                            )
                        }
                        .size(24.dp)
                        .graphicsLayer {
                            alpha = ((t - 0.15f) / 0.65f).coerceIn(0f, 1f)
                            val s = 0.55f + 0.45f * t
                            scaleX = s
                            scaleY = s
                        },
                )
            }

            if (rVal > 14f) {
                val t = (rVal / thresholdPx).coerceIn(0f, 1f)
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = if (t >= 1f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset {
                            IntOffset(
                                x = -(rVal * 0.42f - with(density) { 12.dp.toPx() }).roundToInt(),
                                y = (rightAnchorY - with(density) { 12.dp.toPx() }).roundToInt(),
                            )
                        }
                        .size(24.dp)
                        .graphicsLayer {
                            alpha = ((t - 0.15f) / 0.65f).coerceIn(0f, 1f)
                            val s = 0.55f + 0.45f * t
                            scaleX = s
                            scaleY = s
                        },
                )
            }
        }
    }
}
