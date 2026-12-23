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
    val privacyScreenShield: Boolean = false,
    val lowEndDeviceMode: Boolean = false,
    val dockOrbBlurEnabled: Boolean = true,
    val backgroundDotsEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val gyroLogoPerspectiveEnabled: Boolean = true,
    val faceDepthParallaxEnabled: Boolean = false,
    val allowSiteCamera: Boolean = false,
    val allowSiteMic: Boolean = false,
    val allowSiteLocation: Boolean = false,
    val homeLeftButton: HomeShortcut = HomeShortcut.SETTINGS,
    val homeRightButton: HomeShortcut = HomeShortcut.RECENT_TABS,
    val translateLanguage: TranslateLanguage = TranslateLanguage.RU,
)

enum class ActiveSheet {
    NONE,
    TABS,
    PINNED_TABS,
    LIBRARY,
    DOWNLOADS,
    MENU,
    SETTINGS,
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
    val isDesktopMode: Boolean = false,
    val isPinned: Boolean = false,
    val errorMessage: String? = null,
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

data class HistoryItem(
    val id: Long = 0,
    val url: String,
    val title: String,
    val visitedAt: Long,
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
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val settings: BrowserSettings = BrowserSettings(),
    val tutorialStep: TutorialStep? = null,
    val permissionsPromptPending: Boolean = false,
    val defaultBrowserPromptPending: Boolean = false,
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val pinnedTabs: List<BrowserTab>
        get() = tabs.filter { it.isPinned }

    val isCurrentUrlBookmarked: Boolean
        get() {
            val currentUrl = activeTab.url
            if (currentUrl.isBlank()) return false
            return bookmarks.any { it.url == currentUrl }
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
}

object UrlResolver {
    fun resolveInput(raw: String, searchEngine: SearchEngine): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed
        }

        val hasWhitespace = trimmed.any { it.isWhitespace() }
        val looksLikeLocalHost = lower.startsWith("localhost") || lower.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$"))
        val looksLikeDomain = !hasWhitespace &&
            (looksLikeLocalHost || (trimmed.contains('.') && Patterns.WEB_URL.matcher(trimmed).matches()))

        return if (looksLikeDomain) {
            val scheme = if (looksLikeLocalHost) "http://" else "https://"
            "$scheme$trimmed"
        } else {
            searchEngine.buildSearchUrl(trimmed)
        }
    }
}
