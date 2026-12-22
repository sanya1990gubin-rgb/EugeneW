package com.example.features.dock

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserUiState
import com.example.core.model.DockMode
import com.example.core.model.LibrarySection
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.features.browser.BrowserDockBarContent
import com.example.features.library.LibraryPanelContent
import com.example.features.search.SearchPanelContent
import com.example.features.settings.MenuPanelContent

/**
 * Единый морфирующийся нижний контейнер всего браузера EugeneW brauzer.
 * Кнопка "+" / док браузера плавно трансформируется в поиск, меню или библиотеку,
 * а при открытии вкладок док остаётся видимым, пока прямо из кнопки вкладок
 * над ним вырастает [com.example.features.tabs.TabsPullMorphOverlay].
 */
@Composable
fun MorphingDock(
    state: BrowserUiState,
    tabsPullProgress: Float,
    onTabsButtonPositioned: (Offset) -> Unit,
    onTabsDragDelta: (Float) -> Unit,
    onTabsDragEnd: () -> Unit,
    onOpenSearch: (prefillCurrentUrl: Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onNewTab: () -> Unit,
    onToggleTabs: () -> Unit,
    onOpenLibrary: (LibrarySection) -> Unit,
    onSelectLibrarySection: (LibrarySection) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onCycleTheme: () -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val mode = state.dockMode
    val activeTab = state.activeTab
    val pillInteraction = remember { MutableInteractionSource() }

    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 550f),
        label = "morphing_dock_drag",
    )

    LaunchedEffect(mode) {
        dragOffset = 0f
    }

    val transition = updateTransition(targetState = mode, label = "unified_dock_morph")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(bottom = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val maxPanelWidth = (maxWidth - 20.dp).coerceAtMost(580.dp)
        val maxPanelHeight = (maxHeight - 24.dp).coerceAtLeast(240.dp)

        val menuDesiredHeight = (if (activeTab.isHome) 354.dp else 432.dp)
            .coerceAtMost(maxPanelHeight)
        val searchDesiredHeight = maxPanelHeight.coerceAtMost(460.dp)
        val libraryDesiredHeight = maxPanelHeight.coerceAtMost(470.dp)

        val containerWidth by transition.animateDp(
            transitionSpec = { EwMotion.SpatialSpringDp },
            label = "dock_width",
        ) { target ->
            when (target) {
                DockMode.HOME_PLUS -> 88.dp
                DockMode.BROWSER_DOCK,
                DockMode.SEARCH,
                DockMode.TABS,
                DockMode.LIBRARY,
                DockMode.MENU,
                -> maxPanelWidth
            }
        }

        val containerHeight by transition.animateDp(
            transitionSpec = { EwMotion.SpatialHeightSpringDp },
            label = "dock_height",
        ) { target ->
            when (target) {
                DockMode.HOME_PLUS -> 58.dp
                DockMode.BROWSER_DOCK,
                DockMode.TABS,
                -> 60.dp
                DockMode.SEARCH -> searchDesiredHeight
                DockMode.LIBRARY -> libraryDesiredHeight
                DockMode.MENU -> menuDesiredHeight
            }
        }

        val cornerRadius by transition.animateDp(
            transitionSpec = { EwMotion.SpatialSpringDp },
            label = "dock_corner",
        ) { target ->
            when (target) {
                DockMode.HOME_PLUS -> 29.dp
                DockMode.BROWSER_DOCK,
                DockMode.TABS,
                -> 30.dp
                DockMode.SEARCH,
                DockMode.LIBRARY,
                DockMode.MENU,
                -> 32.dp
            }
        }

        val plusRotate by transition.animateFloat(
            transitionSpec = { EwMotion.SpatialSpringFloat },
            label = "plus_icon_rotate",
        ) { target ->
            if (target == DockMode.HOME_PLUS) 0f else 45f
        }

        val dragProgress = (animatedDragOffset / 240f).coerceIn(0f, 1f)

        val dismissDragModifier = if (mode.isExpanded) {
            Modifier.pointerInput(mode) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffset > 96f) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onDismiss()
                        } else {
                            dragOffset = 0f
                        }
                    },
                    onDragCancel = { dragOffset = 0f },
                    onVerticalDrag = { _, delta ->
                        dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                    },
                )
            }
        } else {
            Modifier
        }

        val containerModifier = Modifier
            .width(containerWidth)
            .height(containerHeight)
            .graphicsLayer {
                translationY = animatedDragOffset.coerceAtLeast(0f)
                val shrink = 1f - dragProgress * 0.045f
                scaleX = shrink
                scaleY = shrink
            }
            .then(
                when (mode) {
                    DockMode.HOME_PLUS -> Modifier
                        .minimumInteractiveComponentSize()
                        .ewPressScale(pillInteraction, pressedScale = 0.91f)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = null,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onOpenSearch(false)
                            },
                        )
                        .testTag("home_plus_pill_button")

                    DockMode.BROWSER_DOCK,
                    DockMode.TABS,
                    -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("browser_bottom_dock")

                    DockMode.SEARCH -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("expanded_search_panel")

                    DockMode.LIBRARY -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("library_sheet")

                    DockMode.MENU -> Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("browser_menu_sheet")
                },
            )

        NaturalBlurSurface(
            shape = RoundedCornerShape(cornerRadius),
            elevation = NaturalBlurElevation.Primary,
            modifier = containerModifier,
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val enter = fadeIn(animationSpec = tween(durationMillis = 190, delayMillis = 45)) +
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = EwMotion.SpatialSpringFloat,
                        )
                    val exit = fadeOut(animationSpec = tween(durationMillis = 120)) +
                        scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(durationMillis = 120),
                        )
                    enter.togetherWith(exit)
                },
                label = "dock_mode_content",
                modifier = Modifier.fillMaxSize(),
            ) { currentMode ->
                when (currentMode) {
                    DockMode.HOME_PLUS -> {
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

                    DockMode.BROWSER_DOCK,
                    DockMode.TABS,
                    -> {
                        BrowserDockBarContent(
                            tab = activeTab,
                            tabsCount = state.tabs.size,
                            tabsPullProgress = tabsPullProgress,
                            onTabsButtonPositioned = onTabsButtonPositioned,
                            onTabsDragDelta = onTabsDragDelta,
                            onTabsDragEnd = onTabsDragEnd,
                            onBack = onBack,
                            onUrlBarClick = { onOpenSearch(true) },
                            onTabsClick = onToggleTabs,
                            onMenuClick = onOpenMenu,
                        )
                    }

                    DockMode.SEARCH -> {
                        SearchPanelContent(
                            query = state.searchQuery,
                            tabsCount = state.tabs.size,
                            history = state.history,
                            bookmarks = state.bookmarks,
                            searchEngine = state.searchEngine,
                            themeMode = state.themeMode,
                            dragHandleModifier = dismissDragModifier,
                            onQueryChange = onQueryChange,
                            onSubmit = onSubmitSearch,
                            onNewTab = onNewTab,
                            onOpenTabs = onToggleTabs,
                            onOpenBookmarks = { onOpenLibrary(LibrarySection.BOOKMARKS) },
                            onOpenHistory = { onOpenLibrary(LibrarySection.HISTORY) },
                            onCycleTheme = onCycleTheme,
                        )
                    }

                    DockMode.LIBRARY -> {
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
                        )
                    }

                    DockMode.MENU -> {
                        MenuPanelContent(
                            tab = activeTab,
                            isBookmarked = state.isCurrentUrlBookmarked,
                            themeMode = state.themeMode,
                            searchEngine = state.searchEngine,
                            dragHandleModifier = dismissDragModifier,
                            onBack = onBack,
                            onForward = onForward,
                            onReloadOrStop = onReloadOrStop,
                            onHome = onHome,
                            onNewTab = onNewTab,
                            onToggleBookmark = onToggleBookmark,
                            onToggleDesktopMode = onToggleDesktopMode,
                            onOpenBookmarks = { onOpenLibrary(LibrarySection.BOOKMARKS) },
                            onOpenHistory = { onOpenLibrary(LibrarySection.HISTORY) },
                            onSelectTheme = onSelectTheme,
                            onSelectSearchEngine = onSelectSearchEngine,
                            onDismiss = onDismiss,
                        )
                    }
                }
            }
        }
    }
}
