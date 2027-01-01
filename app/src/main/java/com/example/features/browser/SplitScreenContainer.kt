package com.example.features.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.ewPressScale
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val SPLIT_SNAP_DETENTS = floatArrayOf(0.30f, 0.50f, 0.70f)

/**
 * Полупрозрачные три точки сверху окна БЕЗ тёмной/чёрной подложки.
 * Используются и в разделённом экране, и в плавающих окнах на планшете.
 * Светлая/контрастная тонкая обводка гарантирует читаемость и на светлых, и на тёмных сайтах.
 */
@Composable
fun TranslucentWindowDotsHandle(
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    contentDescription: String = "Перетащить окно",
) {
    val dotSizeRaw by animateDpAsState(
        targetValue = if (isActive) 6.5.dp else 5.5.dp,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
        label = "win_dots_size",
    )
    val dotSize = dotSizeRaw.coerceAtLeast(4.dp)
    val spacingRaw by animateDpAsState(
        targetValue = if (isActive) 6.dp else 4.5.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "win_dots_spacing",
    )
    val spacing = spacingRaw.coerceAtLeast(3.dp)
    val dotAlpha by animateFloatAsState(
        targetValue = if (isActive) 0.92f else 0.58f,
        animationSpec = EwMotion.enterTween(140),
        label = "win_dots_alpha",
    )

    val dotFill = MaterialTheme.colorScheme.onSurface.copy(alpha = dotAlpha)
    val dotRim = MaterialTheme.colorScheme.surface.copy(alpha = if (isActive) 0.72f else 0.48f)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(dotFill)
                        .border(width = 0.65.dp, color = dotRim, shape = CircleShape),
                )
            }
        }
    }
}

/**
 * №2 «Две вкладки сразу»: разделение экрана с минимальными монохромными рамками,
 * меню по нажатию на полосу-разделитель («Поменять местами», пресеты 30/50/70, «Закрыть»)
 * и полупрозрачными тремя точками сверху каждого окна (без чёрной подложки) для
 * живого перетаскивания и обмена окон местами.
 */
