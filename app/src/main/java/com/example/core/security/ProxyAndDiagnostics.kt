package com.example.core.security

import android.content.Context
import android.content.pm.PackageManager
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.core.model.ProxyMode
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executor

data class WebViewVersionInfo(
    val packageName: String,
    val versionName: String,
    val majorVersion: Int,
    val isOutdated: Boolean
)

data class ProxyApplyResult(
    val applied: Boolean,
    val message: String,
    val supportsProxyOverride: Boolean
)

data class OrbotStatus(
    val installed: Boolean,
    val httpProxyReachable: Boolean
)

/**
 * Checks System WebView version, Orbot availability, and manages ProxyController
 * overrides. Explicitly surfaces Android WebView limitations (WebRTC IP leaks,
 * DownloadManager bypass, no Tor Browser anonymity guarantee).
 */
object ProxyAndDiagnostics {
    const val ORBOT_PACKAGE = "org.torproject.android"
    const val ORBOT_DEFAULT_HTTP_PROXY = "127.0.0.1:8118"
    const val ORBOT_PROXY_HOST = "127.0.0.1"
    const val ORBOT_PROXY_PORT = 8118
    const val MIN_RECOMMENDED_WEBVIEW_MAJOR = 120

    fun getWebViewVersionInfo(context: Context): WebViewVersionInfo {
        val pkg = try {
            WebViewCompat.getCurrentWebViewPackage(context)
        } catch (_: Throwable) {
            null
        }
        val pkgName = pkg?.packageName ?: "не найден"
        val versionName = pkg?.versionName ?: "неизвестно"
        val major = versionName.substringBefore('.').toIntOrNull() ?: 0
        return WebViewVersionInfo(
            packageName = pkgName,
            versionName = versionName,
            majorVersion = major,
            isOutdated = major in 1 until MIN_RECOMMENDED_WEBVIEW_MAJOR
        )
    }

    fun isOrbotInstalled(context: Context): Boolean {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(ORBOT_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Checks if local Orbot HTTP proxy port is reachable (must run off main thread).
     */
    fun checkOrbotProxyReachable(timeoutMs: Int = 600): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ORBOT_PROXY_HOST, ORBOT_PROXY_PORT), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun checkOrbotStatus(context: Context): OrbotStatus {
        val installed = isOrbotInstalled(context)
        val reachable = if (installed) checkOrbotProxyReachable() else false
        return OrbotStatus(installed = installed, httpProxyReachable = reachable)
    }

    fun isValidProxyHostPort(raw: String): Boolean {
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() || it.isISOControl() }) {
            return false
        }
        val hostPort = cleaned
            .removePrefix("http://")
            .removePrefix("https://")
        if (hostPort.contains('/') || hostPort.contains('@')) return false

        val lastColon = hostPort.lastIndexOf(':')
        if (lastColon <= 0 || lastColon == hostPort.lastIndex) return false
        val host = hostPort.substring(0, lastColon).trim('[', ']')
        val port = hostPort.substring(lastColon + 1).toIntOrNull() ?: return false
        return host.isNotEmpty() && port in 1..65535
    }

    fun normalizeProxyAddress(raw: String): String? {
        if (!isValidProxyHostPort(raw)) return null
        return raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
    }

    fun applyProxyConfiguration(
        mode: ProxyMode,
        customProxyAddress: String,
        executor: Executor = Executor { it.run() },
        onComplete: (ProxyApplyResult) -> Unit = {}
    ) {
        val supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
        if (!supported) {
            onComplete(
                ProxyApplyResult(
                    applied = false,
                    message = "Текущий System WebView не поддерживает управление прокси (PROXY_OVERRIDE).",
                    supportsProxyOverride = false
                )
            )
            return
        }

        val controller = ProxyController.getInstance()
        when (mode) {
            ProxyMode.OFF -> {
                controller.clearProxyOverride(executor) {
                    onComplete(
                        ProxyApplyResult(
                            applied = true,
                            message = "Прокси отключён (прямое соединение).",
                            supportsProxyOverride = true
                        )
                    )
                }
            }

            ProxyMode.ORBOT -> {
                val config = ProxyConfig.Builder()
                    .addProxyRule(ORBOT_DEFAULT_HTTP_PROXY)
                    .build()
                controller.setProxyOverride(config, executor) {
                    onComplete(
                        ProxyApplyResult(
                            applied = true,
                            message = "Включён прокси Orbot ($ORBOT_DEFAULT_HTTP_PROXY). Убедитесь, что Orbot запущен. Утечки WebRTC и DownloadManager не блокируются полностью.",
                            supportsProxyOverride = true
                        )
                    )
                }
            }

            ProxyMode.CUSTOM -> {
                val normalized = normalizeProxyAddress(customProxyAddress)
                if (normalized == null) {
                    controller.clearProxyOverride(executor) {
                        onComplete(
                            ProxyApplyResult(
                                applied = false,
                                message = "Некорректный адрес прокси. Используйте формат host:port (например 127.0.0.1:8080).",
                                supportsProxyOverride = true
                            )
                        )
                    }
                    return
                }
                val config = ProxyConfig.Builder()
                    .addProxyRule(normalized)
                    .build()
                controller.setProxyOverride(config, executor) {
                    onComplete(
                        ProxyApplyResult(
                            applied = true,
                            message = "Включён прокси $normalized. Проверьте утечки DNS/WebRTC. DownloadManager обходит прокси.",
                            supportsProxyOverride = true
                        )
                    )
                }
            }
        }
    }
}
