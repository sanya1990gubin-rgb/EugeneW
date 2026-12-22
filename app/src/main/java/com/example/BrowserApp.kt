package com.example

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurHost
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.ActiveSheet
import com.example.core.model.DockPinState
import com.example.core.model.HomeShortcut
import com.example.core.model.LibrarySection
import com.example.core.model.TutorialStep
import com.example.core.motion.EwMotion
import com.example.core.security.BrowserSecurity
import com.example.engine.ChromiumWebViewPool
import com.example.features.browser.BrowserScreen
import com.example.features.dock.MorphingDock
import com.example.features.effects.FavoriteFlyEvent
import com.example.features.effects.FavoriteWaveFlyOverlay
import com.example.features.home.InteractiveLogoCanvas
import com.example.features.settings.DefaultBrowserHelper
import com.example.features.settings.DefaultBrowserPromptDialog
import com.example.features.settings.SettingsPullMorphOverlay
import com.example.features.tabs.TabsPullMorphOverlay
import com.example.features.tutorial.InteractiveTutorialOverlay
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun BrowserApp(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingCommand by viewModel.pendingCommand.collectAsStateWithLifecycle()
    val favicons by viewModel.favicons.collectAsStateWithLifecycle()
    val activeTab = state.activeTab
    val context = LocalContext.current
    val view = LocalView.current

    val webViewPool = remember(viewModel) { ChromiumWebViewPool(callbacks = viewModel) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var dockPinState by remember { mutableStateOf(DockPinState.BAR) }

    LaunchedEffect(activeTab.isHome, state.isAnyOverlayOpen) {
        if (activeTab.isHome || state.isAnyOverlayOpen) {
            dockPinState = DockPinState.BAR
        }
    }

    // Координаты и прогресс живого морфинга нижней полосы поиска → открытая строка поиска
    var compactUrlPillBounds by remember { mutableStateOf(Rect.Zero) }
    var expandedSearchPillBounds by remember { mutableStateOf(Rect.Zero) }
    val searchMorphProgress = remember { Animatable(0f) }
    var isSiteSearchMorphActive by remember { mutableStateOf(false) }

    LaunchedEffect(state.isSearchExpanded, activeTab.isHome) {
        if (!activeTab.isHome && compactUrlPillBounds != Rect.Zero) {
            val target = if (state.isSearchExpanded) 1f else 0f
            if (kotlin.math.abs(searchMorphProgress.value - target) > 0.01f) {
                isSiteSearchMorphActive = true
                searchMorphProgress.animateTo(target, EwMotion.SpatialSpringFloat)
                isSiteSearchMorphActive = false
            }
        } else {
            isSiteSearchMorphActive = false
            searchMorphProgress.snapTo(if (state.isSearchExpanded) 1f else 0f)
        }
    }

    // Прогресс вытягивания кнопки НЕДАВНИХ вкладок
    val tabsPullProgress = remember { Animatable(0f) }
    var tabsButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var openingTabsTabId by remember { mutableStateOf<String?>(null) }
    val openingTabsProgress = remember { Animatable(0f) }

    // Прогресс вытягивания кнопки ЗАКРЕПЛЁННЫХ вкладок
    val pinnedPullProgress = remember { Animatable(0f) }
    var pinnedButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var openingPinnedTabId by remember { mutableStateOf<String?>(null) }
    val openingPinnedProgress = remember { Animatable(0f) }

    // Прогресс вытягивания кнопки НАСТРОЕК
    val settingsPullProgress = remember { Animatable(0f) }
    var settingsButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultBrowserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.checkDefaultBrowserStatus(DefaultBrowserHelper.isDefaultBrowser(context))
    }

    // Учёт активного времени в приложении (1 раз в секунду, только на переднем плане)
    LaunchedEffect(lifecycleOwner, context) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.checkDefaultBrowserStatus(DefaultBrowserHelper.isDefaultBrowser(context))
            while (true) {
                delay(1000L)
                viewModel.recordForegroundSecond(DefaultBrowserHelper.isDefaultBrowser(context))
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkDefaultBrowserStatus(DefaultBrowserHelper.isDefaultBrowser(context))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Границы кнопок главного экрана для прожектора туториала
    var plusButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var settingsButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var tabsButtonBounds by remember { mutableStateOf(Rect.Zero) }

    // Волна-вспышка и перелёт экрана в кнопку недавних при нажатии на кнопку избранного
    var favoriteFlyEvent by remember { mutableStateOf<FavoriteFlyEvent?>(null) }
    val tabsButtonBounce = remember { Animatable(1f) }

    val expandTravelPx = with(density) { 270.dp.toPx().coerceAtLeast(190f) }

    LaunchedEffect(state.isTabsOverlayOpen) {
        val target = if (state.isTabsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(tabsPullProgress.value - target) > 0.01f) {
            val spec = if (target == 1f) EwMotion.PullMorphOpenSpring else EwMotion.PullMorphCloseSpring
            tabsPullProgress.animateTo(target, spec)
        }
    }

    LaunchedEffect(state.isPinnedTabsOverlayOpen) {
        val target = if (state.isPinnedTabsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(pinnedPullProgress.value - target) > 0.01f) {
            val spec = if (target == 1f) EwMotion.PullMorphOpenSpring else EwMotion.PullMorphCloseSpring
            pinnedPullProgress.animateTo(target, spec)
        }
    }

    LaunchedEffect(state.isSettingsOverlayOpen) {
        val target = if (state.isSettingsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(settingsPullProgress.value - target) > 0.01f) {
            val spec = if (target == 1f) EwMotion.PullMorphOpenSpring else EwMotion.PullMorphCloseSpring
            settingsPullProgress.animateTo(target, spec)
        }
    }

    val settlePullSheet: (Animatable<Float, *>, Float, ActiveSheet, Boolean) -> Unit = { anim, velocityY, sheet, isOpen ->
        val shouldOpen = when {
            velocityY < -420f -> true
            velocityY > 420f -> false
            else -> anim.value >= 0.30f
        }
        val springSpec = if (shouldOpen) EwMotion.PullMorphOpenSpring else EwMotion.PullMorphCloseSpring
        if (shouldOpen) {
            viewModel.openSheet(sheet)
            scope.launch { anim.animateTo(1f, springSpec) }
        } else {
            if (isOpen) viewModel.dismissOverlays()
            scope.launch { anim.animateTo(0f, springSpec) }
        }
    }

    val handleTabsDragDelta: (Float) -> Unit = { dragAmount ->
        scope.launch {
            val next = (tabsPullProgress.value - dragAmount / expandTravelPx).coerceIn(0f, 1.18f)
            tabsPullProgress.snapTo(next)
        }
    }

    val handleTabsDragEnd: (Float) -> Unit = { velocityY ->
        settlePullSheet(tabsPullProgress, velocityY, ActiveSheet.TABS, state.isTabsOverlayOpen)
    }

    val handlePinnedDragDelta: (Float) -> Unit = { dragAmount ->
        scope.launch {
            val next = (pinnedPullProgress.value - dragAmount / expandTravelPx).coerceIn(0f, 1.18f)
            pinnedPullProgress.snapTo(next)
        }
    }

    val handlePinnedDragEnd: (Float) -> Unit = { velocityY ->
        settlePullSheet(pinnedPullProgress, velocityY, ActiveSheet.PINNED_TABS, state.isPinnedTabsOverlayOpen)
    }

    val handleSettingsDragDelta: (Float) -> Unit = { dragAmount ->
        scope.launch {
            val next = (settingsPullProgress.value - dragAmount / expandTravelPx).coerceIn(0f, 1.18f)
            settingsPullProgress.snapTo(next)
        }
    }

    val handleSettingsDragEnd: (Float) -> Unit = { velocityY ->
        settlePullSheet(settingsPullProgress, velocityY, ActiveSheet.SETTINGS, state.isSettingsOverlayOpen)
    }

    val handleToggleTabs: () -> Unit = {
        if (state.isTabsOverlayOpen || tabsPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            viewModel.openSheet(ActiveSheet.TABS)
        }
    }

    val handleTogglePinnedTabs: () -> Unit = {
        if (state.isPinnedTabsOverlayOpen || pinnedPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            viewModel.openSheet(ActiveSheet.PINNED_TABS)
        }
    }

    val handleToggleSettings: () -> Unit = {
        if (state.isSettingsOverlayOpen || settingsPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            viewModel.openSheet(ActiveSheet.SETTINGS)
        }
    }

    val addedMsg = context.getString(R.string.added_to_favorites)
    val handleFavoriteButtonClick: (Offset) -> Unit = { origin ->
        if (activeTab.isHome) {
            favoriteFlyEvent = FavoriteFlyEvent(
                originInRoot = origin,
                targetInRoot = tabsButtonCenterInRoot,
                snapshot = null,
                favicon = null,
                domain = "",
                title = "",
                includeWindowFly = false,
            )
            viewModel.openSheet(ActiveSheet.LIBRARY, LibrarySection.BOOKMARKS)
        } else {
            val snapshot = webViewPool.captureSnapshot(activeTab.id)
            viewModel.addCurrentToBookmarks()
            Toast.makeText(context, addedMsg, Toast.LENGTH_SHORT).show()
            viewModel.dismissOverlays()
            favoriteFlyEvent = FavoriteFlyEvent(
                originInRoot = origin,
                targetInRoot = tabsButtonCenterInRoot,
                snapshot = snapshot,
                favicon = favicons[activeTab.id],
                domain = activeTab.displayDomain,
                title = activeTab.title,
                includeWindowFly = true,
            )
        }
    }

    DisposableEffect(webViewPool) {
        onDispose { webViewPool.destroyAll() }
    }

    val anyOverlayOrPull = state.isAnyOverlayOpen ||
        tabsPullProgress.value > 0.05f ||
        pinnedPullProgress.value > 0.05f ||
        settingsPullProgress.value > 0.05f

    val isModalTutorial = state.tutorialStep == TutorialStep.WELCOME ||
        state.tutorialStep == TutorialStep.GESTURE_TIPS ||
        state.tutorialStep == TutorialStep.FINISH_TELEGRAM

    BackHandler(enabled = anyOverlayOrPull || isModalTutorial || (!activeTab.isHome && activeTab.canGoBack)) {
        when {
            anyOverlayOrPull -> {
                viewModel.dismissOverlays()
                scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            }
            isModalTutorial -> viewModel.completeTutorial()
            !activeTab.isHome && activeTab.canGoBack -> viewModel.goBack()
        }
    }

    val showDefaultBrowserPrompt = state.defaultBrowserPromptPending && state.tutorialStep == null

    val maxPullBlur = maxOf(
        tabsPullProgress.value,
        pinnedPullProgress.value,
        settingsPullProgress.value,
    )
    val showMorphingUrlPill = isSiteSearchMorphActive && compactUrlPillBounds != Rect.Zero

    NaturalBlurHost(
        isOverlayActive = state.isAnyOverlayOpen || showDefaultBrowserPrompt,
        externalBlurProgress = maxPullBlur,
        blurEnabled = !state.settings.lowEndDeviceMode,
        onDismissOverlay = {
            if (showDefaultBrowserPrompt) return@NaturalBlurHost
            viewModel.dismissOverlays()
            scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
        },
        captureForPills = activeTab.isHome,
        modifier = modifier.fillMaxSize(),
        content = {
            AnimatedContent(
                targetState = activeTab.isHome,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.96f, animationSpec = EwMotion.SpatialSpringFloat))
                        .togetherWith(fadeOut() + scaleOut(targetScale = 0.97f))
                },
                label = "home_browser_transition",
            ) { isHome ->
                if (isHome) {
                    InteractiveLogoCanvas()
                } else {
                    BrowserScreen(
                        tab = activeTab,
                        settings = state.settings,
                        pool = webViewPool,
                        pendingCommand = pendingCommand,
                        onCommandHandled = viewModel::onCommandHandled,
                        onRetry = viewModel::reloadOrStop,
                        isDockVisible = dockPinState == DockPinState.BAR,
                    )
                }
            }
        },
        overlayContent = {
            // Прямоугольник НЕДАВНИХ папок-вкладок
            TabsPullMorphOverlay(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                favicons = favicons,
                progress = tabsPullProgress.value,
                tabsButtonCenterInRoot = tabsButtonCenterInRoot,
                isPinnedMode = false,
                immersiveCardsEnabled = state.settings.immersiveCardsEnabled,
                hapticsEnabled = state.settings.hapticsEnabled,
                openingTabId = openingTabsTabId,
                openingProgress = openingTabsProgress.value,
                onDragDelta = handleTabsDragDelta,
                onDragEnd = handleTabsDragEnd,
                onSelectTab = { tabId ->
                    if (openingTabsTabId != null) return@TabsPullMorphOverlay
                    openingTabsTabId = tabId
                    viewModel.selectTab(tabId, dismiss = false)
                    scope.launch {
                        openingTabsProgress.snapTo(0f)
                        openingTabsProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                        )
                        viewModel.dismissOverlays()
                        tabsPullProgress.snapTo(0f)
                        openingTabsTabId = null
                        openingTabsProgress.snapTo(0f)
                    }
                },
                onTogglePinTab = viewModel::togglePinTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = {
                    viewModel.createNewTab()
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
            )

            // Прямоугольник ЗАКРЕПЛЁННЫХ вкладок
            TabsPullMorphOverlay(
                tabs = state.pinnedTabs,
                activeTabId = state.activeTabId,
                favicons = favicons,
                progress = pinnedPullProgress.value,
                tabsButtonCenterInRoot = pinnedButtonCenterInRoot,
                isPinnedMode = true,
                immersiveCardsEnabled = state.settings.immersiveCardsEnabled,
                hapticsEnabled = state.settings.hapticsEnabled,
                openingTabId = openingPinnedTabId,
                openingProgress = openingPinnedProgress.value,
                onDragDelta = handlePinnedDragDelta,
                onDragEnd = handlePinnedDragEnd,
                onSelectTab = { tabId ->
                    if (openingPinnedTabId != null) return@TabsPullMorphOverlay
                    openingPinnedTabId = tabId
                    viewModel.selectTab(tabId, dismiss = false)
                    scope.launch {
                        openingPinnedProgress.snapTo(0f)
                        openingPinnedProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                        )
                        viewModel.dismissOverlays()
                        pinnedPullProgress.snapTo(0f)
                        openingPinnedTabId = null
                        openingPinnedProgress.snapTo(0f)
                    }
                },
                onTogglePinTab = viewModel::togglePinTab,
                onCloseTab = viewModel::closeTab,
                onNewTab = {
                    viewModel.createNewTab()
                    scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
            )

            // Вытягиваемое меню НАСТРОЕК (открывается свайпом вверх, как недавние вкладки)
            val settingsFallbackAlign = when {
                !activeTab.isHome -> Alignment.CenterHorizontally
                state.settings.homeLeftButton == HomeShortcut.SETTINGS -> Alignment.Start
                state.settings.homeRightButton == HomeShortcut.SETTINGS -> Alignment.End
                else -> Alignment.CenterHorizontally
            }
            SettingsPullMorphOverlay(
                settings = state.settings,
                progress = settingsPullProgress.value,
                buttonCenterInRoot = if (activeTab.isHome) settingsButtonCenterInRoot else Offset.Zero,
                fallbackAlignment = settingsFallbackAlign,
                onDragDelta = handleSettingsDragDelta,
                onDragEnd = handleSettingsDragEnd,
                onUpdateSettings = viewModel::updateSettings,
                onSelectTranslateLanguage = viewModel::setTranslateLanguage,
                onClearSiteData = viewModel::clearSiteData,
                onReplayTutorial = {
                    scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                    viewModel.replayTutorial()
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
            )

            // Единый нижний док + персонализируемые кнопки главного экрана
            MorphingDock(
                state = state,
                dockPinState = dockPinState,
                isTabsOverlayOpen = state.isTabsOverlayOpen ||
                    state.isPinnedTabsOverlayOpen ||
                    state.isSettingsOverlayOpen ||
                    tabsPullProgress.value > 0.05f ||
                    pinnedPullProgress.value > 0.05f ||
                    settingsPullProgress.value > 0.05f,
                tabsPullProgress = tabsPullProgress.value,
                pinnedPullProgress = pinnedPullProgress.value,
                settingsPullProgress = settingsPullProgress.value,
                tabsButtonBounceScale = tabsButtonBounce.value,
                urlPillAlpha = if (showMorphingUrlPill) 0f else 1f,
                searchPillAlpha = if (showMorphingUrlPill) 0f else 1f,
                onUrlPillBoundsChanged = { bounds -> compactUrlPillBounds = bounds },
                onSearchPillBoundsChanged = { bounds -> expandedSearchPillBounds = bounds },
                onPlusButtonBoundsChanged = { bounds -> plusButtonBounds = bounds },
                onDockPinStateChange = { dockPinState = it },
                onTabsButtonPositioned = { center -> tabsButtonCenterInRoot = center },
                onPinnedButtonPositioned = { center -> pinnedButtonCenterInRoot = center },
                onSettingsButtonPositioned = { center -> settingsButtonCenterInRoot = center },
                onTabsButtonBoundsChanged = { bounds -> tabsButtonBounds = bounds },
                onSettingsButtonBoundsChanged = { bounds -> settingsButtonBounds = bounds },
                onTabsDragDelta = handleTabsDragDelta,
                onTabsDragEnd = handleTabsDragEnd,
                onPinnedDragDelta = handlePinnedDragDelta,
                onPinnedDragEnd = handlePinnedDragEnd,
                onSettingsDragDelta = handleSettingsDragDelta,
                onSettingsDragEnd = handleSettingsDragEnd,
                onOpenSearch = { prefill -> viewModel.openSearch(prefillCurrentUrl = prefill) },
                onQueryChange = viewModel::updateSearchQuery,
                onSubmitSearch = { input -> viewModel.submitSearch(rawInput = input) },
                onFavoriteButtonClick = handleFavoriteButtonClick,
                onNewTab = viewModel::createNewTab,
                onToggleTabs = handleToggleTabs,
                onTogglePinnedTabs = handleTogglePinnedTabs,
                onTogglePinCurrentTab = { viewModel.togglePinTab(activeTab.id) },
                onOpenLibrary = { section -> viewModel.openSheet(ActiveSheet.LIBRARY, section) },
                onSelectLibrarySection = viewModel::selectLibrarySection,
                onOpenDownloads = { viewModel.openSheet(ActiveSheet.DOWNLOADS) },
                onOpenSettings = handleToggleSettings,
                onDeleteBookmark = viewModel::deleteBookmark,
                onDeleteHistoryItem = viewModel::deleteHistoryItem,
                onClearHistory = viewModel::clearHistory,
                onDeleteDownload = viewModel::deleteDownloadItem,
                onClearDownloads = viewModel::clearDownloads,
                onClearSiteData = viewModel::clearSiteData,
                onOpenMenu = { viewModel.openSheet(ActiveSheet.MENU) },
                onBack = viewModel::goBack,
                onForward = viewModel::goForward,
                onReloadOrStop = viewModel::reloadOrStop,
                onHome = viewModel::goHome,
                onToggleBookmark = viewModel::toggleBookmark,
                onToggleDesktopMode = viewModel::toggleDesktopMode,
                onTranslatePage = viewModel::translateCurrentPage,
                onSelectTheme = viewModel::setThemeMode,
                onCycleTheme = viewModel::cycleThemeQuick,
                onSelectSearchEngine = viewModel::setSearchEngine,
                onSelectTranslateLanguage = viewModel::setTranslateLanguage,
                onUpdateSettings = viewModel::updateSettings,
                onDismiss = viewModel::dismissOverlays,
            )

            // Летящая морфирующаяся пилюля строки поиска (из нижнего дока в верх открытого поиска и обратно)
            if (showMorphingUrlPill) {
                val p = searchMorphProgress.value.coerceIn(0f, 1f)
                val targetRect = if (expandedSearchPillBounds != Rect.Zero) {
                    expandedSearchPillBounds
                } else {
                    val estHeightPx = with(density) { 54.dp.toPx() }
                    val estTopPx = (compactUrlPillBounds.top - with(density) { 386.dp.toPx() }).coerceAtLeast(with(density) { 64.dp.toPx() })
                    val estLeftPx = with(density) { 20.dp.toPx() }
                    val estRightPx = (compactUrlPillBounds.right + with(density) { 100.dp.toPx() }).coerceAtLeast(estLeftPx + estHeightPx)
                    Rect(estLeftPx, estTopPx, estRightPx, estTopPx + estHeightPx)
                }

                val curLeft = lerp(compactUrlPillBounds.left, targetRect.left, p)
                val curTop = lerp(compactUrlPillBounds.top, targetRect.top, p)
                val curWidth = lerp(compactUrlPillBounds.width, targetRect.width, p).coerceAtLeast(48f)
                val curHeight = lerp(compactUrlPillBounds.height, targetRect.height, p).coerceAtLeast(44f)

                val curWidthDp = with(density) { curWidth.toDp() }
                val curHeightDp = with(density) { curHeight.toDp() }

                NaturalBlurSurface(
                    shape = EwShapes.Pill,
                    elevation = NaturalBlurElevation.Nested,
                    modifier = Modifier
                        .offset { IntOffset(curLeft.roundToInt(), curTop.roundToInt()) }
                        .width(curWidthDp)
                        .height(curHeightDp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Компактное содержимое (иконка безопасности + домен) плавно уходит
                        Row(
                            modifier = Modifier.graphicsLayer { alpha = (1f - p * 1.45f).coerceIn(0f, 1f) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (activeTab.isSecure) Icons.Rounded.Lock else Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeTab.displayDomain.ifBlank { stringResource(R.string.search_placeholder) },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // Расширенное содержимое (лупа + запрос/плейсхолдер) плавно появляется
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = ((p - 0.32f) * 1.5f).coerceIn(0f, 1f) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = state.searchQuery.ifBlank { stringResource(R.string.search_placeholder) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface.copy(
                                    alpha = if (state.searchQuery.isBlank()) 0.65f else 0.95f,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Полноэкранная волна-вспышка и перелёт окна в кнопку недавних
            FavoriteWaveFlyOverlay(
                event = favoriteFlyEvent,
                onLandingBounce = {
                    if (state.settings.hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    scope.launch {
                        tabsButtonBounce.snapTo(1.26f)
                        tabsButtonBounce.animateTo(1f, EwMotion.BounceSpringFloat)
                    }
                },
                onFinished = {
                    favoriteFlyEvent = null
                },
            )

            // Интерактивный туториал при первом запуске (реальные нажатия и свайпы по интерфейсу)
            InteractiveTutorialOverlay(
                step = state.tutorialStep,
                plusButtonBounds = if (activeTab.isHome) plusButtonBounds else Rect.Zero,
                settingsButtonBounds = if (activeTab.isHome) settingsButtonBounds else Rect.Zero,
                tabsButtonBounds = if (activeTab.isHome) tabsButtonBounds else Rect.Zero,
                hapticsEnabled = state.settings.hapticsEnabled,
                onNextStep = viewModel::advanceTutorial,
                onSkip = viewModel::completeTutorial,
                onFinish = viewModel::completeTutorial,
                onOpenTelegramUrl = { rawUrl ->
                    val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, httpsOnly = true)
                    if (safeUrl != null) {
                        viewModel.completeTutorial()
                        val external = BrowserSecurity.buildSafeExternalIntent(android.net.Uri.parse(safeUrl))
                        try {
                            if (external != null) {
                                context.startActivity(external)
                            } else {
                                viewModel.openExternalUrl(safeUrl)
                            }
                        } catch (_: Exception) {
                            viewModel.openExternalUrl(safeUrl)
                        }
                    }
                },
            )

            // Окно с предложением выбрать EugeneW браузером по умолчанию (после 10 мин использования)
            DefaultBrowserPromptDialog(
                visible = showDefaultBrowserPrompt,
                hapticsEnabled = state.settings.hapticsEnabled,
                onSelectDefaultBrowser = {
                    val intent = DefaultBrowserHelper.createDefaultBrowserChooserIntent(context)
                    if (intent != null) {
                        try {
                            defaultBrowserLauncher.launch(intent)
                        } catch (_: Exception) {
                            try {
                                defaultBrowserLauncher.launch(DefaultBrowserHelper.createFallbackSettingsIntent())
                            } catch (_: Exception) {
                            }
                        }
                    }
                },
                onDismiss = viewModel::dismissDefaultBrowserPrompt,
            )
        },
    )
}
