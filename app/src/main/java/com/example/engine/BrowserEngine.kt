package com.example.engine

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.ValueCallback
import com.example.core.model.BrowserSettings
import com.example.core.model.PendingDownloadRequest
import com.example.core.model.PendingExternalIntentRequest
import com.example.core.model.RedirectChainAlert
import com.example.core.model.SitePermissionRequest
import com.example.core.model.SiteSecurityPolicy

/**
 * Запрос выбора файлов от веб-страницы (`<input type="file">`).
 */
data class WebFileChooserRequest(
    val allowMultiple: Boolean,
    val acceptMimeTypes: List<String>,
    val isCapturePreferred: Boolean,
    val callback: ValueCallback<Array<Uri>>,
    val id: Long = System.nanoTime(),
)

/**
 * Модульный интерфейс движка браузера (сейчас реализован на Chromium / Android System WebView).
 * Позволяет легко заменить или расширить движок (например, GeckoView или Custom Tabs)
 * без переписывания UI-слоя.
 */
interface BrowserEngineCallbacks {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onHistoryStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onPageError(tabId: String, message: String)
    fun onSslStatusChanged(tabId: String, isSecure: Boolean, sslErrorOccurred: Boolean) {}
    fun onRedirectChainDetected(tabId: String, alert: RedirectChainAlert) {}
    fun onSitePermissionRequest(request: SitePermissionRequest) {}
    fun onDownloadRequested(request: PendingDownloadRequest) {}
    fun onExternalIntentRequested(request: PendingExternalIntentRequest) {}
    fun onVisitCommitted(url: String, title: String)
    fun onFaviconReceived(tabId: String, icon: Bitmap) {}
    fun onSiteThemeColorChanged(tabId: String, argb: Long) {}
    fun onLinkLongPressed(url: String, screenX: Float, screenY: Float) {}
    fun onImageLongPressed(imageUrl: String, sourceUrl: String, screenX: Float, screenY: Float) {}
    fun onImageLongPressedWithLink(
        imageUrl: String,
        thumbnailUrl: String?,
        linkUrl: String?,
        sourceUrl: String,
        screenX: Float,
        screenY: Float,
    ) {
        onImageLongPressed(imageUrl, sourceUrl, screenX, screenY)
    }
    fun onDownloadStarted(
        url: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        systemDownloadId: Long,
    ) {}
    fun onShowFileChooser(request: WebFileChooserRequest): Boolean = false
}

sealed interface EngineCommand {
    data class LoadUrl(val tabId: String, val url: String, val nonce: Long = System.nanoTime()) : EngineCommand
    data class GoBack(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
    data class GoForward(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
    data class Reload(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
    data class Stop(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
    data class SetDesktopMode(val tabId: String, val enabled: Boolean, val nonce: Long = System.nanoTime()) : EngineCommand
    data class ApplySettings(val settings: BrowserSettings, val nonce: Long = System.nanoTime()) : EngineCommand
    data class UpdateSitePolicies(
        val policies: Map<String, SiteSecurityPolicy>,
        val nonce: Long = System.nanoTime(),
    ) : EngineCommand
    data class ClearSiteData(val includeHistory: Boolean = false, val nonce: Long = System.nanoTime()) : EngineCommand
    data class DestroyTab(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
}
