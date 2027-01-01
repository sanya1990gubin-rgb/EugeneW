package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.engine.ChromiumWebViewHost
import com.example.engine.ChromiumWebViewPool
import com.example.engine.EngineCommand
import com.example.features.effects.PinchSaveState
import com.example.ui.theme.EwShapes

/**
 * Экран активной веб-вкладки на движке Chromium WebView с функциями EugeneW 1.3 «Живой браузер»:
 * - №2 Две вкладки сразу (SplitScreenContainer)
 * - №6 Жидкий свайп назад/вперёд от края (LiquidEdgeGestureOverlay)
 * - №7 Обновление страницы сеткой точек (DotGridPullRefreshOverlay)
 * - №8 Цвет сайта в полосе прогресса
 * - №9 Интерактивный офлайн-экран со срастающейся сетью точек (OfflineConstellationScreen)
 */
@Composable
fun BrowserScreen(
    tab: BrowserTab,
    settings: BrowserSettings,
    pool: ChromiumWebViewPool,
    pendingCommand: EngineCommand?,
    onCommandHandled: () -> Unit,
    onRetry: () -> Unit,
    sitePolicies: Map<String, com.example.core.model.SiteSecurityPolicy> = emptyMap(),
    isDockVisible: Boolean = true,
    siteAccentColor: Color? = null,
    isOnline: Boolean = true,
    secondaryTab: BrowserTab? = null,
    splitRatio: Float = 0.5f,
    onFocusTab: (String) -> Unit = {},
    onSplitRatioChange: (Float) -> Unit = {},
    onSwapSplitTabs: () -> Unit = {},
    onCloseSplit: () -> Unit = {},
    onBack: () -> Unit = {},
    onForward: () -> Unit = {},
    onDotRefresh: () -> Unit = onRetry,
    onNavigateUrl: (String) -> Unit = {},
    splitTabsCount: Int = 1,
    onSplitOpenSettings: () -> Unit = {},
    onSplitOpenSearch: (tabId: String) -> Unit = {},
    onSplitOpenTabs: () -> Unit = {},
    snapshotBackdrop: ImageBitmap? = null,
    isHomePaused: Boolean = false,
    pixelBackState: PixelBackState = remember { PixelBackState() },
    pinchSaveState: PinchSaveState = remember { PinchSaveState() },
    onFourFingerPinchSave: (tiltZ: Float) -> Unit = {},
    onEditGoogleQuery: (String) -> Unit = {},
    onGoogleRedesignActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val resolvedAccent = siteAccentColor ?: MaterialTheme.colorScheme.primary
    val animatedAccent by animateColorAsState(
        targetValue = resolvedAccent,
        animationSpec = EwMotion.enterTween(360),
        label = "browser_site_accent",
    )

    LaunchedEffect(sitePolicies) {
        pool.updateSitePolicies(sitePolicies)
    }

    // Монохромный шнур обновления из правого верхнего угла (0% случайных обновлений при листании)
    val pullCordState = remember { PullCordState() }
    LaunchedEffect(pool) {
        pool.setPullRefreshListeners(null, null)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = tab.progress.coerceIn(0f, 1f),
        animationSpec = EwMotion.GentleSpringFloat,
        label = "browser_load_progress",
    )

    val progressBarHeight by animateDpAsState(
        targetValue = if (tab.isLoading && animatedProgress > 0f && animatedProgress < 1f) 2.5.dp else 0.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "browser_progress_height",
    )

    val looksOfflineError = tab.errorMessage != null && (
        !isOnline ||
            tab.errorMessage.contains("ERR_INTERNET_DISCONNECTED", ignoreCase = true) ||
            tab.errorMessage.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true) ||
            tab.errorMessage.contains("ERR_NETWORK_CHANGED", ignoreCase = true) ||
            tab.errorMessage.contains("ERR_ADDRESS_UNREACHABLE", ignoreCase = true)
        )

    // Перерисованный монохромный интерфейс Google
    val isGoogleUrl = secondaryTab == null &&
        settings.customGoogleUiEnabled &&
        GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(tab.url)
    val googleSearchKey = remember(tab.url) {
        GoogleSearchUrlHelper.searchStateKey(tab.url)
    }
    var bypassedGoogleKey by remember(tab.id) { mutableStateOf<String?>(null) }
    var googlePageData by remember(tab.id, googleSearchKey) { mutableStateOf<GoogleSearchPageData?>(null) }
    var isExtractingGoogle by remember(tab.id, googleSearchKey) { mutableStateOf(false) }
    var hasCompletedLoadExtract by remember(tab.id, googleSearchKey) { mutableStateOf(false) }
    var extractTrigger by remember(tab.id) { mutableIntStateOf(0) }

    val isGoogleBypassed = bypassedGoogleKey == googleSearchKey || googlePageData?.isCaptchaOrConsent == true
    val showGoogleRedesign = isGoogleUrl &&
        !looksOfflineError &&
        !isGoogleBypassed

    LaunchedEffect(showGoogleRedesign) {
        onGoogleRedesignActiveChange(showGoogleRedesign)
    }
    DisposableEffect(Unit) {
        onDispose { onGoogleRedesignActiveChange(false) }
    }

    LaunchedEffect(tab.id, googleSearchKey, tab.isLoading, isGoogleUrl, isGoogleBypassed, extractTrigger) {
        if (!isGoogleUrl || isGoogleBypassed || GoogleSearchUrlHelper.isGoogleHomepageUrl(tab.url)) {
            isExtractingGoogle = false
            return@LaunchedEffect
        }
        if (hasCompletedLoadExtract && googlePageData?.hasAnyContent == true && !tab.isLoading) {
            isExtractingGoogle = false
            return@LaunchedEffect
        }
        isExtractingGoogle = true
        val retryDelaysMs = if (tab.isLoading) {
            longArrayOf(2200L, 1400L, 1600L)
        } else {
            longArrayOf(120L, 380L, 750L, 1200L, 1800L, 2600L)
        }
        for (waitMs in retryDelaysMs) {
            delay(waitMs)
            val parsed = suspendCancellableCoroutine<GoogleSearchPageData?> { cont ->
                pool.extractGoogleSearch(tab.id, fallbackUrl = tab.url) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
            if (parsed != null) {
                if (parsed.isCaptchaOrConsent || parsed.hasAnyContent || parsed.isExplicitNoResults) {
                    googlePageData = parsed
                    if (!tab.isLoading) hasCompletedLoadExtract = true
                    break
                }
                if (googlePageData == null) {
                    googlePageData = parsed
                }
            }
        }
        isExtractingGoogle = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        // Задний план в стиле Google Pixel, проявляющийся при свайпе назад/вперёд
        PixelBackBackdrop(state = pixelBackState)

        val backShiftPx = with(density) { 26.dp.toPx() }
        val backBorderColor = MaterialTheme.colorScheme.outlineVariant

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val backP = pixelBackState.progress.value
                    val visualBackP = backP.coerceIn(0f, 1f)
                    val backDir = if (pixelBackState.edge == 0) 1f else -1f
                    val baseScale = if (backP > 0.002f) 1f - 0.11f * visualBackP else 1f
                    val pinchP = pinchSaveState.liveProgress.value.coerceIn(0f, 1.15f)
                    val pinchVisualP = pinchP.coerceIn(0f, 1f)
                    val pinchScale = if (pinchP > 0.002f) 1f - 0.16f * pinchVisualP else 1f
                    val s = baseScale * pullCordState.pageRecoilScale.value * pinchScale
                    scaleX = s
                    scaleY = s
                    if (pinchP > 0.002f) {
                        cameraDistance = 18f * density.density
                        rotationZ = pinchSaveState.liveTiltZ.value
                        rotationX = 5.5f * pinchVisualP
                    } else {
                        rotationZ = 0f
                        rotationX = 0f
                    }
                    val activeRoundP = maxOf(visualBackP, pinchVisualP)
                    if (activeRoundP > 0.002f) {
                        translationX = if (backP > 0.002f) backDir * backShiftPx * visualBackP else 0f
                        shape = RoundedCornerShape((30f * activeRoundP).dp)
                        clip = true
                        shadowElevation = (14f * activeRoundP).dp.toPx()
                    } else {
                        translationX = 0f
                        clip = false
                        shadowElevation = 0f
                    }
                }
                .drawWithContent {
                    drawContent()
                    val visualBackP = pixelBackState.progress.value.coerceIn(0f, 1f)
                    val pinchVisualP = pinchSaveState.liveProgress.value.coerceIn(0f, 1f)
                    val activeRoundP = maxOf(visualBackP, pinchVisualP)
                    if (activeRoundP > 0.005f) {
                        val radiusPx = (30f * activeRoundP).dp.toPx()
                        val borderAlpha = if (pinchVisualP > visualBackP) {
                            if (pinchSaveState.thresholdReached) 0.72f * pinchVisualP else 0.36f * pinchVisualP
                        } else {
                            0.5f * visualBackP
                        }
                        drawRoundRect(
                            color = backBorderColor.copy(alpha = borderAlpha),
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                            style = Stroke(width = (if (pinchSaveState.thresholdReached) 2.dp else 1.dp).toPx()),
                        )
                    }
                },
        ) {
            if (secondaryTab != null) {
                SplitScreenContainer(
                    primaryTab = tab,
                    secondaryTab = secondaryTab,
                    activeTabId = tab.id,
                    initialRatio = splitRatio,
                    accentColor = animatedAccent,
                    hapticsEnabled = settings.hapticsEnabled,
                    onRatioCommitted = onSplitRatioChange,
                    onFocusTab = onFocusTab,
                    onSwapTabs = onSwapSplitTabs,
                    onCloseSplit = onCloseSplit,
                    snapshotBackdrop = snapshotBackdrop,
                    modifier = Modifier.fillMaxSize(),
                ) { paneTab, isFocused ->
                    if (paneTab.isHome) {
                        SplitHomePane(
                            tabsCount = splitTabsCount,
                            showBackgroundDots = settings.backgroundDotsEnabled,
                            animationsEnabled = settings.animationsEnabled,
                            gyroPerspectiveEnabled = settings.gyroLogoPerspectiveEnabled,
                            hapticsEnabled = settings.hapticsEnabled,
                            onOpenSettings = {
                                onFocusTab(paneTab.id)
                                onSplitOpenSettings()
                            },
                            onOpenSearch = {
                                onFocusTab(paneTab.id)
                                onSplitOpenSearch(paneTab.id)
                            },
                            onOpenTabs = {
                                onFocusTab(paneTab.id)
                                onSplitOpenTabs()
                            },
                            isBackgroundPaused = isHomePaused,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        ChromiumWebViewHost(
                            tabId = paneTab.id,
                            url = paneTab.url,
                            isDesktopMode = paneTab.isDesktopMode,
                            settings = settings,
                            pool = pool,
                            pendingCommand = if (isFocused) pendingCommand else null,
                            onCommandHandled = { if (isFocused) onCommandHandled() },
                            pausePreviousOnAttach = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                ChromiumWebViewHost(
                    tabId = tab.id,
                    url = tab.url,
                    isDesktopMode = tab.isDesktopMode,
                    settings = settings,
                    pool = pool,
                    pendingCommand = pendingCommand,
                    onCommandHandled = onCommandHandled,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Монохромный перерисованный Google поверх WebView (с сохранением всех ссылок и кнопок)
            AnimatedVisibility(
                visible = showGoogleRedesign,
                enter = fadeIn(EwMotion.enterTween(180)),
                exit = fadeOut(EwMotion.exitTween(140)),
            ) {
                GoogleRedesignOverlay(
                    currentUrl = tab.url,
                    isLoading = tab.isLoading,
                    isExtracting = isExtractingGoogle,
                    pageData = googlePageData,
                    hapticsEnabled = settings.hapticsEnabled,
                    onNavigateUrl = onNavigateUrl,
                    onEditQuery = onEditGoogleQuery,
                    onRefresh = {
                        googlePageData = null
                        extractTrigger += 1
                        onDotRefresh()
                    },
                    onShowOriginalWeb = { bypassedGoogleKey = googleSearchKey },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Компактная кнопка возврата в монохромный вид EW, когда открыт обычный Google / капча / согласие
        AnimatedVisibility(
            visible = isGoogleUrl && !looksOfflineError && isGoogleBypassed,
            enter = fadeIn(EwMotion.enterTween(180)) + scaleIn(initialScale = 0.88f),
            exit = fadeOut(EwMotion.exitTween(120)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 64.dp),
        ) {
            val returnInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurface,
                contentColor = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .ewPressScale(returnInteraction, pressedScale = 0.92f)
                    .clickable(
                        interactionSource = returnInteraction,
                        indication = null,
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            bypassedGoogleKey = null
                            googlePageData = null
                            extractTrigger += 1
                        },
                    )
                    .testTag("google_return_to_ew_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Вид EW",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }

        // Полоса загрузки сверху с цветом открытого сайта (#8)
        if (progressBarHeight > 0.1.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(progressBarHeight)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(progressBarHeight)
                        .background(animatedAccent),
                )
            }
        }

        // №6 Возвращение назад/вперёд в стиле Google Pixel по свайпу от края
        if (settings.edgeGesturesEnabled && secondaryTab == null && isDockVisible) {
            LiquidEdgeGestureOverlay(
                canGoBack = tab.canGoBack,
                canGoForward = tab.canGoForward,
                enabled = settings.edgeGesturesEnabled,
                accentColor = animatedAccent,
                hapticsEnabled = settings.hapticsEnabled,
                onBack = onBack,
                onForward = onForward,
                pixelBackState = pixelBackState,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // №7 Обновление страницы верёвкой из правого верхнего угла + вспышка (исключает случайное обновление при скролле)
        PullCordRefreshOverlay(
            enabled = settings.dotPullRefreshEnabled && !looksOfflineError,
            state = pullCordState,
            hapticsEnabled = settings.hapticsEnabled,
            snapshotBackdrop = snapshotBackdrop,
            onRefresh = {
                if (showGoogleRedesign) {
                    googlePageData = null
                    extractTrigger += 1
                }
                onDotRefresh()
            },
            modifier = Modifier.fillMaxSize(),
        )

        // №9 Интерактивный офлайн-экран со срастающейся сетью точек
        if (looksOfflineError) {
            OfflineConstellationScreen(
                domain = tab.displayDomain,
                isOnline = isOnline,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Спокойное сообщение об ошибке загрузки страницы или блокировке безопасности
            AnimatedVisibility(
                visible = tab.errorMessage != null,
                enter = fadeIn() + scaleIn(initialScale = 0.92f, animationSpec = EwMotion.SpatialSpringFloat),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                val retryInteraction = remember { MutableInteractionSource() }
                val errorText = tab.errorMessage?.takeIf { it.isNotBlank() && it != "error" }
                    ?: stringResource(R.string.page_load_error)
                NaturalBlurSurface(
                    shape = EwShapes.Sheet,
                    elevation = NaturalBlurElevation.Primary,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 380.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (tab.displayDomain.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tab.displayDomain,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onRetry,
                            interactionSource = retryInteraction,
                            shape = EwShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = animatedAccent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .ewPressScale(retryInteraction, pressedScale = 0.93f)
                                .testTag("error_retry_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.retry))
                        }
                    }
                }
            }
        }
    }
}
