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
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.core.model.BrowserSettings
import com.example.core.security.BrowserSecurity

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Пул живых экземпляров Chromium WebView по ID вкладки.
 * Применяет строгие протоколы защиты: Safe Browsing, запрет mixed-content,
 * отклонённые невалидные SSL-сертификаты, фильтрацию схем, защиту загрузок,
 * блокировку всплывающих окон и запрет несанкционированных запросов к камере/геоданным.
 */
@Stable
class ChromiumWebViewPool(
    private val callbacks: BrowserEngineCallbacks,
    private val onFileChooserRequest: ((WebFileChooserRequest) -> Unit)? = null,
) {
    private val webViews = mutableMapOf<String, WebView>()
    private val desktopFlags = mutableMapOf<String, Boolean>()
    private val defaultUserAgents = mutableMapOf<String, String>()
    private var currentSettings: BrowserSettings = BrowserSettings()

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
            applyWebSettings(existing, settingsModel)
            if (desktopFlags[tabId] != isDesktop) {
                applyDesktopMode(existing, tabId, isDesktop, reload = false)
            }
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )

            defaultUserAgents[tabId] = settings.userAgentString ?: ""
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
                if (isDesktop) {
                    userAgentString = DESKTOP_USER_AGENT
                }
            }
            applyWebSettings(this, settingsModel)

            setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                val rawUrl = url.orEmpty()
                val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, currentSettings.httpsOnlyMode)
                    ?: return@setDownloadListener
                val safeMime = mimeType.orEmpty().ifBlank { "application/octet-stream" }
                val rawName = URLUtil.guessFileName(safeUrl, contentDisposition, safeMime)
                val fileName = BrowserSecurity.sanitizeFileName(rawName)
                var systemId = -1L
                try {
                    val uri = Uri.parse(safeUrl)
                    val request = DownloadManager.Request(uri).apply {
                        setTitle(fileName)
                        setDescription(uri.host.orEmpty())
                        setMimeType(safeMime)
                        if (!userAgent.isNullOrBlank()) {
                            addRequestHeader("User-Agent", userAgent)
                        }
                        setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                        )
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    systemId = manager?.enqueue(request) ?: -1L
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
                    mimeType = safeMime,
                    contentLength = contentLength,
                    systemDownloadId = systemId,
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
                        val upgraded = BrowserSecurity.sanitizeAndUpgradeUrl(
                            rawUrl = uri.toString(),
                            httpsOnly = currentSettings.httpsOnlyMode,
                        )
                        if (upgraded != null && upgraded != uri.toString() && request.isForMainFrame) {
                            view?.loadUrl(upgraded)
                            return true
                        }
                        return false
                    }
                    val externalIntent = BrowserSecurity.buildSafeExternalIntent(uri) ?: return true
                    return try {
                        context.startActivity(externalIntent)
                        true
                    } catch (_: Exception) {
                        true
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    // Никогда не пропускаем невалидные/подменённые сертификаты
                    handler?.cancel()
                    callbacks.onPageError(
                        tabId = tabId,
                        message = context.getString(R.string.ssl_blocked_error),
                    )
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val target = url.orEmpty()
                    callbacks.onPageStarted(tabId, target)
                    callbacks.onHistoryStateChanged(
                        tabId = tabId,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true,
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val target = url.orEmpty()
                    val title = view?.title.orEmpty()
                    callbacks.onPageFinished(tabId, target, title)
                    callbacks.onHistoryStateChanged(
                        tabId = tabId,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true,
                    )
                    if (BrowserSecurity.isSafeWebUrl(target)) {
                        callbacks.onVisitCommitted(target, title)
                    }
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
                        message = "Renderer process restarted",
                    )
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    callbacks.onProgressChanged(tabId, newProgress)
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
                    val hasSystemPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                    val allow = hasSystemPerm && currentSettings.allowSiteLocation
                    callback?.invoke(origin, allow, false)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    val requested = req.resources ?: emptyArray()
                    val grantedResources = requested.filter { res ->
                        when (res) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                                currentSettings.allowSiteCamera &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA,
                                    ) == PackageManager.PERMISSION_GRANTED
                            }
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                                currentSettings.allowSiteMic &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                            }
                            else -> false
                        }
                    }
                    if (grantedResources.isNotEmpty()) {
                        req.grant(grantedResources.toTypedArray())
                    } else {
                        req.deny()
                    }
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
            }
        }

        webViews[tabId] = webView
        val safeInitial = BrowserSecurity.sanitizeAndUpgradeUrl(initialUrl, settingsModel.httpsOnlyMode)
        if (!safeInitial.isNullOrBlank()) {
            webView.loadUrl(safeInitial)
        }
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebSettings(webView: WebView, model: BrowserSettings) {
        webView.settings.apply {
            javaScriptEnabled = model.javaScriptEnabled
            javaScriptCanOpenWindowsAutomatically = !model.blockPopups
            builtInZoomControls = model.zoomEnabled
            setSupportZoom(model.zoomEnabled)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = model.safeBrowsingEnabled
            }
        }
        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, model.thirdPartyCookies)
        } catch (_: Exception) {
        }
    }

    fun execute(command: EngineCommand) {
        when (command) {
            is EngineCommand.LoadUrl -> {
                val wv = webViews[command.tabId] ?: return
                val safe = BrowserSecurity.sanitizeAndUpgradeUrl(command.url, currentSettings.httpsOnlyMode)
                if (!safe.isNullOrBlank()) {
                    wv.loadUrl(safe)
                }
            }
            is EngineCommand.GoBack -> {
                val wv = webViews[command.tabId] ?: return
                if (wv.canGoBack()) {
                    wv.goBack()
                }
            }
            is EngineCommand.GoForward -> {
                val wv = webViews[command.tabId] ?: return
                if (wv.canGoForward()) {
                    wv.goForward()
                }
            }
            is EngineCommand.Reload -> webViews[command.tabId]?.reload()
            is EngineCommand.Stop -> webViews[command.tabId]?.stopLoading()
            is EngineCommand.SetDesktopMode -> {
                val wv = webViews[command.tabId] ?: return
                applyDesktopMode(wv, command.tabId, command.enabled, reload = true)
            }
            is EngineCommand.ApplySettings -> {
                currentSettings = command.settings
                webViews.values.forEach { applyWebSettings(it, command.settings) }
            }
            is EngineCommand.ClearSiteData -> {
                clearAllSiteData()
            }
            is EngineCommand.DestroyTab -> destroyTab(command.tabId)
        }
    }

    private fun clearAllSiteData() {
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
            val safeScale = scale.coerceIn(0.15f, 0.75f)
            val maxW = if (safeScale <= 0.3f) 320 else 540
            val maxH = if (safeScale <= 0.3f) 640 else 960
            val bmpW = (w * safeScale).toInt().coerceIn(1, maxW)
            val bmpH = (h * safeScale).toInt().coerceIn(1, maxH)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(bmpW.toFloat() / w.toFloat(), bmpH.toFloat() / h.toFloat())
            wv.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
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

    fun destroyTab(tabId: String) {
        val wv = webViews.remove(tabId) ?: return
        desktopFlags.remove(tabId)
        defaultUserAgents.remove(tabId)
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    fun destroyAll() {
        webViews.keys.toList().forEach(::destroyTab)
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
                target.onResume()
            }
        },
    )

    DisposableEffect(tabId) {
        onDispose { }
    }
}
