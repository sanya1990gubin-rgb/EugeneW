package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.media.ImageDownloader
import com.example.core.model.BrowserSettings
import com.example.core.model.PendingDownloadRequest
import com.example.core.model.PendingExternalIntentRequest
import com.example.core.model.ProxyMode
import com.example.core.model.SitePermissionRequest
import com.example.core.model.SitePermissionType
import com.example.core.model.SiteSecurityPolicy
import com.example.core.security.AdBlockerEngine
import com.example.core.security.BrowserSecurity
import com.example.core.security.RedirectChainGuard
import com.example.core.security.TrackerBlocklist
import com.example.core.ui.SiteThemeExtractor
import com.example.features.browser.ReaderArticle
import com.example.features.browser.ReaderExtractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.hypot

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Пул живых экземпляров Chromium WebView по ID вкладки.
 * Максимальный профиль защиты:
 * - Zero `addJavascriptInterface`, запрет `file://` и `content://`.
 * - Явный `SafeBrowsingResponse.backToSafety(true)` и жёсткий отказ при SSL-ошибках.
 * - Блокировка server-side 302 HTTP-даунгрейдов при HTTPS-Only (глобально и по сайтам).
 * - Best-effort блокировка сторонних трекеров через `shouldInterceptRequest`.
 * - Контроль цепочек перенаправлений `A -> B -> C` с отзывом прав для всех сайтов цепочки.
 * - Подтверждение пользователя перед разрешениями сайтов, загрузками (с APK-предупреждением)
 *   и открытием внешних приложений.
 */
