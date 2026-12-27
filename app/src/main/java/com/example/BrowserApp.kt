package com.example

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurHost
import com.example.core.blur.NaturalBlurSurface
import com.example.core.data.AppUpdateChecker
import com.example.core.data.DownloadProgressState
import com.example.core.data.DownloadProgressTracker
import com.example.core.model.ActiveSheet
import com.example.core.model.DockPinState
import com.example.core.model.HomeShortcut
import com.example.core.model.LibrarySection
import com.example.core.model.TutorialStep
import com.example.core.motion.EwMotion
import com.example.core.permissions.BrowserPermissionType
import com.example.core.permissions.BrowserPermissionsHelper
import com.example.core.security.BrowserSecurity
import com.example.core.security.DownloadConfirmDialog
import com.example.core.security.ExternalIntentConfirmDialog
import com.example.core.security.RedirectChainBanner
import com.example.core.security.SitePermissionConfirmDialog
import com.example.core.share.LINK_CONTEXT_ACTIONS
import com.example.core.share.LinkContextAction
import com.example.core.share.NearbyShareSheetDialog
import com.example.core.share.NearbyShareTab
import com.example.core.share.QrCodeShareDialog
import com.example.core.share.ReceivedNearbyUrlDialog
import com.example.core.sync.GroupSyncRepository
import com.example.core.sync.GroupsSyncDialog
import com.example.core.sync.LocalDeviceLabel
import com.example.core.sync.SyncAuthHelper
import com.example.core.sync.SyncAuthState
import com.example.core.sync.findActivity
import com.example.core.ui.UndoClosedTabBanner
import com.example.engine.ChromiumWebViewPool
import com.example.engine.WebFileChooserRequest
import com.example.features.browser.BrowserScreen
import com.example.features.browser.CustomFilePickerOverlay
import com.example.features.dock.MorphingDock
import com.example.features.effects.DownloadOrbFlyEvent
import com.example.features.effects.DownloadOrbFlyOverlay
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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val requestedType = pendingPermissionType
        pendingPermissionType = null
        permissionStatuses = BrowserPermissionsHelper.snapshotStatuses(context)
        if (granted && requestedType != null) {
            when (requestedType) {
                BrowserPermissionType.CAMERA -> viewModel.updateSettings { it.copy(allowSiteCamera = true) }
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

    val customVideoView by webViewPool.customVideoView.collectAsStateWithLifecycle()
    val blockedAdsCount by webViewPool.blockedAdsCount.collectAsStateWithLifecycle()

    // Live download tracking + orb fly-and-impact physics state
    var downloadProgressMap by remember { mutableStateOf<Map<Long, DownloadProgressState>>(emptyMap()) }
    var menuButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var downloadOrbEvent by remember { mutableStateOf<DownloadOrbFlyEvent?>(null) }
    val menuImpactX = remember { Animatable(0f) }
    val menuImpactY = remember { Animatable(0f) }
    val menuImpactScale = remember { Animatable(1f) }
    var downloadJustStartedPulse by remember { mutableStateOf(false) }

    LaunchedEffect(downloadJustStartedPulse) {
        if (downloadJustStartedPulse) {
            delay(2600L)
            downloadJustStartedPulse = false
        }
    }

    val downloadIdsKey = remember(state.downloads) {
        state.downloads.map { it.systemDownloadId }.filter { it > 0L }
    }
    LaunchedEffect(downloadIdsKey, context) {
        if (downloadIdsKey.isEmpty()) {
            downloadProgressMap = emptyMap()
            return@LaunchedEffect
        }
        while (true) {
            val snapshot = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                DownloadProgressTracker.query(context, downloadIdsKey)
            }
            downloadProgressMap = snapshot
            val anyRunning = snapshot.values.any { it.isActive }
            if (!anyRunning) break
            delay(500L)
        }
    }

    val activeDownloadStates = remember(downloadProgressMap) {
        downloadProgressMap.values.filter { it.isRunning }
    }
    val hasActiveDownloads = activeDownloadStates.isNotEmpty() ||
        downloadOrbEvent != null ||
        downloadJustStartedPulse
    val aggregateDownloadProgress = remember(activeDownloadStates) {
        if (activeDownloadStates.isEmpty()) {
            -1f
        } else {
            val knownTotal = activeDownloadStates.sumOf { if (it.totalBytes > 0L) it.totalBytes else 0L }
            val knownDone = activeDownloadStates.sumOf { if (it.totalBytes > 0L) it.bytesDownloaded else 0L }
            if (knownTotal > 0L) {
                (knownDone.toFloat() / knownTotal.toFloat()).coerceIn(0f, 1f)
            } else {
                -1f
            }
        }
    }

    // Groups & Cloud Sync (Google Sign-In only via CredentialManager)
    val syncPrefs = remember(context) {
        context.getSharedPreferences("eugenew_group_sync", Context.MODE_PRIVATE)
    }
    val groupSyncRepo = remember(context) { GroupSyncRepository(context) }
    var syncAuthState by remember { mutableStateOf(SyncAuthHelper.currentAuthState()) }
    var groupsDialogVisible by remember { mutableStateOf(false) }
    var activeGroupId by remember {
        mutableStateOf(syncPrefs.getString("active_group_id", null)?.takeIf { it.isNotBlank() })
    }
    var autoSyncHistory by remember {
        mutableStateOf(syncPrefs.getBoolean("auto_sync_history", true))
    }
    var lastSyncedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        activeTab.id,
        activeTab.url,
        activeTab.title,
        activeTab.isLoading,
        activeTab.isHome,
        activeGroupId,
        autoSyncHistory,
        syncAuthState,
        state.settings.saveHistory,
    ) {
        val groupId = activeGroupId ?: return@LaunchedEffect
        if (!autoSyncHistory || !state.settings.saveHistory) return@LaunchedEffect
        if (syncAuthState !is SyncAuthState.SignedIn) return@LaunchedEffect
        if (activeTab.isHome || activeTab.isLoading) return@LaunchedEffect
        val url = activeTab.url.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return@LaunchedEffect
        val dedupeKey = "$groupId|$url"
        if (lastSyncedUrl == dedupeKey) return@LaunchedEffect
        lastSyncedUrl = dedupeKey
        groupSyncRepo.pushHistoryEntry(
            groupId = groupId,
            title = activeTab.title,
            url = url,
            deviceName = LocalDeviceLabel.current(),
        )
    }

    // iOS-style hold-and-slide link context menu + QR + Bluetooth/NFC nearby share
    var linkMenuVisible by remember { mutableStateOf(false) }
    var linkMenuUrl by remember { mutableStateOf("") }
    var linkMenuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var linkMenuItemBounds by remember { mutableStateOf<List<Rect>>(emptyList()) }
    var linkMenuHoveredIndex by remember { mutableStateOf<Int?>(null) }

    var qrDialogUrl by remember { mutableStateOf<String?>(null) }
    var nearbyShareVisible by remember { mutableStateOf(false) }
    var nearbyShareUrl by remember { mutableStateOf("") }
    var nearbyShareInitialTab by remember { mutableStateOf(NearbyShareTab.BLUETOOTH) }
    var receivedNearbyUrl by remember { mutableStateOf<Pair<String, String>?>(null) }

    val resolveLinkMenuHoveredIndex: (Offset) -> Int? = { rootPos ->
        val valid = linkMenuItemBounds
        if (valid.isEmpty() || valid.all { it == Rect.Zero }) {
            null
        } else {
            val minLeft = valid.filter { it != Rect.Zero }.minOfOrNull { it.left } ?: Float.MAX_VALUE
            val maxRight = valid.filter { it != Rect.Zero }.maxOfOrNull { it.right } ?: Float.MIN_VALUE
            if (rootPos.x < minLeft - 140f || rootPos.x > maxRight + 140f) {
                null
            } else {
                val found = valid.indexOfFirst { rect ->
                    rect != Rect.Zero &&
                        rootPos.y >= rect.top - 6f &&
                        rootPos.y <= rect.bottom + 6f
                }
                if (found >= 0) found else null
            }
        }
    }

    val handleLinkContextAction: (LinkContextAction, String) -> Unit = { action, rawUrl ->
        linkMenuVisible = false
        linkMenuHoveredIndex = null
        val target = rawUrl.trim()
        when (action) {
            LinkContextAction.COPY -> {
                val clean = BrowserSecurity.stripTrackingParams(target)
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("url", clean))
                Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
            }
            LinkContextAction.QR_CODE -> {
                qrDialogUrl = target
            }
            LinkContextAction.BLUETOOTH -> {
                nearbyShareUrl = target
                nearbyShareInitialTab = NearbyShareTab.BLUETOOTH
                nearbyShareVisible = true
            }
            LinkContextAction.NFC -> {
                nearbyShareUrl = target
                nearbyShareInitialTab = NearbyShareTab.NFC
                nearbyShareVisible = true
            }
        }
    }

    LaunchedEffect(state.dockMode) {
        if (state.dockMode != com.example.core.model.DockMode.SEARCH && linkMenuVisible) {
            linkMenuVisible = false
            linkMenuHoveredIndex = null
        }
    }

    LaunchedEffect(state.settings.autoCheckUpdatesOnLaunch) {
        if (!state.settings.autoCheckUpdatesOnLaunch) return@LaunchedEffect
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

    // Быстрый выбор вкладки через зажатие кнопки «Недавние» -> движение вверх -> влево/вправо
    var isTabsQuickScrubbing by remember { mutableStateOf(false) }
    var tabsQuickScrubStartPage by remember { mutableIntStateOf(0) }
    var tabsQuickScrubDeltaX by remember { mutableFloatStateOf(0f) }
    var tabsQuickScrubPage by remember { mutableIntStateOf(0) }

    val orbBlurLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(
        orbBlurLifecycleOwner,
        dockPinState,
        activeTab.id,
        activeTab.isHome,
        state.isAnyOverlayOpen,
        state.settings.dockOrbBlurEnabled,
        state.settings.lowEndDeviceMode,
        isTabsQuickScrubbing,
    ) {
        val shouldCapture = !activeTab.isHome &&
            !state.settings.lowEndDeviceMode &&
            (dockPinState == DockPinState.BAR || state.settings.dockOrbBlurEnabled)
        if (!shouldCapture) {
            orbBackdropBitmap = null
        } else if (!state.isAnyOverlayOpen && !isTabsQuickScrubbing) {
            // Значительно снижаем частоту software wv.draw() и используем компактный RGB_565 буфер (0.16x)
            val minIntervalMs = if (dockPinState == DockPinState.BAR) 420L else 260L
            val idleIntervalMs = if (dockPinState == DockPinState.BAR) 2200L else 950L
            orbBlurLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var lastCaptureMs = 0L
                val captureNow: () -> Boolean = {
                    val bmp = webViewPool.captureSnapshot(activeTab.id, scale = 0.16f)
                    if (bmp != null) {
                        lastCaptureMs = android.os.SystemClock.uptimeMillis()
                        try {
                            orbBackdropBitmap = bmp.asImageBitmap()
                        } catch (_: Exception) {
                        }
                        true
                    } else {
                        false
                    }
                }
                // Сразу захватываем первый кадр при открытии вкладки
                if (!captureNow()) {
                    delay(80L)
                    captureNow()
                }
                // Реагируем на скролл и загрузку страницы без лишней нагрузки в покое
                launch {
                    webViewPool.visualRevision.collect {
                        val elapsed = android.os.SystemClock.uptimeMillis() - lastCaptureMs
                        if (elapsed < minIntervalMs) {
                            delay(minIntervalMs - elapsed)
                        }
                        captureNow()
                    }
                }
                while (true) {
                    delay(idleIntervalMs)
                    val elapsed = android.os.SystemClock.uptimeMillis() - lastCaptureMs
                    if (elapsed >= idleIntervalMs) {
                        captureNow()
                    }
                }
            }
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
            val spec = if (target == 1f) EwMotion.SpatialSpringFloat else EwMotion.PullMorphCloseSpring
            tabsPullProgress.animateTo(target, spec)
        }
    }

    LaunchedEffect(state.isPinnedTabsOverlayOpen) {
        val target = if (state.isPinnedTabsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(pinnedPullProgress.value - target) > 0.01f) {
            val spec = if (target == 1f) EwMotion.SpatialSpringFloat else EwMotion.PullMorphCloseSpring
            pinnedPullProgress.animateTo(target, spec)
        }
    }

    LaunchedEffect(state.isSettingsOverlayOpen) {
        val target = if (state.isSettingsOverlayOpen) 1f else 0f
        if (kotlin.math.abs(settingsPullProgress.value - target) > 0.01f) {
            val spec = if (target == 1f) EwMotion.SpatialSpringFloat else EwMotion.PullMorphCloseSpring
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
        val springSpec = if (shouldOpen) EwMotion.SpatialSpringFloat else EwMotion.PullMorphCloseSpring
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

    val selectRecentTabWithZoom: (String) -> Unit = { tabId ->
        if (openingTabsTabId == null) {
            openingTabsTabId = tabId
            viewModel.selectTab(tabId, dismiss = false)
            scope.launch {
                openingTabsProgress.snapTo(0f)
                openingTabsProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = EwMotion.enterTween(250),
                )
                viewModel.dismissOverlays()
                tabsPullProgress.snapTo(0f)
                openingTabsTabId = null
                openingTabsProgress.snapTo(0f)
            }
        }
    }

    val handleTabsQuickScrubStart: () -> Unit = {
        val startIdx = state.tabs.indexOfFirst { it.id == state.activeTabId }.coerceAtLeast(0)
        tabsQuickScrubStartPage = startIdx
        tabsQuickScrubPage = startIdx
        tabsQuickScrubDeltaX = 0f
        isTabsQuickScrubbing = true
        viewModel.openSheet(ActiveSheet.TABS)
        scope.launch {
            tabsPullProgress.animateTo(1f, EwMotion.PullMorphOpenSpring)
        }
    }

    val handleTabsQuickScrubDeltaX: (Float) -> Unit = { dx ->
        tabsQuickScrubDeltaX += dx
    }

    val handleTabsQuickScrubEnd: (Boolean) -> Unit = { cancelled ->
        val finalPage = tabsQuickScrubPage
        isTabsQuickScrubbing = false
        tabsQuickScrubDeltaX = 0f
        if (cancelled) {
            viewModel.dismissOverlays()
            scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
        } else {
            if (state.settings.hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            if (finalPage in state.tabs.indices) {
                selectRecentTabWithZoom(state.tabs[finalPage].id)
            } else {
                viewModel.createNewTab()
                scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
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

    val anyPullPastThreshold by remember {
        derivedStateOf {
            tabsPullProgress.value > 0.05f ||
                pinnedPullProgress.value > 0.05f ||
                settingsPullProgress.value > 0.05f
        }
    }
    val anyOverlayOrPull = state.isAnyOverlayOpen || anyPullPastThreshold

    val isModalTutorial = state.tutorialStep == TutorialStep.WELCOME ||
        state.tutorialStep == TutorialStep.GESTURE_TIPS ||
        state.tutorialStep == TutorialStep.FINISH_TELEGRAM

    val anyFrostedDialogOpen = groupsDialogVisible ||
        !qrDialogUrl.isNullOrBlank() ||
        nearbyShareVisible ||
        receivedNearbyUrl != null

    BackHandler(enabled = customVideoView != null || anyFrostedDialogOpen || linkMenuVisible || anyOverlayOrPull || isModalTutorial || (!activeTab.isHome && activeTab.canGoBack)) {
        when {
            customVideoView != null -> webViewPool.exitFullscreenVideo()
            receivedNearbyUrl != null -> receivedNearbyUrl = null
            nearbyShareVisible -> nearbyShareVisible = false
            !qrDialogUrl.isNullOrBlank() -> qrDialogUrl = null
            groupsDialogVisible -> groupsDialogVisible = false
            linkMenuVisible -> {
                linkMenuVisible = false
                linkMenuHoveredIndex = null
            }
            anyOverlayOrPull -> {
                isTabsQuickScrubbing = false
                tabsQuickScrubDeltaX = 0f
                viewModel.dismissOverlays()
                scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            }
            isModalTutorial -> viewModel.completeTutorial()
            !activeTab.isHome && activeTab.canGoBack -> viewModel.goBack()
        }
    }

    // Chrome-like fullscreen HTML5 video: hide system bars & rotate freely to landscape
    DisposableEffect(customVideoView, context, view) {
        val videoActive = customVideoView != null
        val activity = context.findActivity()
        if (videoActive && activity != null) {
            val prevOrientation = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = prevOrientation
            }
        } else {
            onDispose { }
        }
    }

    val showPermissionsPrompt = state.permissionsPromptPending && state.tutorialStep == null
    val showDefaultBrowserPrompt = state.defaultBrowserPromptPending &&
        state.tutorialStep == null &&
        !showPermissionsPrompt

    // Ensure frosted dialogs always receive a fresh blurred WebView snapshot on non-home pages
    val anySnapshotDialogOpen = anyFrostedDialogOpen ||
        showPermissionsPrompt ||
        showDefaultBrowserPrompt
    LaunchedEffect(anySnapshotDialogOpen, activeTab.id, activeTab.isHome, state.settings.lowEndDeviceMode) {
        if (anySnapshotDialogOpen && !activeTab.isHome && !state.settings.lowEndDeviceMode) {
            val bmp = webViewPool.captureSnapshot(activeTab.id, scale = 0.24f)
            if (bmp != null) {
                try {
                    orbBackdropBitmap = bmp.asImageBitmap()
                } catch (_: Exception) {
                }
            }
        }
    }

    val isHomeOverlayCovered = anyOverlayOrPull ||
        anyFrostedDialogOpen ||
        linkMenuVisible ||
        showPermissionsPrompt ||
        showDefaultBrowserPrompt ||
        activeFileChooserRequest != null ||
        isModalTutorial

    NaturalBlurHost(
        isOverlayActive = state.isAnyOverlayOpen ||
            anyFrostedDialogOpen ||
            linkMenuVisible ||
            showPermissionsPrompt ||
            showDefaultBrowserPrompt ||
            activeFileChooserRequest != null,
        externalBlurProgressProvider = {
            maxOf(
                tabsPullProgress.value,
                pinnedPullProgress.value,
                settingsPullProgress.value,
            )
        },
        blurEnabled = !state.settings.lowEndDeviceMode,
        onDismissOverlay = {
            if (receivedNearbyUrl != null) {
                receivedNearbyUrl = null
                return@NaturalBlurHost
            }
            if (nearbyShareVisible) {
                nearbyShareVisible = false
                return@NaturalBlurHost
            }
            if (!qrDialogUrl.isNullOrBlank()) {
                qrDialogUrl = null
                return@NaturalBlurHost
            }
            if (groupsDialogVisible) {
                groupsDialogVisible = false
                return@NaturalBlurHost
            }
            if (linkMenuVisible) {
                linkMenuVisible = false
                linkMenuHoveredIndex = null
                return@NaturalBlurHost
            }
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
                        (fadeIn(EwMotion.enterTween(220)) + scaleIn(initialScale = 0.96f, animationSpec = EwMotion.enterTween(260)))
                            .togetherWith(fadeOut(EwMotion.exitTween(160)) + scaleOut(targetScale = 0.97f, animationSpec = EwMotion.exitTween(160)))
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
                        isBackgroundPaused = isHomeOverlayCovered,
                    )
                } else {
                    BrowserScreen(
                        tab = activeTab,
                        settings = state.settings,
                        pool = webViewPool,
                        pendingCommand = pendingCommand,
                        onCommandHandled = viewModel::onCommandHandled,
                        onRetry = viewModel::reloadOrStop,
                        sitePolicies = state.sitePolicies,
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
                isHomeOrigin = activeTab.isHome,
                immersiveCardsEnabled = state.settings.immersiveCardsEnabled,
                hapticsEnabled = state.settings.hapticsEnabled,
                openingTabId = openingTabsTabId,
                openingProgress = openingTabsProgress.value,
                isQuickScrubbing = isTabsQuickScrubbing,
                quickScrubStartPage = tabsQuickScrubStartPage,
                quickScrubDeltaX = tabsQuickScrubDeltaX,
                onQuickScrubPageChanged = { page -> tabsQuickScrubPage = page },
                onDragDelta = handleTabsDragDelta,
                onDragEnd = handleTabsDragEnd,
                onSelectTab = selectRecentTabWithZoom,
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
                restoredTabEvent = state.lastRestoredTab,
            )

            // Прямоугольник ЗАКРЕПЛЁННЫХ вкладок
            TabsPullMorphOverlay(
                tabs = state.pinnedTabs,
                activeTabId = state.activeTabId,
                favicons = favicons,
                progress = pinnedPullProgress.value,
                tabsButtonCenterInRoot = pinnedButtonCenterInRoot,
                isPinnedMode = true,
                isHomeOrigin = activeTab.isHome,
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
                            animationSpec = EwMotion.enterTween(250),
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
                restoredTabEvent = state.lastRestoredTab,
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
                isHomeOrigin = activeTab.isHome,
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
                    anyPullPastThreshold,
                tabsPullProgress = tabsPullProgress.value,
                pinnedPullProgress = pinnedPullProgress.value,
                settingsPullProgress = settingsPullProgress.value,
                tabsButtonBounceScale = tabsButtonBounce.value,
                urlPillAlpha = 1f,
                searchPillAlpha = 1f,
                orbBackdropBitmap = orbBackdropBitmap,
                hasUpdateAvailable = updateState is AppUpdateChecker.UpdateState.UpdateAvailable,
                downloadProgressMap = downloadProgressMap,
                hasActiveDownloads = hasActiveDownloads,
                downloadProgress = aggregateDownloadProgress,
                blockedAdsCount = blockedAdsCount,
                menuImpactOffset = Offset(menuImpactX.value, menuImpactY.value),
                menuImpactScale = menuImpactScale.value,
                onUrlPillBoundsChanged = { bounds -> compactUrlPillBounds = bounds },
                onSearchPillBoundsChanged = { bounds -> expandedSearchPillBounds = bounds },
                onPlusButtonBoundsChanged = { bounds -> plusButtonBounds = bounds },
                onDockPinStateChange = { dockPinState = it },
                onTabsButtonPositioned = { center -> tabsButtonCenterInRoot = center },
                onMenuButtonPositioned = { center -> menuButtonCenterInRoot = center },
                onPinnedButtonPositioned = { center -> pinnedButtonCenterInRoot = center },
                onSettingsButtonPositioned = { center -> settingsButtonCenterInRoot = center },
                onTabsButtonBoundsChanged = { bounds -> tabsButtonBounds = bounds },
                onSettingsButtonBoundsChanged = { bounds -> settingsButtonBounds = bounds },
                onTabsDragDelta = handleTabsDragDelta,
                onTabsDragEnd = handleTabsDragEnd,
                onTabsQuickScrubStart = handleTabsQuickScrubStart,
                onTabsQuickScrubDeltaX = handleTabsQuickScrubDeltaX,
                onTabsQuickScrubEnd = handleTabsQuickScrubEnd,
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
                onUpdateSitePolicy = viewModel::updateSitePolicy,
                onResetSitePolicy = viewModel::resetSitePolicy,
                onOpenNearbyReceive = {
                    nearbyShareUrl = activeTab.url.takeIf { !activeTab.isHome }.orEmpty()
                    nearbyShareInitialTab = NearbyShareTab.RECEIVE
                    nearbyShareVisible = true
                },
                onOpenGroups = {
                    viewModel.dismissOverlays()
                    groupsDialogVisible = true
                },
                isLinkHoldMenuOpen = linkMenuVisible,
                linkHoldHoveredIndex = linkMenuHoveredIndex,
                onLinkHoldMenuStart = { url, anchor ->
                    linkMenuUrl = url
                    linkMenuAnchorBounds = anchor
                    linkMenuItemBounds = emptyList()
                    linkMenuHoveredIndex = null
                    linkMenuVisible = true
                },
                onLinkHoldDragPosition = { rootPos ->
                    if (linkMenuVisible) {
                        linkMenuHoveredIndex = resolveLinkMenuHoveredIndex(rootPos)
                    }
                },
                onLinkHoldRelease = { rootPos ->
                    if (linkMenuVisible) {
                        val hit = resolveLinkMenuHoveredIndex(rootPos) ?: linkMenuHoveredIndex
                        if (hit != null && hit in LINK_CONTEXT_ACTIONS.indices) {
                            handleLinkContextAction(LINK_CONTEXT_ACTIONS[hit].action, linkMenuUrl)
                        } else {
                            // Keep menu open for regular taps (authentic iOS behavior)
                            linkMenuHoveredIndex = null
                        }
                    }
                },
                onLinkHoldMenuBoundsChanged = { bounds -> linkMenuItemBounds = bounds },
                onLinkHoldActionSelected = { action -> handleLinkContextAction(action, linkMenuUrl) },
                onLinkHoldMenuDismiss = {
                    linkMenuVisible = false
                    linkMenuHoveredIndex = null
                },
                onDismiss = viewModel::dismissOverlays,
            )

            // Баннер отмены закрытия вкладки (5 секунд, 5 соединений созвездия)
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val isLandscapeBanner = maxWidth > maxHeight
                val tabsOrPinnedOpen by remember {
                    derivedStateOf { tabsPullProgress.value > 0.2f || pinnedPullProgress.value > 0.2f }
                }
                val bottomPadding = when {
                    isLandscapeBanner -> 16.dp
                    tabsOrPinnedOpen -> 18.dp
                    else -> 98.dp
                }
                UndoClosedTabBanner(
                    closedTab = state.recentlyClosedTab,
                    hapticsEnabled = state.settings.hapticsEnabled,
                    onUndo = viewModel::undoCloseTab,
                    onDismiss = viewModel::dismissUndoClosedTab,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(
                            start = 14.dp,
                            end = if (isLandscapeBanner && !tabsOrPinnedOpen) 82.dp else 14.dp,
                            bottom = bottomPadding,
                        ),
                )
            }

            // Предупреждение о цепочке перенаправлений A -> B -> C
            if (!activeTab.isHome && !state.isAnyOverlayOpen) {
                val isLandscapeScreen = androidx.compose.ui.platform.LocalConfiguration.current.let {
                    it.screenWidthDp > it.screenHeightDp
                }
                RedirectChainBanner(
                    alert = activeTab.redirectAlert,
                    onDismiss = { viewModel.dismissRedirectAlert(activeTab.id) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 12.dp,
                            end = if (isLandscapeScreen) 82.dp else 12.dp,
                            bottom = if (isLandscapeScreen) 16.dp else 104.dp,
                        ),
                )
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

            // Белый светящийся кружок из нажатой кнопки "Скачать" -> ускоряется и бьёт в три точки с инерцией
            DownloadOrbFlyOverlay(
                event = downloadOrbEvent,
                onImpact = { impactDir ->
                    if (state.settings.hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    val impulsePx = with(density) { 14.dp.toPx() }
                    val recoilSpring = spring<Float>(
                        dampingRatio = 0.34f,
                        stiffness = 340f,
                    )
                    scope.launch {
                        menuImpactX.snapTo(impactDir.x * impulsePx)
                        menuImpactX.animateTo(0f, recoilSpring)
                    }
                    scope.launch {
                        menuImpactY.snapTo(impactDir.y * impulsePx)
                        menuImpactY.animateTo(0f, recoilSpring)
                    }
                    scope.launch {
                        menuImpactScale.snapTo(1.24f)
                        menuImpactScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
                    }
                },
                onFinished = {
                    downloadOrbEvent = null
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
                backdropSnapshot = orbBackdropBitmap,
            )

            // Стартовое меню настройки разрешений браузера (после прохождения или пропуска обучения)
            PermissionsPromptDialog(
                visible = showPermissionsPrompt,
                statuses = permissionStatuses,
                hapticsEnabled = state.settings.hapticsEnabled,
                onRequestPermission = handleRequestPermission,
                onDismiss = viewModel::dismissPermissionsPrompt,
                backdropSnapshot = orbBackdropBitmap,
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

            // Подтверждение загрузок (с предупреждением об APK/исполняемых файлах и обходе прокси)
            DownloadConfirmDialog(
                request = state.pendingDownload,
                onConfirm = {
                    val req = state.pendingDownload
                    viewModel.dismissPendingDownload()
                    if (req != null) {
                        downloadJustStartedPulse = true
                        val rootLoc = IntArray(2)
                        view.getLocationOnScreen(rootLoc)
                        val origin = if (req.hasTapOrigin) {
                            Offset(
                                x = req.originScreenX - rootLoc[0],
                                y = req.originScreenY - rootLoc[1],
                            )
                        } else {
                            Offset.Zero
                        }
                        if (state.settings.animationsEnabled && state.settings.particleAnimationsEnabled) {
                            downloadOrbEvent = DownloadOrbFlyEvent(
                                originInRoot = origin,
                                targetInRoot = menuButtonCenterInRoot,
                            )
                        }
                        webViewPool.enqueueApprovedDownload(context, req)
                    }
                },
                onDismiss = viewModel::dismissPendingDownload,
            )

            // Подтверждение разрешений сайтов (камера, микрофон, геопозиция)
            SitePermissionConfirmDialog(
                request = state.pendingPermission,
                onAllow = {
                    val req = viewModel.consumePendingSitePermission(allow = true)
                    if (req != null) {
                        webViewPool.respondSitePermission(req.id, allow = true)
                    }
                },
                onDeny = {
                    val req = viewModel.consumePendingSitePermission(allow = false)
                    if (req != null) {
                        webViewPool.respondSitePermission(req.id, allow = false)
                    }
                },
            )

            // Подтверждение перехода во внешнее приложение (mailto, tel, sms, geo, tg)
            ExternalIntentConfirmDialog(
                request = state.pendingExternalIntent,
                onConfirm = {
                    val req = state.pendingExternalIntent
                    viewModel.dismissPendingExternalIntent()
                    if (req != null) {
                        val intent = BrowserSecurity.buildSafeExternalIntent(Uri.parse(req.uriString))
                        if (intent != null) {
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }
                    }
                },
                onDismiss = viewModel::dismissPendingExternalIntent,
            )

            // Native offline QR code generator dialog
            QrCodeShareDialog(
                url = qrDialogUrl,
                onOpenNearbyShare = { tab ->
                    val target = qrDialogUrl.orEmpty()
                    qrDialogUrl = null
                    if (target.isNotBlank()) {
                        nearbyShareUrl = target
                        nearbyShareInitialTab = tab
                        nearbyShareVisible = true
                    }
                },
                onDismiss = { qrDialogUrl = null },
                backdropSnapshot = orbBackdropBitmap,
            )

            // Real Bluetooth RFCOMM + NFC HCE Type 4 Tag sharing & receive dialog
            NearbyShareSheetDialog(
                visible = nearbyShareVisible,
                urlToSend = nearbyShareUrl,
                initialTab = nearbyShareInitialTab,
                httpsOnly = state.settings.httpsOnlyMode,
                onUrlReceived = { url, via ->
                    nearbyShareVisible = false
                    receivedNearbyUrl = url to via
                },
                onDismiss = { nearbyShareVisible = false },
                backdropSnapshot = orbBackdropBitmap,
            )

            // Explicit confirmation before opening any link received via NFC / Bluetooth
            ReceivedNearbyUrlDialog(
                url = receivedNearbyUrl?.first,
                viaChannel = receivedNearbyUrl?.second.orEmpty(),
                onOpen = { rawUrl ->
                    receivedNearbyUrl = null
                    val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(
                        rawUrl,
                        httpsOnly = state.settings.httpsOnlyMode,
                    )
                    if (safeUrl != null) {
                        viewModel.openExternalUrl(safeUrl)
                    }
                },
                onDismiss = { receivedNearbyUrl = null },
                backdropSnapshot = orbBackdropBitmap,
            )

            // Sync groups dialog (folders + device-tagged history synced via Firestore)
            GroupsSyncDialog(
                visible = groupsDialogVisible,
                authState = syncAuthState,
                repository = groupSyncRepo,
                activeGroupId = activeGroupId,
                currentTabTitle = activeTab.title,
                currentTabUrl = activeTab.url.takeIf { !activeTab.isHome }.orEmpty(),
                autoSyncHistory = autoSyncHistory,
                onAutoSyncHistoryChange = { enabled ->
                    autoSyncHistory = enabled
                    syncPrefs.edit().putBoolean("auto_sync_history", enabled).apply()
                },
                onSelectActiveGroup = { groupId ->
                    activeGroupId = groupId
                    lastSyncedUrl = null
                    syncPrefs.edit().putString("active_group_id", groupId).apply()
                },
                onAuthStateChanged = { nextState ->
                    syncAuthState = nextState
                    if (nextState is SyncAuthState.SignedOut) {
                        activeGroupId = null
                        lastSyncedUrl = null
                        syncPrefs.edit().remove("active_group_id").apply()
                    }
                },
                onOpenUrl = { rawUrl ->
                    val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(
                        rawUrl,
                        httpsOnly = state.settings.httpsOnlyMode,
                    )
                    if (safeUrl != null) {
                        groupsDialogVisible = false
                        viewModel.openExternalUrl(safeUrl)
                    }
                },
                onDismiss = { groupsDialogVisible = false },
                backdropSnapshot = orbBackdropBitmap,
            )
        },
    )

    // Fullscreen HTML5 video container covering all browser chrome and overlays
    val videoView = customVideoView
    if (videoView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = {
                    (videoView.parent as? ViewGroup)?.removeView(videoView)
                    videoView
                },
                update = { hosted ->
                    hosted.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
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
