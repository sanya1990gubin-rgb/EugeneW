package com.example.core.model

import android.net.Uri
import android.util.Patterns
import java.net.URLEncoder
import java.util.UUID

enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

enum class AnimationMode(val storageValue: String) {
    MAXIMUM("max"),
    CALM("calm"),
    OFF("off");

    companion object {
        fun fromStorage(value: String?): AnimationMode =
            entries.firstOrNull { it.storageValue == value } ?: MAXIMUM
    }
}

enum class DeviceLayoutMode(val storageValue: String) {
    AUTO("auto"),
    PHONE("phone"),
    TABLET("tablet");

    companion object {
        fun fromStorage(value: String?): DeviceLayoutMode =
            entries.firstOrNull { it.storageValue == value } ?: AUTO
    }
}

enum class SearchEngine(
    val displayName: String,
    val storageValue: String,
    val queryPrefix: String,
) {
    GOOGLE("Google", "google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "duckduckgo", "https://duckduckgo.com/?q="),
    YANDEX("Яндекс", "yandex", "https://yandex.ru/search/?text="),
    BING("Bing", "bing", "https://www.bing.com/search?q=");

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        return "$queryPrefix$encoded"
    }

    companion object {
        fun fromStorage(value: String?): SearchEngine =
            entries.firstOrNull { it.storageValue == value } ?: GOOGLE
    }
}

enum class TranslateLanguage(
    val code: String,
    val shortLabel: String,
) {
    RU("ru", "RU"),
    EN("en", "EN"),
    UK("uk", "UK"),
    DE("de", "DE"),
    ES("es", "ES"),
    FR("fr", "FR");

    fun buildTranslateUrl(sourceUrl: String): String {
        val encoded = URLEncoder.encode(sourceUrl.trim(), Charsets.UTF_8.name())
        return "https://translate.google.com/translate?sl=auto&tl=$code&u=$encoded"
    }

    companion object {
        fun fromStorage(value: String?): TranslateLanguage =
            entries.firstOrNull { it.code == value } ?: RU
    }
}

enum class HomeShortcut(
    val storageValue: String,
    val supportsPullMorph: Boolean = false,
) {
    SETTINGS("settings", supportsPullMorph = true),
    RECENT_TABS("recent", supportsPullMorph = true),
    PINNED_TABS("pinned", supportsPullMorph = true),
    BOOKMARKS("bookmarks"),
    DOWNLOADS("downloads"),
    HISTORY("history");

    companion object {
        fun fromStorage(value: String?, fallback: HomeShortcut): HomeShortcut =
            entries.firstOrNull { it.storageValue == value } ?: fallback
    }
}

enum class ProxyMode(val storageValue: String) {
    OFF("off"),
    ORBOT("orbot"),
    CUSTOM("custom");

    companion object {
        fun fromStorage(value: String?): ProxyMode =
            entries.firstOrNull { it.storageValue == value } ?: OFF
    }
}

enum class SitePermissionType {
    CAMERA,
    MICROPHONE,
    LOCATION,
}

data class SiteSecurityPolicy(
    val httpsOnlyOverride: Boolean? = null,
    val javaScriptEnabledOverride: Boolean? = null,
    val blockTrackersOverride: Boolean? = null,
    val blockAdsOverride: Boolean? = null,
    val thirdPartyCookiesOverride: Boolean? = null,
    val permissionsRevoked: Boolean = false,
    val allowCamera: Boolean = false,
    val allowMic: Boolean = false,
    val allowLocation: Boolean = false,
)

data class RedirectChainAlert(
    val chainDomains: List<String>,
    val timestampMs: Long,
    val permissionsRevoked: Boolean = true,
) {
    val formattedChain: String
        get() = chainDomains.joinToString(" → ")
}

data class PendingDownloadRequest(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long,
    val suggestedFileName: String,
    val isExecutableOrApk: Boolean,
    val bypassesProxy: Boolean,
    val originScreenX: Float = 0f,
    val originScreenY: Float = 0f,
    val hasTapOrigin: Boolean = false,
    val sourcePageUrl: String = "",
)

