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

enum class ActiveSheet {
    NONE,
    TABS,
    LIBRARY,
    MENU,
}

enum class DockMode {
    HOME_PLUS,
    BROWSER_DOCK,
    SEARCH,
    TABS,
    LIBRARY,
    MENU;

    val isExpanded: Boolean
        get() = this != HOME_PLUS && this != BROWSER_DOCK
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
    val errorMessage: String? = null,
) {
    val isHome: Boolean get() = url.isBlank()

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

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val isSearchExpanded: Boolean = false,
    val searchQuery: String = "",
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val librarySection: LibrarySection = LibrarySection.BOOKMARKS,
    val history: List<HistoryItem> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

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
            activeSheet == ActiveSheet.MENU -> DockMode.MENU
            activeTab.isHome -> DockMode.HOME_PLUS
            else -> DockMode.BROWSER_DOCK
        }

    val isTabsOverlayOpen: Boolean
        get() = activeSheet == ActiveSheet.TABS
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
