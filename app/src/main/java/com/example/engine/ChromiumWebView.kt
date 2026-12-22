package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Пул живых экземпляров Chromium WebView по ID вкладки.
 * При переключении вкладок сохраняются прокрутка, состояние форм и история.
 */
@Stable
class ChromiumWebViewPool(
    private val callbacks: BrowserEngineCallbacks,
) {
    private val webViews = mutableMapOf<String, WebView>()
    private val desktopFlags = mutableMapOf<String, Boolean>()
    private val defaultUserAgents = mutableMapOf<String, String>()

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(context: Context, tabId: String, initialUrl: String, isDesktop: Boolean): WebView {
        val existing = webViews[tabId]
        if (existing != null) {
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
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
                if (isDesktop) {
                    userAgentString = DESKTOP_USER_AGENT
                }
            }

            try {
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            } catch (_: Exception) {
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    if (scheme == "http" || scheme == "https" || scheme == "about") {
                        return false
                    }
                    return try {
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        true
                    } catch (_: Exception) {
                        true
                    }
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
                    if (target.startsWith("http")) {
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
            }
        }

        webViews[tabId] = webView
        if (initialUrl.isNotBlank()) {
            webView.loadUrl(initialUrl)
        }
        return webView
    }

    fun execute(command: EngineCommand) {
        when (command) {
            is EngineCommand.LoadUrl -> {
                val wv = webViews[command.tabId]
                if (wv != null) {
                    if (command.url.isNotBlank()) {
                        wv.loadUrl(command.url)
                    }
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
            is EngineCommand.DestroyTab -> destroyTab(command.tabId)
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
            val target = pool.obtain(container.context, tabId, url, isDesktopMode)
            val currentChild = if (container.childCount > 0) container.getChildAt(0) else null
            if (currentChild !== target) {
                (target.parent as? ViewGroup)?.removeView(target)
                container.removeAllViews()
                container.addView(target)
                if (url.isNotBlank() && target.url.isNullOrBlank()) {
                    target.loadUrl(url)
                }
                target.onResume()
            }
        },
    )

    DisposableEffect(tabId) {
        onDispose { }
    }
}
