package com.example.features.tabs

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.motion.EwMotion
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Интерактивный индикатор точек в меню недавних/закреплённых вкладок:
 * - При зажатии (с вибрацией) превращается в увеличенную пилюлю.
 * - При ведении пальцем влево/вправо мгновенно пролистывает папки с тактильными откликами.
 * - При отпускании пальца сразу открывает ту папку, на которой остановились.
 */
@Composable
fun TabStackDotScrubber(
    totalPages: Int,
    pagerState: PagerState,
    hapticsEnabled: Boolean,
    onScrubActiveChange: (Boolean) -> Unit,
    onTapPage: (Int) -> Unit,
    onCommitPage: (Int) -> Unit,
    forceScrubVisual: Boolean = false,
    forcedActivePage: Int? = null,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val safeTotal = totalPages.coerceAtLeast(1)
    val dotCount = safeTotal.coerceIn(1, 8)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPage by remember { mutableIntStateOf(pagerState.currentPage.coerceIn(0, safeTotal - 1)) }
    var scrubRawPosition by remember { mutableFloatStateOf(-1f) }
    var trackWidthPx by remember { mutableIntStateOf(0) }

    val currentOnScrubActiveChange by rememberUpdatedState(onScrubActiveChange)
    val currentOnTapPage by rememberUpdatedState(onTapPage)
    val currentOnCommitPage by rememberUpdatedState(onCommitPage)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    // Последовательная синхронизация положения пальца с HorizontalPager без накопления корутин
    LaunchedEffect(pagerState, safeTotal) {
        snapshotFlow { scrubRawPosition }
            .collectLatest { rawPos ->
                if (rawPos >= 0f && safeTotal > 1) {
                    val clamped = rawPos.coerceIn(0f, (safeTotal - 1).toFloat())
                    val page = clamped.roundToInt().coerceIn(0, safeTotal - 1)
                    val offsetFraction = (clamped - page).coerceIn(-0.5f, 0.5f)
                    pagerState.scrollToPage(page = page, pageOffsetFraction = offsetFraction)
                }
            }
    }

    val visuallyScrubbing = isScrubbing || forceScrubVisual

    val pillScale by animateFloatAsState(
        targetValue = if (visuallyScrubbing) 1.08f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "dot_scrubber_pill_scale",
    )
    val pillColor by animateColorAsState(
        targetValue = if (visuallyScrubbing) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            Color.Transparent
        },
        label = "dot_scrubber_pill_color",
    )
    val pillPadH by animateDpAsState(
        targetValue = if (visuallyScrubbing) 18.dp else 8.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "dot_scrubber_pad_h",
    )
    val pillPadV by animateDpAsState(
        targetValue = if (visuallyScrubbing) 12.dp else 6.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "dot_scrubber_pad_v",
    )
    val targetPillWidthDp = (dotCount * 24).dp.coerceIn(136.dp, 260.dp)
    val minPillWidth by animateDpAsState(
        targetValue = if (visuallyScrubbing) targetPillWidthDp else 0.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "dot_scrubber_min_w",
    )
    val dotSpacing by animateDpAsState(
        targetValue = if (visuallyScrubbing) 10.dp else 6.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "dot_scrubber_spacing",
    )
    val dotHeight by animateDpAsState(
        targetValue = if (visuallyScrubbing) 9.dp else 5.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "dot_scrubber_dot_h",
    )

    val displayedPage = when {
        isScrubbing -> scrubPage
        forceScrubVisual && forcedActivePage != null -> forcedActivePage.coerceIn(0, safeTotal - 1)
        else -> pagerState.currentPage.coerceIn(0, safeTotal - 1)
    }
    val activeDotIndex = if (safeTotal <= 1 || dotCount <= 1) {
        0
    } else if (safeTotal <= 8) {
        displayedPage.coerceIn(0, dotCount - 1)
    } else {
        ((displayedPage.toFloat() / (safeTotal - 1).toFloat()) * (dotCount - 1))
            .roundToInt()
            .coerceIn(0, dotCount - 1)
    }

    val scrubHalfTrackPx = with(density) {
        (targetPillWidthDp / 2 - 12.dp).coerceAtLeast(48.dp).toPx()
    }
    val horizontalScrubStartSlop = with(density) { 8.dp.toPx() }
    val verticalCancelSlop = with(density) { 26.dp.toPx() }

    fun mapXToRawPosition(x: Float): Float {
        if (safeTotal <= 1) return 0f
        val centerX = trackWidthPx.toFloat() / 2f
        val leftX = centerX - scrubHalfTrackPx
        val fraction = ((x - leftX) / (scrubHalfTrackPx * 2f)).coerceIn(0f, 1f)
        return fraction * (safeTotal - 1)
    }

    Box(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .height(48.dp)
            .onSizeChanged { trackWidthPx = it.width }
            .pointerInput(safeTotal) {
                val holdTimeoutMs = 170L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downId = down.id

                    var activated = false
                    var aborted = false
                    var releasedEarly = false
                    var latestX = downPos.x

                    val trigger = withTimeoutOrNull(holdTimeoutMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == downId } ?: break
                            if (!change.pressed) {
                                releasedEarly = true
                                latestX = change.position.x
                                break
                            }
                            latestX = change.position.x
                            val dx = latestX - downPos.x
                            val dy = change.position.y - downPos.y
                            if (abs(dy) > verticalCancelSlop && abs(dy) > abs(dx)) {
                                aborted = true
                                break
                            }
                            if (abs(dx) >= horizontalScrubStartSlop) {
                                change.consume()
                                activated = true
                                break
                            }
                        }
                    }

                    if (aborted) return@awaitEachGesture

                    if (releasedEarly) {
                        val tappedPage = mapXToRawPosition(latestX).roundToInt().coerceIn(0, safeTotal - 1)
                        if (currentHapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        currentOnTapPage(tappedPage)
                        return@awaitEachGesture
                    }

                    // Таймаут истёк при удержании пальца (trigger == null) или пошёл горизонтальный сдвиг
                    if (trigger == null || activated) {
                        isScrubbing = true
                        currentOnScrubActiveChange(true)
                        if (currentHapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }

                        var rawPos = mapXToRawPosition(latestX)
                        var selectedPage = rawPos.roundToInt().coerceIn(0, safeTotal - 1)
                        scrubRawPosition = rawPos
                        scrubPage = selectedPage

                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == downId }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            change.consume()
                            if (!change.pressed) {
                                break
                            }
                            latestX = change.position.x
                            rawPos = mapXToRawPosition(latestX)
                            val nextPage = rawPos.roundToInt().coerceIn(0, safeTotal - 1)
                            scrubRawPosition = rawPos
                            if (nextPage != selectedPage) {
                                selectedPage = nextPage
                                scrubPage = nextPage
                                if (currentHapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        }

                        val finalPage = selectedPage.coerceIn(0, safeTotal - 1)
                        isScrubbing = false
                        scrubRawPosition = -1f
                        currentOnScrubActiveChange(false)

                        if (!cancelled) {
                            if (currentHapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            currentOnCommitPage(finalPage)
                        }
                    }
                }
            }
            .testTag("tabs_dot_scrubber"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .widthIn(min = minPillWidth)
                .clip(CircleShape)
                .background(pillColor)
                .padding(horizontal = pillPadH, vertical = pillPadV),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(dotSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(dotCount) { idx ->
                    val isActive = idx == activeDotIndex
                    val targetWidth = when {
                        visuallyScrubbing && isActive -> 24.dp
                        visuallyScrubbing -> 9.dp
                        isActive -> 18.dp
                        else -> 6.dp
                    }
                    val dotWidth by animateDpAsState(
                        targetValue = targetWidth,
                        animationSpec = EwMotion.SpatialSpringDp,
                        label = "tab_stack_dot_width",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = if (visuallyScrubbing) 0.30f else 0.24f)
                        },
                        label = "tab_stack_dot_color",
                    )
                    Box(
                        modifier = Modifier
                            .width(dotWidth.coerceAtLeast(1.dp))
                            .height(dotHeight)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
    }
}
