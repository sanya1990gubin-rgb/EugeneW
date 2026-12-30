package com.example.features.browser

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * №5 «Плавающее видео»: свёрнутый видеоплеер, который можно бросить в любой угол.
 * Летит по инерции и мягко отскакивает с пружинной физикой.
 */
@Composable
fun FloatingVideoOverlay(
    videoView: View,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationMode = LocalEffectiveAnimationMode.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var showControls by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding(),
    ) {
        val marginPx = with(density) { 14.dp.toPx() }
        val bottomMarginPx = with(density) { 94.dp.toPx() }
        val cardWidthDp = (maxWidth * 0.56f).coerceIn(192.dp, 280.dp)
        val cardHeightDp = cardWidthDp * (9f / 16f)
        val cardW = with(density) { cardWidthDp.toPx() }
        val cardH = with(density) { cardHeightDp.toPx() }
        val maxX = (with(density) { maxWidth.toPx() } - cardW - marginPx).coerceAtLeast(marginPx)
        val maxY = (with(density) { maxHeight.toPx() } - cardH - bottomMarginPx).coerceAtLeast(marginPx)

        val offsetX = remember { Animatable(maxX) }
        val offsetY = remember { Animatable(marginPx) }

        val velocityTracker = remember { VelocityTracker() }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Black,
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .size(width = cardWidthDp, height = cardHeightDp)
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showControls = !showControls },
                )
                .pointerInput(maxX, maxY, animationMode) {
                    detectDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(marginPx * 0.4f, maxX + marginPx * 0.6f))
                                offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(marginPx * 0.4f, maxY + marginPx * 0.6f))
                            }
                        },
                        onDragEnd = {
                            val vel = velocityTracker.calculateVelocity()
                            val projectedX = offsetX.value + vel.x * 0.22f
                            val projectedY = offsetY.value + vel.y * 0.22f
                            val targetX = if (projectedX < (marginPx + maxX) * 0.5f) marginPx else maxX
                            val targetY = if (projectedY < (marginPx + maxY) * 0.5f) marginPx else maxY
                            scope.launch {
                                if (animationMode == AnimationMode.OFF) {
                                    offsetX.snapTo(targetX)
                                    offsetY.snapTo(targetY)
                                } else {
                                    val damping = if (animationMode == AnimationMode.CALM) {
                                        Spring.DampingRatioNoBouncy
                                    } else {
                                        0.68f
                                    }
                                    launch {
                                        offsetX.animateTo(
                                            targetValue = targetX,
                                            initialVelocity = vel.x,
                                            animationSpec = spring(
                                                dampingRatio = damping,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                    launch {
                                        offsetY.animateTo(
                                            targetValue = targetY,
                                            initialVelocity = vel.y,
                                            animationSpec = spring(
                                                dampingRatio = damping,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
                .testTag("floating_video_pip"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (videoView.parent as? ViewGroup)?.removeView(videoView)
                            addView(
                                videoView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                    update = { container ->
                        if (videoView.parent !== container) {
                            (videoView.parent as? ViewGroup)?.removeView(videoView)
                            container.removeAllViews()
                            container.addView(
                                videoView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                )

                AnimatedVisibility(
                    visible = showControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(
                                onClick = onExpand,
                                modifier = Modifier.testTag("floating_video_expand"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Развернуть видео",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("floating_video_close"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Закрыть видео",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