data class SitePermissionRequest(
    val id: String = UUID.randomUUID().toString(),
    val domain: String,
    val types: List<SitePermissionType>,
    val isRevokedDomain: Boolean = false,
)

data class PendingExternalIntentRequest(
    val uriString: String,
    val scheme: String,
    val summary: String,
)

data class BrowserSettings(
    val javaScriptEnabled: Boolean = true,
    val saveHistory: Boolean = true,
    val thirdPartyCookies: Boolean = false,
    val zoomEnabled: Boolean = true,
    val desktopByDefault: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val particleAnimationsEnabled: Boolean = true,
    val holdToHideDockEnabled: Boolean = true,
    val immersiveCardsEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val blockPopups: Boolean = true,
    val blockTrackers: Boolean = true,
    val blockAds: Boolean = true,
    val clearOnExit: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val redirectChainGuardEnabled: Boolean = true,
    val proxyMode: ProxyMode = ProxyMode.OFF,
    val customProxyAddress: String = "",
    val autoCheckUpdatesOnLaunch: Boolean = false,
    val privacyScreenShield: Boolean = false,
    val lowEndDeviceMode: Boolean = false,
    val dockOrbBlurEnabled: Boolean = true,
    val backgroundDotsEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val animationMode: AnimationMode = AnimationMode.MAXIMUM,
    val respectSystemMotion: Boolean = true,
    val siteThemeColorEnabled: Boolean = true,
    val edgeGesturesEnabled: Boolean = true,
    val dotPullRefreshEnabled: Boolean = true,
    val linkPeekEnabled: Boolean = true,
    val customGoogleUiEnabled: Boolean = false,
    val betaUnlocked: Boolean = false,
    val gyroLogoPerspectiveEnabled: Boolean = true,
    val allowSiteCamera: Boolean = false,
    val allowSiteMic: Boolean = false,
    val allowSiteLocation: Boolean = false,
    val homeLeftButton: HomeShortcut = HomeShortcut.SETTINGS,
    val homeRightButton: HomeShortcut = HomeShortcut.RECENT_TABS,
    val translateLanguage: TranslateLanguage = TranslateLanguage.RU,
    val deviceLayoutMode: DeviceLayoutMode = DeviceLayoutMode.AUTO,
)

enum class ActiveSheet {
    NONE,
    TABS,
    PINNED_TABS,
    LIBRARY,
    DOWNLOADS,
    MENU,
    SETTINGS,
    CLIPPINGS,
    SAVED_SITES,
}

enum class TutorialStep {
    WELCOME,
    TAP_SEARCH,
    CLOSE_SEARCH,
    TAP_SETTINGS,
    CLOSE_SETTINGS,
    TAP_RECENT_TABS,
    CLOSE_TABS,
    GESTURE_TIPS,
    FINISH_TELEGRAM,
}

enum class DockMode {
    HOME_PLUS,
    BROWSER_DOCK,
    SEARCH,
    TABS,
    LIBRARY,
    DOWNLOADS,
    MENU,
    SETTINGS;

    val isExpanded: Boolean
        get() = this != HOME_PLUS && this != BROWSER_DOCK
}

enum class DockPinState {
    BAR,
    ORB,
    EDGE_LEFT,
    EDGE_RIGHT,
    EDGE_TOP,
}

enum class LibrarySection {
    BOOKMARKS,
    HISTORY,
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "",
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false,
    val sslErrorOccurred: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isPinned: Boolean = false,
    val errorMessage: String? = null,
    val redirectAlert: RedirectChainAlert? = null,
    val siteThemeColorArgb: Long? = null,
) {
    val isHome: Boolean get() = url.isBlank()

    val isTranslated: Boolean
        get() = url.contains("translate.google.com/translate") || url.contains("translate.goog")

    val displayDomain: String
        get() {
            if (url.isBlank()) return ""
            return try {
                val uri = Uri.parse(url)
                (uri.host ?: url).removePrefix("www.")
            } catch (_: Exception) {
                url
            }
        }
}

data class RecentlyClosedTab(
    val token: Long = System.nanoTime(),
    val tab: BrowserTab,
    val index: Int,
    val wasActive: Boolean,
    val durationSeconds: Int = 5,
)

