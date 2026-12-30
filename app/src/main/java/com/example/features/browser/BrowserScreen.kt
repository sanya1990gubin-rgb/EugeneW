package com.example.features.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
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
    splitTabsCount: Int = 1,
    onSplitOpenSettings: () -> Unit = {},
    onSplitOpenSearch: (tabId: String) -> Unit = {},
    onSplitOpenTabs: () -> Unit = {},
    snapshotBackdrop: ImageBitmap? = null,
    isHomePaused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val resolvedAccent = siteAccentColor ?: MaterialTheme.colorScheme.primary
    val animatedAccent by animateColorAsState(
        targetValue = resolvedAccent,
        animationSpec = EwMotion.enterTween(360),
        label = "browser_site_accent",
    )

    LaunchedEffect(sitePolicies) {
        pool.updateSitePolicies(sitePolicies)
    }

    // Состояние натяжения сетки точек для pull-to-refresh (#7)
    var pullDistancePx by remember { mutableFloatStateOf(0f) }
    val refreshThresholdPx = with(density) { 88.dp.toPx() }
    val pullFraction = (pullDistancePx / refreshThresholdPx).coerceIn(0f, 1.25f)

    DisposableEffect(pool, settings.dotPullRefreshEnabled, onDotRefresh, refreshThresholdPx) {
        if (settings.dotPullRefreshEnabled) {
            pool.setPullRefreshListeners(
                onDelta = { dy ->
                    pullDistancePx = (pullDistancePx + dy * 0.62f).coerceIn(0f, refreshThresholdPx * 1.4f)
                },
                onRelease = {
                    val shouldRefresh = pullDistancePx >= refreshThresholdPx
                    pullDistancePx = 0f
                    if (shouldRefresh) {
                        onDotRefresh()
                    }
                },
            )
        } else {
            pool.setPullRefreshListeners(null, null)
            pullDistancePx = 0f
        }
        onDispose {
            pool.setPullRefreshListeners(null, null)
        }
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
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

        // №7 Обновление страницы сеткой точек с бегущим импульсом
        if (settings.dotPullRefreshEnabled && (pullFraction > 0.02f || tab.isLoading)) {
            DotGridPullRefreshOverlay(
                pullFraction = pullFraction,
                isRefreshing = tab.isLoading && pullFraction <= 0.02f,
                accentColor = animatedAccent,
                dotColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(104.dp),
            )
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

        // №6 Жидкие капли «назад» / «вперёд» по краям экрана
        if (settings.edgeGesturesEnabled && secondaryTab == null && isDockVisible) {
            LiquidEdgeGestureOverlay(
                canGoBack = tab.canGoBack,
                canGoForward = tab.canGoForward,
                enabled = settings.edgeGesturesEnabled,
                accentColor = animatedAccent,
                hapticsEnabled = settings.hapticsEnabled,
                onBack = onBack,
                onForward = onForward,
                modifier = Modifier.fillMaxSize(),
            )
        }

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
