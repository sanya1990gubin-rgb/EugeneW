package com.example.core.security

import android.content.Intent
import android.net.Uri
import java.net.IDN
import java.net.URI
import java.util.Locale

/**
 * Централизованный модуль защиты браузера:
 * - Проверка и нормализация URL (блокировка опасных схем, обходов loopback и control-символов).
 * - Автоматическое повышение http -> https при включённом режиме HTTPS-Only.
 * - Обнаружение подмены адреса (user:pass@, IDN/punycode, смешанные алфавиты кириллица+латиница).
 * - Строгий белый список внешних схем (mailto, tel, sms, geo, tg) без component/selector.
 * - Очистка имён скачиваемых файлов (включая Unicode BiDi overrides) и детекция APK/исполняемых файлов.
 * - Удаление известных трекинг-параметров (utm_*, fbclid, gclid и др.) при копировании/шаринге ссылок.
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

    private val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "mailto",
        "tel",
        "sms",
        "geo",
        "tg",
    )

    private val ALLOWED_GITHUB_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    private val LOOPBACK_HOSTS = setOf(
        "localhost",
        "127.0.0.1",
        "::1",
        "[::1]",
        "0.0.0.0",
        "0x7f000001",
        "2130706433",
    )

    private val SECOND_LEVEL_TLDS = setOf(
        "co.uk", "org.uk", "gov.uk", "ac.uk",
        "com.ua", "org.ua", "net.ua", "gov.ua", "in.ua", "kiev.ua", "kyiv.ua",
        "com.ru", "org.ru", "net.ru", "msk.ru", "spb.ru",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        "com.br", "com.tr", "co.in", "com.cn", "co.il", "com.pl",
    )

    private val EXECUTABLE_EXTENSIONS = setOf(
        ".apk", ".apks", ".apkm", ".xapk", ".aab",
        ".dex", ".jar", ".so", ".sh", ".bat", ".cmd",
        ".exe", ".msi", ".dmg", ".pkg", ".scr", ".com",
    )

    private val TRACKING_PARAM_PREFIXES = listOf("utm_", "mtm_", "pk_", "ga_")

    private val TRACKING_PARAMS = setOf(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid",
        "yclid", "ymclid", "_openstat", "igshid", "igsh", "si",
        "mc_cid", "mc_eid", "ref", "ref_src", "ref_url", "spm",
        "hsenc", "hsmi", "oly_anon_id", "oly_enc_id", "vero_id",
        "wickedid", "rb_clickid", "twclid", "s_cid", "cmpid",
    )

    private val BIDI_AND_CONTROL_REGEX = Regex(
        "[\\r\\n\\t\\u0000-\\u001F\\u007F-\\u009F\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]"
    )

    fun hasControlOrWhitespaceEvasion(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.any { it.isISOControl() || it == '\u200E' || it == '\u200F' || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }
    }

    fun isSafeWebUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || hasControlOrWhitespaceEvasion(trimmed)) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            scheme in ALLOWED_WEB_SCHEMES && !uri.rawAuthority.isNullOrBlank() && !extractHost(trimmed).isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isBlockedScheme(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT) ?: return false
        return scheme in BLOCKED_SCHEMES
    }

    fun isBlockedSchemeString(rawUrl: String?): Boolean {
        val scheme = rawUrl?.substringBefore(':')?.lowercase(Locale.ROOT)?.trim() ?: return false
        return scheme in BLOCKED_SCHEMES
    }

    fun isLoopbackHost(host: String?): Boolean {
        val clean = normalizeHost(host) ?: return false
        if (clean in LOOPBACK_HOSTS) return true
        val unbracketed = clean.trim('[', ']')
        if (unbracketed == "::1" || unbracketed == "0:0:0:0:0:0:0:1") return true
        if (unbracketed.startsWith("127.") || unbracketed == "0.0.0.0") return true
        // Detect octal/hex single-integer 127.0.0.1 variants such as 0177.0.0.1
        if (unbracketed.startsWith("0177.")) return true
        if (unbracketed.startsWith("0x7f.")) return true
        return false
    }

    fun normalizeHost(rawHost: String?): String? {
        val cleaned = rawHost
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.trimEnd('.')
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return cleaned
    }

    fun extractHost(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return try {
            val uri = URI(trimmed)
            val host = uri.host
            if (!host.isNullOrBlank()) {
                return normalizeHost(host)
            }
            // Fallback for hosts with non-ASCII chars or userInfo tricks
            val afterScheme = trimmed.substringAfter("://", "")
            if (afterScheme.isEmpty()) return null
            val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            val hostPort = authority.substringAfterLast('@')
            if (hostPort.startsWith('[')) {
                normalizeHost(hostPort.substringBefore(']') + "]")
            } else {
                normalizeHost(hostPort.substringBefore(':'))
            }
        } catch (_: Exception) {
            val afterScheme = trimmed.substringAfter("://", "")
            if (afterScheme.isEmpty()) return null
            val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            val hostPort = authority.substringAfterLast('@')
            if (hostPort.startsWith('[')) {
                normalizeHost(hostPort.substringBefore(']') + "]")
            } else {
                normalizeHost(hostPort.substringBefore(':'))
            }
        }
    }

    fun extractRegistrableDomain(rawUrl: String?): String? {
        val host = extractHost(rawUrl) ?: return null
        return extractRegistrableDomainFromHost(host)
    }

    private fun isIpv4Literal(host: String): Boolean {
        var dots = 0
        var digits = 0
        var num = 0
        for (i in 0 until host.length) {
            val ch = host[i]
            if (ch in '0'..'9') {
                num = num * 10 + (ch - '0')
                digits++
                if (digits > 3 || num > 255) return false
            } else if (ch == '.') {
                if (digits == 0) return false
                dots++
                if (dots > 3) return false
                digits = 0
                num = 0
            } else {
                return false
            }
        }
        return dots == 3 && digits > 0
    }

    fun extractRegistrableDomainFromHost(rawHost: String): String {
        val host = normalizeHost(rawHost)?.removePrefix("www.") ?: return ""
        if (host.isEmpty()) return ""
        if (host[0] == '[' || isIpv4Literal(host)) {
            return host
        }
        val lastDot = host.lastIndexOf('.')
        if (lastDot <= 0) return host
        val prevDot = host.lastIndexOf('.', lastDot - 1)
        if (prevDot < 0) return host
        val lastTwo = host.substring(prevDot + 1)
        if (lastTwo in SECOND_LEVEL_TLDS) {
            val prevPrevDot = host.lastIndexOf('.', prevDot - 1)
            return if (prevPrevDot >= 0) host.substring(prevPrevDot + 1) else host
        }
        return lastTwo
    }

    /**
     * Checks URL for phishing/address-spoofing indicators:
     * - embedded credentials (`user:pass@host`)
     * - punycode (`xn--`) homograph domains
     * - mixed Latin + Cyrillic characters inside the host
     */
    fun detectSpoofWarning(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val afterScheme = trimmed.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.contains('@')) {
            return "Подозрительная ссылка: содержит «@» для скрытия настоящего адреса."
        }
        val host = extractHost(trimmed) ?: return null
        if (host.contains("xn--")) {
            return "Внимание: IDN-домен (punycode). Возможна подмена похожими буквами."
        }
        val hasLatin = host.any { it in 'a'..'z' || it in 'A'..'Z' }
        val hasCyrillic = host.any { it in '\u0400'..'\u04FF' }
        if (hasLatin && hasCyrillic) {
            return "Внимание: в домене смешаны кириллица и латиница."
        }
        return null
    }

    /**
     * Returns ASCII/punycode host for display when spoof warning triggers,
     * otherwise a clean normalized host without `www.`.
     */
    fun formatSafeDisplayHost(rawUrl: String?): String {
        val host = extractHost(rawUrl) ?: return ""
        val cleaned = host.removePrefix("www.")
        return try {
            val ascii = IDN.toASCII(cleaned)
            if (ascii.contains("xn--")) ascii else cleaned
        } catch (_: Exception) {
            cleaned
        }
    }

    /**
     * Применяет строгую проверку схемы и, если включён HTTPS-Only, повышает http:// до https://
     * (кроме локальных адресов localhost/127.0.0.1).
     */
    fun sanitizeAndUpgradeUrl(rawUrl: String, httpsOnly: Boolean): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || hasControlOrWhitespaceEvasion(trimmed)) return null
        return try {
            val scheme = trimmed.substringBefore(':', "").lowercase(Locale.ROOT)
            if (scheme !in ALLOWED_WEB_SCHEMES) return null
            val host = extractHost(trimmed) ?: return null
            if (host.isBlank()) return null

            if (httpsOnly && scheme == "http" && !isLoopbackHost(host)) {
                "https://" + trimmed.substringAfter("://")
            } else {
                trimmed
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isValidExternalScheme(scheme: String?): Boolean {
        val lower = scheme?.lowercase(Locale.ROOT)?.trim() ?: return false
        return lower in ALLOWED_EXTERNAL_SCHEMES
    }

    /**
     * Строит безопасный внешний Intent только для явно разрешённых схем
     * (`mailto:`, `tel:`, `sms:`, `geo:`, `tg:`), сбрасывая component/selector.
     */
    fun buildSafeExternalIntent(uri: Uri): Intent? {
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme in BLOCKED_SCHEMES || scheme == "intent") return null
        if (!isValidExternalScheme(scheme)) return null
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Validates that update-checker URLs stay strictly on HTTPS GitHub hosts.
     */
    fun isAllowedGitHubHost(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        if (hasControlOrWhitespaceEvasion(trimmed)) return false
        val afterScheme = trimmed.substringAfter("://", "")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.contains('@')) return false
        val host = extractHost(trimmed) ?: return false
        return host in ALLOWED_GITHUB_HOSTS
    }

    /**
     * Очищает имя загружаемого файла от слешей, "..", управляющих и BiDi-символов (`\u202E` и т.п.).
     */
    fun sanitizeFileName(rawName: String?): String {
        val base = rawName.orEmpty()
            .replace(BIDI_AND_CONTROL_REGEX, "")
            .replace('\\', '_')
            .replace('/', '_')
            .replace("..", "_")
            .trim()
            .trimStart('.')
        val safe = base.ifBlank { "download" }
        return if (safe.length > 120) safe.take(120) else safe
    }

    fun isExecutableOrApkDownload(fileName: String?, mimeType: String?): Boolean {
        val lowerName = fileName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        val lowerMime = mimeType?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (lowerMime.contains("android.package-archive") ||
            lowerMime.contains("x-msdownload") ||
            lowerMime.contains("x-sh") ||
            lowerMime.contains("java-archive")
        ) {
            return true
        }
        return EXECUTABLE_EXTENSIONS.any { lowerName.endsWith(it) }
    }

    /**
     * Removes common analytics/tracking query parameters when copying or sharing links.
     */
    fun stripTrackingParams(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val qIndex = trimmed.indexOf('?')
        if (qIndex < 0) return trimmed
        val hashIndex = trimmed.indexOf('#', qIndex)
        val base = trimmed.substring(0, qIndex)
        val query = if (hashIndex >= 0) trimmed.substring(qIndex + 1, hashIndex) else trimmed.substring(qIndex + 1)
        val fragment = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
        if (query.isEmpty()) return base + fragment

        val kept = query.split('&').filter { pair ->
            if (pair.isBlank()) return@filter false
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            key !in TRACKING_PARAMS && TRACKING_PARAM_PREFIXES.none { key.startsWith(it) }
        }
        return if (kept.isEmpty()) {
            base + fragment
        } else {
            "$base?${kept.joinToString("&")}$fragment"
        }
    }
}
