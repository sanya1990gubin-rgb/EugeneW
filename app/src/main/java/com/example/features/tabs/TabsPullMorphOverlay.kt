package com.example.features.tabs

import android.graphics.Bitmap
import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.ui.PullMorphSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Прямоугольник папок-вкладок (работает и для недавних вкладок, и для закреплённых),
 * который плавно вырастает из круглой кнопки над полосой дока и раскрывается веером карточек.
 */
@Composable
fun TabsPullMorphOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    favicons: Map<String, Bitmap>,
    progress: Float,
    tabsButtonCenterInRoot: Offset,
    isPinnedMode: Boolean = false,
    isHomeOrigin: Boolean = false,
    immersiveCardsEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    openingTabId: String? = null,
    openingProgress: Float = 0f,
    isQuickScrubbing: Boolean = false,
    quickScrubStartPage: Int = 0,
    quickScrubDeltaX: Float = 0f,
    onQuickScrubPageChanged: (Int) -> Unit = {},
    onDragDelta: (Float) -> Unit,
    onDragEnd: (velocityY: Float) -> Unit,
    onSelectTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
    onOpenInSplitScreen: (String) -> Unit = {},
    snapshotBackdrop: androidx.compose.ui.graphics.ImageBitmap? = null,
    restoredTabEvent: Pair<String, Long>? = null,
    modifier: Modifier = Modifier,
) {
    val openP = openingProgress.coerceIn(0f, 1f)
    val sheetAlphaMult = (1f - openP * 1.45f).coerceIn(0f, 1f)
    val sheetScaleMult = 1f + openP * 0.06f

    // Когда шторка полностью закрыта, держим только лёгкий трекер координат PullMorphSheet —
    // не создаём HorizontalPager, snapshotFlow и RenderEffect для обоих скрытых меню вкладок.
    if (progress <= 0.004f && !isQuickScrubbing) {
        PullMorphSheet(
            progress = 0f,
            originButtonCenterInRoot = tabsButtonCenterInRoot,
            originIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FolderCopy,
            fallbackStartAlignment = if (isPinnedMode) Alignment.Start else Alignment.End,
            desiredHeight = 372.dp,
            testTag = if (isPinnedMode) "pinned_tabs_pull_overlay" else "tabs_pull_overlay",
            anchorToBottom = isHomeOrigin,
            snapshotBackdrop = snapshotBackdrop,
            modifier = modifier,
        ) { _, _ -> }
        return
    }

    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo
    val sideBlurStep1 = NaturalBlurDefaults.rememberCardBlurEffect(1.8.dp)
    val sideBlurStep2 = NaturalBlurDefaults.rememberCardBlurEffect(3.4.dp)
    val sideCardBlurEffect = NaturalBlurDefaults.rememberCardBlurEffect(5.5.dp)
    val cardBlurEnabled = LocalBlurEnabled.current &&
        NaturalBlurDefaults.supportsHardwareBlur &&
        sideCardBlurEffect != null
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val scope = rememberCoroutineScope()
    var isDotScrubbing by remember { mutableStateOf(false) }

    val totalPages = if (isPinnedMode) tabs.size else tabs.size + 1
    val safeMaxPage = (totalPages - 1).coerceAtLeast(0)
    val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, safeMaxPage),
        pageCount = { totalPages.coerceAtLeast(1) },
    )

    val currentOnQuickScrubPageChanged by rememberUpdatedState(onQuickScrubPageChanged)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    var activeScrubPage by remember { mutableIntStateOf(activeIndex.coerceIn(0, safeMaxPage)) }
    val scrubStepPx = with(density) { 44.dp.toPx() }

    LaunchedEffect(isQuickScrubbing, quickScrubStartPage, safeMaxPage) {
        if (isQuickScrubbing) {
            val start = quickScrubStartPage.coerceIn(0, safeMaxPage)
            activeScrubPage = start
            currentOnQuickScrubPageChanged(start)
            pagerState.scrollToPage(start, 0f)
        }
    }

    LaunchedEffect(isQuickScrubbing, quickScrubStartPage, quickScrubDeltaX, totalPages) {
        if (!isQuickScrubbing) return@LaunchedEffect
        if (totalPages <= 1) {
            activeScrubPage = 0
            currentOnQuickScrubPageChanged(0)
            return@LaunchedEffect
        }
        val clamped = (quickScrubStartPage + quickScrubDeltaX / scrubStepPx)
            .coerceIn(0f, safeMaxPage.toFloat())
        val page = clamped.roundToInt().coerceIn(0, safeMaxPage)
        val offsetFraction = (clamped - page).coerceIn(-0.5f, 0.5f)
        pagerState.scrollToPage(page = page, pageOffsetFraction = offsetFraction)
        if (page != activeScrubPage) {
            activeScrubPage = page
            currentOnQuickScrubPageChanged(page)
            if (currentHapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    LaunchedEffect(pagerState, hapticsEnabled, isDotScrubbing, isQuickScrubbing) {
        if (!isDotScrubbing && !isQuickScrubbing) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .drop(1)
                .collect { tick() }
        }
    }

    // Scroll smoothly back to a tab that was just restored via Undo
    LaunchedEffect(restoredTabEvent, tabs) {
        val restoredId = restoredTabEvent?.first ?: return@LaunchedEffect
        val targetIndex = tabs.indexOfFirst { it.id == restoredId }
        if (targetIndex in 0..safeMaxPage) {
            pagerState.animateScrollToPage(
                page = targetIndex,
                animationSpec = EwMotion.enterTween(280),
            )
        }
    }

    val homeContentReveal = remember { Animatable(0f) }
    var hasRevealedOnHome by remember { mutableStateOf(false) }
    val isSheetClosed = progress <= 0.02f
    val isSheetOpening = progress > 0.02f

    LaunchedEffect(isHomeOrigin, isSheetOpening, isSheetClosed, isQuickScrubbing) {
        if (!isHomeOrigin) {
            hasRevealedOnHome = false
            homeContentReveal.snapTo(1f)
            return@LaunchedEffect
        }
        when {
            isSheetClosed -> {
                hasRevealedOnHome = false
                homeContentReveal.snapTo(0f)
            }
            isQuickScrubbing -> {
                hasRevealedOnHome = true
                homeContentReveal.snapTo(1f)
            }
            isSheetOpening && !hasRevealedOnHome -> {
                // 1-to-1 match with HOME_PLUS -> SEARCH: let the button morph into the panel first
                homeContentReveal.snapTo(0f)
                delay(235L)
                hasRevealedOnHome = true
                homeContentReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 310f),
                )
            }
        }
    }

    val homeCloseFade = if (hasRevealedOnHome) {
        ((progress - 0.28f) / 0.62f).coerceIn(0f, 1f)
    } else {
        1f
    }
    val homeVisualReveal = if (isQuickScrubbing) {
        1f
    } else {
        (homeContentReveal.value * homeCloseFade).coerceIn(0f, 1f)
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val useHomeBottomMorph = isHomeOrigin && !isLandscape
        val ghostAlphaOverride = when {
            isQuickScrubbing -> 0f
            useHomeBottomMorph -> (1f - homeVisualReveal).coerceIn(0f, 1f)
            else -> null
        }
        PullMorphSheet(
            progress = progress,
            originButtonCenterInRoot = tabsButtonCenterInRoot,
            originIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FolderCopy,
            fallbackStartAlignment = if (isPinnedMode) Alignment.Start else Alignment.End,
            desiredHeight = 372.dp,
            testTag = if (isPinnedMode) "pinned_tabs_pull_overlay" else "tabs_pull_overlay",
            anchorToBottom = isHomeOrigin,
            sheetAlphaMultiplier = sheetAlphaMult,
            sheetScaleMultiplier = sheetScaleMult,
            ghostIconAlphaOverride = ghostAlphaOverride,
            alwaysKeepContentMounted = useHomeBottomMorph && (hasRevealedOnHome || isQuickScrubbing),
            snapshotBackdrop = snapshotBackdrop,
        ) { contentEase, endWidth ->
            val effectiveContentEase = if (useHomeBottomMorph) {
                homeVisualReveal
            } else {
                contentEase
            }
            val currentOnDragDelta by rememberUpdatedState(onDragDelta)
            val currentOnDragEnd by rememberUpdatedState(onDragEnd)
            val horizontalCloseDrag = remember {
                Modifier.pointerInput(Unit) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onDragEnd = { currentOnDragEnd(velocityTracker.calculateVelocity().x) },
                        onDragCancel = { currentOnDragEnd(0f) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            currentOnDragDelta(dragAmount)
                        },
                    )
                }
            }
            val verticalCloseDrag = remember {
                Modifier.pointerInput(Unit) {
                    val velocityTracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { velocityTracker.resetTracking() },
                        onDragEnd = { currentOnDragEnd(velocityTracker.calculateVelocity().y) },
                        onDragCancel = { currentOnDragEnd(0f) },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            currentOnDragDelta(dragAmount)
                        },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = effectiveContentEase
                        val shift = (1f - effectiveContentEase) * with(density) { 18.dp.toPx() }
                        if (isLandscape) {
                            translationX = shift
                        } else {
                            translationY = shift
                        }
                        val scale = 0.94f + 0.06f * effectiveContentEase
                        scaleX = scale
                        scaleY = scale
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val isCompactSheet = maxHeight < 250.dp
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = if (isLandscape) 12.dp else 0.dp,
                                top = if (isCompactSheet) 6.dp else 12.dp,
                                bottom = if (isCompactSheet) 6.dp else 10.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Хэндл + заголовок: в портрете тянем вниз, в горизонтальном — вправо обратно к доку
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isLandscape) 0.dp else 12.dp)
                                .then(if (isLandscape) horizontalCloseDrag else verticalCloseDrag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (!isLandscape) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp, bottom = 4.dp)
                                        .width(34.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val titleText = if (isPinnedMode) {
                                    stringResource(R.string.pinned_tabs_title)
                                } else {
                                    stringResource(R.string.open_tabs_title)
                                }
                                Text(
                                    text = "$titleText · ${tabs.size}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                val closeInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = {
                                        tick()
                                        onDismiss()
                                    },
                                    interactionSource = closeInteraction,
                                    modifier = Modifier
                                        .ewPressScale(closeInteraction, pressedScale = 0.85f)
                                        .testTag("tabs_close_overlay_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.close_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                    if (isPinnedMode && tabs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f),
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.empty_pinned_tabs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        val horizontalPeek = ((endWidth - 196.dp) / 2).coerceIn(36.dp, 120.dp)
                        val tabEdgeFadeBrush = remember {
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.06f to Color.White,
                                0.94f to Color.White,
                                1.00f to Color.Transparent,
                            )
                        }
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = horizontalPeek),
                            pageSpacing = if (immersiveCardsEnabled) (-12).dp else 10.dp,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = openingTabId == null && !isDotScrubbing && !isQuickScrubbing,
                            key = { page -> if (page < tabs.size) tabs[page].id else "__new_tab__" },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = tabEdgeFadeBrush,
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                        ) { page ->
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)

                            val stackScale = if (immersiveCardsEnabled) {
                                (1f - absOffset * 0.13f).coerceAtLeast(0.78f)
                            } else {
                                1f
                            }
                            val fanEase = 0.55f + 0.45f * contentEase
                            val tuckTranslationX = if (immersiveCardsEnabled) {
                                pageOffset * with(density) { 24.dp.toPx() } * fanEase +
                                    (1f - contentEase) * pageOffset * with(density) { -20.dp.toPx() }
                            } else {
                                (1f - contentEase) * pageOffset * with(density) { -18.dp.toPx() }
                            }
                            val tuckTranslationY = if (immersiveCardsEnabled) {
                                absOffset * with(density) { 8.dp.toPx() }
                            } else {
                                0f
                            }
                            val tiltZ = if (immersiveCardsEnabled) pageOffset * -3.6f * fanEase else 0f

                            // Generous top/bottom headroom inside the Offscreen mask so scaled, glowing,
                            // tilted, or pressed folder cards are never sliced off by an invisible edge.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = if (isCompactSheet) 6.dp else 18.dp)
                                    .zIndex(-absOffset)
                                    .graphicsLayer {
                                        scaleX = stackScale
                                        scaleY = stackScale
                                        translationX = tuckTranslationX
                                        translationY = tuckTranslationY
                                        rotationZ = tiltZ
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (page < tabs.size) {
                                    val tab = tabs[page]
                                    val quantizedSideBlur = when {
                                        !cardBlurEnabled || absOffset < 0.14f -> null
                                        absOffset < 0.42f -> sideBlurStep1
                                        absOffset < 0.72f -> sideBlurStep2
                                        else -> sideCardBlurEffect
                                    }
                                    TabWindowFolderCard(
                                        tab = tab,
                                        favicon = favicons[tab.id],
                                        isSelected = tab.id == activeTabId,
                                        isQuickScrubHighlighted = isQuickScrubbing && page == activeScrubPage,
                                        absOffset = absOffset,
                                        blurEnabled = cardBlurEnabled,
                                        sideBlurEffect = quantizedSideBlur,
                                        ewLogoRes = logoRes,
                                        hapticsEnabled = hapticsEnabled,
                                        swipeEnabled = openingTabId == null && !isDotScrubbing && !isQuickScrubbing,
                                        onClick = {
                                            if (openingTabId == null) {
                                                tick()
                                                onSelectTab(tab.id)
                                            }
                                        },
                                        onTogglePin = {
                                            tick()
                                            onTogglePinTab(tab.id)
                                        },
                                        onClose = {
                                            tick()
                                            onCloseTab(tab.id)
                                        },
                                        showSplitButton = !isPinnedMode && tabs.size >= 2 && tab.id != activeTabId,
                                        onSplitScreen = {
                                            tick()
                                            onOpenInSplitScreen(tab.id)
                                        },
                                    )
                                } else {
                                    NewTabFolderCard(
                                        isQuickScrubHighlighted = isQuickScrubbing && page == activeScrubPage,
                                        absOffset = absOffset,
                                        blurEnabled = cardBlurEnabled,
                                        sideBlurEffect = sideCardBlurEffect,
                                        onClick = {
                                            tick()
                                            onNewTab()
                                        },
                                    )
                                }
                            }
                        }

                        TabStackDotScrubber(
                            totalPages = totalPages,
                            pagerState = pagerState,
                            hapticsEnabled = hapticsEnabled,
                            forceScrubVisual = isQuickScrubbing,
                            forcedActivePage = activeScrubPage,
                            onScrubActiveChange = { active -> isDotScrubbing = active },
                            onTapPage = { targetPage ->
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            },
                            onCommitPage = { finalPage ->
                                if (openingTabId != null) return@TabStackDotScrubber
                                if (finalPage < tabs.size) {
                                    onSelectTab(tabs[finalPage].id)
                                } else if (!isPinnedMode) {
                                    onNewTab()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    }
                }
                if (isLandscape) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(40.dp)
                            .then(horizontalCloseDrag)
                            .testTag("tabs_landscape_close_handle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)),
                        )
                    }
                }
            }
        }

        // Плавное раскрытие выбранной вкладки поверх растворяющегося меню
        val openingTab = if (openingTabId != null && openP > 0.004f) {
            tabs.firstOrNull { it.id == openingTabId }
        } else {
            null
        }
        if (openingTab != null) {
            val expandScale = 1f + openP * 1.45f
            val liftY = if (isLandscape) 0f else -openP * with(density) { 88.dp.toPx() }
            val cardAlpha = (1f - ((openP - 0.18f) / 0.82f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(
                        bottom = if (isLandscape) 0.dp else 82.dp,
                        end = if (isLandscape) 68.dp else 0.dp,
                    ),
                contentAlignment = if (isLandscape) Alignment.Center else Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = if (isLandscape) 0.dp else 42.dp)
                        .width(196.dp)
                        .height(228.dp)
                        .graphicsLayer {
                            scaleX = expandScale
                            scaleY = expandScale
                            translationY = liftY
                            alpha = cardAlpha
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center,
                ) {
                    val openingFavicon = favicons[openingTab.id]
                    val openingFaviconImg = remember(openingFavicon) {
                        if (openingFavicon != null && !openingFavicon.isRecycled) {
                            try {
                                openingFavicon.asImageBitmap()
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            null
                        }
                    }
                    val openingLabel = if (openingTab.isHome) {
                        stringResource(R.string.home_tab_title)
                    } else {
                        openingTab.displayDomain.ifBlank { openingTab.title }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                openingTab.isHome -> Image(
                                    painter = painterResource(id = logoRes),
                                    contentDescription = openingLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(42.dp),
                                )
                                openingFaviconImg != null -> Image(
                                    bitmap = openingFaviconImg,
                                    contentDescription = openingLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                else -> Text(
                                    text = openingLabel.firstOrNull()?.uppercaseChar()?.toString() ?: "E",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = openingLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabWindowFolderCard(
    tab: BrowserTab,
    favicon: Bitmap?,
    isSelected: Boolean,
    isQuickScrubHighlighted: Boolean,
    absOffset: Float,
    blurEnabled: Boolean,
    sideBlurEffect: RenderEffect?,
    ewLogoRes: Int,
    hapticsEnabled: Boolean,
    swipeEnabled: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    showSplitButton: Boolean = false,
    onSplitScreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val cardInteraction = remember { MutableInteractionSource() }
    val blurAmount = absOffset.coerceIn(0f, 1f)
    val focusT = 1f - blurAmount
    val cardShape = RoundedCornerShape(20.dp)
    val glowAlpha by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1f else 0f,
        animationSpec = EwMotion.standardTween(160),
        label = "tab_card_scrub_glow",
    )
    val scrubScale by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1.04f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "tab_card_scrub_scale",
    )

    // Swipe-up close state: smooth damped lift + Decal Gaussian blur dissolve (no hard off-edge clip)
    val swipeRawDragY = remember(tab.id) { Animatable(0f) }
    val swipeExitProgress = remember(tab.id) { Animatable(0f) }
    val buttonDeleteProgress = remember(tab.id) { Animatable(0f) }
    var isClosing by remember(tab.id) { mutableStateOf(false) }
    var passedThresholdHaptic by remember(tab.id) { mutableStateOf(false) }
    val currentOnClose by rememberUpdatedState(onClose)

    val swipeThresholdPx = with(density) { 78.dp.toPx() }
    val maxVisualLiftPx = with(density) { 24.dp.toPx() }
    val exitExtraLiftPx = with(density) { 14.dp.toPx() }

    val triggerSwipeClose: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            if (hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            scope.launch {
                swipeExitProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = EwMotion.EmphasizedDecel),
                )
                currentOnClose()
            }
        }
    }

    val triggerButtonDelete: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            if (hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            scope.launch {
                buttonDeleteProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 250, easing = EwMotion.EmphasizedAccel),
                )
                currentOnClose()
            }
        }
    }

    val dragFraction = (-swipeRawDragY.value / (swipeThresholdPx * 1.45f)).coerceIn(0f, 1f)
    val downBouncePx = if (swipeRawDragY.value > 0f) swipeRawDragY.value * 0.25f else 0f
    val dampedDragLiftPx = if (swipeRawDragY.value < 0f) {
        val rawUp = -swipeRawDragY.value
        val norm = rawUp / swipeThresholdPx
        -(maxVisualLiftPx * (norm / (1f + norm * 0.55f)))
    } else {
        downBouncePx
    }
    val visualLiftY = dampedDragLiftPx - swipeExitProgress.value * exitExtraLiftPx
    val swipeDissolveT = maxOf(dragFraction * 0.62f, swipeExitProgress.value).coerceIn(0f, 1f)
    val deleteT = buttonDeleteProgress.value.coerceIn(0f, 1f)
    val errorTintColor = MaterialTheme.colorScheme.error
    val isPastCloseThreshold = -swipeRawDragY.value >= swipeThresholdPx

    // Quantized Decal-tiled Gaussian blur dissolve on API 31+ (reuses RenderEffect across 3px steps)
    val swipeBlurRadiusPx = if (blurEnabled && swipeDissolveT > 0.04f) {
        ((with(density) { (swipeDissolveT * 22f).dp.toPx() } / 3f).roundToInt() * 3).toFloat()
    } else {
        0f
    }
    val swipeBlurEffect = remember(swipeBlurRadiusPx) {
        if (swipeBlurRadiusPx >= 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.graphics.RenderEffect
                .createBlurEffect(
                    swipeBlurRadiusPx,
                    swipeBlurRadiusPx,
                    Shader.TileMode.DECAL,
                )
                .asComposeRenderEffect()
        } else {
            null
        }
    }

    // Непрозрачная карточка: по центру чёткая, по бокам — блюр (обычный режим) или спокойный серый (слабые устройства)
    val centerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val sideBg = if (blurEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val folderBg = lerp(sideBg, centerBg, focusT)

    val label = if (tab.isHome) {
        stringResource(R.string.home_tab_title)
    } else {
        tab.displayDomain.ifBlank { tab.title }
    }

    val faviconImage = remember(favicon) {
        if (favicon != null && !favicon.isRecycled) {
            try {
                favicon.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    val dragEnabled = swipeEnabled && blurAmount < 0.45f && !isClosing
    val dragHintAlpha by animateFloatAsState(
        targetValue = if (isPastCloseThreshold && !isClosing) 1f else 0f,
        animationSpec = EwMotion.standardTween(160),
        label = "tab_swipe_hint_alpha",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .pointerInput(tab.id, dragEnabled) {
                if (!dragEnabled) return@pointerInput
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        passedThresholdHaptic = false
                    },
                    onDragCancel = {
                        passedThresholdHaptic = false
                        if (!isClosing) {
                            scope.launch {
                                swipeRawDragY.animateTo(0f, EwMotion.SpatialSpringFloat)
                            }
                        }
                    },
                    onDragEnd = {
                        val velY = velocityTracker.calculateVelocity().y
                        if (-swipeRawDragY.value >= swipeThresholdPx || velY < -620f) {
                            triggerSwipeClose()
                        } else {
                            passedThresholdHaptic = false
                            scope.launch {
                                swipeRawDragY.animateTo(0f, EwMotion.SpatialSpringFloat)
                            }
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (isClosing) return@detectVerticalDragGestures
                        val next = swipeRawDragY.value + if (dragAmount > 0f && swipeRawDragY.value >= 0f) {
                            dragAmount * 0.22f
                        } else {
                            dragAmount
                        }
                        if (next < 0f || swipeRawDragY.value < 0f || dragAmount < 0f) {
                            change.consume()
                        }
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val clamped = next.coerceIn(-swipeThresholdPx * 2.2f, 36f)
                        if (!passedThresholdHaptic && -clamped >= swipeThresholdPx) {
                            passedThresholdHaptic = true
                            if (hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        } else if (passedThresholdHaptic && -clamped < swipeThresholdPx) {
                            passedThresholdHaptic = false
                        }
                        scope.launch {
                            swipeRawDragY.snapTo(clamped)
                        }
                    },
                )
            }
            .graphicsLayer {
                // Distinct transform 1: Swipe-up stays inside the sheet & melts into a soft Decal blur cloud
                val swipeScale = 1f - dragFraction * 0.06f - swipeExitProgress.value * 0.12f
                val swipeTiltX = dragFraction * 5f + swipeExitProgress.value * 4f
                val swipeAlpha = (1f - swipeExitProgress.value * 1.06f - dragFraction * 0.34f).coerceIn(0f, 1f)

                // Distinct transform 2: X-button shrinks inward with a crisp spin & fade
                val deleteScale = 1f - deleteT * 0.66f
                val deleteRotZ = -12f * deleteT
                val deleteAlpha = (1f - deleteT * 1.15f).coerceIn(0f, 1f)

                translationY = visualLiftY
                scaleX = (scrubScale * swipeScale * deleteScale).coerceAtLeast(0.05f)
                scaleY = (scrubScale * swipeScale * deleteScale).coerceAtLeast(0.05f)
                rotationX = swipeTiltX
                rotationZ = deleteRotZ
                alpha = swipeAlpha * deleteAlpha
                renderEffect = swipeBlurEffect
                clip = false
                cameraDistance = 12f * density.density
            }
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier.shadow(
                        elevation = (14f * glowAlpha).dp,
                        shape = cardShape,
                        ambientColor = Color.White,
                        spotColor = Color.White,
                    )
                } else {
                    Modifier
                },
            )
            .ewPressScale(cardInteraction, pressedScale = 0.95f, enabled = !isClosing)
            .clip(cardShape)
            .background(folderBg)
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier
                        .border(4.5.dp, Color.White.copy(alpha = 0.28f * glowAlpha), cardShape)
                        .border(2.5.dp, Color.White.copy(alpha = glowAlpha), cardShape)
                } else if (swipeDissolveT > 0.05f || deleteT > 0.05f) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = errorTintColor.copy(alpha = maxOf(swipeDissolveT * 0.42f, deleteT * 0.85f)),
                        shape = cardShape,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                enabled = !isClosing,
                onClick = onClick,
            )
            .testTag("tab_folder_${tab.id}"),
    ) {
        // Единичный проход рендеринга карточки: без двойного дублирования дерева во время прокрутки
        TabFolderCardInnerContent(
            tab = tab,
            label = label,
            faviconImage = faviconImage,
            isSelected = isSelected,
            focusT = focusT,
            ewLogoRes = ewLogoRes,
            isInteractive = blurAmount < 0.45f,
            buttonsEnabled = blurAmount < 0.45f && !isClosing,
            closeSpinProgress = deleteT,
            onTogglePin = onTogglePin,
            onClose = triggerButtonDelete,
            showSplitButton = showSplitButton,
            onSplitScreen = onSplitScreen,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (blurEnabled && sideBlurEffect != null) {
                        Modifier.graphicsLayer {
                            clip = true
                            renderEffect = sideBlurEffect
                        }
                    } else {
                        Modifier
                    },
                ),
        )

        // Subtle red tint wash on X-button delete or swipe-up past threshold
        val washAlpha = maxOf(deleteT * 0.24f, dragHintAlpha * 0.14f)
        if (washAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(errorTintColor.copy(alpha = washAlpha)),
            )
        }

        // Small upward release hint pill while pulled past swipe-close threshold
        if (dragHintAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp)
                    .graphicsLayer { alpha = dragHintAlpha }
                    .clip(CircleShape)
                    .background(errorTintColor.copy(alpha = 0.88f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.swipe_up_close_hint),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onError,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TabFolderCardInnerContent(
    tab: BrowserTab,
    label: String,
    faviconImage: androidx.compose.ui.graphics.ImageBitmap?,
    isSelected: Boolean,
    focusT: Float,
    ewLogoRes: Int,
    isInteractive: Boolean,
    buttonsEnabled: Boolean,
    closeSpinProgress: Float,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    showSplitButton: Boolean = false,
    onSplitScreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val labelColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        focusT,
    )
    Box(modifier = modifier) {
        if (isInteractive) {
            val pinInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onTogglePin,
                enabled = buttonsEnabled,
                interactionSource = pinInteraction,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .ewPressScale(pinInteraction, pressedScale = 0.82f)
                    .testTag("pin_tab_${tab.id}"),
            ) {
                TabPinBadge(isPinned = tab.isPinned)
            }
            if (showSplitButton) {
                val splitInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onSplitScreen,
                    enabled = buttonsEnabled,
                    interactionSource = splitInteraction,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .ewPressScale(splitInteraction, pressedScale = 0.82f)
                        .testTag("split_tab_${tab.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerticalSplit,
                            contentDescription = "Открыть рядом (2 вкладки)",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            val closeInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onClose,
                enabled = buttonsEnabled,
                interactionSource = closeInteraction,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .ewPressScale(closeInteraction, pressedScale = 0.82f)
                    .testTag("close_tab_${tab.id}"),
            ) {
                TabCloseBadge(
                    spinProgress = closeSpinProgress,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                TabPinBadge(isPinned = tab.isPinned)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                TabCloseBadge(spinProgress = 0f)
            }
        }

        // Центр папки-окна: логотип сайта или логотип EW для домашней вкладки
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 12.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                tab.isHome -> {
                    Image(
                        painter = painterResource(id = ewLogoRes),
                        contentDescription = if (isInteractive) label else null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(42.dp),
                    )
                }
                faviconImage != null -> {
                    Image(
                        bitmap = faviconImage,
                        contentDescription = if (isInteractive) label else null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                else -> {
                    val letter = label.firstOrNull()?.uppercaseChar()?.toString() ?: "E"
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = labelColor,
                    )
                }
            }
        }

        // Подпись домена снизу папки-окна
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
        )
    }
}

