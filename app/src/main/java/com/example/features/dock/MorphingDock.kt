package com.example.features.dock

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserUiState
import com.example.core.model.DockMode
import com.example.core.model.DockPinState
import com.example.core.model.HomeShortcut
import com.example.core.model.LibrarySection
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.model.TranslateLanguage
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.ui.LocalDeviceLayoutInfo
import com.example.features.browser.BrowserDockBarContent
import com.example.features.browser.BrowserLandscapeSideRail
import com.example.features.browser.TabletLeftEdgeNavBar
import com.example.features.browser.TabletLeftEdgeNavRail
import com.example.features.browser.tabsQuickScrubOrPullGesture
import com.example.features.downloads.DownloadsPanelContent
import com.example.features.library.LibraryPanelContent
import com.example.features.search.SearchPanelContent
import com.example.features.settings.MenuPanelContent
import com.example.features.settings.SettingsPanelContent
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DockVisualState {
    HOME_PLUS,
    BAR,
    ORB,
    EDGE_LEFT,
    EDGE_RIGHT,
    EDGE_TOP,
    SEARCH,
    LIBRARY,
    DOWNLOADS,
    MENU,
}

/**
 * Единый морфирующийся нижний контейнер браузера EugeneW brauzer.
 * Боковые кнопки главного экрана полностью персонализируются в Настройках
 * (по умолчанию: слева — Настройки, справа — Недавние вкладки).
 */
