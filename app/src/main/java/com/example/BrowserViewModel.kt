package com.example

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.BrowserPreferences
import com.example.core.data.BrowserRepository
import com.example.core.model.ActiveSheet
import com.example.core.model.BrowserTab
import com.example.core.model.BrowserUiState
import com.example.core.model.LibrarySection
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.model.UrlResolver
import com.example.engine.BrowserEngineCallbacks
import com.example.engine.EngineCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowserViewModel(
    private val repository: BrowserRepository,
    private val preferences: BrowserPreferences,
) : ViewModel(), BrowserEngineCallbacks {

    private val initialTab = BrowserTab()

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
            themeMode = preferences.themeMode.value,
            searchEngine = preferences.searchEngine.value,
        ),
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _pendingCommand = MutableStateFlow<EngineCommand?>(null)
    val pendingCommand: StateFlow<EngineCommand?> = _pendingCommand.asStateFlow()

    private val _favicons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val favicons: StateFlow<Map<String, Bitmap>> = _favicons.asStateFlow()

    init {
        viewModelScope.launch {
            repository.history.collect { items ->
                _uiState.update { it.copy(history = items) }
            }
        }
        viewModelScope.launch {
            repository.bookmarks.collect { items ->
                _uiState.update { it.copy(bookmarks = items) }
            }
        }
        viewModelScope.launch {
            preferences.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            preferences.searchEngine.collect { engine ->
                _uiState.update { it.copy(searchEngine = engine) }
            }
        }
    }

    fun openSearch(prefillCurrentUrl: Boolean = false) {
        _uiState.update { state ->
            state.copy(
                isSearchExpanded = true,
                activeSheet = ActiveSheet.NONE,
                searchQuery = if (prefillCurrentUrl) state.activeTab.url else "",
            )
        }
    }

    fun closeSearch() {
        _uiState.update { it.copy(isSearchExpanded = false, searchQuery = "") }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitSearch(rawInput: String? = null, openInNewTab: Boolean = false) {
        val state = _uiState.value
        val query = (rawInput ?: state.searchQuery).trim()
        if (query.isEmpty()) return

        val resolvedUrl = UrlResolver.resolveInput(query, state.searchEngine)
        if (resolvedUrl.isBlank()) return

        if (openInNewTab) {
            val newTab = BrowserTab(url = resolvedUrl, isLoading = true, progress = 0.08f, isSecure = resolvedUrl.startsWith("https://"))
            _uiState.update {
                it.copy(
                    tabs = it.tabs + newTab,
                    activeTabId = newTab.id,
                    isSearchExpanded = false,
                    searchQuery = "",
                    activeSheet = ActiveSheet.NONE,
                )
            }
        } else {
            val currentId = state.activeTab.id
            val wasHome = state.activeTab.isHome
            updateTab(currentId) {
                it.copy(
                    url = resolvedUrl,
                    isLoading = true,
                    progress = 0.08f,
                    isSecure = resolvedUrl.startsWith("https://"),
                    errorMessage = null,
                )
            }
            _uiState.update {
                it.copy(
                    isSearchExpanded = false,
                    searchQuery = "",
                    activeSheet = ActiveSheet.NONE,
                )
            }
            if (!wasHome) {
                _pendingCommand.value = EngineCommand.LoadUrl(currentId, resolvedUrl)
            }
        }
    }

    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        submitSearch(rawInput = url, openInNewTab = !_uiState.value.activeTab.isHome)
    }

    fun createNewTab() {
        val newTab = BrowserTab()
        _uiState.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
                activeSheet = ActiveSheet.NONE,
                isSearchExpanded = false,
                searchQuery = "",
            )
        }
    }

    fun selectTab(tabId: String) {
        _uiState.update { state ->
            if (state.tabs.none { it.id == tabId }) state
            else state.copy(activeTabId = tabId, activeSheet = ActiveSheet.NONE, isSearchExpanded = false)
        }
    }

    fun closeTab(tabId: String) {
        _pendingCommand.value = EngineCommand.DestroyTab(tabId)
        _favicons.update { it - tabId }
        _uiState.update { state ->
            val remaining = state.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = BrowserTab()
                state.copy(tabs = listOf(fresh), activeTabId = fresh.id)
            } else {
                val nextActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                state.copy(tabs = remaining, activeTabId = nextActive)
            }
        }
    }

    fun goHome() {
        val tabId = _uiState.value.activeTab.id
        _pendingCommand.value = EngineCommand.DestroyTab(tabId)
        _favicons.update { it - tabId }
        updateTab(tabId) {
            it.copy(
                url = "",
                title = "",
                isLoading = false,
                progress = 0f,
                canGoBack = false,
                canGoForward = false,
                isSecure = false,
                errorMessage = null,
            )
        }
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE, isSearchExpanded = false) }
    }

    fun goBack() {
        val tab = _uiState.value.activeTab
        if (!tab.isHome && tab.canGoBack) {
            _pendingCommand.value = EngineCommand.GoBack(tab.id)
        }
    }

    fun goForward() {
        val tab = _uiState.value.activeTab
        if (!tab.isHome && tab.canGoForward) {
            _pendingCommand.value = EngineCommand.GoForward(tab.id)
        }
    }

    fun reloadOrStop() {
        val tab = _uiState.value.activeTab
        if (tab.isHome) return
        _pendingCommand.value = if (tab.isLoading) {
            EngineCommand.Stop(tab.id)
        } else {
            updateTab(tab.id) { it.copy(errorMessage = null) }
            EngineCommand.Reload(tab.id)
        }
    }

    fun toggleDesktopMode() {
        val tab = _uiState.value.activeTab
        val next = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        if (!tab.isHome) {
            _pendingCommand.value = EngineCommand.SetDesktopMode(tab.id, next)
        }
    }

    fun toggleBookmark() {
        val tab = _uiState.value.activeTab
        if (tab.url.isBlank()) return
        val exists = _uiState.value.bookmarks.any { it.url == tab.url }
        viewModelScope.launch {
            if (exists) {
                repository.removeBookmark(tab.url)
            } else {
                repository.addBookmark(tab.url, tab.title.ifBlank { tab.displayDomain })
            }
        }
    }

    fun deleteBookmark(url: String) {
        viewModelScope.launch { repository.removeBookmark(url) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun openSheet(sheet: ActiveSheet, librarySection: LibrarySection? = null) {
        _uiState.update { state ->
            state.copy(
                activeSheet = sheet,
                isSearchExpanded = false,
                librarySection = librarySection ?: state.librarySection,
            )
        }
    }

    fun selectLibrarySection(section: LibrarySection) {
        _uiState.update { it.copy(librarySection = section) }
    }

    fun dismissOverlays() {
        _uiState.update {
            it.copy(
                isSearchExpanded = false,
                activeSheet = ActiveSheet.NONE,
                searchQuery = "",
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun setSearchEngine(engine: SearchEngine) {
        preferences.setSearchEngine(engine)
    }

    fun cycleThemeQuick() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        preferences.setThemeMode(next)
    }

    fun onCommandHandled() {
        _pendingCommand.value = null
    }

    // BrowserEngineCallbacks
    override fun onPageStarted(tabId: String, url: String) {
        updateTab(tabId) {
            it.copy(
                url = url,
                isLoading = true,
                progress = 0.08f,
                isSecure = url.startsWith("https://"),
                errorMessage = null,
            )
        }
    }

    override fun onPageFinished(tabId: String, url: String, title: String) {
        updateTab(tabId) {
            it.copy(
                url = url.ifBlank { it.url },
                title = title.ifBlank { it.title },
                isLoading = false,
                progress = 1f,
                isSecure = url.startsWith("https://"),
            )
        }
    }

    override fun onProgressChanged(tabId: String, progress: Int) {
        updateTab(tabId) {
            it.copy(
                progress = (progress / 100f).coerceIn(0f, 1f),
                isLoading = progress in 1..99,
            )
        }
    }

    override fun onTitleChanged(tabId: String, title: String) {
        updateTab(tabId) { it.copy(title = title) }
    }

    override fun onHistoryStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateTab(tabId) { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    override fun onPageError(tabId: String, message: String) {
        updateTab(tabId) {
            it.copy(
                isLoading = false,
                errorMessage = message.ifBlank { "error" },
            )
        }
    }

    override fun onVisitCommitted(url: String, title: String) {
        viewModelScope.launch {
            repository.recordVisit(url, title)
        }
    }

    override fun onFaviconReceived(tabId: String, icon: Bitmap) {
        val copy = try {
            icon.copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: Exception) {
            null
        } ?: return
        _favicons.update { current -> current + (tabId to copy) }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) transform(it) else it },
            )
        }
    }

    class Factory(
        private val repository: BrowserRepository,
        private val preferences: BrowserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(repository, preferences) as T
        }
    }
}
