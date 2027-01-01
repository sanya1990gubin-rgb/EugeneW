package com.example

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.CancellationException
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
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
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurHost
import com.example.core.blur.NaturalBlurSurface
import com.example.core.data.AppUpdateChecker
import com.example.core.data.DownloadProgressState
import com.example.core.data.DownloadProgressTracker
import com.example.core.model.ActiveSheet
import com.example.core.model.AnimationMode
import com.example.core.model.DockPinState
import com.example.core.model.HomeShortcut
import com.example.core.model.LibrarySection
import com.example.core.model.TutorialStep
import com.example.core.motion.EwMotion
import com.example.core.media.ImageDownloadResult
import com.example.core.media.ImageDownloader
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.rememberEffectiveAnimationMode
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
import com.example.core.ui.LocalDeviceLayoutInfo
import com.example.core.ui.SiteThemeExtractor
import com.example.core.ui.UndoClosedTabBanner
import com.example.core.ui.rememberDeviceLayoutInfo
import com.example.engine.BrowserEngineCallbacks
import com.example.engine.ChromiumWebViewPool
import com.example.engine.WebFileChooserRequest
import com.example.features.browser.BrowserScreen
import com.example.features.browser.CustomFilePickerOverlay
import com.example.features.browser.FloatingVideoOverlay
import com.example.features.browser.GoogleSearchUrlHelper
import com.example.features.browser.ImageActionSheetOverlay
import com.example.features.browser.PixelBackState
import com.example.features.browser.ImageLongPressRequest
import com.example.features.browser.ImageViewerOverlay
import com.example.features.browser.LinkPeekPreviewOverlay
import com.example.features.browser.LinkPeekRequest
import com.example.features.browser.PageImagesGallerySheet
import com.example.features.browser.ReaderArticle
import com.example.features.browser.ReaderModeOverlay
import com.example.features.browser.SavedImageBanner
import com.example.features.browser.SavedImageBannerState
import com.example.features.browser.TabletFloatingWindow
import com.example.features.browser.TabletWindowWorkspaceOverlay
import com.example.features.browser.WindowSnapZone
import com.example.features.browser.computeDefaultFloatingBounds
import com.example.features.browser.rememberIsOnline
import com.example.features.clippings.ClippingFlyEvent
import com.example.features.clippings.ClippingFlyOverlay
import com.example.features.clippings.ClippingsShelfOverlay
import com.example.features.dock.MenuQuickSwipeOverlay
import com.example.features.dock.MorphingDock
import com.example.features.dock.QuickMenuAction
import com.example.features.dock.buildQuickMenuItems
import com.example.features.dock.resolveQuickMenuHoveredIndex
import com.example.features.effects.DownloadOrbFlyEvent
import com.example.features.effects.DownloadOrbFlyOverlay
import com.example.features.effects.FavoriteFlyEvent
import com.example.features.effects.FavoriteWaveFlyOverlay
import com.example.features.effects.FourFingerPinchInterceptor
import com.example.features.effects.PinchSaveState
import com.example.features.effects.PinchToPlusFlyEvent
import com.example.features.effects.PinchToPlusFlyOverlay
import com.example.features.home.InteractiveLogoCanvas
import com.example.features.saved.SavedFaviconStore
import com.example.features.saved.SavedSitesPullMorphOverlay
import com.example.features.settings.DefaultBrowserHelper
import com.example.features.settings.DefaultBrowserPromptDialog
import com.example.features.settings.PermissionsPromptDialog
import com.example.features.settings.SettingsPullMorphOverlay
import com.example.features.settings.SitePermissionsSheetOverlay
import com.example.features.tabs.TabsPullMorphOverlay
import com.example.features.tutorial.CinematicIntroOverlay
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
    val pendingCommands by viewModel.pendingCommands.collectAsStateWithLifecycle()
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

    // EugeneW 1.3 «Живой браузер» runtime states
    val effectiveAnimationMode = rememberEffectiveAnimationMode(state.settings)
    val isOnline = rememberIsOnline()
    val isDarkSurface = NaturalBlurDefaults.isSurfaceDark()
    // Строгая монохромная тема: отключаем окраску интерфейса цветом сайта (включая красный).
    val siteAccentColor: Color? = null
    val effectiveAccentColor = MaterialTheme.colorScheme.primary

    var linkPeekRequest by remember { mutableStateOf<LinkPeekRequest?>(null) }
    var imageActionRequest by remember { mutableStateOf<ImageLongPressRequest?>(null) }
    var imageViewerRequest by remember { mutableStateOf<ImageLongPressRequest?>(null) }
    var isSavingImage by remember { mutableStateOf(false) }
    var isSharingImage by remember { mutableStateOf(false) }
    var pageImagesSheetVisible by remember { mutableStateOf(false) }
    var pageImagesList by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoadingPageImages by remember { mutableStateOf(false) }
    var isBatchSavingImages by remember { mutableStateOf(false) }
    var batchSavedCount by remember { mutableIntStateOf(0) }
    var batchTotalCount by remember { mutableIntStateOf(0) }
    var savedImageBanner by remember { mutableStateOf<SavedImageBannerState?>(null) }
    var readerArticle by remember { mutableStateOf<ReaderArticle?>(null) }
    var clippingFlyEvent by remember { mutableStateOf<ClippingFlyEvent?>(null) }
    var floatingVideoView by remember { mutableStateOf<android.view.View?>(null) }
    var floatingWindows by remember { mutableStateOf<List<TabletFloatingWindow>>(emptyList()) }
    val deviceLayout = rememberDeviceLayoutInfo(state.settings.deviceLayoutMode)
    val hasFloatingWindows = deviceLayout.isTablet && floatingWindows.isNotEmpty()
    // КРИТИЧЕСКИ ВАЖНО: captureForPills включает GraphicsLayer.record() для живого блюра Главного экрана.
    // Когда открыт Split Screen или плавающие окна с WebView, его ОБЯЗАТЕЛЬНО нужно выключать,
    // иначе запись аппаратного WebView в RenderNode вызывает фатальный краш на Android 12+.
    var isCustomGoogleActive by remember { mutableStateOf(false) }
    val pixelBackState = remember { PixelBackState() }
    val isSingleHomeScreen = activeTab.isHome && state.splitScreen == null && !hasFloatingWindows

    LaunchedEffect(state.tabs, state.readerModeTabId) {
        val validIds = state.tabs.map { it.id }.toSet()
        if (floatingWindows.isNotEmpty()) {
            floatingWindows = floatingWindows.filter { it.tabId in validIds }
        }
        val activeReaderId = state.readerModeTabId
        if (readerArticle != null && (activeReaderId == null || activeReaderId !in validIds)) {
            readerArticle = null
            if (activeReaderId != null) viewModel.setReaderModeTab(null)
        }
    }
    LaunchedEffect(deviceLayout.isTablet) {
        if (!deviceLayout.isTablet && floatingWindows.isNotEmpty()) {
            floatingWindows = emptyList()
        }
    }

    val openTabletFloatingWindows: () -> Unit = {
        viewModel.closeSplitScreen()
        viewModel.dismissOverlays()
        if (floatingWindows.isEmpty()) {
            val firstTab = activeTab
            val existingOther = state.tabs.firstOrNull { it.id != firstTab.id }
            val secondTabId = existingOther?.id ?: viewModel.createHomeTabForWindow()
            val w1 = TabletFloatingWindow(
                tabId = firstTab.id,
                bounds = computeDefaultFloatingBounds(0),
                snapZone = WindowSnapZone.LEFT_HALF,
                prevFloatingBounds = computeDefaultFloatingBounds(0),
                zIndex = 1,
            )
            val w2 = TabletFloatingWindow(
                tabId = secondTabId,
                bounds = computeDefaultFloatingBounds(1),
                snapZone = WindowSnapZone.RIGHT_HALF,
                prevFloatingBounds = computeDefaultFloatingBounds(1),
                zIndex = 2,
            )
            floatingWindows = listOf(w1, w2)
            viewModel.selectTab(secondTabId, dismiss = false)
        } else {
            val newTabId = viewModel.createHomeTabForWindow()
            val maxZ = floatingWindows.maxOfOrNull { it.zIndex } ?: 0
            val bounds = computeDefaultFloatingBounds(floatingWindows.size)
            val newWin = TabletFloatingWindow(
                tabId = newTabId,
                bounds = bounds,
                snapZone = WindowSnapZone.FLOATING,
                prevFloatingBounds = bounds,
                zIndex = maxZ + 1,
            )
            floatingWindows = floatingWindows + newWin
            viewModel.selectTab(newTabId, dismiss = false)
        }
    }

    val webViewCallbacks = remember(viewModel, context, view) {
        object : BrowserEngineCallbacks by viewModel {
            override fun onLinkLongPressed(url: String, screenX: Float, screenY: Float) {
                val loc = IntArray(2)
                view.getLocationOnScreen(loc)
                linkPeekRequest = LinkPeekRequest(
                    url = url,
                    originInRoot = Offset(screenX - loc[0], screenY - loc[1]),
                )
            }

            override fun onImageLongPressed(
                imageUrl: String,
                sourceUrl: String,
                screenX: Float,
                screenY: Float,
            ) {
                onImageLongPressedWithLink(
                    imageUrl = imageUrl,
                    thumbnailUrl = null,
                    linkUrl = null,
                    sourceUrl = sourceUrl,
                    screenX = screenX,
                    screenY = screenY,
                )
            }

            override fun onImageLongPressedWithLink(
                imageUrl: String,
                thumbnailUrl: String?,
                linkUrl: String?,
                sourceUrl: String,
                screenX: Float,
                screenY: Float,
            ) {
                val loc = IntArray(2)
                view.getLocationOnScreen(loc)
                if (state.settings.hapticsEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
                imageActionRequest = ImageLongPressRequest(
                    imageUrl = imageUrl,
                    thumbnailUrl = thumbnailUrl,
                    linkUrl = linkUrl,
                    sourcePageUrl = sourceUrl,
                    userAgent = "",
                    originInRoot = Offset(screenX - loc[0], screenY - loc[1]),
                )
            }
        }
    }

    val webViewPool = remember(webViewCallbacks) {
        ChromiumWebViewPool(
            callbacks = webViewCallbacks,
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
    val dockLiveBackdropState = remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val dockLiveBackdropProvider = remember { { dockLiveBackdropState.value } }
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
    val downloadLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(downloadIdsKey, context, downloadLifecycleOwner) {
        if (downloadIdsKey.isEmpty()) {
            downloadProgressMap = emptyMap()
            return@LaunchedEffect
        }
        downloadLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val snapshot = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    DownloadProgressTracker.query(context, downloadIdsKey)
                }
                downloadProgressMap = snapshot
                val anyRunning = snapshot.values.any { it.isActive }
                if (!anyRunning) break
                delay(650L)
            }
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

    // Свайп вверх по кнопке «три точки» -> всплывающее меню с выбором пальцем
    var menuQuickSwipeVisible by remember { mutableStateOf(false) }
    var menuQuickSwipeItemBounds by remember { mutableStateOf<List<Rect>>(emptyList()) }
    var menuQuickSwipeHoveredIndex by remember { mutableStateOf<Int?>(null) }
    val quickMenuItems = remember(activeTab.isHome, state.isCurrentUrlBookmarked) {
        buildQuickMenuItems(
            isHome = activeTab.isHome,
            isBookmarked = state.isCurrentUrlBookmarked,
        )
    }

    var qrDialogUrl by remember { mutableStateOf<String?>(null) }
    var nearbyShareVisible by remember { mutableStateOf(false) }
    var nearbyShareUrl by remember { mutableStateOf("") }
    var nearbyShareInitialTab by remember { mutableStateOf(NearbyShareTab.BLUETOOTH) }
    var receivedNearbyUrl by remember { mutableStateOf<Pair<String, String>?>(null) }
    var sitePermissionsMenuVisible by remember { mutableStateOf(false) }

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

    LaunchedEffect(state.activeTabId, isSingleHomeScreen) {
        if (sitePermissionsMenuVisible) sitePermissionsMenuVisible = false
        if (linkMenuVisible) {
            linkMenuVisible = false
            linkMenuHoveredIndex = null
        }
        if (menuQuickSwipeVisible) {
            menuQuickSwipeVisible = false
            menuQuickSwipeHoveredIndex = null
        }
        if (isSingleHomeScreen) {
            pixelBackState.progress.snapTo(0f)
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
        activeTab.isLoading,
        isSingleHomeScreen,
        state.isAnyOverlayOpen,
        state.settings.dockOrbBlurEnabled,
        state.settings.lowEndDeviceMode,
        isTabsQuickScrubbing,
    ) {
        val shouldCapture = !isSingleHomeScreen &&
            !state.settings.lowEndDeviceMode &&
            (dockPinState == DockPinState.BAR || state.settings.dockOrbBlurEnabled)
        if (!shouldCapture) {
            orbBackdropBitmap = null
            dockLiveBackdropState.value = null
        } else if (!state.isAnyOverlayOpen && !isTabsQuickScrubbing) {
            val isBarDock = dockPinState == DockPinState.BAR
            // Док с доменом: >= 24 fps (цель ~25–26 fps, чтение строго в draw-фазе -> 0 рекомпозиций)
            val minIntervalMs = if (isBarDock) 38L else 280L
            val activeLoopIntervalMs = if (isBarDock) 40L else 700L
            val overlaySyncIntervalMs = 420L
            orbBlurLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var lastCaptureStartMs = 0L
                var lastOverlaySyncMs = 0L
                val captureTabId = if (!activeTab.isHome) {
                    activeTab.id
                } else {
                    state.splitScreen?.secondaryTabId
                        ?: floatingWindows.firstOrNull { w ->
                            state.tabs.any { it.id == w.tabId && !it.isHome }
                        }?.tabId
                        ?: activeTab.id
                }
                val captureNow: () -> Boolean = {
                    val startMs = android.os.SystemClock.uptimeMillis()
                    lastCaptureStartMs = startMs
                    val bmp = webViewPool.captureSnapshot(captureTabId, scale = 0.16f)
                    if (bmp != null) {
                        try {
                            val img = bmp.asImageBitmap()
                            dockLiveBackdropState.value = img
                            // Обновляем orbBackdropBitmap для оверлеев/меню лениво, чтобы не вызывать 25 рекомпозиций/с
                            if (orbBackdropBitmap == null || startMs - lastOverlaySyncMs >= overlaySyncIntervalMs) {
                                lastOverlaySyncMs = startMs
                                orbBackdropBitmap = img
                            }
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
                // Мгновенно реагируем на скролл и загрузку страницы
                launch {
                    webViewPool.visualRevision.collect {
                        val elapsed = android.os.SystemClock.uptimeMillis() - lastCaptureStartMs
                        if (elapsed < minIntervalMs) {
                            delay(minIntervalMs - elapsed)
                        }
                        captureNow()
                    }
                }
                // Для дока с доменом поддерживаем стабильные ~25 fps (видео, GIF, CSS-анимации, внутренний скролл)
                if (isBarDock || activeTab.isLoading) {
                    while (true) {
                        val elapsedSinceStart = android.os.SystemClock.uptimeMillis() - lastCaptureStartMs
                        val waitMs = (activeLoopIntervalMs - elapsedSinceStart).coerceAtLeast(16L)
                        delay(waitMs)
                        val elapsedAfterDelay = android.os.SystemClock.uptimeMillis() - lastCaptureStartMs
                        if (elapsedAfterDelay >= activeLoopIntervalMs - 2L) {
                            captureNow()
                        }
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

    // Прогресс вытягивания сохранённых сайтов из кнопки «+» и 4-пальцевого жеста
    val savedSitesPullProgress = remember { Animatable(0f) }
    var plusButtonCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    val plusButtonBounce = remember { Animatable(1f) }
    val pinchSaveState = remember { PinchSaveState() }
    var pinchFlyEvent by remember { mutableStateOf<PinchToPlusFlyEvent?>(null) }

    LaunchedEffect(state.activeTabId, isSingleHomeScreen) {
        pinchSaveState.snapReset()
    }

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

    val isFullOverlayOccludingWeb = state.isTabsOverlayOpen ||
        state.isPinnedTabsOverlayOpen ||
        state.isSettingsOverlayOpen ||
        readerArticle != null
    val visibleWebTabIds = remember(
        activeTab.id,
        activeTab.isHome,
        state.splitScreen,
        state.tabs,
        floatingWindows,
        hasFloatingWindows,
        isFullOverlayOccludingWeb,
    ) {
        if (isFullOverlayOccludingWeb) {
            emptySet()
        } else if (hasFloatingWindows) {
            val tabById = state.tabs.associateBy { it.id }
            floatingWindows
                .asSequence()
                .filter { !it.isMinimized }
                .mapNotNull { w -> tabById[w.tabId]?.takeIf { !it.isHome }?.id }
                .toSet()
        } else {
            buildSet {
                if (!activeTab.isHome) add(activeTab.id)
                val secId = state.splitScreen?.secondaryTabId
                if (secId != null && state.tabs.any { it.id == secId && !it.isHome }) {
                    add(secId)
                }
            }
        }
    }
    val hasActiveVideoPlayback = customVideoView != null || floatingVideoView != null

    LaunchedEffect(visibleWebTabIds, lifecycleOwner) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            webViewPool.syncVisibleTabs(visibleWebTabIds, resumeTimers = true)
        }
    }

    DisposableEffect(lifecycleOwner, context, visibleWebTabIds, hasActiveVideoPlayback) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.checkDefaultBrowserStatus(DefaultBrowserHelper.isDefaultBrowser(context))
                    permissionStatuses = BrowserPermissionsHelper.snapshotStatuses(context)
                    webViewPool.syncVisibleTabs(visibleWebTabIds, resumeTimers = true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (!hasActiveVideoPlayback) {
                        webViewPool.pauseAll(pauseJsTimers = false)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    webViewPool.pauseAll(pauseJsTimers = !hasActiveVideoPlayback)
                }
                else -> Unit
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

    val savedStripOpenSpring = remember {
        androidx.compose.animation.core.spring<Float>(dampingRatio = 0.84f, stiffness = 340f)
    }
    val savedStripCloseSpring = remember {
        androidx.compose.animation.core.spring<Float>(dampingRatio = 0.88f, stiffness = 390f)
    }
    LaunchedEffect(state.isSavedSitesOverlayOpen) {
        val target = if (state.isSavedSitesOverlayOpen) 1f else 0f
        if (kotlin.math.abs(savedSitesPullProgress.value - target) > 0.01f && !savedSitesPullProgress.isRunning) {
            val spec = if (target == 1f) savedStripOpenSpring else savedStripCloseSpring
            savedSitesPullProgress.animateTo(target, spec)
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

    val savedStripExpandTravelPx = with(density) { 128.dp.toPx() }
    val handleSavedSitesDragDelta: (Float) -> Unit = { dragAmount ->
        scope.launch {
            val next = (savedSitesPullProgress.value - dragAmount / savedStripExpandTravelPx).coerceIn(0f, 1.16f)
            savedSitesPullProgress.snapTo(next)
        }
    }

    val handleSavedSitesDragEnd: (Float) -> Unit = { velocityY ->
        val progressVelocity = (-velocityY / savedStripExpandTravelPx).coerceIn(-6f, 6f)
        val isOpen = state.isSavedSitesOverlayOpen
        val shouldOpen = when {
            velocityY < -320f -> true
            velocityY > 320f -> false
            isOpen -> savedSitesPullProgress.value >= 0.72f
            else -> savedSitesPullProgress.value >= 0.28f
        }
        val spec = if (shouldOpen) savedStripOpenSpring else savedStripCloseSpring
        if (shouldOpen) {
            viewModel.openSheet(ActiveSheet.SAVED_SITES)
            scope.launch {
                savedSitesPullProgress.animateTo(1f, spec, initialVelocity = progressVelocity)
            }
        } else {
            if (isOpen) viewModel.dismissOverlays()
            scope.launch {
                savedSitesPullProgress.animateTo(0f, spec, initialVelocity = progressVelocity)
            }
        }
    }

    val savedToPlusToast = context.getString(R.string.saved_sites_added_toast)
    val alreadyInPlusToast = context.getString(R.string.saved_sites_already_toast)
    val handleFourFingerPinchSave: (Float) -> Unit = { tiltZ ->
        if (!activeTab.isHome && pinchFlyEvent == null) {
            val alreadySaved = state.isCurrentUrlBookmarked
            val snapshot = webViewPool.captureSnapshot(activeTab.id)
            val currentFavicon = favicons[activeTab.id]
            val currentPinchP = pinchSaveState.liveProgress.value.coerceIn(0f, 1f)
            val handoffScale = (1f - 0.16f * currentPinchP).coerceIn(0.75f, 1f)
            val handoffCornerDp = (30f * currentPinchP).coerceIn(0f, 36f)
            if (!alreadySaved) {
                viewModel.addCurrentToBookmarks()
            }
            if (currentFavicon != null && !currentFavicon.isRecycled) {
                scope.launch { SavedFaviconStore.save(context, activeTab.url, currentFavicon) }
            }
            pinchFlyEvent = PinchToPlusFlyEvent(
                snapshot = snapshot,
                favicon = currentFavicon,
                domain = activeTab.displayDomain,
                title = activeTab.title,
                targetInRoot = plusButtonCenterInRoot,
                initialTiltZ = tiltZ,
                initialScale = handoffScale,
                initialCornerDp = handoffCornerDp,
            )
            // Плавно возвращаем живую страницу под уже закрывшим экран морфинг-слоем (без скачка)
            scope.launch {
                delay(120L)
                pinchSaveState.snapReset()
            }
            Toast.makeText(
                context,
                if (alreadySaved) alreadyInPlusToast else savedToPlusToast,
                Toast.LENGTH_SHORT,
            ).show()
        } else {
            scope.launch { pinchSaveState.settleBack() }
        }
    }

    val selectRecentTabWithZoom: (String) -> Unit = { tabId ->
        if (openingTabsTabId == null) {
            openingTabsTabId = tabId
            viewModel.selectTab(tabId, dismiss = false)
            scope.launch {
                try {
                    openingTabsProgress.snapTo(0f)
                    openingTabsProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = EwMotion.enterTween(250),
                    )
                    viewModel.dismissOverlays()
                    tabsPullProgress.snapTo(0f)
                } finally {
                    openingTabsTabId = null
                    openingTabsProgress.snapTo(0f)
                }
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
        openingTabsTabId = null
        menuQuickSwipeVisible = false
        menuQuickSwipeHoveredIndex = null
        sitePermissionsMenuVisible = false
        if (state.isTabsOverlayOpen || tabsPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            dockPinState = DockPinState.BAR
            viewModel.openSheet(ActiveSheet.TABS)
        }
    }

    val handleTogglePinnedTabs: () -> Unit = {
        openingPinnedTabId = null
        menuQuickSwipeVisible = false
        menuQuickSwipeHoveredIndex = null
        sitePermissionsMenuVisible = false
        if (state.isPinnedTabsOverlayOpen || pinnedPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            dockPinState = DockPinState.BAR
            viewModel.openSheet(ActiveSheet.PINNED_TABS)
        }
    }

    val handleToggleSettings: () -> Unit = {
        menuQuickSwipeVisible = false
        menuQuickSwipeHoveredIndex = null
        sitePermissionsMenuVisible = false
        if (state.isSettingsOverlayOpen || settingsPullProgress.value > 0.5f) {
            viewModel.dismissOverlays()
        } else {
            dockPinState = DockPinState.BAR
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

    LaunchedEffect(webViewPool, pendingCommands) {
        if (pendingCommands.isNotEmpty()) {
            val snapshot = pendingCommands.toList()
            for (cmd in snapshot) {
                webViewPool.execute(cmd)
                viewModel.onCommandHandled(cmd)
            }
        }
    }

    DisposableEffect(webViewPool) {
        onDispose { webViewPool.destroyAll() }
    }

    val anyPullPastThreshold by remember {
        derivedStateOf {
            tabsPullProgress.value > 0.05f ||
                pinnedPullProgress.value > 0.05f ||
                settingsPullProgress.value > 0.05f ||
                savedSitesPullProgress.value > 0.05f
        }
    }
    val anyOverlayOrPull = state.isAnyOverlayOpen || anyPullPastThreshold

    val pinchInterceptor = remember { FourFingerPinchInterceptor() }
    val hostActivity = remember(context) { context.findActivity() as? MainActivity }
    val canFourFingerPinchSave = !activeTab.isHome &&
        !anyOverlayOrPull &&
        !hasFloatingWindows &&
        pinchFlyEvent == null
    DisposableEffect(hostActivity, pinchInterceptor) {
        hostActivity?.fourFingerPinchInterceptor = pinchInterceptor
        onDispose {
            if (hostActivity?.fourFingerPinchInterceptor === pinchInterceptor) {
                hostActivity.fourFingerPinchInterceptor = null
            }
            pinchInterceptor.reset()
        }
    }
    SideEffect {
        pinchInterceptor.enabled = canFourFingerPinchSave
        pinchInterceptor.hapticsEnabled = state.settings.hapticsEnabled
        pinchInterceptor.state = pinchSaveState
        pinchInterceptor.viewProvider = { hostActivity?.window?.decorView }
        pinchInterceptor.scope = scope
        pinchInterceptor.onCommit = handleFourFingerPinchSave
        pinchInterceptor.density = density.density
        pinchInterceptor.screenWidthPx = hostActivity?.window?.decorView?.width?.toFloat()?.takeIf { it > 1f } ?: 1080f
    }

    val handleQuickMenuAction: (QuickMenuAction) -> Unit = { action ->
        menuQuickSwipeVisible = false
        menuQuickSwipeHoveredIndex = null
        when (action) {
            QuickMenuAction.SETTINGS -> handleToggleSettings()
            QuickMenuAction.HISTORY -> viewModel.openSheet(ActiveSheet.LIBRARY, LibrarySection.HISTORY)
            QuickMenuAction.DOWNLOADS -> viewModel.openSheet(ActiveSheet.DOWNLOADS)
            QuickMenuAction.SPLIT_SCREEN -> viewModel.openSplitScreenWithHomeOrOther()
            QuickMenuAction.TOGGLE_BOOKMARK -> viewModel.toggleBookmark()
            QuickMenuAction.RELOAD -> viewModel.reloadOrStop()
            QuickMenuAction.NEW_TAB -> viewModel.createNewTab()
        }
    }

    var introDismissed by rememberSaveable { mutableStateOf(false) }

    val isModalTutorial = state.tutorialStep == TutorialStep.WELCOME ||
        state.tutorialStep == TutorialStep.GESTURE_TIPS ||
        state.tutorialStep == TutorialStep.FINISH_TELEGRAM

    val showCinematicIntro = !introDismissed &&
        isSingleHomeScreen &&
        state.tutorialStep == TutorialStep.WELCOME &&
        state.settings.animationsEnabled &&
        effectiveAnimationMode != AnimationMode.OFF

    val anyFrostedDialogOpen = groupsDialogVisible ||
        !qrDialogUrl.isNullOrBlank() ||
        nearbyShareVisible ||
        receivedNearbyUrl != null

    val hasBlockingOverlay = customVideoView != null ||
        floatingVideoView != null ||
        pageImagesSheetVisible ||
        imageViewerRequest != null ||
        imageActionRequest != null ||
        linkPeekRequest != null ||
        readerArticle != null ||
        state.isClippingsOverlayOpen ||
        anyFrostedDialogOpen ||
        linkMenuVisible ||
        sitePermissionsMenuVisible ||
        menuQuickSwipeVisible ||
        anyOverlayOrPull ||
        showCinematicIntro ||
        isModalTutorial ||
        hasFloatingWindows ||
        state.splitScreen != null

    PredictiveBackHandler(
        enabled = !hasBlockingOverlay && !activeTab.isHome && activeTab.canGoBack,
    ) { progressFlow ->
        var lastEdge = 0
        var lastProgress = 0f
        var crossed = false
        try {
            progressFlow.collect { backEvent ->
                lastEdge = backEvent.swipeEdge
                lastProgress = backEvent.progress
                val p = (backEvent.progress * 1.15f).coerceIn(0f, 1.2f)
                if (!crossed && backEvent.progress >= 0.35f) {
                    crossed = true
                    if (state.settings.hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                pixelBackState.snapProgress(
                    value = p,
                    edge = backEvent.swipeEdge,
                    isForward = false,
                    anchorY = backEvent.touchY,
                    isSystemGesture = true,
                    thresholdReached = crossed,
                )
            }
            if (lastProgress >= 0.05f && effectiveAnimationMode != AnimationMode.OFF) {
                pixelBackState.animateCommit { viewModel.goBack() }
            } else {
                viewModel.goBack()
                pixelBackState.progress.snapTo(0f)
            }
        } catch (_: CancellationException) {
            pixelBackState.animateCancel()
        }
    }

    BackHandler(enabled = hasBlockingOverlay) {
        when {
            customVideoView != null -> webViewPool.exitFullscreenVideo()
            floatingVideoView != null -> {
                webViewPool.closeDetachedVideoView(floatingVideoView)
                floatingVideoView = null
            }
            pageImagesSheetVisible -> pageImagesSheetVisible = false
            imageViewerRequest != null -> imageViewerRequest = null
            imageActionRequest != null -> imageActionRequest = null
            linkPeekRequest != null -> linkPeekRequest = null
            readerArticle != null -> {
                readerArticle = null
                viewModel.setReaderModeTab(null)
            }
            state.isClippingsOverlayOpen -> viewModel.dismissOverlays()
            receivedNearbyUrl != null -> receivedNearbyUrl = null
            nearbyShareVisible -> nearbyShareVisible = false
            !qrDialogUrl.isNullOrBlank() -> qrDialogUrl = null
            groupsDialogVisible -> groupsDialogVisible = false
            linkMenuVisible -> {
                linkMenuVisible = false
                linkMenuHoveredIndex = null
            }
            sitePermissionsMenuVisible -> sitePermissionsMenuVisible = false
            menuQuickSwipeVisible -> {
                menuQuickSwipeVisible = false
                menuQuickSwipeHoveredIndex = null
            }
            anyOverlayOrPull -> {
                isTabsQuickScrubbing = false
                tabsQuickScrubDeltaX = 0f
                viewModel.dismissOverlays()
                scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                scope.launch { savedSitesPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            }
            showCinematicIntro -> introDismissed = true
            isModalTutorial -> viewModel.completeTutorial()
            hasFloatingWindows -> floatingWindows = emptyList()
            state.splitScreen != null -> viewModel.closeSplitScreen()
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
        sitePermissionsMenuVisible ||
        state.pendingDownload != null ||
        state.pendingPermission != null ||
        state.pendingExternalIntent != null ||
        showPermissionsPrompt ||
        showDefaultBrowserPrompt
    LaunchedEffect(anySnapshotDialogOpen, activeTab.id, isSingleHomeScreen, state.settings.lowEndDeviceMode) {
        if (anySnapshotDialogOpen && !isSingleHomeScreen && !state.settings.lowEndDeviceMode) {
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
        sitePermissionsMenuVisible ||
        menuQuickSwipeVisible ||
        linkPeekRequest != null ||
        readerArticle != null ||
        state.isClippingsOverlayOpen ||
        showPermissionsPrompt ||
        showDefaultBrowserPrompt ||
        activeFileChooserRequest != null ||
        showCinematicIntro ||
        isModalTutorial

    val openReaderModeForActiveTab: () -> Unit = {
        viewModel.dismissOverlays()
        webViewPool.extractReaderArticle(activeTab.id) { extracted ->
            if (extracted != null && extracted.blocks.isNotEmpty()) {
                readerArticle = extracted
                viewModel.setReaderModeTab(activeTab.id)
            } else {
                Toast.makeText(context, "Не удалось выделить текст статьи", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val quickClipCurrentPage: () -> Unit = {
        webViewPool.extractSelectionForClip(activeTab.id) { text, sourceUrl ->
            val payload = text.ifBlank { activeTab.title }
            if (payload.isNotBlank()) {
                viewModel.addClipping(text = payload, sourceUrl = sourceUrl.ifBlank { activeTab.url })
                clippingFlyEvent = ClippingFlyEvent(originInRoot = Offset.Zero)
                Toast.makeText(context, "Сохранено на полку вырезок", Toast.LENGTH_SHORT).show()
            }
        }
    }

    CompositionLocalProvider(
        LocalEffectiveAnimationMode provides effectiveAnimationMode,
        LocalDeviceLayoutInfo provides deviceLayout,
    ) {
    NaturalBlurHost(
        isOverlayActive = (state.isAnyOverlayOpen && !state.isSavedSitesOverlayOpen) ||
            anyFrostedDialogOpen ||
            linkMenuVisible ||
            sitePermissionsMenuVisible ||
            menuQuickSwipeVisible ||
            state.pendingDownload != null ||
            state.pendingPermission != null ||
            state.pendingExternalIntent != null ||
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
            if (sitePermissionsMenuVisible) {
                sitePermissionsMenuVisible = false
                return@NaturalBlurHost
            }
            if (menuQuickSwipeVisible) {
                menuQuickSwipeVisible = false
                menuQuickSwipeHoveredIndex = null
                return@NaturalBlurHost
            }
            if (showPermissionsPrompt || showDefaultBrowserPrompt || activeFileChooserRequest != null) {
                return@NaturalBlurHost
            }
            viewModel.dismissOverlays()
            scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            scope.launch { pinnedPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            scope.launch { settingsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
            scope.launch { savedSitesPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
        },
        captureForPills = isSingleHomeScreen,
        modifier = modifier.fillMaxSize(),
        content = {
            if (hasFloatingWindows) {
                TabletWindowWorkspaceOverlay(
                    windows = floatingWindows,
                    tabs = state.tabs,
                    activeTabId = state.activeTabId,
                    settings = state.settings,
                    pool = webViewPool,
                    pendingCommand = null,
                    onCommandHandled = {},
                    onBringToFront = { windowId ->
                        val maxZ = floatingWindows.maxOfOrNull { it.zIndex } ?: 0
                        val targetWin = floatingWindows.firstOrNull { it.id == windowId }
                        if (targetWin != null) {
                            floatingWindows = floatingWindows.map { w ->
                                if (w.id == windowId) w.copy(zIndex = maxZ + 1, isMinimized = false) else w
                            }
                            viewModel.selectTab(targetWin.tabId, dismiss = false)
                        }
                    },
                    onUpdateWindow = { windowId, transform ->
                        floatingWindows = floatingWindows.map { w ->
                            if (w.id == windowId) transform(w) else w
                        }
                    },
                    onCloseWindow = { windowId ->
                        floatingWindows = floatingWindows.filterNot { it.id == windowId }
                    },
                    onAddNewWindow = {
                        val newTabId = viewModel.createHomeTabForWindow()
                        val maxZ = floatingWindows.maxOfOrNull { it.zIndex } ?: 0
                        val bounds = computeDefaultFloatingBounds(floatingWindows.size)
                        floatingWindows = floatingWindows + TabletFloatingWindow(
                            tabId = newTabId,
                            bounds = bounds,
                            snapZone = WindowSnapZone.FLOATING,
                            prevFloatingBounds = bounds,
                            zIndex = maxZ + 1,
                        )
                        viewModel.selectTab(newTabId, dismiss = false)
                    },
                    onOpenSettings = {
                        viewModel.openSheet(ActiveSheet.SETTINGS)
                        scope.launch { settingsPullProgress.animateTo(1f, EwMotion.PullMorphOpenSpring) }
                    },
                    onOpenSearch = { tabId ->
                        viewModel.selectTab(tabId, dismiss = false)
                        viewModel.openSearch(prefillCurrentUrl = false)
                    },
                    onOpenTabs = {
                        viewModel.openSheet(ActiveSheet.TABS)
                        scope.launch { tabsPullProgress.animateTo(1f, EwMotion.PullMorphOpenSpring) }
                    },
                    onExitWindowMode = {
                        floatingWindows = emptyList()
                    },
                    snapshotBackdrop = orbBackdropBitmap,
                )
            } else {
                AnimatedContent(
                    targetState = isSingleHomeScreen,
                    transitionSpec = {
                        if (state.settings.animationsEnabled && effectiveAnimationMode != AnimationMode.OFF) {
                            (fadeIn(EwMotion.enterTween(220)) + scaleIn(initialScale = 0.96f, animationSpec = EwMotion.enterTween(260)))
                                .togetherWith(fadeOut(EwMotion.exitTween(160)) + scaleOut(targetScale = 0.97f, animationSpec = EwMotion.exitTween(160)))
                        } else {
                            fadeIn(animationSpec = tween(0)).togetherWith(fadeOut(animationSpec = tween(0)))
                        }
                    },
                    label = "home_browser_transition",
                ) { isHome ->
                    if (isHome) {
                        var betaTapCount by remember { mutableIntStateOf(0) }
                        var lastBetaTapMs by remember { mutableLongStateOf(0L) }
                        val betaUnlockedMsg = stringResource(R.string.beta_unlocked_toast)
                        InteractiveLogoCanvas(
                            showBackgroundDots = state.settings.backgroundDotsEnabled,
                            animationsEnabled = state.settings.animationsEnabled && effectiveAnimationMode != AnimationMode.OFF,
                            gyroPerspectiveEnabled = state.settings.gyroLogoPerspectiveEnabled && effectiveAnimationMode != AnimationMode.OFF,
                            isBackgroundPaused = isHomeOverlayCovered,
                            onLogoTap = {
                                if (!state.settings.betaUnlocked) {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    betaTapCount = if (now - lastBetaTapMs > 1800L) 1 else betaTapCount + 1
                                    lastBetaTapMs = now
                                    if (betaTapCount == 5) {
                                        betaTapCount = 0
                                        viewModel.updateSettings { it.copy(betaUnlocked = true) }
                                        if (state.settings.hapticsEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        Toast.makeText(context, betaUnlockedMsg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                    } else {
                        val splitState = state.splitScreen
                        val secondaryTab = splitState?.let { split ->
                            state.tabs.firstOrNull { it.id == split.secondaryTabId && it.id != activeTab.id }
                        }
                        BrowserScreen(
                            tab = activeTab,
                            settings = state.settings,
                            pool = webViewPool,
                            pendingCommand = null,
                            onCommandHandled = {},
                            onRetry = viewModel::reloadOrStop,
                            sitePolicies = state.sitePolicies,
                            isDockVisible = dockPinState == DockPinState.BAR,
                            siteAccentColor = siteAccentColor,
                            isOnline = isOnline,
                            secondaryTab = secondaryTab,
                            splitRatio = splitState?.ratio ?: 0.5f,
                            onFocusTab = { tabId -> viewModel.selectTab(tabId, dismiss = false) },
                            onSplitRatioChange = viewModel::updateSplitRatio,
                            onSwapSplitTabs = viewModel::swapSplitTabs,
                            onCloseSplit = viewModel::closeSplitScreen,
                            onBack = viewModel::goBack,
                            onForward = viewModel::goForward,
                            onDotRefresh = viewModel::reloadOrStop,
                            onNavigateUrl = { url -> viewModel.submitSearch(rawInput = url) },
                            splitTabsCount = state.tabs.size,
                            onSplitOpenSettings = {
                                viewModel.openSheet(ActiveSheet.SETTINGS)
                                scope.launch { settingsPullProgress.animateTo(1f, EwMotion.PullMorphOpenSpring) }
                            },
                            onSplitOpenSearch = { tabId ->
                                viewModel.selectTab(tabId, dismiss = false)
                                viewModel.openSearch(prefillCurrentUrl = false)
                            },
                            onSplitOpenTabs = {
                                viewModel.openSheet(ActiveSheet.TABS)
                                scope.launch { tabsPullProgress.animateTo(1f, EwMotion.PullMorphOpenSpring) }
                            },
                            snapshotBackdrop = orbBackdropBitmap,
                            isHomePaused = isHomeOverlayCovered,
                            pixelBackState = pixelBackState,
                            pinchSaveState = pinchSaveState,
                            onFourFingerPinchSave = handleFourFingerPinchSave,
                            onEditGoogleQuery = { q ->
                                viewModel.openSearch(prefillCurrentUrl = false, prefillOverride = q)
                            },
                            onGoogleRedesignActiveChange = { active ->
                                isCustomGoogleActive = active
                            },
                        )
                    }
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
                isHomeOrigin = isSingleHomeScreen,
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
                onOpenInSplitScreen = { tabId ->
                    viewModel.openSplitScreen(tabId)
                    scope.launch { tabsPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
                snapshotBackdrop = if (!isSingleHomeScreen) orbBackdropBitmap else null,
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
                isHomeOrigin = isSingleHomeScreen,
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
                        try {
                            openingPinnedProgress.snapTo(0f)
                            openingPinnedProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = EwMotion.enterTween(250),
                            )
                            viewModel.dismissOverlays()
                            pinnedPullProgress.snapTo(0f)
                        } finally {
                            openingPinnedTabId = null
                            openingPinnedProgress.snapTo(0f)
                        }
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
                snapshotBackdrop = if (!isSingleHomeScreen) orbBackdropBitmap else null,
                restoredTabEvent = state.lastRestoredTab,
            )

            // Вытягиваемое меню НАСТРОЕК (открывается свайпом вверх, как недавние вкладки)
            val settingsFallbackAlign = when {
                !isSingleHomeScreen -> Alignment.CenterHorizontally
                state.settings.homeLeftButton == HomeShortcut.SETTINGS -> Alignment.Start
                state.settings.homeRightButton == HomeShortcut.SETTINGS -> Alignment.End
                else -> Alignment.CenterHorizontally
            }
            SettingsPullMorphOverlay(
                settings = state.settings,
                progress = settingsPullProgress.value,
                buttonCenterInRoot = if (isSingleHomeScreen) settingsButtonCenterInRoot else Offset.Zero,
                fallbackAlignment = settingsFallbackAlign,
                isHomeOrigin = isSingleHomeScreen,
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
                snapshotBackdrop = if (!isSingleHomeScreen) orbBackdropBitmap else null,
            )

            // Компактная полоса сохранённых сайтов прямо над нижними кнопками (закруглённые логотипы)
            SavedSitesPullMorphOverlay(
                bookmarks = state.bookmarks,
                progress = savedSitesPullProgress.value,
                plusButtonCenterInRoot = plusButtonCenterInRoot,
                isHomeOrigin = isSingleHomeScreen,
                hapticsEnabled = state.settings.hapticsEnabled,
                tabs = state.tabs,
                favicons = favicons,
                onDragDelta = handleSavedSitesDragDelta,
                onDragEnd = handleSavedSitesDragEnd,
                onOpenUrl = { url ->
                    viewModel.dismissOverlays()
                    scope.launch { savedSitesPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                    viewModel.submitSearch(rawInput = url, openInNewTab = false)
                },
                onAddSite = { rawInput ->
                    viewModel.addBookmarkUrl(rawInput)
                },
                onDeleteSite = { url ->
                    viewModel.deleteBookmark(url)
                    val remaining = state.bookmarks.map { it.url }.filterNot { it == url }
                    scope.launch { SavedFaviconStore.removeIfUnused(context, url, remaining) }
                },
                onDismiss = {
                    viewModel.dismissOverlays()
                    scope.launch { savedSitesPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
                snapshotBackdrop = if (!isSingleHomeScreen) orbBackdropBitmap else null,
            )

            // Единый нижний док + персонализируемые кнопки главного экрана
            if (!hasFloatingWindows || state.isSearchExpanded) {
            MorphingDock(
                state = state,
                dockPinState = dockPinState,
                isTabsOverlayOpen = state.isTabsOverlayOpen ||
                    state.isPinnedTabsOverlayOpen ||
                    state.isSettingsOverlayOpen ||
                    state.isSavedSitesOverlayOpen ||
                    anyPullPastThreshold,
                tabsPullProgress = tabsPullProgress.value,
                pinnedPullProgress = pinnedPullProgress.value,
                settingsPullProgress = settingsPullProgress.value,
                tabsButtonBounceScale = tabsButtonBounce.value,
                savedSitesPullProgress = savedSitesPullProgress.value,
                plusButtonBounceScale = plusButtonBounce.value,
                urlPillAlpha = 1f,
                searchPillAlpha = 1f,
                orbBackdropBitmap = orbBackdropBitmap,
                orbBackdropProvider = dockLiveBackdropProvider,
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
                onPlusButtonPositioned = { center -> plusButtonCenterInRoot = center },
                onSavedSitesDragDelta = handleSavedSitesDragDelta,
                onSavedSitesDragEnd = handleSavedSitesDragEnd,
                onDismissSavedSites = {
                    viewModel.dismissOverlays()
                    scope.launch { savedSitesPullProgress.animateTo(0f, EwMotion.PullMorphCloseSpring) }
                },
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
                onMenuQuickSwipeStart = { rootPos ->
                    menuQuickSwipeItemBounds = emptyList()
                    menuQuickSwipeHoveredIndex = null
                    menuQuickSwipeVisible = true
                },
                onMenuQuickSwipeMove = { rootPos ->
                    if (menuQuickSwipeVisible) {
                        menuQuickSwipeHoveredIndex = resolveQuickMenuHoveredIndex(rootPos, menuQuickSwipeItemBounds)
                    }
                },
                onMenuQuickSwipeEnd = { rootPos, cancelled ->
                    if (menuQuickSwipeVisible) {
                        val hit = if (cancelled) null else {
                            resolveQuickMenuHoveredIndex(rootPos, menuQuickSwipeItemBounds) ?: menuQuickSwipeHoveredIndex
                        }
                        val target = hit?.let { quickMenuItems.getOrNull(it)?.action }
                        menuQuickSwipeVisible = false
                        menuQuickSwipeHoveredIndex = null
                        if (target != null) {
                            if (state.settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            handleQuickMenuAction(target)
                        }
                    }
                },
                isCustomGoogleActive = isCustomGoogleActive,
                onPinnedDragDelta = handlePinnedDragDelta,
                onPinnedDragEnd = handlePinnedDragEnd,
                onSettingsDragDelta = handleSettingsDragDelta,
                onSettingsDragEnd = handleSettingsDragEnd,
                onOpenSearch = { prefill ->
                    val overrideQuery = if (
                        prefill &&
                        isCustomGoogleActive &&
                        GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(activeTab.url)
                    ) {
                        GoogleSearchUrlHelper.extractQuery(activeTab.url)
                    } else {
                        null
                    }
                    viewModel.openSearch(prefillCurrentUrl = prefill, prefillOverride = overrideQuery)
                },
                onTwoFingerDomainSwipeUp = {
                    val domain = activeTab.displayDomain.trim()
                    if (activeTab.isHome || domain.isBlank()) {
                        Toast.makeText(
                            context,
                            "Откройте сайт, чтобы настроить разрешения",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        menuQuickSwipeVisible = false
                        menuQuickSwipeHoveredIndex = null
                        linkMenuVisible = false
                        linkMenuHoveredIndex = null
                        viewModel.dismissOverlays()
                        sitePermissionsMenuVisible = true
                    }
                },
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
                onOpenMenu = {
                    menuQuickSwipeVisible = false
                    menuQuickSwipeHoveredIndex = null
                    sitePermissionsMenuVisible = false
                    linkMenuVisible = false
                    linkMenuHoveredIndex = null
                    dockPinState = DockPinState.BAR
                    viewModel.openSheet(ActiveSheet.MENU)
                },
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
                siteAccentColor = siteAccentColor,
                onOpenReaderMode = openReaderModeForActiveTab,
                onOpenClippings = { viewModel.openSheet(ActiveSheet.CLIPPINGS) },
                onQuickClip = quickClipCurrentPage,
                onOpenSplitScreen = {
                    viewModel.openSplitScreenWithHomeOrOther()
                },
                onOpenFloatingWindows = openTabletFloatingWindows,
                onOpenPageImages = {
                    if (!activeTab.isHome) {
                        pageImagesSheetVisible = true
                        isLoadingPageImages = true
                        pageImagesList = emptyList()
                        webViewPool.extractPageImages(activeTab.id) { found ->
                            pageImagesList = found
                            isLoadingPageImages = false
                        }
                    }
                },
            )
            }

            // Меню настроек разрешений сайта по свайпу двумя пальцами вверх по домену
            val currentSiteDomain = activeTab.displayDomain.trim()
            SitePermissionsSheetOverlay(
                visible = sitePermissionsMenuVisible && !activeTab.isHome && currentSiteDomain.isNotBlank(),
                domain = currentSiteDomain,
                isSecure = activeTab.isSecure,
                settings = state.settings,
                policy = state.sitePolicies[currentSiteDomain],
                anchorBoundsInRoot = compactUrlPillBounds,
                backdropSnapshot = orbBackdropBitmap,
                hapticsEnabled = state.settings.hapticsEnabled,
                blurEnabled = !state.settings.lowEndDeviceMode,
                onUpdateSitePolicy = viewModel::updateSitePolicy,
                onResetSitePolicy = viewModel::resetSitePolicy,
                onDismiss = { sitePermissionsMenuVisible = false },
            )

            // Всплывающее меню с блюром при свайпе вверх по кнопке «три точки»
            val isLandscapeQuickMenu = androidx.compose.ui.platform.LocalConfiguration.current.let {
                it.screenWidthDp > it.screenHeightDp
            }
            MenuQuickSwipeOverlay(
                visible = menuQuickSwipeVisible,
                items = quickMenuItems,
                hoveredIndex = menuQuickSwipeHoveredIndex,
                anchorCenterInRoot = menuButtonCenterInRoot,
                isLandscape = isLandscapeQuickMenu,
                hapticsEnabled = state.settings.hapticsEnabled,
                blurEnabled = !state.settings.lowEndDeviceMode,
                onItemBoundsChanged = { bounds -> menuQuickSwipeItemBounds = bounds },
                onActionSelected = handleQuickMenuAction,
                onDismiss = {
                    menuQuickSwipeVisible = false
                    menuQuickSwipeHoveredIndex = null
                },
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

            // Иммерсивный вылет всего экрана сайта с лёгким 3D-наклоном в кнопку «+» (жест 4 пальцами)
            PinchToPlusFlyOverlay(
                event = pinchFlyEvent,
                onLandingBounce = {
                    if (state.settings.hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    scope.launch {
                        plusButtonBounce.snapTo(1.26f)
                        plusButtonBounce.animateTo(1f, EwMotion.BounceSpringFloat)
                    }
                },
                onFinished = {
                    pinchFlyEvent = null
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
                step = if (showCinematicIntro) null else state.tutorialStep,
                plusButtonBounds = if (isSingleHomeScreen) plusButtonBounds else Rect.Zero,
                settingsButtonBounds = if (isSingleHomeScreen) settingsButtonBounds else Rect.Zero,
                tabsButtonBounds = if (isSingleHomeScreen) tabsButtonBounds else Rect.Zero,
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

            // Кинематографичное вступление при первом запуске перед приветствием туториала
            CinematicIntroOverlay(
                visible = showCinematicIntro,
                settingsButtonBounds = settingsButtonBounds,
                plusButtonBounds = plusButtonBounds,
                tabsButtonBounds = tabsButtonBounds,
                onComplete = { introDismissed = true },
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
                backdropSnapshot = orbBackdropBitmap,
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
                backdropSnapshot = orbBackdropBitmap,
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
                backdropSnapshot = orbBackdropBitmap,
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
            // №1 «Заглянуть по ссылке» (живой предпросмотр)
            linkPeekRequest?.let { peek ->
                LinkPeekPreviewOverlay(
                    request = peek,
                    javaScriptEnabled = state.settings.javaScriptEnabled,
                    hapticsEnabled = state.settings.hapticsEnabled,
                    accentColor = effectiveAccentColor,
                    onDismiss = { linkPeekRequest = null },
                    onOpenInCurrentTab = { url ->
                        linkPeekRequest = null
                        viewModel.submitSearch(rawInput = url, openInNewTab = false)
                    },
                    onOpenInNewTab = { url ->
                        linkPeekRequest = null
                        viewModel.openUrlInNewTab(url)
                    },
                    onCopyLink = { url ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("url", url))
                        Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                    },
                )
            }

            // Баннер успешного сохранения фото в галерею с кнопкой «Открыть»
            LaunchedEffect(savedImageBanner) {
                if (savedImageBanner != null) {
                    delay(4500L)
                    savedImageBanner = null
                }
            }
            SavedImageBanner(
                banner = savedImageBanner,
                accentColor = effectiveAccentColor,
                onOpenGallery = { banner ->
                    savedImageBanner = null
                    val viewIntent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        setDataAndType(banner.uri, banner.mimeType)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(viewIntent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Фото сохранено в папку Pictures/EugeneW", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { savedImageBanner = null },
                modifier = Modifier
                    .align(if (deviceLayout.isTablet) Alignment.TopEnd else Alignment.TopCenter)
                    .padding(top = 18.dp, end = if (deviceLayout.isTablet) 16.dp else 0.dp),
            )

            val launchSaveImage: (ImageLongPressRequest, String) -> Unit = { req, targetUrl ->
                if (!isSavingImage) {
                    isSavingImage = true
                    scope.launch {
                        val result = try {
                            ImageDownloader.saveImageToGallery(
                                context = context,
                                imageUrl = targetUrl,
                                pageUrl = req.sourcePageUrl,
                                userAgent = req.userAgent,
                            )
                        } finally {
                            isSavingImage = false
                        }
                        when (result) {
                            is ImageDownloadResult.Success -> {
                                val origin = req.originInRoot
                                imageActionRequest = null
                                downloadJustStartedPulse = true
                                if (state.settings.animationsEnabled &&
                                    state.settings.particleAnimationsEnabled &&
                                    origin != Offset.Zero
                                ) {
                                    downloadOrbEvent = DownloadOrbFlyEvent(
                                        originInRoot = origin,
                                        targetInRoot = menuButtonCenterInRoot,
                                    )
                                }
                                if (BrowserSecurity.isSafeWebUrl(result.sourceUrl)) {
                                    viewModel.onDownloadStarted(
                                        url = result.sourceUrl,
                                        fileName = result.fileName,
                                        mimeType = result.mimeType,
                                        contentLength = result.sizeBytes,
                                        systemDownloadId = -1L,
                                    )
                                }
                                savedImageBanner = SavedImageBannerState(
                                    uri = result.uri,
                                    fileName = result.fileName,
                                    mimeType = result.mimeType,
                                    count = 1,
                                )
                            }
                            is ImageDownloadResult.Error -> {
                                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }

            val launchShareImage: (ImageLongPressRequest, String) -> Unit = { req, targetUrl ->
                if (!isSharingImage) {
                    isSharingImage = true
                    scope.launch {
                        val shared = try {
                            ImageDownloader.prepareShareImageUri(
                                context = context,
                                imageUrl = targetUrl,
                                pageUrl = req.sourcePageUrl,
                                userAgent = req.userAgent,
                            )
                        } finally {
                            isSharingImage = false
                        }
                        if (shared != null) {
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = shared.second
                                putExtra(android.content.Intent.EXTRA_STREAM, shared.first)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Поделиться фото"))
                        } else if (BrowserSecurity.isSafeWebUrl(targetUrl)) {
                            val urlIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, targetUrl)
                            }
                            context.startActivity(android.content.Intent.createChooser(urlIntent, "Поделиться ссылкой"))
                        } else {
                            Toast.makeText(context, "Не удалось подготовить фото для отправки", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            // Компактное анимированное меню выбора фото (ровно 2 кнопки: «Скачать» и «Посмотреть»)
            imageActionRequest?.let { req ->
                val currentUa = remember(activeTab.id) { webViewPool.getUserAgent(activeTab.id) }
                val enrichedReq = remember(req, currentUa) {
                    if (req.userAgent.isBlank()) req.copy(userAgent = currentUa) else req
                }
                ImageActionSheetOverlay(
                    request = enrichedReq,
                    accentColor = effectiveAccentColor,
                    isSaving = isSavingImage,
                    backdropSnapshot = if (!activeTab.isHome) orbBackdropBitmap else null,
                    onSaveToGallery = { targetUrl -> launchSaveImage(enrichedReq, targetUrl) },
                    onOpenViewer = { viewerReq ->
                        imageActionRequest = null
                        imageViewerRequest = viewerReq
                    },
                    onDismiss = { imageActionRequest = null },
                )
            }

            // Отдельное окно просмотра фотографии с зумом и всеми дополнительными действиями
            imageViewerRequest?.let { req ->
                val currentUa = remember(activeTab.id) { webViewPool.getUserAgent(activeTab.id) }
                val enrichedReq = remember(req, currentUa) {
                    if (req.userAgent.isBlank()) req.copy(userAgent = currentUa) else req
                }
                ImageViewerOverlay(
                    request = enrichedReq,
                    accentColor = effectiveAccentColor,
                    isSaving = isSavingImage,
                    isSharing = isSharingImage,
                    onSaveToGallery = { targetUrl -> launchSaveImage(enrichedReq, targetUrl) },
                    onShareImage = { targetUrl -> launchShareImage(enrichedReq, targetUrl) },
                    onOpenImageInNewTab = { targetUrl ->
                        imageViewerRequest = null
                        viewModel.openUrlInNewTab(targetUrl)
                    },
                    onClipToShelf = { targetUrl ->
                        val origin = enrichedReq.originInRoot
                        imageViewerRequest = null
                        viewModel.addClipping(imageUrl = targetUrl, sourceUrl = enrichedReq.sourcePageUrl)
                        clippingFlyEvent = ClippingFlyEvent(originInRoot = origin)
                        Toast.makeText(context, "Сохранено на полку вырезок", Toast.LENGTH_SHORT).show()
                    },
                    onPeekLink = { linkUrl ->
                        val origin = enrichedReq.originInRoot
                        imageViewerRequest = null
                        linkPeekRequest = LinkPeekRequest(url = linkUrl, originInRoot = origin)
                    },
                    onCopyImageUrl = { targetUrl ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("url", targetUrl))
                        Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                    },
                    onOpenAllPageImages = {
                        imageViewerRequest = null
                        pageImagesSheetVisible = true
                        isLoadingPageImages = true
                        pageImagesList = emptyList()
                        webViewPool.extractPageImages(activeTab.id) { found ->
                            pageImagesList = found
                            isLoadingPageImages = false
                        }
                    },
                    onDismiss = { imageViewerRequest = null },
                )
            }

            // Пакетная галерея всех фото с открытой страницы
            if (pageImagesSheetVisible) {
                val currentUa = remember(activeTab.id) { webViewPool.getUserAgent(activeTab.id) }
                PageImagesGallerySheet(
                    images = pageImagesList,
                    pageUrl = activeTab.url,
                    userAgent = currentUa,
                    accentColor = effectiveAccentColor,
                    isLoadingList = isLoadingPageImages,
                    isBatchSaving = isBatchSavingImages,
                    savedProgress = batchSavedCount,
                    totalToSave = batchTotalCount,
                    backdropSnapshot = if (!activeTab.isHome) orbBackdropBitmap else null,
                    onDownloadSelected = { selectedUrls ->
                        if (!isBatchSavingImages && selectedUrls.isNotEmpty()) {
                            isBatchSavingImages = true
                            batchSavedCount = 0
                            batchTotalCount = selectedUrls.size
                            scope.launch {
                                var lastSuccess: ImageDownloadResult.Success? = null
                                var okCount = 0
                                try {
                                    for (url in selectedUrls) {
                                        val res = ImageDownloader.saveImageToGallery(
                                            context = context,
                                            imageUrl = url,
                                            pageUrl = activeTab.url,
                                            userAgent = currentUa,
                                        )
                                        if (res is ImageDownloadResult.Success) {
                                            okCount++
                                            lastSuccess = res
                                            if (BrowserSecurity.isSafeWebUrl(res.sourceUrl)) {
                                                viewModel.onDownloadStarted(
                                                    url = res.sourceUrl,
                                                    fileName = res.fileName,
                                                    mimeType = res.mimeType,
                                                    contentLength = res.sizeBytes,
                                                    systemDownloadId = -1L,
                                                )
                                            }
                                        }
                                        batchSavedCount++
                                    }
                                } finally {
                                    isBatchSavingImages = false
                                }
                                if (lastSuccess != null) {
                                    pageImagesSheetVisible = false
                                    downloadJustStartedPulse = true
                                    savedImageBanner = SavedImageBannerState(
                                        uri = lastSuccess.uri,
                                        fileName = lastSuccess.fileName,
                                        mimeType = lastSuccess.mimeType,
                                        count = okCount,
                                    )
                                } else {
                                    Toast.makeText(context, "Не удалось скачать выбранные фото", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    onInspectImage = { imgUrl ->
                        pageImagesSheetVisible = false
                        imageViewerRequest = ImageLongPressRequest(
                            imageUrl = imgUrl,
                            sourcePageUrl = activeTab.url,
                            userAgent = currentUa,
                        )
                    },
                    onDismiss = {
                        if (!isBatchSavingImages) {
                            pageImagesSheetVisible = false
                        }
                    },
                )
            }

            // №3 «Полка вырезок» + полёт точки
            if (state.isClippingsOverlayOpen) {
                ClippingsShelfOverlay(
                    clippings = state.clippings,
                    accentColor = effectiveAccentColor,
                    snapshotBackdrop = if (!activeTab.isHome) orbBackdropBitmap else null,
                    onCopyText = { text ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("clipping", text))
                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                    },
                    onOpenSource = { sourceUrl ->
                        viewModel.dismissOverlays()
                        viewModel.openExternalUrl(sourceUrl)
                    },
                    onDelete = viewModel::deleteClipping,
                    onClearAll = viewModel::clearClippings,
                    onDismiss = viewModel::dismissOverlays,
                )
            }

            clippingFlyEvent?.let { evt ->
                ClippingFlyOverlay(
                    event = evt,
                    accentColor = effectiveAccentColor,
                    onFinished = { clippingFlyEvent = null },
                )
            }

            // №4 «Режим чтения»
            readerArticle?.let { article ->
                ReaderModeOverlay(
                    article = article,
                    accentColor = effectiveAccentColor,
                    onClipText = { snippet ->
                        viewModel.addClipping(text = snippet, sourceUrl = article.sourceUrl)
                        clippingFlyEvent = ClippingFlyEvent(originInRoot = Offset.Zero)
                        Toast.makeText(context, "Сохранено на полку вырезок", Toast.LENGTH_SHORT).show()
                    },
                    onClose = {
                        readerArticle = null
                        viewModel.setReaderModeTab(null)
                    },
                )
            }
        },
    )

    // №5 «Плавающее видео» (свайп вниз из полноэкранного плеера)
    val detachedVideo = floatingVideoView
    if (detachedVideo != null) {
        FloatingVideoOverlay(
            videoView = detachedVideo,
            onExpand = {
                floatingVideoView = null
                webViewPool.reattachCustomVideoView(detachedVideo)
            },
            onClose = {
                webViewPool.closeDetachedVideoView(detachedVideo)
                floatingVideoView = null
            },
        )
    }

    // Fullscreen HTML5 video container covering all browser chrome and overlays (swipe down -> floating PiP!)
    val videoView = customVideoView
    if (videoView != null) {
        var videoDragY by remember { mutableFloatStateOf(0f) }
        val popOutThresholdPx = with(density) { 100.dp.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(videoView) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (videoDragY >= popOutThresholdPx) {
                                val detached = webViewPool.detachCustomVideoView()
                                if (detached != null) floatingVideoView = detached
                            }
                            videoDragY = 0f
                        },
                        onDragCancel = { videoDragY = 0f },
                        onVerticalDrag = { _, dy ->
                            videoDragY = (videoDragY + dy).coerceAtLeast(0f)
                        },
                    )
                },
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
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = (videoDragY / (popOutThresholdPx * 2.2f)).coerceIn(0f, 0.35f)
                        translationY = videoDragY * 0.45f
                        scaleX = 1f - t
                        scaleY = 1f - t
                    },
            )
            // Компактная кнопка сворачивания в плавающее окошко
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            ) {
                IconButton(
                    onClick = {
                        val detached = webViewPool.detachCustomVideoView()
                        if (detached != null) floatingVideoView = detached
                    },
                    modifier = Modifier.testTag("video_popout_pip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Свернуть в плавающее окно",
                        tint = Color.White,
                    )
                }
            }
        }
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