@Composable
fun MorphingDock(
    state: BrowserUiState,
    dockPinState: DockPinState,
    isTabsOverlayOpen: Boolean,
    tabsPullProgress: Float,
    pinnedPullProgress: Float,
    settingsPullProgress: Float,
    tabsButtonBounceScale: Float,
    savedSitesPullProgress: Float = 0f,
    plusButtonBounceScale: Float = 1f,
    urlPillAlpha: Float = 1f,
    searchPillAlpha: Float = 1f,
    orbBackdropBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    orbBackdropProvider: (() -> androidx.compose.ui.graphics.ImageBitmap?)? = null,
    hasUpdateAvailable: Boolean = false,
    downloadProgressMap: Map<Long, com.example.core.data.DownloadProgressState> = emptyMap(),
    hasActiveDownloads: Boolean = false,
    downloadProgress: Float = -1f,
    blockedAdsCount: Int = 0,
    menuImpactOffset: Offset = Offset.Zero,
    menuImpactScale: Float = 1f,
    isCustomGoogleActive: Boolean = false,
    onUrlPillBoundsChanged: (Rect) -> Unit = {},
    onSearchPillBoundsChanged: (Rect) -> Unit = {},
    onPlusButtonBoundsChanged: (Rect) -> Unit = {},
    onPlusButtonPositioned: (Offset) -> Unit = {},
    onDockPinStateChange: (DockPinState) -> Unit,
    onTabsButtonPositioned: (Offset) -> Unit,
    onMenuButtonPositioned: (Offset) -> Unit = {},
    onPinnedButtonPositioned: (Offset) -> Unit,
    onSettingsButtonPositioned: (Offset) -> Unit,
    onTabsButtonBoundsChanged: (Rect) -> Unit = {},
    onSettingsButtonBoundsChanged: (Rect) -> Unit = {},
    onTabsDragDelta: (Float) -> Unit,
    onTabsDragEnd: (Float) -> Unit,
    onSavedSitesDragDelta: (Float) -> Unit = {},
    onSavedSitesDragEnd: (Float) -> Unit = {},
    onDismissSavedSites: () -> Unit = {},
    onTabsQuickScrubStart: () -> Unit = {},
    onTabsQuickScrubDeltaX: (Float) -> Unit = {},
    onTabsQuickScrubEnd: (cancelled: Boolean) -> Unit = {},
    onMenuQuickSwipeStart: (Offset) -> Unit = {},
    onMenuQuickSwipeMove: (Offset) -> Unit = {},
    onMenuQuickSwipeEnd: (Offset, Boolean) -> Unit = { _, _ -> },
    onPinnedDragDelta: (Float) -> Unit,
    onPinnedDragEnd: (Float) -> Unit,
    onSettingsDragDelta: (Float) -> Unit,
    onSettingsDragEnd: (Float) -> Unit,
    onOpenSearch: (prefillCurrentUrl: Boolean) -> Unit,
    onTwoFingerDomainSwipeUp: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onFavoriteButtonClick: (Offset) -> Unit,
    onCopyCurrentUrl: () -> Unit = {},
    onNewTab: () -> Unit,
    onToggleTabs: () -> Unit,
    onTogglePinnedTabs: () -> Unit,
    onTogglePinCurrentTab: () -> Unit,
    onOpenLibrary: (LibrarySection) -> Unit,
    onSelectLibrarySection: (LibrarySection) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDeleteDownload: (Long) -> Unit,
    onClearDownloads: () -> Unit,
    onClearSiteData: () -> Unit,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onTranslatePage: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onSelectTranslateLanguage: (TranslateLanguage) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onUpdateSitePolicy: (String, (com.example.core.model.SiteSecurityPolicy) -> com.example.core.model.SiteSecurityPolicy) -> Unit = { _, _ -> },
    onResetSitePolicy: (String) -> Unit = {},
    onOpenNearbyReceive: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    isLinkHoldMenuOpen: Boolean = false,
    linkHoldHoveredIndex: Int? = null,
    onLinkHoldMenuStart: (url: String, anchorBoundsInRoot: Rect) -> Unit = { _, _ -> },
    onLinkHoldDragPosition: (rootPosition: Offset) -> Unit = {},
    onLinkHoldRelease: (rootPosition: Offset) -> Unit = {},
    onLinkHoldMenuBoundsChanged: (List<Rect>) -> Unit = {},
    onLinkHoldActionSelected: (com.example.core.share.LinkContextAction) -> Unit = {},
    onLinkHoldMenuDismiss: () -> Unit = {},
    onDismiss: () -> Unit,
    siteAccentColor: androidx.compose.ui.graphics.Color? = null,
    onOpenReaderMode: () -> Unit = {},
    onOpenClippings: () -> Unit = {},
    onQuickClip: () -> Unit = {},
    onOpenSplitScreen: () -> Unit = {},
    onOpenFloatingWindows: (() -> Unit)? = null,
    onOpenPageImages: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val mode = state.dockMode
    val activeTab = state.activeTab
    val settings = state.settings
    val hapticsEnabled = settings.hapticsEnabled
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val pillInteraction = remember { MutableInteractionSource() }
    val orbInteraction = remember { MutableInteractionSource() }
    val edgeInteraction = remember { MutableInteractionSource() }

    val effectivePin = if (mode == DockMode.BROWSER_DOCK && !isTabsOverlayOpen) {
        dockPinState
    } else {
        DockPinState.BAR
    }

    val visualState = when {
        mode == DockMode.HOME_PLUS && state.splitScreen == null -> DockVisualState.HOME_PLUS
        mode == DockMode.SEARCH -> DockVisualState.SEARCH
        mode == DockMode.LIBRARY -> DockVisualState.LIBRARY
        mode == DockMode.DOWNLOADS -> DockVisualState.DOWNLOADS
        mode == DockMode.MENU -> DockVisualState.MENU
        effectivePin == DockPinState.ORB -> DockVisualState.ORB
        effectivePin == DockPinState.EDGE_LEFT -> DockVisualState.EDGE_LEFT
        effectivePin == DockPinState.EDGE_RIGHT -> DockVisualState.EDGE_RIGHT
        effectivePin == DockPinState.EDGE_TOP -> DockVisualState.EDGE_TOP
        else -> DockVisualState.BAR
    }

    val currentOnDockPinStateChange by rememberUpdatedState(onDockPinStateChange)
    val currentOnOpenSearch by rememberUpdatedState(onOpenSearch)
    val currentHoldEnabled by rememberUpdatedState(settings.holdToHideDockEnabled)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val currentIsLinkHoldMenuOpen by rememberUpdatedState(isLinkHoldMenuOpen)
    val currentOnSavedSitesDragDelta by rememberUpdatedState(onSavedSitesDragDelta)
    val currentOnSavedSitesDragEnd by rememberUpdatedState(onSavedSitesDragEnd)
    var railSwipeDragX by remember { mutableFloatStateOf(0f) }
    val animatedRailSwipeX by animateFloatAsState(
        targetValue = railSwipeDragX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
        label = "landscape_rail_swipe_x",
    )

    var orbXFraction by remember { mutableFloatStateOf(0.5f) }
    var orbYFraction by remember { mutableFloatStateOf(0.84f) }

    var isOrbDragging by remember { mutableStateOf(false) }
    var isContinuousOrbDrag by remember { mutableStateOf(false) }
    var isUrlPillPressed by remember { mutableStateOf(false) }
    val urlHoldProgress = remember { Animatable(0f) }

    var orbDragDeltaX by remember { mutableFloatStateOf(0f) }
    var orbDragDeltaY by remember { mutableFloatStateOf(0f) }

    var isEdgePulling by remember { mutableStateOf(false) }
    var edgePullDeltaX by remember { mutableFloatStateOf(0f) }
    var edgePullDeltaY by remember { mutableFloatStateOf(0f) }

    val restAnimX = remember { Animatable(0f) }
    val restAnimY = remember { Animatable(0f) }

    var sheetDragOffset by remember { mutableFloatStateOf(0f) }
    val animatedSheetDragOffset by animateFloatAsState(
        targetValue = sheetDragOffset,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 550f),
        label = "morphing_dock_drag",
    )

    val searchContentReveal = remember { Animatable(if (visualState == DockVisualState.SEARCH) 1f else 0f) }
    val isSearchContentRevealed by remember {
        derivedStateOf { searchContentReveal.value >= 0.42f }
    }

    // Непрерывный морфинг пилюли домена <-> строки поиска (без пропадания пилюли)
    val lastVisualStateRef = remember { mutableStateOf(visualState) }
    var isBarSearchMorphActive by remember { mutableStateOf(false) }
    var barSearchTransitionRunning by remember { mutableStateOf(false) }
    val barSearchPillMorph = remember { Animatable(if (visualState == DockVisualState.SEARCH) 1f else 0f) }
    var dockStageOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var measuredUrlPillRectInRoot by remember { mutableStateOf(Rect.Zero) }
    var measuredSearchPillRectInRoot by remember { mutableStateOf(Rect.Zero) }
    var cachedBarDomainText by remember { mutableStateOf("") }
    var cachedBarIsSecure by remember { mutableStateOf(true) }
    var cachedBarSiteAccent by remember { mutableStateOf<Color?>(null) }

    LaunchedEffect(mode) {
        sheetDragOffset = 0f
    }

    val isSearchVisualState = visualState == DockVisualState.SEARCH
    val isBarVisualState = visualState == DockVisualState.BAR
    val enteredSearchFromBarSync =
        lastVisualStateRef.value == DockVisualState.BAR && visualState == DockVisualState.SEARCH
    val exitedSearchToBarSync =
        lastVisualStateRef.value == DockVisualState.SEARCH && visualState == DockVisualState.BAR
    val barSearchWillStartSync = enteredSearchFromBarSync || exitedSearchToBarSync
    val useBarSearchPillStyle = isBarSearchMorphActive || barSearchWillStartSync
    val isBarSearchBridgeActive = barSearchTransitionRunning || barSearchWillStartSync

    if (isBarVisualState) {
        val label = if (isCustomGoogleActive &&
            com.example.features.browser.GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(activeTab.url)
        ) {
            com.example.features.browser.GoogleSearchUrlHelper.extractQuery(activeTab.url).ifBlank { "Google" }
        } else {
            activeTab.displayDomain
        }
        if (label.isNotBlank()) cachedBarDomainText = label
        cachedBarIsSecure = activeTab.isSecure
        cachedBarSiteAccent = siteAccentColor
    }

    LaunchedEffect(visualState, settings.animationsEnabled) {
        val prev = lastVisualStateRef.value
        lastVisualStateRef.value = visualState
        val fromBarToSearch = prev == DockVisualState.BAR && visualState == DockVisualState.SEARCH
        val fromSearchToBar = prev == DockVisualState.SEARCH && visualState == DockVisualState.BAR

        when {
            fromBarToSearch -> {
                isBarSearchMorphActive = true
                if (!settings.animationsEnabled) {
                    barSearchTransitionRunning = false
                    barSearchPillMorph.snapTo(1f)
                    searchContentReveal.snapTo(1f)
                } else {
                    barSearchTransitionRunning = true
                    barSearchPillMorph.snapTo(0f)
                    searchContentReveal.snapTo(0f)
                    launch {
                        searchContentReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 400f),
                        )
                    }
                    try {
                        barSearchPillMorph.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                        )
                    } finally {
                        barSearchTransitionRunning = false
                    }
                }
            }
            fromSearchToBar -> {
                isBarSearchMorphActive = true
                if (!settings.animationsEnabled) {
                    barSearchTransitionRunning = false
                    barSearchPillMorph.snapTo(0f)
                    searchContentReveal.snapTo(0f)
                } else {
                    barSearchTransitionRunning = true
                    launch {
                        searchContentReveal.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                        )
                    }
                    try {
                        barSearchPillMorph.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                        )
                    } finally {
                        barSearchTransitionRunning = false
                    }
                }
            }
            visualState == DockVisualState.SEARCH -> {
                isBarSearchMorphActive = false
                barSearchTransitionRunning = false
                barSearchPillMorph.snapTo(1f)
                if (!settings.animationsEnabled) {
                    searchContentReveal.snapTo(1f)
                } else {
                    // 1. Быстрое раскрытие капсулы «+» (измерение контента выполняется ровно 1 раз)
                    searchContentReveal.snapTo(0f)
                    kotlinx.coroutines.delay(90L)
                    // 2. Плавное проявление интерфейса поиска на 120fps через graphicsLayer (0 рекомпозиций)
                    searchContentReveal.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                    )
                }
            }
            else -> {
                isBarSearchMorphActive = false
                barSearchTransitionRunning = false
                barSearchPillMorph.snapTo(0f)
                searchContentReveal.snapTo(0f)
            }
        }
    }

    LaunchedEffect(effectivePin) {
        if (effectivePin == DockPinState.BAR) {
            isOrbDragging = false
            isContinuousOrbDrag = false
            orbDragDeltaX = 0f
            orbDragDeltaY = 0f
            isEdgePulling = false
            edgePullDeltaX = 0f
            edgePullDeltaY = 0f
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
            .padding(bottom = 10.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val pos = coords.boundsInRoot().topLeft
                    if (dockStageOriginInRoot != pos) {
                        dockStageOriginInRoot = pos
                    }
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val device = LocalDeviceLayoutInfo.current
        val isTablet = device.isTablet
        val isLandscape = maxWidth > maxHeight
        val isImeOpen = if (isLandscape && visualState == DockVisualState.BAR) {
            WindowInsets.ime.getBottom(density) > 0
        } else {
            false
        }
        val railImeHideFraction by animateFloatAsState(
            targetValue = if (isImeOpen) 1f else 0f,
            animationSpec = EwMotion.SpatialSpringFloat,
            label = "landscape_rail_ime_hide",
        )
        val railWidthDp = 58.dp
        val railHeightDp = 236.dp.coerceAtMost((maxHeight - 24.dp).coerceAtLeast(180.dp))
        val railMarginPx = with(density) { 10.dp.toPx() }
        val railWPx = with(density) { railWidthDp.toPx() }
        val railHPx = with(density) { railHeightDp.toPx() }
        val orbSizeDp = 58.dp
        val edgeVisualWidthDp = 30.dp
        val edgeVisualHeightDp = 88.dp
        val topEdgeVisualWidthDp = 88.dp
        val topEdgeVisualHeightDp = 30.dp
        val orbPx = with(density) { orbSizeDp.toPx() }
        val edgeWPx = with(density) { edgeVisualWidthDp.toPx() }
        val edgeHPx = with(density) { edgeVisualHeightDp.toPx() }
        val topEdgeHPx = with(density) { topEdgeVisualHeightDp.toPx() }
        val sideMarginPx = with(density) { 12.dp.toPx() }
        val topMarginPx = with(density) { 12.dp.toPx() }
        val edgeRestoreThresholdPx = with(density) { 52.dp.toPx() }
        val railCollapseThresholdPx = with(density) { 44.dp.toPx() }

        val tabletEdgeMarginDp = 24.dp
        val tabletHomeBottomPadDp = 0.dp

        val maxPanelWidth = when {
            isTablet && visualState == DockVisualState.BAR && !isLandscape ->
                (maxWidth * 0.56f).coerceIn(320.dp, 460.dp)
            isTablet && mode.isExpanded ->
                480.dp.coerceAtMost(maxWidth - 44.dp)
            isLandscape ->
                (maxWidth - 96.dp).coerceIn(320.dp, 620.dp)
            else ->
                (maxWidth - 20.dp).coerceAtMost(580.dp)
        }
        val maxPanelWidthPx = with(density) { maxPanelWidth.toPx() }
        val maxPanelHeight = (maxHeight - if (isLandscape) 12.dp else 24.dp).coerceAtLeast(220.dp)

        val menuDesiredHeight = (if (activeTab.isHome) 406.dp else 564.dp)
            .coerceAtMost(maxPanelHeight)
        val searchDesiredHeight = maxPanelHeight.coerceAtMost(486.dp)
        val libraryDesiredHeight = maxPanelHeight.coerceAtMost(470.dp)
        val downloadsDesiredHeight = maxPanelHeight.coerceAtMost(460.dp)

        val targetRestX = when {
            visualState == DockVisualState.BAR && isLandscape ->
                maxWidthPx / 2f - railWPx / 2f - railMarginPx
            visualState == DockVisualState.BAR && isTablet ->
                0f
            visualState == DockVisualState.HOME_PLUS && isTablet ->
                0f
            visualState == DockVisualState.ORB -> {
                val minCx = orbPx / 2f + sideMarginPx
                val maxCx = (maxWidthPx - orbPx / 2f - sideMarginPx).coerceAtLeast(minCx)
                val cx = (orbXFraction * maxWidthPx).coerceIn(minCx, maxCx)
                cx - maxWidthPx / 2f
            }
            visualState == DockVisualState.EDGE_LEFT -> edgeWPx / 2f - maxWidthPx / 2f
            visualState == DockVisualState.EDGE_RIGHT -> maxWidthPx / 2f - edgeWPx / 2f
            visualState == DockVisualState.EDGE_TOP -> 0f
            isTablet && mode.isExpanded ->
                0f
            isLandscape && mode.isExpanded -> 0f
            else -> 0f
        }

        val activeExpandedHeightDp = when (visualState) {
            DockVisualState.SEARCH -> searchDesiredHeight
            DockVisualState.LIBRARY -> libraryDesiredHeight
            DockVisualState.DOWNLOADS -> downloadsDesiredHeight
            DockVisualState.MENU -> menuDesiredHeight
            else -> 0.dp
        }
        val activeExpandedHPx = with(density) { activeExpandedHeightDp.toPx() }

        val targetRestY = when {
            visualState == DockVisualState.BAR && isLandscape ->
                -(maxHeightPx - railHPx) / 2f
            isLandscape && mode.isExpanded ->
                -(maxHeightPx - activeExpandedHPx) / 2f
            visualState == DockVisualState.ORB -> {
                val minCy = orbPx / 2f + topMarginPx
                val maxCy = (maxHeightPx - orbPx / 2f).coerceAtLeast(minCy)
                val cy = (orbYFraction * maxHeightPx).coerceIn(minCy, maxCy)
                cy - (maxHeightPx - orbPx / 2f)
            }
            visualState == DockVisualState.EDGE_LEFT ||
                visualState == DockVisualState.EDGE_RIGHT -> {
                val minCy = edgeHPx / 2f + topMarginPx
                val maxCy = (maxHeightPx - edgeHPx / 2f).coerceAtLeast(minCy)
                val cy = (orbYFraction * maxHeightPx).coerceIn(minCy, maxCy)
                cy - (maxHeightPx - edgeHPx / 2f)
            }
            visualState == DockVisualState.EDGE_TOP -> topEdgeHPx - maxHeightPx
            else -> 0f
        }

        val finishOrbDrag: (androidx.compose.ui.unit.Velocity) -> Unit = { velocity ->
            val visualX = restAnimX.value + orbDragDeltaX
            val visualY = restAnimY.value + orbDragDeltaY
            val finalCx = maxWidthPx / 2f + visualX
            val finalCy = (maxHeightPx - orbPx / 2f) + visualY

            val clampedYFraction = (finalCy / maxHeightPx.coerceAtLeast(1f)).coerceIn(0.10f, 0.90f)
            val clampedXFraction = (finalCx / maxWidthPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)

            val strongUpFling = velocity.y < -360f && abs(velocity.y) >= abs(velocity.x)
            val nearTopCenter = finalCy < maxHeightPx * 0.22f &&
                finalCx >= maxWidthPx * 0.22f &&
                finalCx <= maxWidthPx * 0.78f
            val snapTop = strongUpFling || nearTopCenter
            val snapLeft = velocity.x < -360f || finalCx < maxWidthPx * 0.28f
            val snapRight = velocity.x > 360f || finalCx > maxWidthPx * 0.72f

            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                restAnimX.snapTo(visualX)
                restAnimY.snapTo(visualY)
            }
            orbDragDeltaX = 0f
            orbDragDeltaY = 0f
            isOrbDragging = false
            orbYFraction = clampedYFraction

            when {
                snapTop -> {
                    if (currentHapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    currentOnDockPinStateChange(DockPinState.EDGE_TOP)
                }
                snapLeft -> {
                    if (currentHapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    currentOnDockPinStateChange(DockPinState.EDGE_LEFT)
                }
                snapRight -> {
                    if (currentHapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    currentOnDockPinStateChange(DockPinState.EDGE_RIGHT)
                }
                else -> {
                    orbXFraction = clampedXFraction
                }
            }
        }
        val currentFinishOrbDrag by rememberUpdatedState(finishOrbDrag)
        val currentMaxWidthPx by rememberUpdatedState(maxWidthPx)
        val currentMaxHeightPx by rememberUpdatedState(maxHeightPx)
        val currentOrbPx by rememberUpdatedState(orbPx)

        LaunchedEffect(targetRestX, targetRestY, visualState) {
            if (!isOrbDragging && !isEdgePulling) {
                launch { restAnimX.animateTo(targetRestX, EwMotion.SpatialSpringFloat) }
                launch { restAnimY.animateTo(targetRestY, EwMotion.SpatialSpringFloat) }
            }
        }

        val targetWidth = when {
            visualState == DockVisualState.HOME_PLUS -> 88.dp
            visualState == DockVisualState.ORB -> orbSizeDp
            visualState == DockVisualState.EDGE_LEFT || visualState == DockVisualState.EDGE_RIGHT -> edgeVisualWidthDp
            visualState == DockVisualState.EDGE_TOP -> topEdgeVisualWidthDp
            visualState == DockVisualState.BAR && isLandscape -> railWidthDp
            else -> maxPanelWidth
        }

        val targetHeight = when {
            visualState == DockVisualState.HOME_PLUS -> 58.dp
            visualState == DockVisualState.ORB -> orbSizeDp
            visualState == DockVisualState.EDGE_LEFT || visualState == DockVisualState.EDGE_RIGHT -> edgeVisualHeightDp
            visualState == DockVisualState.EDGE_TOP -> topEdgeVisualHeightDp
            visualState == DockVisualState.BAR && isLandscape -> railHeightDp
            visualState == DockVisualState.BAR -> 60.dp
            visualState == DockVisualState.SEARCH -> searchDesiredHeight
            visualState == DockVisualState.LIBRARY -> libraryDesiredHeight
            visualState == DockVisualState.DOWNLOADS -> downloadsDesiredHeight
            else -> menuDesiredHeight
        }

        val baseRadius = when (visualState) {
            DockVisualState.HOME_PLUS,
            DockVisualState.ORB,
            -> 29.dp
            DockVisualState.BAR -> 30.dp
            DockVisualState.EDGE_LEFT,
            DockVisualState.EDGE_RIGHT,
            DockVisualState.EDGE_TOP,
            -> 22.dp
            DockVisualState.SEARCH,
            DockVisualState.LIBRARY,
            DockVisualState.DOWNLOADS,
            DockVisualState.MENU,
            -> 32.dp
        }

        val containerWidth by animateDpAsState(
            targetValue = targetWidth,
            animationSpec = EwMotion.SpatialSpringDp,
            label = "dock_width",
        )
        val containerHeight by animateDpAsState(
            targetValue = targetHeight,
            animationSpec = EwMotion.SpatialHeightSpringDp,
            label = "dock_height",
        )
        val topStartCorner by animateDpAsState(
            targetValue = if (visualState == DockVisualState.EDGE_LEFT || visualState == DockVisualState.EDGE_TOP) 0.dp else baseRadius,
            animationSpec = EwMotion.SpatialSpringDp,
            label = "dock_corner_top_start",
        )
        val topEndCorner by animateDpAsState(
            targetValue = if (visualState == DockVisualState.EDGE_RIGHT || visualState == DockVisualState.EDGE_TOP) 0.dp else baseRadius,
            animationSpec = EwMotion.SpatialSpringDp,
            label = "dock_corner_top_end",
        )
        val bottomStartCorner by animateDpAsState(
            targetValue = if (visualState == DockVisualState.EDGE_LEFT) 0.dp else baseRadius,
            animationSpec = EwMotion.SpatialSpringDp,
            label = "dock_corner_bottom_start",
        )
        val bottomEndCorner by animateDpAsState(
            targetValue = if (visualState == DockVisualState.EDGE_RIGHT) 0.dp else baseRadius,
            animationSpec = EwMotion.SpatialSpringDp,
            label = "dock_corner_bottom_end",
        )

        val plusRotate by animateFloatAsState(
            targetValue = when {
                visualState == DockVisualState.HOME_PLUS -> 45f * savedSitesPullProgress.coerceIn(0f, 1f)
                else -> 45f
            },
            animationSpec = EwMotion.SpatialSpringFloat,
            label = "plus_icon_rotate",
        )

        val sheetDragProgress = (animatedSheetDragOffset / 240f).coerceIn(0f, 1f)
        val sideEdgeStretchRatio = if (visualState == DockVisualState.EDGE_LEFT || visualState == DockVisualState.EDGE_RIGHT) {
            (abs(edgePullDeltaX) / edgeRestoreThresholdPx).coerceIn(0f, 1.35f)
        } else {
            0f
        }
        val topEdgeStretchRatio = if (visualState == DockVisualState.EDGE_TOP) {
            (abs(edgePullDeltaY) / edgeRestoreThresholdPx).coerceIn(0f, 1.35f)
        } else {
            0f
        }

        val dismissDragModifier = if (mode.isExpanded) {
            Modifier.pointerInput(mode) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (!currentIsLinkHoldMenuOpen && sheetDragOffset > 96f) {
                            tick()
                            onDismiss()
                        } else {
                            sheetDragOffset = 0f
                        }
                    },
                    onDragCancel = { sheetDragOffset = 0f },
                    onVerticalDrag = { _, delta ->
                        if (!currentIsLinkHoldMenuOpen) {
                            sheetDragOffset = (sheetDragOffset + delta).coerceAtLeast(0f)
                        }
                    },
                )
            }
        } else {
            Modifier
        }

        val landscapeRailSwipeModifier = if (visualState == DockVisualState.BAR && isLandscape) {
            Modifier.pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        railSwipeDragX = 0f
                    },
                    onDragEnd = {
                        val vx = velocityTracker.calculateVelocity().x
                        val shouldCollapse = railSwipeDragX >= railCollapseThresholdPx || vx > 320f
                        railSwipeDragX = 0f
                        if (shouldCollapse) {
                            if (currentHapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            orbYFraction = 0.50f
                            currentOnDockPinStateChange(DockPinState.EDGE_RIGHT)
                        }
                    },
                    onDragCancel = { railSwipeDragX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        railSwipeDragX = (railSwipeDragX + dragAmount).coerceIn(-16f, railCollapseThresholdPx * 2f)
                    },
                )
            }
        } else {
            Modifier
        }

        val maxHomePull = if (visualState == DockVisualState.HOME_PLUS) {
            maxOf(
                tabsPullProgress,
                pinnedPullProgress,
                settingsPullProgress,
            ).coerceIn(0f, 1f)
        } else {
            0f
        }

        val containerModifier = Modifier
            .width(containerWidth.coerceAtLeast(1.dp))
            .height(containerHeight.coerceAtLeast(1.dp))
            .graphicsLayer {
                val isLandscapeRail = visualState == DockVisualState.BAR && isLandscape
                val swipeProgress = if (isLandscapeRail) {
                    (abs(animatedRailSwipeX) / railCollapseThresholdPx).coerceIn(0f, 1.2f)
                } else {
                    0f
                }
                val imeHideShiftX = if (isLandscapeRail) {
                    railImeHideFraction * (railWPx + railMarginPx + with(density) { 48.dp.toPx() })
                } else {
                    0f
                }
                translationX = restAnimX.value + orbDragDeltaX + edgePullDeltaX * 0.65f +
                    (if (isLandscapeRail) animatedRailSwipeX * 0.85f else 0f) +
                    imeHideShiftX
                val savedStripLiftPx = if (visualState == DockVisualState.HOME_PLUS) {
                    -savedSitesPullProgress.coerceIn(0f, 1f) * with(density) { 2.5.dp.toPx() }
                } else {
                    0f
                }
                translationY = restAnimY.value + orbDragDeltaY + edgePullDeltaY * 0.65f +
                    animatedSheetDragOffset.coerceAtLeast(0f) + savedStripLiftPx
                val homePlusHideT = if (visualState == DockVisualState.HOME_PLUS) {
                    (maxHomePull * 2.8f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                if (isLandscapeRail) {
                    alpha = (1f - railImeHideFraction * 1.15f).coerceIn(0f, 1f)
                } else if (visualState == DockVisualState.HOME_PLUS) {
                    alpha = 1f - homePlusHideT
                }
                val homePlusHideScale = 1f - homePlusHideT * 0.22f
                val homePlusBounce = if (visualState == DockVisualState.HOME_PLUS) plusButtonBounceScale else 1f
                val sheetShrink = 1f - sheetDragProgress * 0.045f
                val orbLiftScale = if (isOrbDragging) 1.12f else 1f
                val edgeScaleX = 1f + sideEdgeStretchRatio * 0.22f - topEdgeStretchRatio * 0.06f - swipeProgress * 0.18f
                val edgeScaleY = 1f - sideEdgeStretchRatio * 0.06f + topEdgeStretchRatio * 0.22f - swipeProgress * 0.14f
                scaleX = (sheetShrink * orbLiftScale * edgeScaleX * homePlusHideScale * homePlusBounce).coerceAtLeast(0.65f)
                scaleY = (sheetShrink * orbLiftScale * edgeScaleY * homePlusHideScale * homePlusBounce).coerceAtLeast(0.65f)
                if (isLandscape && mode.isExpanded) {
                    transformOrigin = TransformOrigin(0.82f, 0.5f)
                }
            }
            .then(landscapeRailSwipeModifier)
            .then(
                when (visualState) {
                    DockVisualState.HOME_PLUS -> Modifier
                        .minimumInteractiveComponentSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                val bounds = coords.boundsInRoot()
                                onPlusButtonBoundsChanged(bounds)
                                onPlusButtonPositioned(bounds.center)
                            }
                        }
                        .pointerInput(Unit) {
                            val velocityTracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = {
                                    velocityTracker.resetTracking()
                                },
                                onDragEnd = {
                                    currentOnSavedSitesDragEnd(velocityTracker.calculateVelocity().y)
                                },
                                onDragCancel = {
                                    currentOnSavedSitesDragEnd(0f)
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    currentOnSavedSitesDragDelta(dragAmount)
                                },
                            )
                        }
                        .ewPressScale(pillInteraction, pressedScale = 0.91f)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = null,
                            onClick = {
                                tick()
                                if (savedSitesPullProgress > 0.35f) {
                                    onDismissSavedSites()
                                } else {
                                    onOpenSearch(false)
                                }
                            },
                        )
                        .testTag("home_plus_pill_button")

                    DockVisualState.BAR -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("browser_bottom_dock")

                    DockVisualState.ORB -> Modifier
                        .ewPressScale(orbInteraction, pressedScale = 0.92f)
                        .testTag("dock_search_orb")

                    DockVisualState.EDGE_LEFT,
                    DockVisualState.EDGE_RIGHT,
                    DockVisualState.EDGE_TOP,
                    -> Modifier
                        .ewPressScale(edgeInteraction, pressedScale = 0.94f)
                        .testTag(if (visualState == DockVisualState.EDGE_TOP) "dock_top_edge_bookmark" else "dock_edge_bookmark")

                    DockVisualState.SEARCH -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("expanded_search_panel")

                    DockVisualState.LIBRARY -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("library_sheet")

                    DockVisualState.DOWNLOADS -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("downloads_sheet")

                    DockVisualState.MENU -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("browser_menu_sheet")
                },
            )

        val safeTopStart = topStartCorner.coerceAtLeast(0.dp)
        val safeTopEnd = topEndCorner.coerceAtLeast(0.dp)
        val safeBottomStart = bottomStartCorner.coerceAtLeast(0.dp)
        val safeBottomEnd = bottomEndCorner.coerceAtLeast(0.dp)
        val isOrbOrEdge = visualState == DockVisualState.ORB ||
            visualState == DockVisualState.EDGE_LEFT ||
            visualState == DockVisualState.EDGE_RIGHT ||
            visualState == DockVisualState.EDGE_TOP
        val isHomePlusVisualState = visualState == DockVisualState.HOME_PLUS
        val dockSurfaceBlurOverride = when {
            isOrbOrEdge -> state.settings.dockOrbBlurEnabled && !state.settings.lowEndDeviceMode
            isBarVisualState || isHomePlusVisualState -> !state.settings.lowEndDeviceMode
            else -> null
        }
        val isDarkSurface = NaturalBlurDefaults.isSurfaceDark()
        val hasLiveBarBlur = isBarVisualState &&
            !state.settings.lowEndDeviceMode &&
            NaturalBlurDefaults.supportsHardwareBlur
        val hasLiveHomeBlur = isHomePlusVisualState &&
            !state.settings.lowEndDeviceMode &&
            NaturalBlurDefaults.supportsHardwareBlur
        val surfaceFrostedTint = when {
            hasLiveHomeBlur -> if (isDarkSurface) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.44f)
            }
            hasLiveBarBlur -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                alpha = if (isDarkSurface) 0.54f else 0.60f,
            )
            else -> null
        }
        val animatedDockShape = RoundedCornerShape(
            topStart = safeTopStart,
            bottomStart = safeBottomStart,
            topEnd = safeTopEnd,
            bottomEnd = safeBottomEnd,
        )

        Box(
            modifier = containerModifier
                .clip(animatedDockShape),
        ) {
            NaturalBlurSurface(
                shape = animatedDockShape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = surfaceFrostedTint,
                blurEnabledOverride = dockSurfaceBlurOverride,
                blurRadiusOverride = if (isHomePlusVisualState) 12.dp else null,
                snapshotBackdrop = if (isOrbOrEdge || isBarVisualState) orbBackdropBitmap else null,
                snapshotBackdropProvider = if (isOrbOrEdge || isBarVisualState) orbBackdropProvider else null,
                modifier = Modifier.matchParentSize(),
            ) {
                // Во время раскрытия из «+» показываем мягкий силуэт лупы в центре подложки;
                // при открытии из домена пилюля сама плавно перетекает вверх (никакой пустой заглушки).
                if (isSearchVisualState && !useBarSearchPillStyle) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = (1f - searchContentReveal.value * 1.15f).coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = visualState,
                transitionSpec = {
                    val enteringSearch = targetState == DockVisualState.SEARCH
                    val exitingSearch = initialState == DockVisualState.SEARCH
                    val isBarSearchMorph =
                        (initialState == DockVisualState.BAR && enteringSearch) ||
                            (exitingSearch && targetState == DockVisualState.BAR)
                    when {
                        isBarSearchMorph && enteringSearch -> {
                            fadeIn(animationSpec = tween(durationMillis = 120))
                                .togetherWith(fadeOut(animationSpec = tween(durationMillis = 110)))
                        }
                        isBarSearchMorph && exitingSearch -> {
                            fadeIn(animationSpec = tween(durationMillis = 150, delayMillis = 55))
                                .togetherWith(fadeOut(animationSpec = tween(durationMillis = 105)))
                        }
                        enteringSearch -> {
                            fadeIn(animationSpec = tween(durationMillis = 0))
                                .togetherWith(fadeOut(animationSpec = EwMotion.exitTween(90)))
                        }
                        exitingSearch -> {
                            fadeIn(animationSpec = EwMotion.enterTween(170))
                                .togetherWith(fadeOut(animationSpec = EwMotion.exitTween(85)))
                        }
                        else -> {
                            val enter = fadeIn(animationSpec = EwMotion.enterTween(200, delayMillis = 35)) +
                                scaleIn(
                                    initialScale = 0.92f,
                                    animationSpec = EwMotion.SpatialSpringFloat,
                                )
                            val exit = fadeOut(animationSpec = EwMotion.exitTween(110)) +
                                scaleOut(
                                    targetScale = 0.94f,
                                    animationSpec = EwMotion.exitTween(110),
                                )
                            enter.togetherWith(exit)
                        }
                    }
                },
                label = "dock_mode_content",
                modifier = Modifier.fillMaxSize(),
            ) { currentVisual ->
                when (currentVisual) {
                    DockVisualState.HOME_PLUS -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.new_search_button_cd),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .size(28.dp)
                                    .graphicsLayer { rotationZ = plusRotate },
                            )
                        }
                    }

                    DockVisualState.ORB -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search_orb_cd),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    DockVisualState.EDGE_LEFT,
                    DockVisualState.EDGE_RIGHT,
                    -> {
                        val isLeft = currentVisual == DockVisualState.EDGE_LEFT
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(if (isLeft) Alignment.CenterEnd else Alignment.CenterStart)
                                    .padding(horizontal = 4.dp)
                                    .width(3.5.dp)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.edge_bookmark_cd),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                    .padding(horizontal = 4.dp)
                                    .size(14.dp),
                            )
                        }
                    }

                    DockVisualState.EDGE_TOP -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.edge_top_bookmark_cd),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 4.dp)
                                    .size(14.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 4.dp)
                                    .width(34.dp)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)),
                            )
                        }
                    }

                    DockVisualState.BAR -> {
                        if (isLandscape) {
                            BrowserLandscapeSideRail(
                                tab = activeTab,
                                tabsCount = state.tabs.size,
                                tabsPullProgress = tabsPullProgress,
                                tabsButtonBounceScale = tabsButtonBounceScale,
                                hasActiveDownloads = hasActiveDownloads,
                                downloadProgress = downloadProgress,
                                menuImpactOffset = menuImpactOffset,
                                menuImpactScale = menuImpactScale,
                                hapticsEnabled = hapticsEnabled,
                                onUrlPillBoundsChanged = onUrlPillBoundsChanged,
                                onTabsButtonPositioned = onTabsButtonPositioned,
                                onMenuButtonPositioned = onMenuButtonPositioned,
                                onTabsDragDelta = onTabsDragDelta,
                                onTabsDragEnd = onTabsDragEnd,
                                onTabsQuickScrubStart = onTabsQuickScrubStart,
                                onTabsQuickScrubDeltaX = onTabsQuickScrubDeltaX,
                                onTabsQuickScrubEnd = onTabsQuickScrubEnd,
                                onBack = onBack,
                                onUrlBarClick = { onOpenSearch(true) },
                                onTwoFingerDomainSwipeUp = onTwoFingerDomainSwipeUp,
                                onTabsClick = onToggleTabs,
                                onMenuClick = onOpenMenu,
                                onMenuQuickSwipeStart = onMenuQuickSwipeStart,
                                onMenuQuickSwipeMove = onMenuQuickSwipeMove,
                                onMenuQuickSwipeEnd = onMenuQuickSwipeEnd,
                                isCustomGoogleActive = isCustomGoogleActive,
                            )
                        } else {
                            BrowserDockBarContent(
                                tab = activeTab,
                                tabsCount = state.tabs.size,
                                tabsPullProgress = tabsPullProgress,
                                tabsButtonBounceScale = tabsButtonBounceScale,
                                urlPillAlpha = if (!isLandscape && isBarSearchBridgeActive) 0f else urlPillAlpha,
                                urlHoldProgress = urlHoldProgress.value,
                                isUrlPillPressed = isUrlPillPressed,
                                hasActiveDownloads = hasActiveDownloads,
                                downloadProgress = downloadProgress,
                                menuImpactOffset = menuImpactOffset,
                                menuImpactScale = menuImpactScale,
                                hapticsEnabled = hapticsEnabled,
                                onUrlPillBoundsChanged = { bounds ->
                                    measuredUrlPillRectInRoot = bounds
                                    onUrlPillBoundsChanged(bounds)
                                },
                                onTabsButtonPositioned = onTabsButtonPositioned,
                                onMenuButtonPositioned = onMenuButtonPositioned,
                                onTabsDragDelta = onTabsDragDelta,
                                onTabsDragEnd = onTabsDragEnd,
                                onTabsQuickScrubStart = onTabsQuickScrubStart,
                                onTabsQuickScrubDeltaX = onTabsQuickScrubDeltaX,
                                onTabsQuickScrubEnd = onTabsQuickScrubEnd,
                                onBack = onBack,
                                onUrlBarClick = { onOpenSearch(true) },
                                onTabsClick = onToggleTabs,
                                onMenuClick = onOpenMenu,
                                onMenuQuickSwipeStart = onMenuQuickSwipeStart,
                                onMenuQuickSwipeMove = onMenuQuickSwipeMove,
                                onMenuQuickSwipeEnd = onMenuQuickSwipeEnd,
                                siteAccentColor = siteAccentColor,
                                isCustomGoogleActive = isCustomGoogleActive,
                            )
                        }
                    }

                    DockVisualState.SEARCH -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            SearchPanelContent(
                                query = state.searchQuery,
                                currentUrl = activeTab.url,
                                isHomeTab = activeTab.isHome,
                                isCurrentBookmarked = state.isCurrentUrlBookmarked,
                                isCurrentTranslated = activeTab.isTranslated,
                                tabsCount = state.tabs.size,
                                history = state.history,
                                bookmarks = state.bookmarks,
                                searchEngine = state.searchEngine,
                                themeMode = state.themeMode,
                                settings = settings,
                                dragHandleModifier = dismissDragModifier,
                                searchPillAlpha = if (!isLandscape && isBarSearchBridgeActive) 0f else searchPillAlpha,
                                revealProgress = 1f,
                                revealProgressProvider = { searchContentReveal.value },
                                isRevealed = isSearchContentRevealed || useBarSearchPillStyle,
                                skipTopPillWave = !isLandscape && useBarSearchPillStyle,
                                onSearchPillBoundsChanged = { bounds ->
                                    measuredSearchPillRectInRoot = bounds
                                    onSearchPillBoundsChanged(bounds)
                                },
                                onQueryChange = onQueryChange,
                                onSubmit = onSubmitSearch,
                                onDeleteHistoryItem = onDeleteHistoryItem,
                                onClearHistory = onClearHistory,
                                onFavoriteButtonClick = onFavoriteButtonClick,
                                onCopyCurrentUrl = onCopyCurrentUrl,
                                onNewTab = onNewTab,
                                onOpenTabs = onToggleTabs,
                                onOpenBookmarks = { onOpenLibrary(LibrarySection.BOOKMARKS) },
                                onOpenHistory = { onOpenLibrary(LibrarySection.HISTORY) },
                                onOpenDownloads = onOpenDownloads,
                                onTranslatePage = onTranslatePage,
                                onOpenSettings = onOpenSettings,
                                onCycleTheme = onCycleTheme,
                                onOpenNearbyReceive = onOpenNearbyReceive,
                                onOpenGroups = onOpenGroups,
                                isLinkHoldMenuOpen = isLinkHoldMenuOpen,
                                linkHoldHoveredIndex = linkHoldHoveredIndex,
                                onLinkHoldMenuStart = onLinkHoldMenuStart,
                                onLinkHoldDragPosition = onLinkHoldDragPosition,
                                onLinkHoldRelease = onLinkHoldRelease,
                                onLinkHoldMenuBoundsChanged = onLinkHoldMenuBoundsChanged,
                                onLinkHoldActionSelected = onLinkHoldActionSelected,
                                onLinkHoldMenuDismiss = onLinkHoldMenuDismiss,
                                modifier = Modifier.requiredSize(
                                    width = maxPanelWidth,
                                    height = searchDesiredHeight,
                                ),
                            )
                        }
                    }

                    DockVisualState.LIBRARY -> {
                        LibraryPanelContent(
                            section = state.librarySection,
                            bookmarks = state.bookmarks,
                            history = state.history,
                            dragHandleModifier = dismissDragModifier,
                            onSelectSection = onSelectLibrarySection,
                            onOpenUrl = onSubmitSearch,
                            onDeleteBookmark = onDeleteBookmark,
                            onDeleteHistoryItem = onDeleteHistoryItem,
                            onClearHistory = onClearHistory,
                            onDismiss = onDismiss,
                            canSaveCurrentPage = !activeTab.isHome && !state.isCurrentUrlBookmarked,
                            currentPageDomain = activeTab.displayDomain,
                            onSaveCurrentPage = onToggleBookmark,
                        )
                    }

                    DockVisualState.DOWNLOADS -> {
                        DownloadsPanelContent(
                            downloads = state.downloads,
                            downloadProgressMap = downloadProgressMap,
                            hapticsEnabled = hapticsEnabled,
                            dragHandleModifier = dismissDragModifier,
                            onDeleteDownload = onDeleteDownload,
                            onClearDownloads = onClearDownloads,
                            onDismiss = onDismiss,
                        )
                    }

                    DockVisualState.MENU -> {
                        MenuPanelContent(
                            tab = activeTab,
                            isBookmarked = state.isCurrentUrlBookmarked,
                            themeMode = state.themeMode,
                            searchEngine = state.searchEngine,
                            hapticsEnabled = hapticsEnabled,
                            animationsEnabled = settings.animationsEnabled,
                            dragHandleModifier = dismissDragModifier,
                            onBack = onBack,
                            onForward = onForward,
                            onReloadOrStop = onReloadOrStop,
                            onHome = onHome,
                            onNewTab = onNewTab,
                            onToggleBookmark = onToggleBookmark,
                            onTogglePinTab = onTogglePinCurrentTab,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onTranslatePage = onTranslatePage,
                            onOpenBookmarks = { onOpenLibrary(LibrarySection.BOOKMARKS) },
                            onOpenHistory = { onOpenLibrary(LibrarySection.HISTORY) },
                            onOpenDownloads = onOpenDownloads,
                            onOpenSettings = onOpenSettings,
                            onOpenGroups = onOpenGroups,
                            onSelectTheme = onSelectTheme,
                            onSelectSearchEngine = onSelectSearchEngine,
                            onDismiss = onDismiss,
                            settings = settings,
                            sitePolicies = state.sitePolicies,
                            blockedAdsCount = blockedAdsCount,
                            onUpdateSitePolicy = onUpdateSitePolicy,
                            onResetSitePolicy = onResetSitePolicy,
                            clippingsCount = state.clippings.size,
                            canSplitScreen = state.tabs.size >= 2,
                            onOpenReaderMode = onOpenReaderMode,
                            onOpenClippings = onOpenClippings,
                            onQuickClip = onQuickClip,
                            onOpenSplitScreen = onOpenSplitScreen,
                            onOpenFloatingWindows = if (isTablet) onOpenFloatingWindows else null,
                            onOpenPageImages = onOpenPageImages,
                        )
                    }
                }
            }
        }

        // Постоянный перехватчик жеста прямо поверх пилюли адреса (фиксированная геометрия без
        // погрешности boundsInRoot): не размонтируется при переходе BAR -> ORB, поэтому удержание
        // мгновенно перетекает в перетаскивание кружка без отрыва пальца!
        if ((visualState == DockVisualState.BAR && !isLandscape) || isContinuousOrbDrag) {
            val pillHitHeightDp = 52.dp
            val boxLeftPx = (maxWidthPx - maxPanelWidthPx) / 2f + with(density) { 58.dp.toPx() }
            val boxTopPx = maxHeightPx - with(density) { 4.dp.toPx() + pillHitHeightDp.toPx() }
            val currentBoxLeftPx by rememberUpdatedState(boxLeftPx)
            val currentBoxTopPx by rememberUpdatedState(boxTopPx)

            val currentOnTwoFingerDomainSwipeUp by rememberUpdatedState(onTwoFingerDomainSwipeUp)

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(maxPanelWidth)
                    .padding(start = 58.dp, end = 110.dp, bottom = 4.dp)
                    .height(pillHitHeightDp)
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            var lastPos = downPos
                            var triggeredHold = false
                            var multiTouchDetected = false
                            var triggeredTwoFingerSwipe = false
                            var twoFingerStartAvgY: Float? = null
                            var cancelledByMove = false
                            val holdCancelSlop = viewConfiguration.touchSlop * 2.2f
                            val twoFingerSwipeSlop = viewConfiguration.touchSlop * 1.4f
                            isUrlPillPressed = true
                            velocityTracker.resetTracking()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)

                            val holdJob = if (currentHoldEnabled && !isContinuousOrbDrag) {
                                scope.launch {
                                    delay(100L)
                                    urlHoldProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 720, easing = LinearEasing),
                                    )
                                    if (multiTouchDetected || triggeredTwoFingerSwipe) {
                                        urlHoldProgress.snapTo(0f)
                                        return@launch
                                    }
                                    triggeredHold = true
                                    isUrlPillPressed = false
                                    if (currentHapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    val w = currentMaxWidthPx.coerceAtLeast(1f)
                                    val h = currentMaxHeightPx.coerceAtLeast(1f)
                                    val o = currentOrbPx
                                    val spawnCx = (currentBoxLeftPx + lastPos.x)
                                        .coerceIn(o / 2f, (w - o / 2f).coerceAtLeast(o / 2f))
                                    val spawnCy = (currentBoxTopPx + lastPos.y)
                                        .coerceIn(o / 2f, (h - o / 2f).coerceAtLeast(o / 2f))
                                    val spawnRestX = spawnCx - w / 2f
                                    val spawnRestY = spawnCy - (h - o / 2f)

                                    isContinuousOrbDrag = true
                                    isOrbDragging = true
                                    orbDragDeltaX = 0f
                                    orbDragDeltaY = 0f
                                    restAnimX.snapTo(spawnRestX)
                                    restAnimY.snapTo(spawnRestY)
                                    orbXFraction = (spawnCx / w).coerceIn(0.08f, 0.92f)
                                    orbYFraction = (spawnCy / h).coerceIn(0.10f, 0.90f)
                                    currentOnDockPinStateChange(DockPinState.ORB)
                                }
                            } else {
                                null
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        break
                                    }
                                    if (pressed.size >= 2 && !triggeredHold) {
                                        if (!multiTouchDetected) {
                                            multiTouchDetected = true
                                            holdJob?.cancel()
                                            isUrlPillPressed = false
                                            scope.launch { urlHoldProgress.snapTo(0f) }
                                        }
                                        val avgY = pressed.map { it.position.y }.average().toFloat()
                                        if (twoFingerStartAvgY == null) {
                                            twoFingerStartAvgY = avgY
                                        } else if (!triggeredTwoFingerSwipe && twoFingerStartAvgY - avgY > twoFingerSwipeSlop) {
                                            triggeredTwoFingerSwipe = true
                                            pressed.forEach { it.consume() }
                                            if (currentHapticsEnabled) {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            }
                                            currentOnTwoFingerDomainSwipeUp()
                                        } else if (triggeredTwoFingerSwipe) {
                                            pressed.forEach { it.consume() }
                                        }
                                        continue
                                    }
                                    if (multiTouchDetected) {
                                        if (triggeredTwoFingerSwipe) {
                                            pressed.forEach { it.consume() }
                                        }
                                        continue
                                    }

                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        break
                                    }
                                    lastPos = change.position
                                    if (triggeredHold) {
                                        val delta = change.positionChange()
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        orbDragDeltaX += delta.x
                                        orbDragDeltaY += delta.y
                                    } else if ((change.position - downPos).getDistance() > holdCancelSlop) {
                                        cancelledByMove = true
                                        break
                                    }
                                }
                            } finally {
                                holdJob?.cancel()
                                isUrlPillPressed = false
                                if (triggeredHold) {
                                    val velocity = velocityTracker.calculateVelocity()
                                    scope.launch { urlHoldProgress.snapTo(0f) }
                                    currentFinishOrbDrag(velocity)
                                    isContinuousOrbDrag = false
                                } else {
                                    scope.launch {
                                        urlHoldProgress.animateTo(0f, tween(durationMillis = 160))
                                    }
                                    if (!cancelledByMove && !multiTouchDetected && !triggeredTwoFingerSwipe) {
                                        tick()
                                        currentOnOpenSearch(true)
                                    }
                                }
                            }
                        }
                    },
            )
        }

        // Стационарная область касаний для кружка поиска
        if (visualState == DockVisualState.ORB && !isContinuousOrbDrag) {
            val orbCd = stringResource(R.string.search_orb_cd)
            Box(
                modifier = Modifier
                    .offset { IntOffset(targetRestX.roundToInt(), targetRestY.roundToInt()) }
                    .size(orbSizeDp)
                    .minimumInteractiveComponentSize()
                    .semantics {
                        contentDescription = orbCd
                        onClick {
                            currentOnDockPinStateChange(DockPinState.BAR)
                            true
                        }
                    }
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        val velocityTracker = VelocityTracker()
                        detectDragGestures(
                            onDragStart = {
                                isOrbDragging = true
                                velocityTracker.resetTracking()
                                tick()
                            },
                            onDragEnd = {
                                currentFinishOrbDrag(velocityTracker.calculateVelocity())
                            },
                            onDragCancel = {
                                val visualX = restAnimX.value + orbDragDeltaX
                                val visualY = restAnimY.value + orbDragDeltaY
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    restAnimX.snapTo(visualX)
                                    restAnimY.snapTo(visualY)
                                }
                                orbDragDeltaX = 0f
                                orbDragDeltaY = 0f
                                isOrbDragging = false
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                orbDragDeltaX += dragAmount.x
                                orbDragDeltaY += dragAmount.y
                            },
                        )
                    }
                    .clickable(
                        interactionSource = orbInteraction,
                        indication = null,
                        onClick = {
                            tick()
                            currentOnDockPinStateChange(DockPinState.BAR)
                        },
                    ),
            )
        }

        // Стационарная область касаний для закладки сверху по центру
        if (visualState == DockVisualState.EDGE_TOP) {
            val topEdgeCd = stringResource(R.string.edge_top_bookmark_cd)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(96.dp)
                    .height(48.dp)
                    .semantics {
                        contentDescription = topEdgeCd
                        onClick {
                            currentOnDockPinStateChange(DockPinState.BAR)
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                isEdgePulling = true
                                velocityTracker.resetTracking()
                                tick()
                            },
                            onDragEnd = {
                                val velocityY = velocityTracker.calculateVelocity().y
                                val shouldRestore = edgePullDeltaY >= edgeRestoreThresholdPx || velocityY > 320f
                                isEdgePulling = false
                                edgePullDeltaY = 0f
                                if (shouldRestore) {
                                    tick()
                                    currentOnDockPinStateChange(DockPinState.BAR)
                                }
                            },
                            onDragCancel = {
                                isEdgePulling = false
                                edgePullDeltaY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                edgePullDeltaY = (edgePullDeltaY + dragAmount)
                                    .coerceIn(0f, edgeRestoreThresholdPx * 2.2f)
                            },
                        )
                    }
                    .clickable(
                        interactionSource = edgeInteraction,
                        indication = null,
                        onClick = {
                            tick()
                            currentOnDockPinStateChange(DockPinState.BAR)
                        },
                    ),
            )
        }

        // Стационарная область касаний для закладки у края
        if (visualState == DockVisualState.EDGE_LEFT || visualState == DockVisualState.EDGE_RIGHT) {
            val isLeft = visualState == DockVisualState.EDGE_LEFT
            val edgeCd = stringResource(R.string.edge_bookmark_cd)
            val touchAdjustX = if (isLeft) with(density) { 9.dp.toPx() } else -with(density) { 9.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset { IntOffset((targetRestX + touchAdjustX).roundToInt(), targetRestY.roundToInt()) }
                    .width(48.dp)
                    .height(96.dp)
                    .semantics {
                        contentDescription = edgeCd
                        onClick {
                            currentOnDockPinStateChange(DockPinState.BAR)
                            true
                        }
                    }
                    .pointerInput(isLeft) {
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isEdgePulling = true
                                velocityTracker.resetTracking()
                                tick()
                            },
                            onDragEnd = {
                                val velocity = velocityTracker.calculateVelocity().x
                                val pulledOut = if (isLeft) edgePullDeltaX else -edgePullDeltaX
                                val flingOut = if (isLeft) velocity > 320f else velocity < -320f
                                val shouldRestore = pulledOut >= edgeRestoreThresholdPx || flingOut
                                isEdgePulling = false
                                edgePullDeltaX = 0f
                                if (shouldRestore) {
                                    tick()
                                    currentOnDockPinStateChange(DockPinState.BAR)
                                }
                            },
                            onDragCancel = {
                                isEdgePulling = false
                                edgePullDeltaX = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val next = edgePullDeltaX + dragAmount
                                edgePullDeltaX = if (isLeft) {
                                    next.coerceIn(0f, edgeRestoreThresholdPx * 2.2f)
                                } else {
                                    next.coerceIn(-edgeRestoreThresholdPx * 2.2f, 0f)
                                }
                            },
                        )
                    }
                    .clickable(
                        interactionSource = edgeInteraction,
                        indication = null,
                        onClick = {
                            tick()
                            currentOnDockPinStateChange(DockPinState.BAR)
                        },
                    ),
            )
        }

        // Левые элементы навигации на планшетах (удобно под левый большой палец)
        if (isTablet && visualState == DockVisualState.BAR) {
            if (isLandscape) {
                TabletLeftEdgeNavRail(
                    tab = activeTab,
                    hapticsEnabled = hapticsEnabled,
                    onBack = onBack,
                    onForward = onForward,
                    onReloadOrStop = onReloadOrStop,
                    onHome = onHome,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp)
                        .graphicsLayer {
                            translationX = -railImeHideFraction * (railWPx + railMarginPx * 2f)
                            alpha = (1f - railImeHideFraction).coerceIn(0f, 1f)
                        },
                )
            } else if ((maxWidth - maxPanelWidth) / 2f >= 232.dp) {
                TabletLeftEdgeNavBar(
                    tab = activeTab,
                    hapticsEnabled = hapticsEnabled,
                    onBack = onBack,
                    onForward = onForward,
                    onReloadOrStop = onReloadOrStop,
                    onHome = onHome,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = tabletEdgeMarginDp),
                )
            }
        }

        // Левая персонализируемая кнопка главного экрана (по умолчанию — Настройки)
        HomeSideShortcutButton(
            visible = visualState == DockVisualState.HOME_PLUS,
            shortcut = settings.homeLeftButton,
            tabsCount = state.tabs.size,
            pinnedCount = state.pinnedTabs.size,
            tabsPullProgress = tabsPullProgress,
            pinnedPullProgress = pinnedPullProgress,
            settingsPullProgress = settingsPullProgress,
            bounceScale = if (settings.homeLeftButton == HomeShortcut.RECENT_TABS) tabsButtonBounceScale else 1f,
            showUpdateDot = hasUpdateAvailable && settings.homeLeftButton == HomeShortcut.SETTINGS,
            hapticsEnabled = hapticsEnabled,
            alignment = Alignment.BottomStart,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = if (isTablet) tabletEdgeMarginDp else 18.dp,
                    bottom = if (isTablet) tabletHomeBottomPadDp else 0.dp,
                ),
            testTag = "home_left_shortcut_button",
            onPositioned = { bounds ->
                val center = bounds.center
                when (settings.homeLeftButton) {
                    HomeShortcut.SETTINGS -> {
                        onSettingsButtonPositioned(center)
                        onSettingsButtonBoundsChanged(bounds)
                    }
                    HomeShortcut.RECENT_TABS -> {
                        onTabsButtonPositioned(center)
                        onTabsButtonBoundsChanged(bounds)
                    }
                    HomeShortcut.PINNED_TABS -> onPinnedButtonPositioned(center)
                    else -> {}
                }
            },
            onDragDelta = { delta ->
                when (settings.homeLeftButton) {
                    HomeShortcut.SETTINGS -> onSettingsDragDelta(delta)
                    HomeShortcut.RECENT_TABS -> onTabsDragDelta(delta)
                    HomeShortcut.PINNED_TABS -> onPinnedDragDelta(delta)
                    else -> {}
                }
            },
            onDragEnd = { velocityY ->
                when (settings.homeLeftButton) {
                    HomeShortcut.SETTINGS -> onSettingsDragEnd(velocityY)
                    HomeShortcut.RECENT_TABS -> onTabsDragEnd(velocityY)
                    HomeShortcut.PINNED_TABS -> onPinnedDragEnd(velocityY)
                    else -> {}
                }
            },
            onQuickScrubStart = {
                if (settings.homeLeftButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubStart()
            },
            onQuickScrubDeltaX = { dx ->
                if (settings.homeLeftButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubDeltaX(dx)
            },
            onQuickScrubEnd = { cancelled ->
                if (settings.homeLeftButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubEnd(cancelled)
            },
            onClick = {
                tick()
                when (settings.homeLeftButton) {
                    HomeShortcut.SETTINGS -> onOpenSettings()
                    HomeShortcut.RECENT_TABS -> onToggleTabs()
                    HomeShortcut.PINNED_TABS -> onTogglePinnedTabs()
                    HomeShortcut.BOOKMARKS -> onOpenLibrary(LibrarySection.BOOKMARKS)
                    HomeShortcut.DOWNLOADS -> onOpenDownloads()
                    HomeShortcut.HISTORY -> onOpenLibrary(LibrarySection.HISTORY)
                }
            },
        )

        // Правая персонализируемая кнопка главного экрана (по умолчанию — Недавние вкладки)
        HomeSideShortcutButton(
            visible = visualState == DockVisualState.HOME_PLUS,
            shortcut = settings.homeRightButton,
            tabsCount = state.tabs.size,
            pinnedCount = state.pinnedTabs.size,
            tabsPullProgress = tabsPullProgress,
            pinnedPullProgress = pinnedPullProgress,
            settingsPullProgress = settingsPullProgress,
            bounceScale = if (settings.homeRightButton == HomeShortcut.RECENT_TABS) tabsButtonBounceScale else 1f,
            showUpdateDot = hasUpdateAvailable && settings.homeRightButton == HomeShortcut.SETTINGS,
            hapticsEnabled = hapticsEnabled,
            alignment = Alignment.BottomEnd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = if (isTablet) tabletEdgeMarginDp else 18.dp,
                    bottom = if (isTablet) tabletHomeBottomPadDp else 0.dp,
                ),
            testTag = "home_right_shortcut_button",
            onPositioned = { bounds ->
                val center = bounds.center
                when (settings.homeRightButton) {
                    HomeShortcut.SETTINGS -> {
                        onSettingsButtonPositioned(center)
                        onSettingsButtonBoundsChanged(bounds)
                    }
                    HomeShortcut.RECENT_TABS -> {
                        onTabsButtonPositioned(center)
                        onTabsButtonBoundsChanged(bounds)
                    }
                    HomeShortcut.PINNED_TABS -> onPinnedButtonPositioned(center)
                    else -> {}
                }
            },
            onDragDelta = { delta ->
                when (settings.homeRightButton) {
                    HomeShortcut.SETTINGS -> onSettingsDragDelta(delta)
                    HomeShortcut.RECENT_TABS -> onTabsDragDelta(delta)
                    HomeShortcut.PINNED_TABS -> onPinnedDragDelta(delta)
                    else -> {}
                }
            },
            onDragEnd = { velocityY ->
                when (settings.homeRightButton) {
                    HomeShortcut.SETTINGS -> onSettingsDragEnd(velocityY)
                    HomeShortcut.RECENT_TABS -> onTabsDragEnd(velocityY)
                    HomeShortcut.PINNED_TABS -> onPinnedDragEnd(velocityY)
                    else -> {}
                }
            },
            onQuickScrubStart = {
                if (settings.homeRightButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubStart()
            },
            onQuickScrubDeltaX = { dx ->
                if (settings.homeRightButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubDeltaX(dx)
            },
            onQuickScrubEnd = { cancelled ->
                if (settings.homeRightButton == HomeShortcut.RECENT_TABS) onTabsQuickScrubEnd(cancelled)
            },
            onClick = {
                tick()
                when (settings.homeRightButton) {
                    HomeShortcut.SETTINGS -> onOpenSettings()
                    HomeShortcut.RECENT_TABS -> onToggleTabs()
                    HomeShortcut.PINNED_TABS -> onTogglePinnedTabs()
                    HomeShortcut.BOOKMARKS -> onOpenLibrary(LibrarySection.BOOKMARKS)
                    HomeShortcut.DOWNLOADS -> onOpenDownloads()
                    HomeShortcut.HISTORY -> onOpenLibrary(LibrarySection.HISTORY)
                }
            },
        )
        // Живая перелетающая пилюля при открытии/закрытии поиска из домена (0 кадров пропадания!)
        if (!isLandscape && isBarSearchBridgeActive) {
            val pillHeightPx = with(density) { 48.dp.toPx() }
            val sideInsetSearchPx = with(density) { 12.dp.toPx() }
            val searchDesiredHeightPx = with(density) { searchDesiredHeight.toPx() }
            val searchPillTopOffsetPx = with(density) { 58.dp.toPx() }
            val barLeftInsetPx = with(density) { 58.dp.toPx() }
            val barRightInsetPx = with(density) { 110.dp.toPx() }
            val barWidthDp = if (isTablet && !isLandscape) {
                (maxWidth * 0.56f).coerceIn(320.dp, 460.dp)
            } else {
                (maxWidth - 20.dp).coerceAtMost(580.dp)
            }
            val barWidthPx = with(density) { barWidthDp.toPx() }
            val barStartX = (maxWidthPx - barWidthPx) / 2f
            val fallbackStartRect = Rect(
                left = barStartX + barLeftInsetPx,
                top = maxHeightPx - with(density) { 54.dp.toPx() },
                right = barStartX + barWidthPx - barRightInsetPx,
                bottom = maxHeightPx - with(density) { 6.dp.toPx() },
            )
            val measuredStart = measuredUrlPillRectInRoot
            val startRect = if (measuredStart.width > 10f && measuredStart.height > 10f) {
                measuredStart.translate(-dockStageOriginInRoot)
            } else {
                fallbackStartRect
            }
            val fallbackEndRect = Rect(
                left = (maxWidthPx - maxPanelWidthPx) / 2f + sideInsetSearchPx,
                top = maxHeightPx - searchDesiredHeightPx + searchPillTopOffsetPx,
                right = (maxWidthPx + maxPanelWidthPx) / 2f - sideInsetSearchPx,
                bottom = maxHeightPx - searchDesiredHeightPx + searchPillTopOffsetPx + pillHeightPx,
            )
            val measuredEnd = measuredSearchPillRectInRoot
            val endRect = if (measuredEnd.width > 10f && measuredEnd.height > 10f &&
                measuredEnd.top - dockStageOriginInRoot.y < fallbackStartRect.top - pillHeightPx * 0.5f
            ) {
                measuredEnd.translate(-dockStageOriginInRoot)
            } else {
                fallbackEndRect
            }
            val isDarkBridge = NaturalBlurDefaults.isSurfaceDark()
            val startTintBase = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                alpha = if (isDarkBridge) 0.24f else 0.34f,
            )
            val startTint = cachedBarSiteAccent?.let { accent ->
                lerpColor(startTintBase, accent.copy(alpha = if (isDarkBridge) 0.30f else 0.22f), 0.72f)
            } ?: startTintBase
            val endTint = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                alpha = if (isDarkBridge) 0.84f else 0.90f,
            )
            val bridgeOnSurface = MaterialTheme.colorScheme.onSurface
            val bridgeVariant = MaterialTheme.colorScheme.onSurfaceVariant
            val bridgeLabel = state.searchQuery.ifBlank { cachedBarDomainText }
            val bridgeIcon = when {
                isCustomGoogleActive &&
                    com.example.features.browser.GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(activeTab.url) ->
                    Icons.Rounded.Search
                cachedBarIsSecure -> Icons.Rounded.Lock
                else -> Icons.Rounded.Public
            }
            val bridgeStrokeColor = bridgeOnSurface.copy(
                alpha = if (isDarkBridge) 0.14f else 0.10f,
            )
            val bridgeStrokeWidthPx = with(density) { 0.8.dp.toPx() }
            val bridgeContentPadPx = with(density) { 14.dp.toPx() }
            val bridgeContentWidthPx = remember { floatArrayOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(30f),
            ) {
                Box(
                    modifier = Modifier
                        .offset {
                            val rawT = barSearchPillMorph.value
                            val left = startRect.left + (endRect.left - startRect.left) * rawT
                            val top = startRect.top + (endRect.top - startRect.top) * rawT
                            IntOffset(left.roundToInt(), top.roundToInt())
                        }
                        .then(
                            Modifier.graphicsLayer {
                                alpha = 1f
                            },
                        )
                        .clip(CircleShape)
                        .drawBehind {
                            val t = barSearchPillMorph.value.coerceIn(0f, 1f)
                            val fill = lerpColor(startTint, endTint, t)
                            val corner = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(color = fill, cornerRadius = corner)
                            drawRoundRect(
                                color = bridgeStrokeColor,
                                cornerRadius = corner,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = bridgeStrokeWidthPx),
                            )
                        }
                        .layout { measurable, constraints ->
                            val rawT = barSearchPillMorph.value
                            val curW = (startRect.width + (endRect.width - startRect.width) * rawT)
                                .roundToInt()
                                .coerceAtLeast(pillHeightPx.roundToInt())
                            val curH = pillHeightPx.roundToInt()
                            val placeable = measurable.measure(
                                androidx.compose.ui.unit.Constraints.fixed(curW, curH),
                            )
                            layout(curW, curH) {
                                placeable.placeRelative(0, 0)
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    bridgeContentWidthPx[0] = coords.size.width.toFloat()
                                }
                            }
                            .graphicsLayer {
                                val rawT = barSearchPillMorph.value
                                val t = rawT.coerceIn(0f, 1f)
                                val curW = startRect.width + (endRect.width - startRect.width) * rawT
                                val cw = bridgeContentWidthPx[0].coerceAtLeast(0f)
                                val centeredX = ((curW - cw) / 2f).coerceAtLeast(bridgeContentPadPx)
                                translationX = centeredX + (bridgeContentPadPx - centeredX) * t
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = bridgeIcon,
                                contentDescription = null,
                                tint = bridgeVariant,
                                modifier = Modifier
                                    .size(14.dp)
                                    .graphicsLayer {
                                        val t = barSearchPillMorph.value.coerceIn(0f, 1f)
                                        alpha = (1f - t * 1.8f).coerceIn(0f, 1f)
                                    },
                            )
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = bridgeOnSurface,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        val t = barSearchPillMorph.value.coerceIn(0f, 1f)
                                        alpha = ((t - 0.14f) * 1.6f).coerceIn(0f, 1f)
                                    },
                            )
                        }
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bridgeLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            ),
                            color = bridgeOnSurface.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSideShortcutButton(
    visible: Boolean,
    shortcut: HomeShortcut,
    tabsCount: Int,
    pinnedCount: Int,
    tabsPullProgress: Float,
    pinnedPullProgress: Float,
    settingsPullProgress: Float,
    bounceScale: Float,
    hapticsEnabled: Boolean,
    alignment: Alignment,
    testTag: String,
    onPositioned: (Rect) -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onQuickScrubStart: () -> Unit = {},
    onQuickScrubDeltaX: (Float) -> Unit = {},
    onQuickScrubEnd: (cancelled: Boolean) -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showUpdateDot: Boolean = false,
) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }

    val activePull = when (shortcut) {
        HomeShortcut.SETTINGS -> settingsPullProgress.coerceIn(0f, 1f)
        HomeShortcut.RECENT_TABS -> tabsPullProgress.coerceIn(0f, 1f)
        HomeShortcut.PINNED_TABS -> pinnedPullProgress.coerceIn(0f, 1f)
        else -> 0f
    }
    val maxAnyPull = maxOf(
        tabsPullProgress.coerceIn(0f, 1f),
        pinnedPullProgress.coerceIn(0f, 1f),
        settingsPullProgress.coerceIn(0f, 1f),
    )
    val otherPullHideT = if (activePull <= 0.002f) {
        (maxAnyPull * 2.8f).coerceIn(0f, 1f)
    } else {
        0f
    }

    val badgeCount = when (shortcut) {
        HomeShortcut.RECENT_TABS -> if (tabsCount > 1) tabsCount else 0
        HomeShortcut.PINNED_TABS -> pinnedCount
        else -> 0
    }

    val iconVector = when (shortcut) {
        HomeShortcut.SETTINGS -> Icons.Rounded.Settings
        HomeShortcut.RECENT_TABS -> Icons.Rounded.FolderCopy
        HomeShortcut.PINNED_TABS -> Icons.Rounded.PushPin
        HomeShortcut.BOOKMARKS -> Icons.Rounded.Bookmark
        HomeShortcut.DOWNLOADS -> Icons.Rounded.Download
        HomeShortcut.HISTORY -> Icons.Rounded.History
    }

    val cdText = when (shortcut) {
        HomeShortcut.SETTINGS -> stringResource(R.string.settings_title)
        HomeShortcut.RECENT_TABS -> stringResource(R.string.folders_cd)
        HomeShortcut.PINNED_TABS -> stringResource(R.string.pinned_tabs_cd)
        HomeShortcut.BOOKMARKS -> stringResource(R.string.bookmarks_title)
        HomeShortcut.DOWNLOADS -> stringResource(R.string.downloads_title)
        HomeShortcut.HISTORY -> stringResource(R.string.history_title)
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = EwMotion.enterTween(220)) + scaleIn(
            initialScale = 0.72f,
            animationSpec = EwMotion.SpatialSpringFloat,
        ),
        exit = fadeOut(animationSpec = EwMotion.exitTween(130)) + scaleOut(
            targetScale = 0.78f,
            animationSpec = EwMotion.exitTween(130),
        ),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached && visible) {
                        onPositioned(coords.boundsInRoot())
                    }
                }
                .graphicsLayer {
                    // Активная кнопка мгновенно отдаёт себя PullMorphSheet (та же позиция, 88x58, radius 29.dp, иконка 26.dp),
                    // а соседняя кнопка мягко уходит назад, повторяя поведение при нажатии на «+».
                    if (activePull > 0.002f) {
                        alpha = 0f
                        scaleX = bounceScale
                        scaleY = bounceScale
                    } else {
                        alpha = 1f - otherPullHideT
                        val hideScale = (1f - otherPullHideT * 0.22f) * bounceScale
                        scaleX = hideScale
                        scaleY = hideScale
                    }
                }
                .ewPressScale(interaction, pressedScale = 0.88f)
                .then(
                    when {
                        shortcut == HomeShortcut.RECENT_TABS -> Modifier
                            .tabsQuickScrubOrPullGesture(
                                hapticsEnabled = hapticsEnabled,
                                onTap = onClick,
                                onDragDelta = onDragDelta,
                                onDragEnd = onDragEnd,
                                onQuickScrubStart = onQuickScrubStart,
                                onQuickScrubDeltaX = onQuickScrubDeltaX,
                                onQuickScrubEnd = onQuickScrubEnd,
                            )
                            .semantics {
                                onClick {
                                    onClick()
                                    true
                                }
                            }
                        shortcut.supportsPullMorph -> Modifier
                            .pointerInput(shortcut) {
                                val velocityTracker = VelocityTracker()
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        velocityTracker.resetTracking()
                                        if (hapticsEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    },
                                    onDragEnd = { onDragEnd(velocityTracker.calculateVelocity().y) },
                                    onDragCancel = { onDragEnd(0f) },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        onDragDelta(dragAmount)
                                    },
                                )
                            }
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = onClick,
                            )
                        else -> Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick,
                        )
                    },
                )
                .testTag(testTag),
            contentAlignment = alignment,
        ) {
            val isDarkButtonSurface = NaturalBlurDefaults.isSurfaceDark()
            val buttonGlassTint = if (isDarkButtonSurface) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.44f)
            }
            val buttonPillShape = RoundedCornerShape(29.dp)
            NaturalBlurSurface(
                shape = buttonPillShape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = buttonGlassTint,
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
                        imageVector = iconVector,
                        contentDescription = cdText,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else if (showUpdateDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