@Composable
fun SplitScreenContainer(
    primaryTab: BrowserTab,
    secondaryTab: BrowserTab,
    activeTabId: String,
    initialRatio: Float,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onRatioCommitted: (Float) -> Unit,
    onFocusTab: (String) -> Unit,
    onSwapTabs: () -> Unit,
    onCloseSplit: () -> Unit,
    snapshotBackdrop: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    paneContent: @Composable (tab: BrowserTab, isFocused: Boolean) -> Unit,
) {
    val animationMode = LocalEffectiveAnimationMode.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val ratioAnim = remember { Animatable(initialRatio.coerceIn(0.24f, 0.76f)) }
    var liveRatio by remember { mutableFloatStateOf(initialRatio.coerceIn(0.24f, 0.76f)) }
    var isDraggingDivider by remember { mutableStateOf(false) }
    var lastSnapIndex by remember { mutableIntStateOf(-1) }
    var showDividerMenu by remember { mutableStateOf(false) }
    var swapSpinDegrees by remember { mutableFloatStateOf(0f) }

    // Перетаскивание окна за полупрозрачные три точки сверху
    var draggingPaneId by remember { mutableStateOf<String?>(null) }
    var paneDragOffset by remember { mutableStateOf(Offset.Zero) }
    var isOverSwapTarget by remember { mutableStateOf(false) }

    // Импульс при прохождении магнитной точки 30 / 50 / 70
    val snapPulse = remember { Animatable(0f) }

    val triggerSnapPulse: () -> Unit = {
        if (animationMode != AnimationMode.OFF) {
            scope.launch {
                snapPulse.snapTo(1f)
                snapPulse.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.52f, stiffness = 360f),
                )
            }
        }
    }

    LaunchedEffect(initialRatio) {
        if (!isDraggingDivider && abs(ratioAnim.value - initialRatio) > 0.01f) {
            if (animationMode == AnimationMode.OFF) {
                ratioAnim.snapTo(initialRatio.coerceIn(0.24f, 0.76f))
            } else {
                ratioAnim.animateTo(
                    targetValue = initialRatio.coerceIn(0.24f, 0.76f),
                    animationSpec = spring(
                        dampingRatio = if (animationMode == AnimationMode.CALM) {
                            Spring.DampingRatioNoBouncy
                        } else {
                            0.68f
                        },
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            liveRatio = ratioAnim.value
        }
    }

    val currentRatio = if (isDraggingDivider) liveRatio else ratioAnim.value
    val isClosingPrimary = isDraggingDivider && currentRatio < 0.14f
    val isClosingSecondary = isDraggingDivider && currentRatio > 0.86f
    val isClosingAny = isClosingPrimary || isClosingSecondary

    val springToRatio: (Float) -> Unit = { target ->
        onRatioCommitted(target)
        scope.launch {
            ratioAnim.snapTo(currentRatio)
            if (animationMode == AnimationMode.OFF) {
                ratioAnim.snapTo(target)
            } else {
                ratioAnim.animateTo(
                    targetValue = target,
                    animationSpec = spring(
                        dampingRatio = if (animationMode == AnimationMode.CALM) {
                            Spring.DampingRatioNoBouncy
                        } else {
                            0.62f
                        },
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            liveRatio = ratioAnim.value
        }
    }

    val onDividerDragDelta: (Float, Float) -> Unit = { deltaPx, totalSpanPx ->
        if (totalSpanPx > 1f) {
            val next = (liveRatio + deltaPx / totalSpanPx).coerceIn(0.08f, 0.92f)
            liveRatio = next
            val nearestIdx = SPLIT_SNAP_DETENTS.indices.minByOrNull { abs(SPLIT_SNAP_DETENTS[it] - next) } ?: -1
            if (nearestIdx >= 0 && abs(SPLIT_SNAP_DETENTS[nearestIdx] - next) < 0.03f && nearestIdx != lastSnapIndex) {
                lastSnapIndex = nearestIdx
                triggerSnapPulse()
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            } else if (nearestIdx >= 0 && abs(SPLIT_SNAP_DETENTS[nearestIdx] - next) > 0.055f) {
                lastSnapIndex = -1
            }
        }
    }

    val onDividerDragEnd: () -> Unit = {
        isDraggingDivider = false
        lastSnapIndex = -1
        when {
            liveRatio < 0.14f -> {
                onFocusTab(secondaryTab.id)
                onCloseSplit()
            }
            liveRatio > 0.86f -> {
                onFocusTab(primaryTab.id)
                onCloseSplit()
            }
            else -> {
                val target = SPLIT_SNAP_DETENTS.minByOrNull { abs(it - liveRatio) } ?: 0.5f
                triggerSnapPulse()
                springToRatio(target)
            }
        }
    }

    val performSwap: () -> Unit = {
        swapSpinDegrees += 180f
        if (hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onSwapTabs()
    }

    val monoInk = MaterialTheme.colorScheme.onSurface
    val monoSubtle = MaterialTheme.colorScheme.outlineVariant

    val animatedSwapRot by animateFloatAsState(
        targetValue = swapSpinDegrees,
        animationSpec = if (animationMode == AnimationMode.OFF) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.58f, stiffness = 360f)
        },
        label = "split_swap_spin",
    )

    val handleThicknessRaw by animateDpAsState(
        targetValue = when {
            isClosingAny -> 5.dp
            isDraggingDivider -> 6.dp
            showDividerMenu -> 5.dp
            else -> 3.5.dp
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "split_handle_thickness",
    )
    val handleThickness = handleThicknessRaw.coerceAtLeast(2.dp)

    val handleLengthRaw by animateDpAsState(
        targetValue = when {
            isClosingAny -> 34.dp
            isDraggingDivider -> 78.dp + (12.dp * snapPulse.value.coerceAtLeast(-0.2f))
            showDividerMenu -> 40.dp
            else -> 56.dp
        },
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 380f),
        label = "split_handle_length",
    )
    val handleLength = handleLengthRaw.coerceAtLeast(24.dp)

    val handleColor by animateColorAsState(
        targetValue = if (isDraggingDivider || showDividerMenu) monoInk else monoSubtle.copy(alpha = 0.85f),
        animationSpec = EwMotion.enterTween(160),
        label = "split_handle_color",
    )

    val haloScale by animateFloatAsState(
        targetValue = if (isDraggingDivider) 1f + 0.35f * snapPulse.value else 0.72f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 380f),
        label = "split_halo_scale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isDraggingDivider) 0.14f + 0.12f * snapPulse.value else 0f,
        animationSpec = EwMotion.enterTween(140),
        label = "split_halo_alpha",
    )

    val primaryPaneAlpha by animateFloatAsState(
        targetValue = if (isClosingPrimary) 0.42f else 1f,
        animationSpec = EwMotion.enterTween(140),
        label = "split_primary_alpha",
    )
    val secondaryPaneAlpha by animateFloatAsState(
        targetValue = if (isClosingSecondary) 0.42f else 1f,
        animationSpec = EwMotion.enterTween(140),
        label = "split_secondary_alpha",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("split_screen_container"),
    ) {
        val isLandscape = maxWidth > maxHeight
        val spanPx = with(density) { (if (isLandscape) maxWidth else maxHeight).toPx() }.coerceAtLeast(1f)
        val swapThresholdPx = spanPx * 0.22f
        val firstWeight = currentRatio.coerceIn(0.10f, 0.90f)
        val secondWeight = (1f - firstWeight).coerceIn(0.10f, 0.90f)

        val buildPaneDragModifier: (BrowserTab, Boolean) -> Modifier = { tab, isPrimaryPane ->
            Modifier.pointerInput(tab.id, isLandscape, swapThresholdPx) {
                detectDragGestures(
                    onDragStart = {
                        showDividerMenu = false
                        draggingPaneId = tab.id
                        paneDragOffset = Offset.Zero
                        isOverSwapTarget = false
                        onFocusTab(tab.id)
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nextOffset = paneDragOffset + dragAmount
                        paneDragOffset = nextOffset
                        val progressAlongAxis = if (isLandscape) {
                            if (isPrimaryPane) nextOffset.x else -nextOffset.x
                        } else {
                            if (isPrimaryPane) nextOffset.y else -nextOffset.y
                        }
                        val entered = progressAlongAxis >= swapThresholdPx
                        if (entered != isOverSwapTarget) {
                            isOverSwapTarget = entered
                            if (hapticsEnabled && entered) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        val shouldSwap = isOverSwapTarget
                        draggingPaneId = null
                        paneDragOffset = Offset.Zero
                        isOverSwapTarget = false
                        if (shouldSwap) {
                            performSwap()
                        }
                    },
                    onDragCancel = {
                        draggingPaneId = null
                        paneDragOffset = Offset.Zero
                        isOverSwapTarget = false
                    },
                )
            }
        }

        val isPrimaryDragged = draggingPaneId == primaryTab.id
        val isSecondaryDragged = draggingPaneId == secondaryTab.id

        val dividerTouchModifier = Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        showDividerMenu = !showDividerMenu
                    },
                    onDoubleTap = {
                        showDividerMenu = false
                        triggerSnapPulse()
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        springToRatio(0.5f)
                    },
                )
            }

        if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                SplitPaneFrame(
                    tab = primaryTab,
                    isFocused = activeTabId == primaryTab.id,
                    isBeingDragged = isPrimaryDragged,
                    isDropTargetHighlighted = isSecondaryDragged && isOverSwapTarget,
                    dragOffset = if (isPrimaryDragged) paneDragOffset else Offset.Zero,
                    onFocus = {
                        showDividerMenu = false
                        onFocusTab(primaryTab.id)
                    },
                    dotsGestureModifier = buildPaneDragModifier(primaryTab, true),
                    onDotsTap = {
                        showDividerMenu = false
                        onFocusTab(primaryTab.id)
                    },
                    modifier = Modifier
                        .weight(firstWeight)
                        .fillMaxHeight()
                        .padding(start = 2.dp, top = 2.dp, bottom = 2.dp)
                        .zIndex(if (isPrimaryDragged) 10f else 0f)
                        .graphicsLayer { alpha = primaryPaneAlpha },
                    content = { paneContent(primaryTab, activeTabId == primaryTab.id) },
                )

                // Минималистичная полоса-разделитель: тап -> меню, свайп -> изменение пропорции
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .minimumInteractiveComponentSize()
                        .fillMaxHeight()
                        .then(dividerTouchModifier)
                        .pointerInput(spanPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    showDividerMenu = false
                                    isDraggingDivider = true
                                    liveRatio = ratioAnim.value
                                    if (hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = onDividerDragEnd,
                                onDragCancel = onDividerDragEnd,
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    onDividerDragDelta(dragAmount, spanPx)
                                },
                            )
                        }
                        .testTag("split_screen_divider"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(handleLength + 16.dp)
                                .graphicsLayer {
                                    scaleX = haloScale
                                    scaleY = haloScale
                                    alpha = haloAlpha
                                }
                                .clip(CircleShape)
                                .background(monoInk),
                        )
                        Box(
                            modifier = Modifier
                                .width(handleThickness)
                                .height(handleLength)
                                .clip(CircleShape)
                                .background(handleColor),
                        )
                    }
                }

                SplitPaneFrame(
                    tab = secondaryTab,
                    isFocused = activeTabId == secondaryTab.id,
                    isBeingDragged = isSecondaryDragged,
                    isDropTargetHighlighted = isPrimaryDragged && isOverSwapTarget,
                    dragOffset = if (isSecondaryDragged) paneDragOffset else Offset.Zero,
                    onFocus = {
                        showDividerMenu = false
                        onFocusTab(secondaryTab.id)
                    },
                    dotsGestureModifier = buildPaneDragModifier(secondaryTab, false),
                    onDotsTap = {
                        showDividerMenu = false
                        onFocusTab(secondaryTab.id)
                    },
                    modifier = Modifier
                        .weight(secondWeight)
                        .fillMaxHeight()
                        .padding(end = 2.dp, top = 2.dp, bottom = 2.dp)
                        .zIndex(if (isSecondaryDragged) 10f else 0f)
                        .graphicsLayer { alpha = secondaryPaneAlpha },
                    content = { paneContent(secondaryTab, activeTabId == secondaryTab.id) },
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                SplitPaneFrame(
                    tab = primaryTab,
                    isFocused = activeTabId == primaryTab.id,
                    isBeingDragged = isPrimaryDragged,
                    isDropTargetHighlighted = isSecondaryDragged && isOverSwapTarget,
                    dragOffset = if (isPrimaryDragged) paneDragOffset else Offset.Zero,
                    onFocus = {
                        showDividerMenu = false
                        onFocusTab(primaryTab.id)
                    },
                    dotsGestureModifier = buildPaneDragModifier(primaryTab, true),
                    onDotsTap = {
                        showDividerMenu = false
                        onFocusTab(primaryTab.id)
                    },
                    modifier = Modifier
                        .weight(firstWeight)
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, top = 2.dp)
                        .zIndex(if (isPrimaryDragged) 10f else 0f)
                        .graphicsLayer { alpha = primaryPaneAlpha },
                    content = { paneContent(primaryTab, activeTabId == primaryTab.id) },
                )

                // Минималистичная полоса-разделитель: тап -> меню, свайп -> изменение пропорции
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .minimumInteractiveComponentSize()
                        .then(dividerTouchModifier)
                        .pointerInput(spanPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    showDividerMenu = false
                                    isDraggingDivider = true
                                    liveRatio = ratioAnim.value
                                    if (hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = onDividerDragEnd,
                                onDragCancel = onDividerDragEnd,
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    onDividerDragDelta(dragAmount, spanPx)
                                },
                            )
                        }
                        .testTag("split_screen_divider"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = isDraggingDivider,
                            enter = fadeIn(EwMotion.enterTween(120)),
                            exit = fadeOut(EwMotion.exitTween(120)),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                SPLIT_SNAP_DETENTS.forEach { detent ->
                                    val isNear = abs(currentRatio - detent) < 0.04f
                                    val dotSizeRaw by animateDpAsState(
                                        targetValue = if (isNear) 7.dp else 4.dp,
                                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                                        label = "snap_dot_size",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(dotSizeRaw.coerceAtLeast(2.dp))
                                            .clip(CircleShape)
                                            .background(if (isNear) monoInk else monoSubtle),
                                    )
                                }
                            }
                        }

                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(handleLength + 16.dp)
                                    .height(18.dp)
                                    .graphicsLayer {
                                        scaleX = haloScale
                                        scaleY = haloScale
                                        alpha = haloAlpha
                                    }
                                    .clip(CircleShape)
                                    .background(monoInk),
                            )
                            Box(
                                modifier = Modifier
                                    .width(handleLength)
                                    .height(handleThickness)
                                    .clip(CircleShape)
                                    .background(handleColor),
                            )
                        }
                    }
                }

                SplitPaneFrame(
                    tab = secondaryTab,
                    isFocused = activeTabId == secondaryTab.id,
                    isBeingDragged = isSecondaryDragged,
                    isDropTargetHighlighted = isPrimaryDragged && isOverSwapTarget,
                    dragOffset = if (isSecondaryDragged) paneDragOffset else Offset.Zero,
                    onFocus = {
                        showDividerMenu = false
                        onFocusTab(secondaryTab.id)
                    },
                    dotsGestureModifier = buildPaneDragModifier(secondaryTab, false),
                    onDotsTap = {
                        showDividerMenu = false
                        onFocusTab(secondaryTab.id)
                    },
                    modifier = Modifier
                        .weight(secondWeight)
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, bottom = 2.dp)
                        .zIndex(if (isSecondaryDragged) 10f else 0f)
                        .graphicsLayer { alpha = secondaryPaneAlpha },
                    content = { paneContent(secondaryTab, activeTabId == secondaryTab.id) },
                )
            }
        }

        // Невидимый перехватчик клика для закрытия меню разделителя при тапе мимо
        if (showDividerMenu) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(18f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showDividerMenu = false },
                    ),
            )
        }

        // Плавающее монохромное меню прямо на полосе-разделителе
        val dividerAnchorOffset = with(density) {
            val total = if (isLandscape) maxWidth.toPx() else maxHeight.toPx()
            val pos = total * firstWeight
            if (isLandscape) {
                IntOffset((pos - maxWidth.toPx() * 0.5f).roundToInt(), 0)
            } else {
                IntOffset(0, (pos - maxHeight.toPx() * 0.5f).roundToInt())
            }
        }
        AnimatedVisibility(
            visible = showDividerMenu && !isDraggingDivider && draggingPaneId == null,
            enter = fadeIn(EwMotion.enterTween(160)) + scaleIn(
                initialScale = 0.82f,
                animationSpec = EwMotion.SpatialSpringFloat,
            ),
            exit = fadeOut(EwMotion.exitTween(120)) + scaleOut(
                targetScale = 0.84f,
                animationSpec = EwMotion.exitTween(130),
            ),
            modifier = Modifier
                .align(Alignment.Center)
                .offset { dividerAnchorOffset }
                .zIndex(20f),
        ) {
            SplitDividerActionMenu(
                isLandscape = isLandscape,
                currentRatio = currentRatio,
                swapRotationDeg = animatedSwapRot,
                snapshotBackdrop = snapshotBackdrop,
                onSwap = {
                    showDividerMenu = false
                    performSwap()
                },
                onSelectRatio = { ratio ->
                    showDividerMenu = false
                    triggerSnapPulse()
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    springToRatio(ratio)
                },
                onClose = {
                    showDividerMenu = false
                    onCloseSplit()
                },
            )
        }
    }
}

