package com.example.core.security

import android.content.Intent
import android.net.Uri

/**
 * Централизованный модуль защиты браузера:
 * - Проверка и нормализация URL (блокировка опасных схем).
 * - Автоматическое повышение http -> https при включённом режиме HTTPS-Only.
 * - Безопасная обработка внешних intent-ссылок (без подмены компонента/селектора).
 * - Очистка имён скачиваемых файлов от символов обхода каталогов.
 */
object BrowserSecurity {
    private val BLOCKED_SCHEMES = setOf(
        "javascript",
        "data",
        "file",
        "content",
        "vbscript",
        "blob",
        "about",
    )

    private val ALLOWED_WEB_SCHEMES = setOf("http", "https")

    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "::1")

    fun isSafeWebUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            scheme in ALLOWED_WEB_SCHEMES && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isBlockedScheme(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase() ?: return false
        return scheme in BLOCKED_SCHEMES
    }

    fun isLoopbackHost(host: String?): Boolean {
        val clean = host?.lowercase()?.trim() ?: return false
        return clean in LOOPBACK_HOSTS || clean.startsWith("127.")
    }

    /**
     * Применяет строгую проверку схемы и, если включён HTTPS-Only, повышает http:// до https://
     * (кроме локальных адресов localhost/127.0.0.1).
     */
    fun sanitizeAndUpgradeUrl(rawUrl: String, httpsOnly: Boolean): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme !in ALLOWED_WEB_SCHEMES) return null
            val host = uri.host ?: return null
            if (host.isBlank()) return null

            if (httpsOnly && scheme == "http" && !isLoopbackHost(host)) {
                uri.buildUpon().scheme("https").build().toString()
            } else {
                uri.toString()
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Строит безопасный внешний Intent из нестандартной схемы (mailto:, tel:, и т.п.),
     * сбрасывая потенциально опасные поля component/selector.
     */
    fun buildSafeExternalIntent(uri: Uri): Intent? {
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme in BLOCKED_SCHEMES || scheme == "intent") return null
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Очищает имя загружаемого файла от слешей, ".." и управляющих символов.
     */
    fun sanitizeFileName(rawName: String?): String {
        val base = rawName.orEmpty()
            .replace('\\', '_')
            .replace('/', '_')
            .replace("..", "_")
            .replace(Regex("[\\r\\n\\t\\u0000-\\u001F\\u007F]"), "")
            .trim()
            .trimStart('.')
        val safe = base.ifBlank { "download" }
        return if (safe.length > 120) safe.take(120) else safe
    }
}
