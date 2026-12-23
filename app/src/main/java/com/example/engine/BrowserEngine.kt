package com.example.engine

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.ValueCallback
import com.example.core.model.BrowserSettings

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
    fun onVisitCommitted(url: String, title: String)
    fun onFaviconReceived(tabId: String, icon: Bitmap) {}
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
    data class ClearSiteData(val nonce: Long = System.nanoTime()) : EngineCommand
    data class DestroyTab(val tabId: String, val nonce: Long = System.nanoTime()) : EngineCommand
}