@Composable
private fun SplitDividerActionMenu(
    isLandscape: Boolean,
    currentRatio: Float,
    swapRotationDeg: Float,
    snapshotBackdrop: ImageBitmap?,
    onSwap: () -> Unit,
    onSelectRatio: (Float) -> Unit,
    onClose: () -> Unit,
) {
    val monoInk = MaterialTheme.colorScheme.onSurface
    val swapInteraction = remember { MutableInteractionSource() }
    val closeInteraction = remember { MutableInteractionSource() }
    val menuShape = RoundedCornerShape(24.dp)

    NaturalBlurSurface(
        shape = menuShape,
        elevation = NaturalBlurElevation.Primary,
        snapshotBackdrop = snapshotBackdrop,
        modifier = Modifier
            .shadow(elevation = 14.dp, shape = menuShape, clip = false)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f),
                shape = menuShape,
            )
            .testTag("split_divider_menu"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Главная кнопка: поменять окна местами
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(monoInk.copy(alpha = 0.08f))
                    .ewPressScale(swapInteraction, pressedScale = 0.92f)
                    .clickable(
                        interactionSource = swapInteraction,
                        indication = null,
                        onClick = onSwap,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("split_screen_swap"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isLandscape) Icons.Rounded.SwapHoriz else Icons.Rounded.SwapVert,
                    contentDescription = "Поменять вкладки местами",
                    tint = monoInk,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = swapRotationDeg },
                )
                Text(
                    text = "Поменять",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = monoInk,
                )
            }

            // Быстрые пропорции 30 / 50 / 70
            SPLIT_SNAP_DETENTS.forEach { detent ->
                val isSelected = abs(currentRatio - detent) < 0.06f
                val ratioInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) monoInk else Color.Transparent)
                        .ewPressScale(ratioInteraction, pressedScale = 0.9f)
                        .clickable(
                            interactionSource = ratioInteraction,
                            indication = null,
                            onClick = { onSelectRatio(detent) },
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("split_ratio_${(detent * 100).toInt()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${(detent * 100).toInt()}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Закрыть разделение
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .ewPressScale(closeInteraction, pressedScale = 0.86f)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        onClick = onClose,
                    )
                    .padding(10.dp)
                    .testTag("split_screen_close"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть разделение экрана",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SplitPaneFrame(
    tab: BrowserTab,
    isFocused: Boolean,
    isBeingDragged: Boolean,
    isDropTargetHighlighted: Boolean,
    dragOffset: Offset,
    onFocus: () -> Unit,
    dotsGestureModifier: Modifier,
    onDotsTap: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val monoInk = MaterialTheme.colorScheme.onSurface
    val borderWidthRaw by animateDpAsState(
        targetValue = when {
            isDropTargetHighlighted -> 2.dp
            isBeingDragged -> 1.5.dp
            isFocused -> 1.dp
            else -> 0.5.dp
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "split_pane_border_w",
    )
    val borderWidth = borderWidthRaw.coerceAtLeast(0.5.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isDropTargetHighlighted -> monoInk.copy(alpha = 0.88f)
            isBeingDragged -> monoInk.copy(alpha = 0.72f)
            isFocused -> monoInk.copy(alpha = 0.52f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
        },
        animationSpec = EwMotion.enterTween(160),
        label = "split_pane_border_color",
    )
    val dragScale by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "split_pane_drag_scale",
    )
    val elevationRaw by animateDpAsState(
        targetValue = if (isBeingDragged) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
        label = "split_pane_drag_elev",
    )

    val paneShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = dragOffset.x
                translationY = dragOffset.y
                scaleX = dragScale
                scaleY = dragScale
            }
            .shadow(elevation = elevationRaw.coerceAtLeast(0.dp), shape = paneShape, clip = false)
            .clip(paneShape)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = paneShape,
            )
            .background(MaterialTheme.colorScheme.surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFocus,
            ),
    ) {
        key(tab.id) {
            content()
        }

        // Мягкая монохромная подсветка слота, когда другое окно наведено для замены
        val highlightAlpha by animateFloatAsState(
            targetValue = if (isDropTargetHighlighted) 0.16f else 0f,
            animationSpec = EwMotion.enterTween(140),
            label = "split_drop_highlight",
        )
        if (highlightAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(monoInk.copy(alpha = highlightAlpha)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    tint = monoInk.copy(alpha = 0.85f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        // Полупрозрачные три точки сверху окна БЕЗ чёрной/тёмной подложки — за них можно перетащить окно
        TranslucentWindowDotsHandle(
            isActive = isBeingDragged,
            contentDescription = "Перетащить окно",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 0.dp)
                .pointerInput(tab.id) {
                    detectTapGestures(onTap = { onDotsTap() })
                }
                .then(dotsGestureModifier)
                .testTag("split_pane_drag_dots_${tab.id}"),
        )
    }
}