@Composable
private fun TabPinBadge(isPinned: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (isPinned) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PushPin,
            contentDescription = if (isPinned) {
                stringResource(R.string.unpin_tab)
            } else {
                stringResource(R.string.pin_tab)
            },
            tint = if (isPinned) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun TabCloseBadge(spinProgress: Float = 0f) {
    val bgColor = if (spinProgress > 0.05f) {
        lerp(
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            MaterialTheme.colorScheme.error,
            (spinProgress * 1.4f).coerceIn(0f, 1f),
        )
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    }
    val fgColor = if (spinProgress > 0.05f) {
        lerp(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.onError,
            (spinProgress * 1.4f).coerceIn(0f, 1f),
        )
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(24.dp)
            .graphicsLayer {
                rotationZ = spinProgress * 90f
                val s = 1f + sin(spinProgress * Math.PI.toFloat()) * 0.25f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.close_tab_cd),
            tint = fgColor,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun NewTabFolderCard(
    isQuickScrubHighlighted: Boolean,
    absOffset: Float,
    blurEnabled: Boolean,
    sideBlurEffect: RenderEffect?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val blurAmount = absOffset.coerceIn(0f, 1f)
    val focusT = 1f - blurAmount
    val cardShape = RoundedCornerShape(20.dp)
    val glowAlpha by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1f else 0f,
        animationSpec = EwMotion.standardTween(160),
        label = "new_tab_card_scrub_glow",
    )
    val scrubScale by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1.04f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "new_tab_card_scrub_scale",
    )
    val centerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val sideBg = if (blurEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val cardBg = lerp(sideBg, centerBg, focusT)
    val fgColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        focusT,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scrubScale
                scaleY = scrubScale
            }
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier.shadow(
                        elevation = (14f * glowAlpha).dp,
                        shape = cardShape,
                        ambientColor = Color.White,
                        spotColor = Color.White,
                    )
                } else {
                    Modifier
                },
            )
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.95f)
            .clip(cardShape)
            .background(cardBg)
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier
                        .border(4.5.dp, Color.White.copy(alpha = 0.28f * glowAlpha), cardShape)
                        .border(2.5.dp, Color.White.copy(alpha = glowAlpha), cardShape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("tabs_new_tab_folder_button"),
        contentAlignment = Alignment.Center,
    ) {
        if (!blurEnabled || sideBlurEffect == null) {
            NewTabFolderInnerContent(fgColor = fgColor, isPrimary = true)
        } else {
            if (blurAmount < 0.99f) {
                NewTabFolderInnerContent(
                    fgColor = fgColor,
                    isPrimary = true,
                    modifier = Modifier.graphicsLayer { alpha = (1f - blurAmount).coerceIn(0f, 1f) },
                )
            }
            if (blurAmount > 0.01f) {
                NewTabFolderInnerContent(
                    fgColor = fgColor,
                    isPrimary = false,
                    modifier = Modifier.graphicsLayer {
                        clip = true
                        renderEffect = sideBlurEffect
                        alpha = blurAmount
                    },
                )
            }
        }
    }
}

@Composable
private fun NewTabFolderInnerContent(
    fgColor: androidx.compose.ui.graphics.Color,
    isPrimary: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (isPrimary) stringResource(R.string.new_tab) else null,
                tint = fgColor,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.new_tab),
            style = MaterialTheme.typography.labelLarge,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