data class HistoryItem(
    val id: Long = 0,
    val url: String,
    val title: String,
    val visitedAt: Long,
    val deviceName: String = "",
) {
    val displayDomain: String
        get() = try {
            (Uri.parse(url).host ?: url).removePrefix("www.")
        } catch (_: Exception) {
            url
        }
}

data class BookmarkItem(
    val id: Long = 0,
    val url: String,
    val title: String,
    val createdAt: Long,
) {
    val displayDomain: String
        get() = try {
            (Uri.parse(url).host ?: url).removePrefix("www.")
        } catch (_: Exception) {
            url
        }
}

data class DownloadItem(
    val id: Long = 0,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val systemDownloadId: Long,
    val createdAt: Long,
) {
    val displayDomain: String
        get() = try {
            (Uri.parse(url).host ?: url).removePrefix("www.")
        } catch (_: Exception) {
            url
        }

    val formattedSize: String
        get() {
            if (sizeBytes <= 0L) return ""
            val kb = sizeBytes / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format("%.1f МБ", mb)
                kb >= 1.0 -> String.format("%.0f КБ", kb)
                else -> "$sizeBytes Б"
            }
        }
}

data class ClippingItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val imageUrl: String = "",
    val sourceUrl: String = "",
    val sourceDomain: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class SplitScreenState(
    val secondaryTabId: String,
    val ratio: Float = 0.5f,
)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val isSearchExpanded: Boolean = false,
    val searchQuery: String = "",
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val librarySection: LibrarySection = LibrarySection.BOOKMARKS,
    val history: List<HistoryItem> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val downloads: List<DownloadItem> = emptyList(),
    val clippings: List<ClippingItem> = emptyList(),
    val splitScreen: SplitScreenState? = null,
    val readerModeTabId: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val settings: BrowserSettings = BrowserSettings(),
    val sitePolicies: Map<String, SiteSecurityPolicy> = emptyMap(),
    val pendingDownload: PendingDownloadRequest? = null,
    val pendingPermission: SitePermissionRequest? = null,
    val pendingExternalIntent: PendingExternalIntentRequest? = null,
    val tutorialStep: TutorialStep? = null,
    val permissionsPromptPending: Boolean = false,
    val defaultBrowserPromptPending: Boolean = false,
    val recentlyClosedTab: RecentlyClosedTab? = null,
    val lastRestoredTab: Pair<String, Long>? = null,
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val pinnedTabs: List<BrowserTab>
        get() = tabs.filter { it.isPinned }

    val isCurrentUrlBookmarked: Boolean
        get() {
            val currentUrl = activeTab.url.trim()
            if (currentUrl.isBlank()) return false
            val target = com.example.core.data.BrowserRepository.normalizeBookmarkUrl(currentUrl)
            return bookmarks.any {
                com.example.core.data.BrowserRepository.normalizeBookmarkUrl(it.url) == target
            }
        }

    val isAnyOverlayOpen: Boolean
        get() = isSearchExpanded || activeSheet != ActiveSheet.NONE

    val dockMode: DockMode
        get() = when {
            isSearchExpanded -> DockMode.SEARCH
            activeSheet == ActiveSheet.LIBRARY -> DockMode.LIBRARY
            activeSheet == ActiveSheet.DOWNLOADS -> DockMode.DOWNLOADS
            activeSheet == ActiveSheet.MENU -> DockMode.MENU
            activeTab.isHome -> DockMode.HOME_PLUS
            else -> DockMode.BROWSER_DOCK
        }

    val isTabsOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.TABS

    val isPinnedTabsOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.PINNED_TABS

    val isSettingsOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.SETTINGS

    val isClippingsOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.CLIPPINGS

    val isSavedSitesOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.SAVED_SITES
}