@Stable
class ChromiumWebViewPool(
    private val callbacks: BrowserEngineCallbacks,
    private val onFileChooserRequest: ((WebFileChooserRequest) -> Unit)? = null,
) {
    private val webViews = mutableMapOf<String, WebView>()
    private val desktopFlags = mutableMapOf<String, Boolean>()
    private val defaultUserAgents = mutableMapOf<String, String>()
    private val sslErrorsByTab = mutableMapOf<String, Boolean>()
    private val currentMainHostByTab = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val currentMainRootByTab = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val redirectGuard = RedirectChainGuard()

    private val pendingWebPermissionRequests =
        mutableMapOf<String, Pair<PermissionRequest, List<String>>>()
    private val pendingGeoRequests =
        mutableMapOf<String, Pair<String, GeolocationPermissions.Callback>>()

    @Volatile
    private var currentSettings: BrowserSettings = BrowserSettings()

    @Volatile
    private var currentSitePolicies: Map<String, SiteSecurityPolicy> = emptyMap()

    @Volatile
    private var lastBlockedEmitUptimeMs: Long = 0L

    private val emptyResponseBytes = ByteArray(0)
    private var snapshotPoolIdx = 0
    private val snapshotPool = arrayOfNulls<Bitmap>(2)
    private val snapshotCanvas = Canvas()
    private var activeTabId: String? = null

    private val _visualRevision = MutableStateFlow(0)
    val visualRevision: StateFlow<Int> = _visualRevision.asStateFlow()

    private val blockedAdsCounter = AtomicInteger(0)
    private val _blockedAdsCount = MutableStateFlow(0)
    val blockedAdsCount: StateFlow<Int> = _blockedAdsCount.asStateFlow()

    private data class TapOrigin(
        val screenX: Float,
        val screenY: Float,
        val uptimeMs: Long,
        val pageUrl: String,
    )

    private val lastTapByTab = mutableMapOf<String, TapOrigin>()

    private val _customVideoView = MutableStateFlow<View?>(null)
    val customVideoView: StateFlow<View?> = _customVideoView.asStateFlow()
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var pullRefreshDeltaListener: ((Float) -> Unit)? = null
    private var pullRefreshReleaseListener: (() -> Unit)? = null

    fun setPullRefreshListeners(
        onDelta: ((Float) -> Unit)?,
        onRelease: (() -> Unit)?,
    ) {
        pullRefreshDeltaListener = onDelta
        pullRefreshReleaseListener = onRelease
    }

    fun detachCustomVideoView(): View? {
        val current = _customVideoView.value ?: return null
        _customVideoView.value = null
        (current.parent as? ViewGroup)?.removeView(current)
        return current
    }

    fun reattachCustomVideoView(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        _customVideoView.value = view
    }

    fun closeDetachedVideoView(view: View?) {
        val cb = customViewCallback
        customViewCallback = null
        (view?.parent as? ViewGroup)?.removeView(view)
        _customVideoView.value = null
        try {
            cb?.onCustomViewHidden()
        } catch (_: Exception) {
        }
    }

    fun extractReaderArticle(tabId: String, onResult: (ReaderArticle?) -> Unit) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        val sourceUrl = wv.url.orEmpty()
        try {
            wv.evaluateJavascript(ReaderExtractor.EXTRACT_READER_ARTICLE_JS) { raw ->
                onResult(ReaderExtractor.parseExtractedJson(raw, sourceUrl))
            }
        } catch (_: Exception) {
            onResult(null)
        }
    }

    fun extractGoogleSearch(
        tabId: String,
        fallbackUrl: String = "",
        onResult: (com.example.features.browser.GoogleSearchPageData?) -> Unit,
    ) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        val sourceUrl = wv.url?.takeIf { it.isNotBlank() } ?: fallbackUrl
        try {
            wv.evaluateJavascript(com.example.features.browser.GoogleSearchExtractor.EXTRACT_SERP_JS) { raw ->
                onResult(com.example.features.browser.GoogleSearchExtractor.parseExtractedJson(raw, sourceUrl))
            }
        } catch (_: Exception) {
            onResult(null)
        }
    }

    fun extractSelectionForClip(
        tabId: String,
        onResult: (text: String, sourceUrl: String) -> Unit,
    ) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult("", "")
            return
        }
        val sourceUrl = wv.url.orEmpty()
        val js = "(function(){try{var s=(window.getSelection?window.getSelection().toString():'').trim();if(s)return s;var m=document.querySelector('meta[name=\"description\"]');return m&&m.content?m.content.trim():document.title||'';}catch(e){return document.title||'';}})();"
        try {
            wv.evaluateJavascript(js) { raw ->
                val cleaned = try {
                    if (!raw.isNullOrBlank() && raw.startsWith("\"")) {
                        org.json.JSONObject("{\"v\":$raw}").getString("v")
                    } else {
                        raw.orEmpty()
                    }
                } catch (_: Exception) {
                    ""
                }.trim()
                onResult(cleaned.take(600), sourceUrl)
            }
        } catch (_: Exception) {
            onResult(wv.title.orEmpty().take(300), sourceUrl)
        }
    }

    private fun extractSiteThemeColor(webView: WebView?, tabId: String) {
        val wv = webView ?: return
        if (!currentSettings.siteThemeColorEnabled) return
        try {
            wv.evaluateJavascript(SiteThemeExtractor.EXTRACT_THEME_COLOR_JS) { raw ->
                val argb = SiteThemeExtractor.parseCssColor(raw)
                if (argb != null) {
                    callbacks.onSiteThemeColorChanged(tabId, argb)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun exitFullscreenVideo() {
        val cb = customViewCallback
        customViewCallback = null
        val activeView = _customVideoView.value
        _customVideoView.value = null
        (activeView?.parent as? ViewGroup)?.removeView(activeView)
        try {
            cb?.onCustomViewHidden()
        } catch (_: Exception) {
        }
    }

    private fun notifyVisualChanged() {
        _visualRevision.value = _visualRevision.value + 1
    }

    private fun incrementBlockedAds() {
        val count = blockedAdsCounter.incrementAndGet()
        val now = SystemClock.uptimeMillis()
        if (now - lastBlockedEmitUptimeMs >= 250L) {
            lastBlockedEmitUptimeMs = now
            _blockedAdsCount.value = count
        }
    }

    private fun policyForUrl(url: String?): SiteSecurityPolicy? {
        val domain = BrowserSecurity.extractRegistrableDomain(url) ?: return null
        return currentSitePolicies[domain]
    }

    private fun effectiveHttpsOnly(url: String?): Boolean =
        policyForUrl(url)?.httpsOnlyOverride ?: currentSettings.httpsOnlyMode

    private fun effectiveJsEnabled(url: String?): Boolean =
        policyForUrl(url)?.javaScriptEnabledOverride ?: currentSettings.javaScriptEnabled

    private fun effectiveBlockTrackers(url: String?): Boolean =
        policyForUrl(url)?.blockTrackersOverride ?: currentSettings.blockTrackers

    private fun effectiveBlockAds(url: String?): Boolean =
        policyForUrl(url)?.blockAdsOverride ?: currentSettings.blockAds

    private fun effectiveThirdPartyCookies(url: String?): Boolean {
        val policy = policyForUrl(url)
        if (policy?.permissionsRevoked == true) return false
        return policy?.thirdPartyCookiesOverride ?: currentSettings.thirdPartyCookies
    }

    private fun injectCosmeticAdBlockIfEnabled(webView: WebView?, url: String?) {
        val wv = webView ?: return
        val target = url ?: wv.url
        if (!effectiveBlockAds(target) || !effectiveJsEnabled(target)) return
        if (!BrowserSecurity.isSafeWebUrl(target.orEmpty())) return
        try {
            wv.evaluateJavascript(AdBlockerEngine.cosmeticAdBlockScript, null)
        } catch (_: Exception) {
        }
    }

    fun updateSitePolicies(policies: Map<String, SiteSecurityPolicy>) {
        currentSitePolicies = policies
        webViews.forEach { (_, wv) ->
            applyEffectiveSiteSettings(wv, wv.url)
        }
    }

    fun respondSitePermission(requestId: String, allow: Boolean) {
        pendingWebPermissionRequests.remove(requestId)?.let { (req, resources) ->
            if (allow) {
                try {
                    req.grant(resources.toTypedArray())
                } catch (_: Exception) {
                    req.deny()
                }
            } else {
                try {
                    req.deny()
                } catch (_: Exception) {
                }
            }
            return
        }
        pendingGeoRequests.remove(requestId)?.let { (origin, callback) ->
            try {
                callback.invoke(origin, allow, false)
            } catch (_: Exception) {
            }
        }
    }

    fun revokeActiveTabResources(domains: Collection<String>) {
        val revokedSet = domains.mapNotNull {
            BrowserSecurity.extractRegistrableDomainFromHost(it).takeIf(String::isNotEmpty)
        }.toSet()
        // Deny any queued prompts for revoked domains immediately
        pendingWebPermissionRequests.entries.toList().forEach { (id, pair) ->
            val originDomain = BrowserSecurity.extractRegistrableDomain(pair.first.origin?.toString())
            if (originDomain != null && originDomain in revokedSet) {
                pendingWebPermissionRequests.remove(id)
                try {
                    pair.first.deny()
                } catch (_: Exception) {
                }
            }
        }
        pendingGeoRequests.entries.toList().forEach { (id, pair) ->
            val originDomain = BrowserSecurity.extractRegistrableDomain(pair.first)
            if (originDomain != null && originDomain in revokedSet) {
                pendingGeoRequests.remove(id)
                try {
                    pair.second.invoke(pair.first, false, false)
                } catch (_: Exception) {
                }
            }
        }
        webViews.values.forEach { wv ->
            applyEffectiveSiteSettings(wv, wv.url)
        }
    }

    fun enqueueApprovedDownload(context: Context, request: PendingDownloadRequest) {
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(request.url, effectiveHttpsOnly(request.url))
            ?: return
        val fileName = BrowserSecurity.sanitizeFileName(request.suggestedFileName)
        var systemId = -1L
        try {
            val uri = Uri.parse(safeUrl)
            val dmRequest = DownloadManager.Request(uri).apply {
                setTitle(fileName)
                setDescription(uri.host.orEmpty())
                setMimeType(request.mimeType.ifBlank { "application/octet-stream" })
                if (request.userAgent.isNotBlank()) {
                    addRequestHeader("User-Agent", request.userAgent)
                }
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            systemId = manager?.enqueue(dmRequest) ?: -1L
            Toast.makeText(
                context,
                context.getString(R.string.download_started),
                Toast.LENGTH_SHORT,
            ).show()
        } catch (_: Exception) {
        }
        callbacks.onDownloadStarted(
            url = safeUrl,
            fileName = fileName,
            mimeType = request.mimeType.ifBlank { "application/octet-stream" },
            contentLength = request.contentLength,
            systemDownloadId = systemId,
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    fun obtain(
        context: Context,
        tabId: String,
        initialUrl: String,
        isDesktop: Boolean,
        settingsModel: BrowserSettings = currentSettings,
    ): WebView {
        currentSettings = settingsModel
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            try {
                WebView.setWebContentsDebuggingEnabled(false)
            } catch (_: Exception) {
            }
        }

        val existing = webViews[tabId]
        if (existing != null) {
            applyEffectiveSiteSettings(existing, existing.url ?: initialUrl)
            if (desktopFlags[tabId] != isDesktop) {
                applyDesktopMode(existing, tabId, isDesktop, reload = false)
            }
            if (initialUrl.isNotBlank() && existing.url.isNullOrBlank()) {
                val safeInitial = BrowserSecurity.sanitizeAndUpgradeUrl(initialUrl, effectiveHttpsOnly(initialUrl))
                if (!safeInitial.isNullOrBlank()) {
                    redirectGuard.onUserInitiatedNavigation(tabId, safeInitial)
                    existing.loadUrl(safeInitial)
                }
            }
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )

            val rawDefaultUa = settings.userAgentString ?: ""
            val cleanMobileUa = buildCleanMobileUserAgent(rawDefaultUa)
            defaultUserAgents[tabId] = cleanMobileUa
            desktopFlags[tabId] = isDesktop

            settings.apply {
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false
                loadWithOverviewMode = true
                useWideViewPort = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                setSupportMultipleWindows(false)
                userAgentString = if (isDesktop) DESKTOP_USER_AGENT else cleanMobileUa
            }
            applyEffectiveSiteSettings(this, initialUrl)
            setOnScrollChangeListener { _, _, _, _, _ ->
                notifyVisualChanged()
            }

            // Record exact last tap location natively (zero JS bridge) for downloads, link peek & image clip
            // Also block WebView pinch-zoom immediately when more than 3 fingers touch the screen
            var downX = 0f
            var downY = 0f
            var blockedZoomForGesture = false
            var dispatchingCancel = false
            @SuppressLint("ClickableViewAccessibility")
            setOnTouchListener { view, event ->
                val wv = view as? WebView
                if (dispatchingCancel) return@setOnTouchListener false
                val action = event.actionMasked
                if (event.pointerCount > 3 && !blockedZoomForGesture) {
                    blockedZoomForGesture = true
                    wv?.settings?.apply {
                        setSupportZoom(false)
                        builtInZoomControls = false
                    }
                    if (wv != null) {
                        val cancelEv = MotionEvent.obtain(
                            event.downTime,
                            event.eventTime,
                            MotionEvent.ACTION_CANCEL,
                            event.x,
                            event.y,
                            0,
                        )
                        dispatchingCancel = true
                        try {
                            wv.onTouchEvent(cancelEv)
                        } finally {
                            dispatchingCancel = false
                            cancelEv.recycle()
                        }
                    }
                    return@setOnTouchListener true
                }
                if (blockedZoomForGesture) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        blockedZoomForGesture = false
                        val zoomAllowed = currentSettings.zoomEnabled
                        wv?.settings?.apply {
                            setSupportZoom(zoomAllowed)
                            builtInZoomControls = zoomAllowed
                        }
                    }
                    return@setOnTouchListener true
                }
                when (action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                    }
                    MotionEvent.ACTION_UP -> {
                        if (hypot(event.rawX - downX, event.rawY - downY) < 28f) {
                            lastTapByTab[tabId] = TapOrigin(
                                screenX = event.rawX,
                                screenY = event.rawY,
                                uptimeMs = SystemClock.uptimeMillis(),
                                pageUrl = wv?.url.orEmpty(),
                            )
                        }
                    }
                }
                false
            }

            setOnLongClickListener { view ->
                val wv = view as? WebView ?: return@setOnLongClickListener false
                val hit = wv.hitTestResult
                val tapX = lastTapByTab[tabId]?.screenX ?: downX
                val tapY = lastTapByTab[tabId]?.screenY ?: downY
                val pageUrl = wv.url.orEmpty()
                when (hit.type) {
                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                        val fallbackImg = hit.extra?.takeIf { ImageDownloader.isSupportedImageSource(it) }
                        val handler = android.os.Handler(android.os.Looper.getMainLooper()) { message ->
                            val anchorUrl = message.data?.getString("url")?.takeIf { BrowserSecurity.isSafeWebUrl(it) }
                            val srcUrl = message.data?.getString("src")?.takeIf { ImageDownloader.isSupportedImageSource(it) }
                                ?: fallbackImg
                            val fullRes = ImageDownloader.extractGoogleFullResUrl(anchorUrl, srcUrl)
                            val targetImg = fullRes ?: srcUrl
                            when {
                                !targetImg.isNullOrBlank() && ImageDownloader.isSupportedImageSource(targetImg) -> {
                                    val thumb = srcUrl?.takeIf { it != targetImg }
                                    callbacks.onImageLongPressedWithLink(
                                        imageUrl = targetImg,
                                        thumbnailUrl = thumb,
                                        linkUrl = anchorUrl,
                                        sourceUrl = pageUrl,
                                        screenX = tapX,
                                        screenY = tapY,
                                    )
                                }
                                !anchorUrl.isNullOrBlank() && currentSettings.linkPeekEnabled -> {
                                    callbacks.onLinkLongPressed(anchorUrl, tapX, tapY)
                                }
                            }
                            true
                        }
                        wv.requestFocusNodeHref(handler.obtainMessage())
                        true
                    }
                    WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                        if (currentSettings.linkPeekEnabled) {
                            val fallbackUrl = hit.extra?.takeIf { BrowserSecurity.isSafeWebUrl(it) }
                            if (!fallbackUrl.isNullOrBlank()) {
                                callbacks.onLinkLongPressed(fallbackUrl, tapX, tapY)
                                return@setOnLongClickListener true
                            }
                            val handler = android.os.Handler(android.os.Looper.getMainLooper()) { message ->
                                val urlFromMsg = message.data?.getString("url")?.takeIf { BrowserSecurity.isSafeWebUrl(it) }
                                if (!urlFromMsg.isNullOrBlank()) {
                                    callbacks.onLinkLongPressed(urlFromMsg, tapX, tapY)
                                }
                                true
                            }
                            wv.requestFocusNodeHref(handler.obtainMessage())
                            return@setOnLongClickListener true
                        }
                        false
                    }
                    WebView.HitTestResult.IMAGE_TYPE -> {
                        val imgUrl = hit.extra
                        if (!imgUrl.isNullOrBlank() && ImageDownloader.isSupportedImageSource(imgUrl)) {
                            callbacks.onImageLongPressedWithLink(
                                imageUrl = imgUrl,
                                thumbnailUrl = null,
                                linkUrl = null,
                                sourceUrl = pageUrl,
                                screenX = tapX,
                                screenY = tapY,
                            )
                            return@setOnLongClickListener true
                        }
                        false
                    }
                    else -> false
                }
            }

            setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                val rawUrl = url.orEmpty()
                if (ImageDownloader.isDataImageUrl(rawUrl)) {
                    val recentTap = lastTapByTab[tabId]
                    callbacks.onImageLongPressedWithLink(
                        imageUrl = rawUrl,
                        thumbnailUrl = null,
                        linkUrl = null,
                        sourceUrl = currentMainHostByTab[tabId]?.let { "https://$it" }.orEmpty(),
                        screenX = recentTap?.screenX ?: 0f,
                        screenY = recentTap?.screenY ?: 0f,
                    )
                    return@setDownloadListener
                }
                val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, effectiveHttpsOnly(rawUrl))
                    ?: return@setDownloadListener
                val safeMime = mimeType.orEmpty().ifBlank { "application/octet-stream" }
                val rawName = URLUtil.guessFileName(safeUrl, contentDisposition, safeMime)
                val fileName = BrowserSecurity.sanitizeFileName(rawName)
                val isApkOrExec = BrowserSecurity.isExecutableOrApkDownload(fileName, safeMime)
                val recentTap = lastTapByTab[tabId]?.takeIf {
                    SystemClock.uptimeMillis() - it.uptimeMs <= 15_000L
                }
                callbacks.onDownloadRequested(
                    PendingDownloadRequest(
                        url = safeUrl,
                        userAgent = userAgent.orEmpty(),
                        contentDisposition = contentDisposition.orEmpty(),
                        mimeType = safeMime,
                        contentLength = contentLength.coerceAtLeast(0L),
                        suggestedFileName = fileName,
                        isExecutableOrApk = isApkOrExec,
                        bypassesProxy = currentSettings.proxyMode != ProxyMode.OFF,
                        originScreenX = recentTap?.screenX ?: 0f,
                        originScreenY = recentTap?.screenY ?: 0f,
                        hasTapOrigin = recentTap != null,
                        sourcePageUrl = recentTap?.pageUrl ?: currentMainHostByTab[tabId].orEmpty(),
                    ),
                )
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return true
                    if (BrowserSecurity.isBlockedScheme(uri)) {
                        return true
                    }
                    val scheme = uri.scheme?.lowercase() ?: return true
                    if (scheme == "http" || scheme == "https") {
                        val urlStr = uri.toString()
                        if (request.isForMainFrame && BrowserSecurity.hasControlOrWhitespaceEvasion(urlStr)) {
                            return true
                        }
                        val currentPageUrl = currentMainHostByTab[tabId]?.let { "https://$it" }
                        if (effectiveBlockAds(currentPageUrl) && AdBlockerEngine.isBlockedPopunderNavigation(urlStr)) {
                            incrementBlockedAds()
                            return true
                        }
                        if (request.isForMainFrame && currentSettings.redirectChainGuardEnabled && request.isRedirect) {
                            redirectGuard.onNavigationHop(tabId, urlStr)?.let { alert ->
                                callbacks.onRedirectChainDetected(tabId, alert)
                            }
                        }
                        val upgraded = BrowserSecurity.sanitizeAndUpgradeUrl(
                            rawUrl = urlStr,
                            httpsOnly = effectiveHttpsOnly(urlStr),
                        )
                        if (upgraded != null && upgraded != urlStr && request.isForMainFrame) {
                            view?.loadUrl(upgraded)
                            return true
                        }
                        return false
                    }
                    if (BrowserSecurity.isValidExternalScheme(scheme)) {
                        val summary = uri.schemeSpecificPart?.take(120).orEmpty()
                        callbacks.onExternalIntentRequested(
                            PendingExternalIntentRequest(
                                uriString = uri.toString(),
                                scheme = scheme,
                                summary = summary,
                            ),
                        )
                    }
                    return true
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val req = request ?: return null
                    if (req.isForMainFrame) return null
                    val reqUrl = req.url ?: return null
                    val reqHost = reqUrl.host ?: return null
                    val pageRoot = currentMainRootByTab[tabId]
                    val policy = if (!pageRoot.isNullOrEmpty()) currentSitePolicies[pageRoot] else null
                    val settings = currentSettings
                    val shouldBlockAds = policy?.blockAdsOverride ?: settings.blockAds
                    val shouldBlockTrackers = policy?.blockTrackersOverride ?: settings.blockTrackers
                    if (!shouldBlockAds && !shouldBlockTrackers) return null

                    val reqPath = reqUrl.path
                    val blockAd = shouldBlockAds &&
                        AdBlockerEngine.isBlockedAdRequestPrecomputed(reqHost, reqPath, pageRoot)
                    val blockTracker = !blockAd && shouldBlockTrackers &&
                        TrackerBlocklist.isBlockedTrackerPrecomputed(reqHost, pageRoot)
                    if (blockAd || blockTracker) {
                        if (blockAd) incrementBlockedAds()
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            ByteArrayInputStream(emptyResponseBytes),
                        )
                    }
                    return null
                }

                override fun onSafeBrowsingHit(
                    view: WebView?,
                    request: WebResourceRequest?,
                    threatType: Int,
                    callback: SafeBrowsingResponse?,
                ) {
                    // Никогда не пропускаем предупреждения Safe Browsing молча
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        callback?.backToSafety(true)
                    }
                    if (request?.isForMainFrame == true) {
                        sslErrorsByTab[tabId] = true
                        callbacks.onSslStatusChanged(tabId, isSecure = false, sslErrorOccurred = true)
                        callbacks.onPageError(
                            tabId = tabId,
                            message = context.getString(R.string.safe_browsing_blocked_error),
                        )
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    // Никогда не пропускаем невалидные/подменённые сертификаты
                    handler?.cancel()
                    sslErrorsByTab[tabId] = true
                    callbacks.onSslStatusChanged(tabId, isSecure = false, sslErrorOccurred = true)
                    callbacks.onPageError(
                        tabId = tabId,
                        message = context.getString(R.string.ssl_blocked_error),
                    )
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val target = url.orEmpty()
                    if (BrowserSecurity.isBlockedSchemeString(target)) {
                        view?.stopLoading()
                        return
                    }
                    val host = BrowserSecurity.extractHost(target)
                    if (!host.isNullOrBlank()) {
                        currentMainHostByTab[tabId] = host
                        currentMainRootByTab[tabId] = BrowserSecurity.extractRegistrableDomainFromHost(host)
                    }

                    // Блокируем серверный 302-даунгрейд с HTTPS на HTTP при включённом HTTPS-Only
                    if (target.startsWith("http://", ignoreCase = true) &&
                        effectiveHttpsOnly(target) &&
                        !BrowserSecurity.isLoopbackHost(host)
                    ) {
                        view?.stopLoading()
                        callbacks.onSslStatusChanged(tabId, isSecure = false, sslErrorOccurred = false)
                        callbacks.onPageError(
                            tabId = tabId,
                            message = context.getString(R.string.https_downgrade_blocked_error),
                        )
                        return
                    }

                    if (currentSettings.redirectChainGuardEnabled && BrowserSecurity.isSafeWebUrl(target)) {
                        redirectGuard.onNavigationHop(tabId, target)?.let { alert ->
                            callbacks.onRedirectChainDetected(tabId, alert)
                        }
                    }

                    sslErrorsByTab[tabId] = false
                    applyEffectiveSiteSettings(view ?: return, target)

                    val isHttps = target.startsWith("https://", ignoreCase = true)
                    val secureNow = isHttps && view.certificate != null && sslErrorsByTab[tabId] != true
                    callbacks.onPageStarted(tabId, target)
                    callbacks.onSslStatusChanged(tabId, isSecure = secureNow, sslErrorOccurred = false)
                    callbacks.onHistoryStateChanged(
                        tabId = tabId,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward(),
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val target = url.orEmpty()
                    val title = view?.title.orEmpty()
                    val hasSslError = sslErrorsByTab[tabId] == true
                    val secureNow = target.startsWith("https://", ignoreCase = true) &&
                        view?.certificate != null &&
                        !hasSslError
                    callbacks.onPageFinished(tabId, target, title)
                    callbacks.onSslStatusChanged(tabId, isSecure = secureNow, sslErrorOccurred = hasSslError)
                    callbacks.onHistoryStateChanged(
                        tabId = tabId,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true,
                    )
                    if (BrowserSecurity.isSafeWebUrl(target)) {
                        callbacks.onVisitCommitted(target, title)
                    }
                    injectCosmeticAdBlockIfEnabled(view, target)
                    extractSiteThemeColor(view, tabId)
                    notifyVisualChanged()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        callbacks.onPageError(
                            tabId = tabId,
                            message = error?.description?.toString().orEmpty(),
                        )
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: android.webkit.RenderProcessGoneDetail?,
                ): Boolean {
                    destroyTab(tabId)
                    callbacks.onPageError(
                        tabId = tabId,
                        message = context.getString(R.string.page_load_error),
                    )
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    callbacks.onProgressChanged(tabId, newProgress)
                    if (newProgress == 100) {
                        injectCosmeticAdBlockIfEnabled(view, view?.url)
                        notifyVisualChanged()
                    } else if (newProgress == 50) {
                        notifyVisualChanged()
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        callbacks.onTitleChanged(tabId, title)
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    if (icon != null && !icon.isRecycled) {
                        callbacks.onFaviconReceived(tabId, icon)
                    }
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?,
                ) {
                    val cb = callback ?: return
                    val safeOrigin = origin.orEmpty()
                    val domain = BrowserSecurity.extractRegistrableDomain(safeOrigin)
                    if (domain.isNullOrBlank()) {
                        cb.invoke(safeOrigin, false, false)
                        return
                    }
                    val hasSystemPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    val policy = currentSitePolicies[domain]
                    if (!hasSystemPerm || policy?.permissionsRevoked == true) {
                        cb.invoke(safeOrigin, false, false)
                        return
                    }
                    if (policy?.allowLocation == true) {
                        cb.invoke(safeOrigin, true, false)
                        return
                    }
                    val req = SitePermissionRequest(
                        domain = domain,
                        types = listOf(SitePermissionType.LOCATION),
                        isRevokedDomain = false,
                    )
                    pendingGeoRequests[req.id] = safeOrigin to cb
                    callbacks.onSitePermissionRequest(req)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    val domain = BrowserSecurity.extractRegistrableDomain(req.origin?.toString())
                    if (domain.isNullOrBlank()) {
                        req.deny()
                        return
                    }
                    val policy = currentSitePolicies[domain]
                    if (policy?.permissionsRevoked == true) {
                        req.deny()
                        return
                    }
                    val requested = req.resources ?: emptyArray()
                    val validResources = mutableListOf<String>()
                    val promptTypes = mutableListOf<SitePermissionType>()
                    var allAlreadyApproved = true

                    requested.forEach { res ->
                        when (res) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                                val hasSys = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasSys) {
                                    validResources.add(res)
                                    promptTypes.add(SitePermissionType.CAMERA)
                                    if (policy?.allowCamera != true) allAlreadyApproved = false
                                }
                            }
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                                val hasSys = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasSys) {
                                    validResources.add(res)
                                    promptTypes.add(SitePermissionType.MICROPHONE)
                                    if (policy?.allowMic != true) allAlreadyApproved = false
                                }
                            }
                        }
                    }

                    if (validResources.isEmpty()) {
                        req.deny()
                        return
                    }
                    if (allAlreadyApproved) {
                        req.grant(validResources.toTypedArray())
                        return
                    }
                    val uiReq = SitePermissionRequest(
                        domain = domain,
                        types = promptTypes.distinct(),
                        isRevokedDomain = false,
                    )
                    pendingWebPermissionRequests[uiReq.id] = req to validResources
                    callbacks.onSitePermissionRequest(uiReq)
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    val cb = filePathCallback ?: return false
                    val acceptTypes = fileChooserParams?.acceptTypes
                        ?.map { it.trim() }
                        ?.filter { it.isNotBlank() }
                        ?: emptyList()
                    val request = WebFileChooserRequest(
                        allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE,
                        acceptMimeTypes = acceptTypes,
                        isCapturePreferred = fileChooserParams?.isCaptureEnabled == true,
                        callback = cb,
                    )
                    val handler = onFileChooserRequest
                    return if (handler != null) {
                        handler(request)
                        true
                    } else if (callbacks.onShowFileChooser(request)) {
                        true
                    } else {
                        cb.onReceiveValue(null)
                        false
                    }
                }
                override fun onShowCustomView(
                    view: View?,
                    callback: CustomViewCallback?,
                ) {
                    val v = view ?: return
                    if (_customVideoView.value != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customViewCallback = callback
                    _customVideoView.value = v
                }

                override fun onHideCustomView() {
                    exitFullscreenVideo()
                }
            }
        }

        webViews[tabId] = webView
        val safeInitial = BrowserSecurity.sanitizeAndUpgradeUrl(initialUrl, effectiveHttpsOnly(initialUrl))
        if (!safeInitial.isNullOrBlank()) {
            redirectGuard.onUserInitiatedNavigation(tabId, safeInitial)
            webView.loadUrl(safeInitial)
        }
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyEffectiveSiteSettings(webView: WebView, url: String?) {
        val jsEnabled = effectiveJsEnabled(url)
        val thirdPartyCookies = effectiveThirdPartyCookies(url)
        val policy = policyForUrl(url)
        val blockPopups = if (policy?.permissionsRevoked == true) true else (currentSettings.blockPopups || effectiveBlockAds(url))

        webView.settings.apply {
            javaScriptEnabled = jsEnabled
            javaScriptCanOpenWindowsAutomatically = !blockPopups
            builtInZoomControls = currentSettings.zoomEnabled
            setSupportZoom(currentSettings.zoomEnabled)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = currentSettings.safeBrowsingEnabled
            }
        }
        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, thirdPartyCookies)
        } catch (_: Exception) {
        }
    }

    fun execute(command: EngineCommand) {
        when (command) {
            is EngineCommand.LoadUrl -> {
                val wv = webViews[command.tabId] ?: return
                val safe = BrowserSecurity.sanitizeAndUpgradeUrl(command.url, effectiveHttpsOnly(command.url))
                if (!safe.isNullOrBlank()) {
                    redirectGuard.onUserInitiatedNavigation(command.tabId, safe)
                    applyEffectiveSiteSettings(wv, safe)
                    wv.loadUrl(safe)
                }
            }
            is EngineCommand.GoBack -> {
                val wv = webViews[command.tabId] ?: return
                if (wv.canGoBack()) {
                    redirectGuard.onUserInitiatedNavigation(command.tabId)
                    wv.goBack()
                }
            }
            is EngineCommand.GoForward -> {
                val wv = webViews[command.tabId] ?: return
                if (wv.canGoForward()) {
                    redirectGuard.onUserInitiatedNavigation(command.tabId)
                    wv.goForward()
                }
            }
            is EngineCommand.Reload -> {
                val wv = webViews[command.tabId] ?: return
                redirectGuard.onUserInitiatedNavigation(command.tabId, wv.url)
                wv.reload()
            }
            is EngineCommand.Stop -> webViews[command.tabId]?.stopLoading()
            is EngineCommand.SetDesktopMode -> {
                val wv = webViews[command.tabId] ?: return
                applyDesktopMode(wv, command.tabId, command.enabled, reload = true)
            }
            is EngineCommand.ApplySettings -> {
                currentSettings = command.settings
                webViews.values.forEach { applyEffectiveSiteSettings(it, it.url) }
            }
            is EngineCommand.UpdateSitePolicies -> {
                updateSitePolicies(command.policies)
            }
            is EngineCommand.ClearSiteData -> {
                clearAllSiteData(includeHistory = command.includeHistory)
            }
            is EngineCommand.DestroyTab -> destroyTab(command.tabId)
        }
    }

    fun clearAllSiteData(includeHistory: Boolean = false) {
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (_: Exception) {
        }
        try {
            WebStorage.getInstance().deleteAllData()
        } catch (_: Exception) {
        }
        webViews.values.forEach { wv ->
            try {
                wv.clearCache(true)
                wv.clearFormData()
                if (includeHistory) {
                    wv.clearHistory()
                }
            } catch (_: Exception) {
            }
        }
    }

    private val pausedTabs = mutableSetOf<String>()

    fun setActiveTab(tabId: String, pausePrevious: Boolean = true) {
        val prevId = activeTabId
        if (pausePrevious && prevId != null && prevId != tabId) {
            pauseTab(prevId)
        }
        activeTabId = tabId
        resumeTab(tabId)
    }

    private fun pauseTab(tabId: String) {
        val wv = webViews[tabId] ?: return
        if (!pausedTabs.add(tabId)) return
        try {
            wv.onPause()
        } catch (_: Exception) {
        }
    }

    private fun resumeTab(tabId: String) {
        val wv = webViews[tabId] ?: return
        pausedTabs.remove(tabId)
        try {
            wv.onResume()
        } catch (_: Exception) {
        }
    }

    fun syncVisibleTabs(visibleTabIds: Set<String>, resumeTimers: Boolean = true) {
        if (resumeTimers) {
            try {
                // Resume global JS timers only when at least one WebView is actively shown
                if (visibleTabIds.isNotEmpty()) {
                    webViews[visibleTabIds.first()]?.resumeTimers()
                }
            } catch (_: Exception) {
            }
        }
        for (id in webViews.keys) {
            if (id in visibleTabIds) {
                resumeTab(id)
            } else {
                pauseTab(id)
            }
        }
    }

    fun pauseAll(pauseJsTimers: Boolean = false) {
        for (id in webViews.keys) {
            pauseTab(id)
        }
        if (pauseJsTimers) {
            try {
                webViews.values.firstOrNull()?.pauseTimers()
            } catch (_: Exception) {
            }
        }
    }

    fun captureSnapshot(tabId: String, scale: Float = 0.5f): Bitmap? {
        val wv = webViews[tabId] ?: return null
        val w = wv.width
        val h = wv.height
        if (w <= 0 || h <= 0) return null
        return try {
            val safeScale = scale.coerceIn(0.12f, 0.75f)
            val isLowResBlur = safeScale <= 0.25f
            val maxW = if (isLowResBlur) 240 else 540
            val maxH = if (isLowResBlur) 480 else 960
            val bmpW = (w * safeScale).toInt().coerceIn(1, maxW)
            val bmpH = (h * safeScale).toInt().coerceIn(1, maxH)
            val bitmap = if (isLowResBlur) {
                val idx = snapshotPoolIdx
                snapshotPoolIdx = (idx + 1) and 1
                val existing = snapshotPool[idx]
                if (existing != null && !existing.isRecycled && existing.width == bmpW && existing.height == bmpH) {
                    existing
                } else {
                    Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888).also {
                        snapshotPool[idx] = it
                    }
                }
            } else {
                Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            }
            snapshotCanvas.setBitmap(bitmap)
            snapshotCanvas.save()
            snapshotCanvas.scale(bmpW.toFloat() / w.toFloat(), bmpH.toFloat() / h.toFloat())
            wv.draw(snapshotCanvas)
            snapshotCanvas.restore()
            snapshotCanvas.setBitmap(null)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun buildCleanMobileUserAgent(rawUa: String): String {
        if (rawUa.isBlank()) return ""
        return rawUa
            .replace("; wv)", ")")
            .replace("; wv ", " ")
            .replace("Version/4.0 ", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    private fun applyDesktopMode(webView: WebView, tabId: String, enabled: Boolean, reload: Boolean) {
        desktopFlags[tabId] = enabled
        webView.settings.userAgentString = if (enabled) {
            DESKTOP_USER_AGENT
        } else {
            defaultUserAgents[tabId].orEmpty()
        }
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = true
        if (reload && webView.url != null) {
            webView.reload()
        }
    }

    fun canGoBack(tabId: String): Boolean = webViews[tabId]?.canGoBack() == true

    fun getUserAgent(tabId: String): String =
        webViews[tabId]?.settings?.userAgentString.orEmpty()

    fun extractPageImages(tabId: String, onResult: (List<String>) -> Unit) {
        val wv = webViews[tabId]
        if (wv == null) {
            onResult(emptyList())
            return
        }
        try {
            wv.evaluateJavascript(ImageDownloader.EXTRACT_PAGE_IMAGES_JS) { raw ->
                onResult(ImageDownloader.parseExtractedImagesJson(raw))
            }
        } catch (_: Exception) {
            onResult(emptyList())
        }
    }

    fun destroyTab(tabId: String) {
        redirectGuard.clearTab(tabId)
        sslErrorsByTab.remove(tabId)
        currentMainHostByTab.remove(tabId)
        currentMainRootByTab.remove(tabId)
        lastTapByTab.remove(tabId)
        pausedTabs.remove(tabId)
        if (activeTabId == tabId) activeTabId = null
        val wv = webViews.remove(tabId) ?: return
        desktopFlags.remove(tabId)
        defaultUserAgents.remove(tabId)
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    fun destroyAll() {
        exitFullscreenVideo()
        webViews.keys.toList().forEach(::destroyTab)
        snapshotPool[0] = null
        snapshotPool[1] = null
        pendingWebPermissionRequests.values.forEach { (req, _) ->
            try { req.deny() } catch (_: Exception) {}
        }
        pendingWebPermissionRequests.clear()
        pendingGeoRequests.values.forEach { (origin, cb) ->
            try { cb.invoke(origin, false, false) } catch (_: Exception) {}
        }
        pendingGeoRequests.clear()
    }
}

@Composable
fun ChromiumWebViewHost(
    tabId: String,
    url: String,
    isDesktopMode: Boolean,
    settings: BrowserSettings,
    pool: ChromiumWebViewPool,
    pendingCommand: EngineCommand?,
    onCommandHandled: () -> Unit,
    pausePreviousOnAttach: Boolean = true,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(pendingCommand) {
        if (pendingCommand != null) {
            pool.execute(pendingCommand)
            onCommandHandled()
        }
    }

    LaunchedEffect(settings) {
        pool.execute(EngineCommand.ApplySettings(settings))
    }

    val containerFactory = remember {
        { context: Context ->
            FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = containerFactory,
        update = { container ->
            val target = pool.obtain(container.context, tabId, url, isDesktopMode, settings)
            val currentChild = if (container.childCount > 0) container.getChildAt(0) else null
            if (currentChild !== target) {
                (target.parent as? ViewGroup)?.removeView(target)
                container.removeAllViews()
                container.addView(target)
                if (url.isNotBlank() && target.url.isNullOrBlank()) {
                    BrowserSecurity.sanitizeAndUpgradeUrl(url, settings.httpsOnlyMode)?.let {
                        target.loadUrl(it)
                    }
                }
                pool.setActiveTab(tabId, pausePrevious = pausePreviousOnAttach)
            }
        },
        onRelease = { container ->
            container.removeAllViews()
        },
    )

    DisposableEffect(tabId) {
        onDispose { }
    }
}
