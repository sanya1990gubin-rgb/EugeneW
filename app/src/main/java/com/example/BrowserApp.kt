package com.example

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.blur.NaturalBlurHost
import com.example.core.model.ActiveSheet
import com.example.core.motion.EwMotion
import com.example.engine.ChromiumWebViewPool
import com.example.features.browser.BrowserScreen
import com.example.features.dock.MorphingDock
import com.example.features.home.InteractiveLogoCanvas
import com.example.features.tabs.TabsPullMorphOverlay
import kotlinx.coroutines.launch

@Composable
fun BrowserApp(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingCommand by viewModel.pendingCommand.collectAsStateWithLifecycle()
    val favicons by viewModel.favicons.collectAsStateWithLifecycle()
    val activeTab = state.activeTab

    val webViewPool = remember(viewModel) { ChromiumWebViewPool(callbacks = viewModel) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Живой прогресс вытягивания кнопки вкладок (0f = закрыто, 1f = прямоугольник над доком)
    val tabsPullProgress = remember { Animatable(0f) }
    var tabsButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastTabsDragDelta by remember { mutableFloatStateOf(0f) }
    val expandTravelPx = with(density) { 260.dp.toPx().coerceAtLeast(180f) }

    LaunchedEffect(state.isTabsOverlayOpen) {
        val target = if (state.isTabsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(tabsPullProgress.value - target) > 0.01f) {
            tabsPullProgress.animateTo(target, EwMotion.SpatialSpringFloat)
        }
    }

    val handleTabsDragDelta: (Float) -> Unit = { dragAmount ->
        lastTabsDragDelta = dragAmount
        scope.launch {
            val next = (tabsPullProgress.value - dragAmount / expandTravelPx).coerceIn(0f, 1.12f)
            tabsPullProgress.snapTo(next)
        }
    }

    val handleTabsDragEnd: () -> Unit = {
        val shouldOpen = when {
            lastTabsDragDelta < -5f -> true
            lastTabsDragDelta > 5f -> false
            else -> tabsPullProgress.value >= 0.30f
        }
        lastTabsDragDelta = 0f
        if (shouldOpen) {
            viewModel.openSheet(ActiveSheet.TABS)
            scope.launch {
                tabsPullProgress.animateTo(1f, EwMotion.SpatialSpringFloat)
            }
        } else {
            if (state.isTabsOverlayOpen) {
                viewModel.dismissOverlays()
            }
            scope.launch {
                tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat)
            }
        }
    }

    val handleToggleTabs: () -> Unit = {
        if (state.isTabsOverlayOpen || tabsPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            viewModel.openSheet(ActiveSheet.TABS)
        }
    }

    DisposableEffect(webViewPool) {
        onDispose { webViewPool.destroyAll() }
    }

    // Системная кнопка "Назад": сначала закрывает вкладки/док, затем идёт назад в WebView
    BackHandler(enabled = state.isAnyOverlayOpen || tabsPullProgress.value > 0.05f || (!activeTab.isHome && activeTab.canGoBack)) {
        when {
            state.isAnyOverlayOpen || tabsPullProgress.value > 0.05f -> {
                viewModel.dismissOverlays()
                scope.launch { tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat) }
            }
            !activeTab.isHome && activeTab.canGoBack -> viewModel.goBack()
        }
    }

    NaturalBlurHost(
        isOverlayActive = state.isAnyOverlayOpen,
        externalBlurProgress = tabsPullProgress.value,
        onDismissOverlay = {
            viewModel.dismissOverlays()
            scope.launch { tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat) }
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
                        pool = webViewPool,
                        pendingCommand = pendingCommand,
                        onCommandHandled = viewModel::onCommandHandled,
                        onRetry = viewModel::reloadOrStop,
                    )
                }
            }
        },
        overlayContent = {
            // Прямоугольник папок-вкладок, морфирующийся прямо из кнопки вкладок над доком
            TabsPullMorphOverlay(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                favicons = favicons,
                progress = tabsPullProgress.value,
                tabsButtonCenterInRoot = tabsButtonCenterInRoot,
                onDragDelta = handleTabsDragDelta,
                onDragEnd = handleTabsDragEnd,
                onSelectTab = { tabId ->
                    viewModel.selectTab(tabId)
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat) }
                },
                onCloseTab = viewModel::closeTab,
                onNewTab = {
                    viewModel.createNewTab()
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat) }
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.SpatialSpringFloat) }
                },
            )

            // Единый нижний док (остаётся на месте, пока над ним раскрываются вкладки)
            MorphingDock(
                state = state,
                tabsPullProgress = tabsPullProgress.value,
                onTabsButtonPositioned = { center -> tabsButtonCenterInRoot = center },
                onTabsDragDelta = handleTabsDragDelta,
                onTabsDragEnd = handleTabsDragEnd,
                onOpenSearch = { prefill -> viewModel.openSearch(prefillCurrentUrl = prefill) },
                onQueryChange = viewModel::updateSearchQuery,
                onSubmitSearch = { input -> viewModel.submitSearch(rawInput = input) },
                onNewTab = viewModel::createNewTab,
                onToggleTabs = handleToggleTabs,
                onOpenLibrary = { section -> viewModel.openSheet(ActiveSheet.LIBRARY, section) },
                onSelectLibrarySection = viewModel::selectLibrarySection,
                onDeleteBookmark = viewModel::deleteBookmark,
                onDeleteHistoryItem = viewModel::deleteHistoryItem,
                onClearHistory = viewModel::clearHistory,
                onOpenMenu = { viewModel.openSheet(ActiveSheet.MENU) },
                onBack = viewModel::goBack,
                onForward = viewModel::goForward,
                onReloadOrStop = viewModel::reloadOrStop,
                onHome = viewModel::goHome,
                onToggleBookmark = viewModel::toggleBookmark,
                onToggleDesktopMode = viewModel::toggleDesktopMode,
                onSelectTheme = viewModel::setThemeMode,
                onCycleTheme = viewModel::cycleThemeQuick,
                onSelectSearchEngine = viewModel::setSearchEngine,
                onDismiss = viewModel::dismissOverlays,
            )
        },
    )
}