object UrlResolver {
    private val embeddedHttpUrlRegex = Regex(
        pattern = """(?i)https?://[^\s"'<>()\[\]{}«»]+""",
    )
    private val bareDomainRegex = Regex(
        pattern = """^(?:[\p{L}\p{N}](?:[\p{L}\p{N}-]{0,61}[\p{L}\p{N}])?\.)+[\p{L}]{2,24}(?::\d{1,5})?(?:[/?#][^\s]*)?$""",
    )
    private val localOrIpRegex = Regex(
        pattern = """^(?:localhost|\d{1,3}(?:\.\d{1,3}){3})(?::\d{1,5})?(?:[/?#][^\s]*)?$""",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * Удаляет невидимые/управляющие/BiDi-символы, которые часто попадают из буфера обмена
     * (Telegram, WhatsApp, Chrome и т.д.), и нормализует переносы строк в обычные пробелы.
     */
    fun cleanClipboardText(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\r' || ch == '\n' || ch == '\t' || ch == '\u00A0' -> sb.append(' ')
                ch == '\u200B' || ch == '\u200C' || ch == '\u200D' ||
                    ch == '\u200E' || ch == '\u200F' || ch == '\u2060' ||
                    ch == '\uFEFF' || ch in '\u202A'..'\u202E' ||
                    ch in '\u2066'..'\u2069' -> Unit
                ch.isISOControl() -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun stripSurroundingWrappers(value: String): String {
        var s = value.trim()
        while (s.length >= 2) {
            val first = s.first()
            val last = s.last()
            val wrapped = (first == '"' && last == '"') ||
                (first == '\'' && last == '\'') ||
                (first == '(' && last == ')') ||
                (first == '[' && last == ']') ||
                (first == '<' && last == '>') ||
                (first == '«' && last == '»')
            if (wrapped) {
                s = s.substring(1, s.length - 1).trim()
            } else {
                break
            }
        }
        while (s.endsWith(',') || s.endsWith(';') || (s.endsWith('.') && !s.endsWith(".."))) {
            s = s.dropLast(1)
        }
        return s
    }

    private fun normalizeHttpScheme(url: String): String {
        val idx = url.indexOf("://")
        if (idx <= 0) return url
        val scheme = url.substring(0, idx).lowercase()
        return if (scheme == "http" || scheme == "https") {
            scheme + url.substring(idx)
        } else {
            url
        }
    }

    /**
     * Если пользователь ввёл или вставил ссылку (включая ссылку внутри текста из мессенджера,
     * с переносами строк, кавычками, www., кириллическим доменом и т.д.) — возвращает готовый URL.
     * Иначе возвращает null (обычный поисковый запрос).
     */
    fun extractDirectUrlOrNull(raw: String): String? {
        val cleaned = cleanClipboardText(raw)
        if (cleaned.isEmpty()) return null

        val unwrapped = stripSurroundingWrappers(cleaned)
        val lower = unwrapped.lowercase()

        // 1. Явная ссылка http:// или https:// (в начале строки)
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val firstToken = embeddedHttpUrlRegex.find(unwrapped)?.value ?: unwrapped.substringBefore(' ')
            val sanitized = stripSurroundingWrappers(firstToken)
            return normalizeHttpScheme(sanitized).replace(" ", "%20")
        }

        // 2. Вставленный текст, содержащий ссылку (например: «Смотри https://youtu.be/...»)
        val embedded = embeddedHttpUrlRegex.find(cleaned)?.value
        if (embedded != null) {
            val sanitized = stripSurroundingWrappers(embedded)
            return normalizeHttpScheme(sanitized).replace(" ", "%20")
        }

        // 3. Одиночный домен без схемы (если нет пробелов)
        if (unwrapped.none { it.isWhitespace() }) {
            val candidate = unwrapped
            if (localOrIpRegex.matches(candidate)) {
                return "http://$candidate"
            }
            if (lower.startsWith("www.") && candidate.contains('.')) {
                return "https://$candidate"
            }
            val matchesPattern = candidate.contains('.') &&
                (bareDomainRegex.matches(candidate) || Patterns.WEB_URL.matcher(candidate).matches())
            if (matchesPattern) {
                return "https://$candidate"
            }
        }
        return null
    }

    fun resolveInput(raw: String, searchEngine: SearchEngine): String {
        val cleaned = cleanClipboardText(raw)
        if (cleaned.isEmpty()) return ""
        return extractDirectUrlOrNull(cleaned) ?: searchEngine.buildSearchUrl(cleaned)
    }
}
