package com.example

import android.net.Uri
import android.view.HapticFeedbackConstants
import android.webkit.ValueCallback
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.core.data.AppUpdateChecker
import com.example.core.model.ActiveSheet
import com.example.core.model.DockPinState
import com.example.core.model.HomeShortcut
import com.example.core.model.LibrarySection
import com.example.core.model.TutorialStep
import com.example.core.motion.EwMotion
import com.example.core.permissions.BrowserPermissionType
import com.example.core.permissions.BrowserPermissionsHelper
import com.example.core.security.BrowserSecurity
import com.example.core.sensors.LocalDepthParallax
import com.example.core.sensors.rememberFaceDepthTracker
import com.example.engine.ChromiumWebViewPool
import com.example.engine.WebFileChooserRequest
import com.example.features.browser.BrowserScreen
import com.example.features.browser.CustomFilePickerOverlay
import com.example.features.dock.MorphingDock
import com.example.features.effects.FavoriteFlyEvent
import com.example.features.effects.FavoriteWaveFlyOverlay
import com.example.features.home.InteractiveLogoCanvas
import com.example.features.settings.DefaultBrowserHelper
import com.example.features.settings.DefaultBrowserPromptDialog
import com.example.features.settings.PermissionsPromptDialog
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

    var activeFileChooserRequest by remember { mutableStateOf<WebFileChooserRequest?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    var permissionStatuses by remember {
        mutableStateOf(BrowserPermissionsHelper.snapshotStatuses(context))
    }
    var pendingPermissionType by remember { mutableStateOf<BrowserPermissionType?>(null) }
    var pendingEnableFaceParallax by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val requestedType = pendingPermissionType
        val enableFaceDepthAfterGrant = pendingEnableFaceParallax
        pendingPermissionType = null
        pendingEnableFaceParallax = false
        permissionStatuses = BrowserPermissionsHelper.snapshotStatuses(context)
        if (granted && requestedType != null) {
            when (requestedType) {
                BrowserPermissionType.CAMERA -> viewModel.updateSettings {
                    it.copy(
                        allowSiteCamera = true,
                        faceDepthParallaxEnabled = if (enableFaceDepthAfterGrant) true else it.faceDepthParallaxEnabled,
                    )
                }
                BrowserPermissionType.MICROPHONE -> viewModel.updateSettings { it.copy(allowSiteMic = true) }
                BrowserPermissionType.LOCATION -> viewModel.updateSettings { it.copy(allowSiteLocation = true) }
                else -> {}
            }
        }
    }

    val handleRequestPermission: (BrowserPermissionType) -> Unit = { type ->
        val perm = type.androidPermission
        if (perm != null) {
            if (BrowserPermissionsHelper.isGranted(context, type)) {
                permissionStatuses = BrowserPermissionsHelper.snapshotStatuses(context)
            } else {
                pendingPermissionType = type
                try {
                    permissionLauncher.launch(perm)
                } catch (_: Exception) {
                    pendingPermissionType = null
                }
            }
        }
    }

    val deliverChosenFiles: (List<Uri>) -> Unit = { uris ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    val pickSingleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        deliverChosenFiles(listOfNotNull(uri))
    }

    val pickMultipleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        deliverChosenFiles(uris)
    }

    val openSingleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        deliverChosenFiles(listOfNotNull(uri))
    }

    val openMultipleDocsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        deliverChosenFiles(uris)
    }

    val webViewPool = remember(viewModel) {
        ChromiumWebViewPool(
            callbacks = viewModel,
            onFileChooserRequest = { req ->
                activeFileChooserRequest?.callback?.onReceiveValue(null)
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = null
                activeFileChooserRequest = req
            },
        )
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var dockPinState by remember { mutableStateOf(DockPinState.BAR) }
    var orbBackdropBitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var updateState by remember {
        mutableStateOf<AppUpdateChecker.UpdateState>(AppUpdateChecker.UpdateState.Idle)
    }

    val handleCheckForUpdates: () -> Unit = {
        if (updateState !is AppUpdateChecker.UpdateState.Checking) {
            updateState = AppUpdateChecker.UpdateState.Checking
            scope.launch {
                updateState = AppUpdateChecker.checkForUpdates()
            }
        }
    }

    val handleOpenSafeExternalUrl: (String) -> Unit = { rawUrl ->
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, httpsOnly = true)
        if (safeUrl != null) {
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
    }

    LaunchedEffect(Unit) {
        delay(2200L)
        if (updateState is AppUpdateChecker.UpdateState.Idle) {
            updateState = AppUpdateChecker.UpdateState.Checking
            updateState = AppUpdateChecker.checkForUpdates()
        }
    }

    LaunchedEffect(activeTab.isHome, state.isAnyOverlayOpen) {
        if (activeTab.isHome || state.isAnyOverlayOpen) {
            dockPinState = DockPinState.BAR
        }
    }

    val orbBlurLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(
        orbBlurLifecycleOwner,
        dockPinState,
        activeTab.id,
        activeTab.isHome,
        state.settings.dockOrbBlurEnabled,
        state.settings.lowEndDeviceMode,
    ) {
        if (dockPinState != DockPinState.BAR &&
            !activeTab.isHome &&
            state.settings.dockOrbBlurEnabled &&
            !state.settings.lowEndDeviceMode
        ) {
            orbBlurLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    val bmp = webViewPool.captureSnapshot(activeTab.id, scale = 0.22f)
                    if (bmp != null) {
                        try {
                            orbBackdropBitmap = bmp.asImageBitmap()
                        } catch (_: Exception) {
                        }
                    }
                    delay(95L)
                }
            }
        } else {
            orbBackdropBitmap = null
        }
    }

    var compactUrlPillBounds by remember { mutableStateOf(Rect.Zero) }
    var expandedSearchPillBounds by remember { mutableStateOf(Rect.Zero) }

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
                permissionStatuses = BrowserPermissionsHelper.snapshotStatuses(context)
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
            velocityY < -360f -> true
            velocityY > 360f -> false
            isOpen -> anim.value >= 0.68f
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

    val showPermissionsPrompt = state.permissionsPromptPending && state.tutorialStep == null
    val showDefaultBrowserPrompt = state.defaultBrowserPromptPending &&
        state.tutorialStep == null &&
        !showPermissionsPrompt

    val maxPullBlur = maxOf(
        tabsPullProgress.value,
        pinnedPullProgress.value,
        settingsPullProgress.value,
    )

    val hasCameraPermission = permissionStatuses[BrowserPermissionType.CAMERA] == true
    val faceDepthState = rememberFaceDepthTracker(
        enabled = state.settings.faceDepthParallaxEnabled && state.settings.animationsEnabled,
        hasCameraPermission = hasCameraPermission,
    )

    CompositionLocalProvider(LocalDepthParallax provides faceDepthState) {
    NaturalBlurHost(
        isOverlayActive = state.isAnyOverlayOpen ||
            showPermissionsPrompt ||
            showDefaultBrowserPrompt ||
            activeFileChooserRequest != null,
        externalBlurProgress = maxPullBlur,
        blurEnabled = !state.settings.lowEndDeviceMode,
        onDismissOverlay = {
            if (showPermissionsPrompt || showDefaultBrowserPrompt || activeFileChooserRequest != null) {
                return@NaturalBlurHost
            }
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
                    if (state.settings.animationsEnabled) {
                        (fadeIn() + scaleIn(initialScale = 0.96f, animationSpec = EwMotion.SpatialSpringFloat))
                            .togetherWith(fadeOut() + scaleOut(targetScale = 0.97f))
                    } else {
                        fadeIn(animationSpec = tween(0)).togetherWith(fadeOut(animationSpec = tween(0)))
                    }
                },
                label = "home_browser_transition",
            ) { isHome ->
                if (isHome) {
                    InteractiveLogoCanvas(
                        showBackgroundDots = state.settings.backgroundDotsEnabled,
                        animationsEnabled = state.settings.animationsEnabled,
                        gyroPerspectiveEnabled = state.settings.gyroLogoPerspectiveEnabled,
                    )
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
                updateState = updateState,
                onCheckForUpdates = handleCheckForUpdates,
                onOpenExternalUrl = handleOpenSafeExternalUrl,
                permissionStatuses = permissionStatuses,
                onRequestPermission = handleRequestPermission,
                isFaceTrackingActive = faceDepthState.isFaceDetected,
                onRequestCameraForFaceDepth = {
                    pendingEnableFaceParallax = true
                    handleRequestPermission(BrowserPermissionType.CAMERA)
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
            )

            // Единый нижний док + персонализируемые кнопки главного экрана
            val dockDepthEnabled = state.settings.faceDepthParallaxEnabled && state.settings.animationsEnabled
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
                urlPillAlpha = 1f,
                searchPillAlpha = 1f,
                orbBackdropBitmap = orbBackdropBitmap,
                hasUpdateAvailable = updateState is AppUpdateChecker.UpdateState.UpdateAvailable,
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
                onCopyCurrentUrl = viewModel::dismissOverlays,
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
                modifier = if (dockDepthEnabled) {
                    Modifier.graphicsLayer {
                        translationX = faceDepthState.offsetX * 5.dp.toPx()
                        translationY = faceDepthState.offsetY * 5.dp.toPx()
                    }
                } else {
                    Modifier
                },
            )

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

            // Стартовое меню настройки разрешений браузера (после прохождения или пропуска обучения)
            PermissionsPromptDialog(
                visible = showPermissionsPrompt,
                statuses = permissionStatuses,
                hapticsEnabled = state.settings.hapticsEnabled,
                onRequestPermission = handleRequestPermission,
                onDismiss = viewModel::dismissPermissionsPrompt,
            )

            // Собственное размытое меню выбора файлов для сайтов (Android Photo Picker + SAF)
            CustomFilePickerOverlay(
                request = activeFileChooserRequest,
                hapticsEnabled = state.settings.hapticsEnabled,
                onPickMedia = { req ->
                    activeFileChooserRequest = null
                    pendingFileCallback = req.callback
                    val mediaType = resolvePhotoPickerMediaType(req.acceptMimeTypes)
                    val pickerReq = PickVisualMediaRequest(mediaType)
                    try {
                        if (req.allowMultiple) {
                            pickMultipleMediaLauncher.launch(pickerReq)
                        } else {
                            pickSingleMediaLauncher.launch(pickerReq)
                        }
                    } catch (_: Exception) {
                        deliverChosenFiles(emptyList())
                    }
                },
                onPickDocuments = { req ->
                    activeFileChooserRequest = null
                    pendingFileCallback = req.callback
                    val mimes = req.acceptMimeTypes
                        .filter { it.contains("/") }
                        .ifEmpty { listOf("*/*") }
                        .toTypedArray()
                    try {
                        if (req.allowMultiple) {
                            openMultipleDocsLauncher.launch(mimes)
                        } else {
                            openSingleDocLauncher.launch(mimes)
                        }
                    } catch (_: Exception) {
                        deliverChosenFiles(emptyList())
                    }
                },
                onCancel = {
                    val req = activeFileChooserRequest
                    activeFileChooserRequest = null
                    req?.callback?.onReceiveValue(null)
                },
            )
        },
    )
    }
}

private fun resolvePhotoPickerMediaType(
    acceptMimeTypes: List<String>,
): ActivityResultContracts.PickVisualMedia.VisualMediaType {
    if (acceptMimeTypes.isEmpty()) {
        return ActivityResultContracts.PickVisualMedia.ImageAndVideo
    }
    val hasImage = acceptMimeTypes.any { it.startsWith("image/", ignoreCase = true) }
    val hasVideo = acceptMimeTypes.any { it.startsWith("video/", ignoreCase = true) }
    return when {
        hasImage && !hasVideo -> ActivityResultContracts.PickVisualMedia.ImageOnly
        hasVideo && !hasImage -> ActivityResultContracts.PickVisualMedia.VideoOnly
        else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
    }
}
