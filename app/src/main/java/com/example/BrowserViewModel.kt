package com.example

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.BrowserPreferences
import com.example.core.data.BrowserRepository
import com.example.core.model.ActiveSheet
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserTab
import com.example.core.model.BrowserUiState
import com.example.core.model.ClippingItem
import com.example.core.model.LibrarySection
import com.example.core.model.PendingDownloadRequest
import com.example.core.model.PendingExternalIntentRequest
import com.example.core.model.RecentlyClosedTab
import com.example.core.model.RedirectChainAlert
import com.example.core.model.SearchEngine
import com.example.core.model.SitePermissionRequest
import com.example.core.model.SitePermissionType
import com.example.core.model.SiteSecurityPolicy
import com.example.core.model.SplitScreenState
import com.example.core.model.ThemeMode
import com.example.core.model.TranslateLanguage
import com.example.core.model.TutorialStep
import com.example.core.model.UrlResolver
import com.example.core.ui.SiteThemeExtractor
import com.example.engine.BrowserEngineCallbacks
import com.example.engine.EngineCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowserViewModel(
    private val repository: BrowserRepository,
    private val preferences: BrowserPreferences,
) : ViewModel(), BrowserEngineCallbacks {

    private val restoredSession = preferences.loadTabsSession()

    private val initialTab = BrowserTab(
        isDesktopMode = preferences.settings.value.desktopByDefault,
    )

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            tabs = restoredSession?.tabs ?: listOf(initialTab),
            activeTabId = restoredSession?.activeTabId ?: initialTab.id,
            themeMode = preferences.themeMode.value,
            searchEngine = preferences.searchEngine.value,
            settings = preferences.settings.value,
            sitePolicies = preferences.sitePolicies.value,
            tutorialStep = if (!preferences.tutorialCompleted.value) TutorialStep.WELCOME else null,
            permissionsPromptPending = preferences.tutorialCompleted.value && !preferences.permissionsPromptShown.value,
            defaultBrowserPromptPending = preferences.defaultBrowserPromptPending.value,
        ),
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _pendingCommands = MutableStateFlow<List<EngineCommand>>(emptyList())
    val pendingCommands: StateFlow<List<EngineCommand>> = _pendingCommands.asStateFlow()

    private fun enqueueCommand(command: EngineCommand) {
        _pendingCommands.update { it + command }
    }

    private val _favicons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val favicons: StateFlow<Map<String, Bitmap>> = _favicons.asStateFlow()

    private var undoCloseJob: Job? = null
    private var pendingDestroyTabId: String? = null
    private var lastClosedTabFavicon: Pair<String, Bitmap>? = null
    private var lastAutoSpawnedBlankTabId: String? = null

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
            repository.downloads.collect { items ->
                _uiState.update { it.copy(downloads = items) }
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
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            preferences.sitePolicies.collect { policies ->
                _uiState.update { it.copy(sitePolicies = policies) }
            }
        }
        viewModelScope.launch {
            preferences.clippings.collect { items ->
                _uiState.update { it.copy(clippings = items) }
            }
        }
    }

    fun openSearch(prefillCurrentUrl: Boolean = false, prefillOverride: String? = null) {
        _uiState.update { state ->
            val nextTutorial = if (state.tutorialStep == TutorialStep.TAP_SEARCH) {
                TutorialStep.CLOSE_SEARCH
            } else {
                state.tutorialStep
            }
            val initialQuery = when {
                prefillOverride != null -> prefillOverride
                prefillCurrentUrl -> state.activeTab.url
                else -> ""
            }
            state.copy(
                isSearchExpanded = true,
                activeSheet = ActiveSheet.NONE,
                searchQuery = initialQuery,
                tutorialStep = nextTutorial,
            )
        }
    }

    fun closeSearch() {
        _uiState.update { state ->
            val nextTutorial = if (state.tutorialStep == TutorialStep.CLOSE_SEARCH) {
                TutorialStep.TAP_SETTINGS
            } else {
                state.tutorialStep
            }
            state.copy(
                isSearchExpanded = false,
                searchQuery = "",
                tutorialStep = nextTutorial,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitSearch(rawInput: String? = null, openInNewTab: Boolean = false) {
        val state = _uiState.value
        val query = (rawInput ?: state.searchQuery).trim()
        if (query.isEmpty()) return

        val resolvedRaw = UrlResolver.resolveInput(query, state.searchEngine)
        val resolvedUrl = com.example.core.security.BrowserSecurity.sanitizeAndUpgradeUrl(
            rawUrl = resolvedRaw,
            httpsOnly = state.settings.httpsOnlyMode,
        ) ?: return

        if (openInNewTab) {
            val newTab = BrowserTab(
                url = resolvedUrl,
                isLoading = true,
                progress = 0.08f,
                isSecure = resolvedUrl.startsWith("https://"),
                isDesktopMode = state.settings.desktopByDefault,
            )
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
                enqueueCommand(EngineCommand.LoadUrl(currentId, resolvedUrl))
            }
        }
        persistSession()
    }

    fun openExternalUrl(url: String) {
        val safeUrl = com.example.core.security.BrowserSecurity.sanitizeAndUpgradeUrl(
            rawUrl = url,
            httpsOnly = _uiState.value.settings.httpsOnlyMode,
        ) ?: return
        submitSearch(rawInput = safeUrl, openInNewTab = !_uiState.value.activeTab.isHome)
    }

    fun clearSiteData(includeHistory: Boolean = false) {
        enqueueCommand(EngineCommand.ClearSiteData(includeHistory = includeHistory))
        if (includeHistory) {
            viewModelScope.launch { repository.clearHistory() }
        }
    }

    fun performClearOnExit() {
        clearSiteData(includeHistory = true)
        preferences.clearSavedTabs()
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun updateSitePolicy(domain: String, transform: (SiteSecurityPolicy) -> SiteSecurityPolicy) {
        preferences.updateSitePolicy(domain, transform)
        enqueueCommand(EngineCommand.UpdateSitePolicies(preferences.sitePolicies.value))
    }

    fun resetSitePolicy(domain: String) {
        preferences.resetSitePolicy(domain)
        enqueueCommand(EngineCommand.UpdateSitePolicies(preferences.sitePolicies.value))
    }

    fun clearSitePolicies() {
        preferences.clearSitePolicies()
        enqueueCommand(EngineCommand.UpdateSitePolicies(emptyMap()))
    }

    fun dismissRedirectAlert(tabId: String) {
        updateTab(tabId) { it.copy(redirectAlert = null) }
    }

    fun dismissPendingDownload() {
        _uiState.update { it.copy(pendingDownload = null) }
    }

    fun dismissPendingExternalIntent() {
        _uiState.update { it.copy(pendingExternalIntent = null) }
    }

    fun consumePendingSitePermission(allow: Boolean): SitePermissionRequest? {
        val req = _uiState.value.pendingPermission ?: return null
        _uiState.update { it.copy(pendingPermission = null) }
        if (allow && !req.isRevokedDomain) {
            preferences.updateSitePolicy(req.domain) { policy ->
                policy.copy(
                    allowCamera = policy.allowCamera || SitePermissionType.CAMERA in req.types,
                    allowMic = policy.allowMic || SitePermissionType.MICROPHONE in req.types,
                    allowLocation = policy.allowLocation || SitePermissionType.LOCATION in req.types,
                )
            }
            enqueueCommand(EngineCommand.UpdateSitePolicies(preferences.sitePolicies.value))
        }
        return req
    }

    fun createNewTab() {
        val newTab = BrowserTab(isDesktopMode = _uiState.value.settings.desktopByDefault)
        _uiState.update {
            it.copy(
                tabs = it.tabs + newTab,
                activeTabId = newTab.id,
                activeSheet = ActiveSheet.NONE,
                isSearchExpanded = false,
                searchQuery = "",
            )
        }
        persistSession()
    }

    fun selectTab(tabId: String, dismiss: Boolean = true) {
        _uiState.update { state ->
            if (state.tabs.none { it.id == tabId }) state
            else if (dismiss) {
                state.copy(activeTabId = tabId, activeSheet = ActiveSheet.NONE, isSearchExpanded = false)
            } else {
                state.copy(activeTabId = tabId)
            }
        }
        persistSession()
    }

    fun togglePinTab(tabId: String) {
        updateTab(tabId) { it.copy(isPinned = !it.isPinned) }
        persistSession()
    }

    fun closeTab(tabId: String) {
        val currentState = _uiState.value
        val closedIndex = currentState.tabs.indexOfFirst { it.id == tabId }
        val closedTab = if (closedIndex >= 0) currentState.tabs[closedIndex] else null
        val closedFavicon = _favicons.value[tabId]
        val wasActive = currentState.activeTabId == tabId

        // Flush any previously closed tab whose 5-second undo window is now being superseded
        val previousPendingDestroy = pendingDestroyTabId
        if (previousPendingDestroy != null && previousPendingDestroy != tabId) {
            enqueueCommand(EngineCommand.DestroyTab(previousPendingDestroy))
        }
        // Keep this tab's WebView alive during the 5-second undo window so Undo restores instantly
        pendingDestroyTabId = tabId
        _favicons.update { it - tabId }

        var spawnedBlankId: String? = null
        val undoEntry = closedTab?.let {
            RecentlyClosedTab(
                tab = it.copy(isLoading = false, progress = 0f, errorMessage = null),
                index = closedIndex,
                wasActive = wasActive,
                durationSeconds = UNDO_CLOSE_DURATION_SECONDS,
            )
        }
        if (closedTab != null && closedFavicon != null) {
            lastClosedTabFavicon = closedTab.id to closedFavicon
        } else {
            lastClosedTabFavicon = null
        }

        _uiState.update { state ->
            val remaining = state.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fresh = BrowserTab(isDesktopMode = state.settings.desktopByDefault)
                spawnedBlankId = fresh.id
                state.copy(
                    tabs = listOf(fresh),
                    activeTabId = fresh.id,
                    splitScreen = null,
                    readerModeTabId = if (state.readerModeTabId == tabId) null else state.readerModeTabId,
                    recentlyClosedTab = undoEntry,
                )
            } else {
                val nextActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                val split = state.splitScreen
                val nextSplit = if (
                    split != null && (
                        split.secondaryTabId == tabId ||
                            split.secondaryTabId == nextActive ||
                            remaining.none { it.id == split.secondaryTabId } ||
                            remaining.size < 2
                        )
                ) {
                    null
                } else {
                    split
                }
                state.copy(
                    tabs = remaining,
                    activeTabId = nextActive,
                    splitScreen = nextSplit,
                    readerModeTabId = if (state.readerModeTabId == tabId) null else state.readerModeTabId,
                    recentlyClosedTab = undoEntry,
                )
            }
        }
        lastAutoSpawnedBlankTabId = spawnedBlankId

        undoCloseJob?.cancel()
        if (undoEntry != null) {
            undoCloseJob = viewModelScope.launch {
                delay(UNDO_CLOSE_DURATION_SECONDS * 1000L)
                var expiredTabId: String? = null
                _uiState.update { state ->
                    if (state.recentlyClosedTab?.token == undoEntry.token) {
                        expiredTabId = undoEntry.tab.id
                        lastClosedTabFavicon = null
                        lastAutoSpawnedBlankTabId = null
                        state.copy(recentlyClosedTab = null)
                    } else {
                        state
                    }
                }
                if (expiredTabId != null && pendingDestroyTabId == expiredTabId) {
                    pendingDestroyTabId = null
                    enqueueCommand(EngineCommand.DestroyTab(expiredTabId))
                }
            }
        } else {
            pendingDestroyTabId = null
            enqueueCommand(EngineCommand.DestroyTab(tabId))
        }
        persistSession()
    }

    fun undoCloseTab() {
        val entry = _uiState.value.recentlyClosedTab ?: return
        undoCloseJob?.cancel()
        undoCloseJob = null
        if (pendingDestroyTabId == entry.tab.id) {
            pendingDestroyTabId = null
        }
        _pendingCommands.update { list ->
            list.filterNot { it is EngineCommand.DestroyTab && it.tabId == entry.tab.id }
        }
        val restoredFav = lastClosedTabFavicon?.takeIf { it.first == entry.tab.id }?.second
        val replaceBlankId = lastAutoSpawnedBlankTabId
        lastClosedTabFavicon = null
        lastAutoSpawnedBlankTabId = null

        if (restoredFav != null) {
            _favicons.update { it + (entry.tab.id to restoredFav) }
        }
        val restoreToken = System.nanoTime()
        _uiState.update { state ->
            val baseTabs = if (
                replaceBlankId != null &&
                state.tabs.size == 1 &&
                state.tabs.first().id == replaceBlankId &&
                state.tabs.first().isHome
            ) {
                emptyList()
            } else {
                state.tabs.filterNot { it.id == entry.tab.id }
            }
            val insertAt = entry.index.coerceIn(0, baseTabs.size)
            val updated = baseTabs.toMutableList().apply { add(insertAt, entry.tab) }
            state.copy(
                tabs = updated,
                activeTabId = if (entry.wasActive) entry.tab.id else state.activeTabId,
                recentlyClosedTab = null,
                lastRestoredTab = entry.tab.id to restoreToken,
            )
        }
        persistSession()
    }

    fun dismissUndoClosedTab() {
        undoCloseJob?.cancel()
        undoCloseJob = null
        val destroyId = pendingDestroyTabId
        pendingDestroyTabId = null
        lastClosedTabFavicon = null
        lastAutoSpawnedBlankTabId = null
        if (destroyId != null) {
            enqueueCommand(EngineCommand.DestroyTab(destroyId))
        }
        _uiState.update { it.copy(recentlyClosedTab = null) }
    }

    fun goHome() {
        val tabId = _uiState.value.activeTab.id
        enqueueCommand(EngineCommand.DestroyTab(tabId))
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
        persistSession()
    }

    fun goBack() {
        val tab = _uiState.value.activeTab
        if (!tab.isHome && tab.canGoBack) {
            enqueueCommand(EngineCommand.GoBack(tab.id))
        }
    }

    fun goForward() {
        val tab = _uiState.value.activeTab
        if (!tab.isHome && tab.canGoForward) {
            enqueueCommand(EngineCommand.GoForward(tab.id))
        }
    }

    fun reloadOrStop() {
        val tab = _uiState.value.activeTab
        if (tab.isHome) return
        enqueueCommand(
            if (tab.isLoading) {
                EngineCommand.Stop(tab.id)
            } else {
                updateTab(tab.id) { it.copy(errorMessage = null) }
                EngineCommand.Reload(tab.id)
            },
        )
    }

    fun toggleDesktopMode() {
        val tab = _uiState.value.activeTab
        val next = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        if (!tab.isHome) {
            enqueueCommand(EngineCommand.SetDesktopMode(tab.id, next))
        }
        persistSession()
    }

    fun translateCurrentPage() {
        val state = _uiState.value
        val tab = state.activeTab
        if (tab.isHome) return
        val targetUrl = if (tab.isTranslated) {
            try {
                Uri.parse(tab.url).getQueryParameter("u") ?: tab.url
            } catch (_: Exception) {
                tab.url
            }
        } else {
            state.settings.translateLanguage.buildTranslateUrl(tab.url)
        }
        if (targetUrl.isNotBlank() && targetUrl != tab.url) {
            updateTab(tab.id) {
                it.copy(
                    url = targetUrl,
                    isLoading = true,
                    progress = 0.08f,
                    errorMessage = null,
                )
            }
            _uiState.update { it.copy(activeSheet = ActiveSheet.NONE, isSearchExpanded = false) }
            enqueueCommand(EngineCommand.LoadUrl(tab.id, targetUrl))
            persistSession()
        }
    }

    fun toggleBookmark() {
        val tab = _uiState.value.activeTab
        val cleanUrl = tab.url.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("about:", ignoreCase = true)) return
        val targetNorm = BrowserRepository.normalizeBookmarkUrl(cleanUrl)
        val exists = _uiState.value.bookmarks.any {
            BrowserRepository.normalizeBookmarkUrl(it.url) == targetNorm
        }
        viewModelScope.launch {
            if (exists) {
                repository.removeBookmark(cleanUrl)
            } else {
                repository.addBookmark(cleanUrl, tab.title.ifBlank { tab.displayDomain.ifBlank { cleanUrl } })
            }
        }
    }

    fun addCurrentToBookmarks() {
        val tab = _uiState.value.activeTab
        val cleanUrl = tab.url.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("about:", ignoreCase = true)) return
        viewModelScope.launch {
            repository.addBookmark(cleanUrl, tab.title.ifBlank { tab.displayDomain.ifBlank { cleanUrl } })
        }
    }

    fun addBookmarkUrl(rawInput: String, title: String = "") {
        val state = _uiState.value
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val resolvedRaw = UrlResolver.resolveInput(trimmed, state.searchEngine)
        val safeUrl = com.example.core.security.BrowserSecurity.sanitizeAndUpgradeUrl(
            rawUrl = resolvedRaw,
            httpsOnly = state.settings.httpsOnlyMode,
        ) ?: return
        val domain = try {
            (Uri.parse(safeUrl).host ?: safeUrl).removePrefix("www.")
        } catch (_: Exception) {
            safeUrl
        }
        viewModelScope.launch {
            repository.addBookmark(safeUrl, title.ifBlank { domain.ifBlank { safeUrl } })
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

    fun deleteDownloadItem(id: Long) {
        viewModelScope.launch { repository.deleteDownload(id) }
    }

    fun clearDownloads() {
        viewModelScope.launch { repository.clearDownloads() }
    }

    fun openUrlInNewTab(url: String) {
        submitSearch(rawInput = url, openInNewTab = true)
    }

    fun addClipping(text: String = "", imageUrl: String = "", sourceUrl: String = "") {
        val cleanText = text.trim()
        val cleanImg = imageUrl.trim()
        if (cleanText.isEmpty() && cleanImg.isEmpty()) return
        val domain = try {
            (Uri.parse(sourceUrl).host ?: sourceUrl).removePrefix("www.")
        } catch (_: Exception) {
            ""
        }
        preferences.addClipping(
            ClippingItem(
                text = cleanText,
                imageUrl = cleanImg,
                sourceUrl = sourceUrl.trim(),
                sourceDomain = domain,
            ),
        )
    }

    fun deleteClipping(id: String) {
        preferences.deleteClipping(id)
    }

    fun clearClippings() {
        preferences.clearClippings()
    }

    fun openSplitScreen(secondaryTabId: String) {
        _uiState.update { state ->
            val targetId = if (secondaryTabId == state.activeTabId) {
                state.tabs.firstOrNull { it.id != state.activeTabId }?.id ?: return@update state
            } else {
                secondaryTabId
            }
            if (state.tabs.none { it.id == targetId }) return@update state
            state.copy(
                splitScreen = SplitScreenState(secondaryTabId = targetId, ratio = 0.5f),
                activeSheet = ActiveSheet.NONE,
                isSearchExpanded = false,
            )
        }
    }

    /**
     * Открывает режим двух окон: сверху всегда появляется полноценный главный экран
     * (если уже есть вкладка «Главная» — используем её, иначе создаём новую),
     * а снизу остаётся текущая открытая страница.
     */
    fun createHomeTabForWindow(): String {
        val homeTab = BrowserTab(title = "", url = "")
        _uiState.update { state ->
            state.copy(tabs = state.tabs + homeTab)
        }
        persistSession()
        return homeTab.id
    }

    fun openSplitScreenWithHomeOrOther() {
        _uiState.update { state ->
            val currentTab = state.tabs.firstOrNull { it.id == state.activeTabId } ?: state.tabs.firstOrNull() ?: return@update state
            val currentId = currentTab.id
            val existingHome = state.tabs.firstOrNull { it.id != currentId && it.isHome }
            if (existingHome != null) {
                state.copy(
                    activeTabId = existingHome.id,
                    splitScreen = SplitScreenState(secondaryTabId = currentId, ratio = 0.5f),
                    activeSheet = ActiveSheet.NONE,
                    isSearchExpanded = false,
                )
            } else {
                val homeTab = BrowserTab(title = "", url = "")
                state.copy(
                    tabs = state.tabs + homeTab,
                    activeTabId = homeTab.id,
                    splitScreen = SplitScreenState(secondaryTabId = currentId, ratio = 0.5f),
                    activeSheet = ActiveSheet.NONE,
                    isSearchExpanded = false,
                )
            }
        }
    }

    fun updateSplitRatio(ratio: Float) {
        _uiState.update { state ->
            val split = state.splitScreen ?: return@update state
            state.copy(splitScreen = split.copy(ratio = ratio.coerceIn(0.24f, 0.76f)))
        }
    }

    fun swapSplitTabs() {
        _uiState.update { state ->
            val split = state.splitScreen ?: return@update state
            state.copy(
                activeTabId = split.secondaryTabId,
                splitScreen = split.copy(secondaryTabId = state.activeTabId, ratio = 1f - split.ratio),
            )
        }
    }

    fun closeSplitScreen() {
        _uiState.update { it.copy(splitScreen = null) }
    }

    fun setReaderModeTab(tabId: String?) {
        _uiState.update { it.copy(readerModeTabId = tabId, activeSheet = ActiveSheet.NONE) }
    }

    fun updateSiteThemeColor(tabId: String, argb: Long) {
        updateTab(tabId) {
            if (it.siteThemeColorArgb == argb) it else it.copy(siteThemeColorArgb = argb)
        }
    }

    fun openSheet(sheet: ActiveSheet, librarySection: LibrarySection? = null) {
        _uiState.update { state ->
            val nextTutorial = when {
                state.tutorialStep == TutorialStep.TAP_SETTINGS && sheet == ActiveSheet.SETTINGS ->
                    TutorialStep.CLOSE_SETTINGS
                state.tutorialStep == TutorialStep.TAP_RECENT_TABS && sheet == ActiveSheet.TABS ->
                    TutorialStep.CLOSE_TABS
                else -> state.tutorialStep
            }
            state.copy(
                activeSheet = sheet,
                isSearchExpanded = false,
                librarySection = librarySection ?: state.librarySection,
                tutorialStep = nextTutorial,
            )
        }
    }

    fun selectLibrarySection(section: LibrarySection) {
        _uiState.update { it.copy(librarySection = section) }
    }

    fun dismissOverlays() {
        _uiState.update { state ->
            val nextTutorial = when {
                state.tutorialStep == TutorialStep.CLOSE_SEARCH && state.isSearchExpanded ->
                    TutorialStep.TAP_SETTINGS
                state.tutorialStep == TutorialStep.CLOSE_SETTINGS && state.activeSheet == ActiveSheet.SETTINGS ->
                    TutorialStep.TAP_RECENT_TABS
                state.tutorialStep == TutorialStep.CLOSE_TABS && state.activeSheet == ActiveSheet.TABS ->
                    TutorialStep.GESTURE_TIPS
                else -> state.tutorialStep
            }
            state.copy(
                isSearchExpanded = false,
                activeSheet = ActiveSheet.NONE,
                searchQuery = "",
                tutorialStep = nextTutorial,
            )
        }
    }

    fun advanceTutorial() {
        _uiState.update { state ->
            val next = when (state.tutorialStep) {
                TutorialStep.WELCOME -> TutorialStep.TAP_SEARCH
                TutorialStep.TAP_SEARCH -> TutorialStep.CLOSE_SEARCH
                TutorialStep.CLOSE_SEARCH -> TutorialStep.TAP_SETTINGS
                TutorialStep.TAP_SETTINGS -> TutorialStep.CLOSE_SETTINGS
                TutorialStep.CLOSE_SETTINGS -> TutorialStep.TAP_RECENT_TABS
                TutorialStep.TAP_RECENT_TABS -> TutorialStep.CLOSE_TABS
                TutorialStep.CLOSE_TABS -> TutorialStep.GESTURE_TIPS
                TutorialStep.GESTURE_TIPS -> TutorialStep.FINISH_TELEGRAM
                TutorialStep.FINISH_TELEGRAM, null -> null
            }
            val shouldOpenSearch = next == TutorialStep.CLOSE_SEARCH && !state.isSearchExpanded
            val shouldOpenSettings = next == TutorialStep.CLOSE_SETTINGS && state.activeSheet != ActiveSheet.SETTINGS
            val shouldOpenTabs = next == TutorialStep.CLOSE_TABS && state.activeSheet != ActiveSheet.TABS
            val shouldCloseAll = next == TutorialStep.TAP_SETTINGS ||
                next == TutorialStep.TAP_RECENT_TABS ||
                next == TutorialStep.GESTURE_TIPS ||
                next == TutorialStep.FINISH_TELEGRAM ||
                next == null

            if (next == null) {
                preferences.setTutorialCompleted(true)
            }

            state.copy(
                tutorialStep = next,
                permissionsPromptPending = if (next == null && !preferences.permissionsPromptShown.value) {
                    true
                } else {
                    state.permissionsPromptPending
                },
                isSearchExpanded = if (shouldOpenSearch) true else if (shouldCloseAll) false else state.isSearchExpanded,
                activeSheet = when {
                    shouldOpenSettings -> ActiveSheet.SETTINGS
                    shouldOpenTabs -> ActiveSheet.TABS
                    shouldCloseAll -> ActiveSheet.NONE
                    else -> state.activeSheet
                },
            )
        }
    }

    fun completeTutorial() {
        preferences.setTutorialCompleted(true)
        _uiState.update {
            it.copy(
                tutorialStep = null,
                permissionsPromptPending = !preferences.permissionsPromptShown.value,
                isSearchExpanded = false,
                activeSheet = ActiveSheet.NONE,
            )
        }
    }

    fun dismissPermissionsPrompt() {
        preferences.setPermissionsPromptShown(true)
        _uiState.update { it.copy(permissionsPromptPending = false) }
    }

    fun replayTutorial() {
        preferences.setTutorialCompleted(false)
        val homeTab = _uiState.value.tabs.firstOrNull { it.isHome }
        if (homeTab != null) {
            _uiState.update {
                it.copy(
                    activeTabId = homeTab.id,
                    isSearchExpanded = false,
                    activeSheet = ActiveSheet.NONE,
                    searchQuery = "",
                    tutorialStep = TutorialStep.WELCOME,
                )
            }
        } else {
            val freshHome = BrowserTab(isDesktopMode = _uiState.value.settings.desktopByDefault)
            _uiState.update {
                it.copy(
                    tabs = it.tabs + freshHome,
                    activeTabId = freshHome.id,
                    isSearchExpanded = false,
                    activeSheet = ActiveSheet.NONE,
                    searchQuery = "",
                    tutorialStep = TutorialStep.WELCOME,
                )
            }
            persistSession()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun setSearchEngine(engine: SearchEngine) {
        preferences.setSearchEngine(engine)
    }

    fun setTranslateLanguage(language: TranslateLanguage) {
        preferences.updateSettings { it.copy(translateLanguage = language) }
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        preferences.updateSettings(transform)
    }

    fun cycleThemeQuick() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        preferences.setThemeMode(next)
    }

    fun onCommandHandled(command: EngineCommand) {
        _pendingCommands.update { list -> list.filterNot { it === command } }
    }

    // BrowserEngineCallbacks
    override fun onPageStarted(tabId: String, url: String) {
        updateTab(tabId) {
            it.copy(
                url = url,
                isLoading = true,
                progress = 0.08f,
                isSecure = false,
                sslErrorOccurred = false,
                errorMessage = null,
            )
        }
        persistSession()
    }

    override fun onPageFinished(tabId: String, url: String, title: String) {
        updateTab(tabId) {
            it.copy(
                url = url.ifBlank { it.url },
                title = title.ifBlank { it.title },
                isLoading = false,
                progress = 1f,
            )
        }
        persistSession()
    }

    override fun onSslStatusChanged(tabId: String, isSecure: Boolean, sslErrorOccurred: Boolean) {
        updateTab(tabId) {
            it.copy(
                isSecure = isSecure,
                sslErrorOccurred = sslErrorOccurred,
            )
        }
    }

    override fun onRedirectChainDetected(tabId: String, alert: RedirectChainAlert) {
        preferences.revokePermissionsForDomains(alert.chainDomains)
        enqueueCommand(EngineCommand.UpdateSitePolicies(preferences.sitePolicies.value))
        updateTab(tabId) { it.copy(redirectAlert = alert) }
    }

    override fun onSitePermissionRequest(request: SitePermissionRequest) {
        _uiState.update { it.copy(pendingPermission = request) }
    }

    override fun onDownloadRequested(request: PendingDownloadRequest) {
        _uiState.update { it.copy(pendingDownload = request) }
    }

    override fun onExternalIntentRequested(request: PendingExternalIntentRequest) {
        _uiState.update { it.copy(pendingExternalIntent = request) }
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
        persistSession()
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
        if (!_uiState.value.settings.saveHistory) return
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
        val existingColor = _uiState.value.tabs.firstOrNull { it.id == tabId }?.siteThemeColorArgb
        if (existingColor == null) {
            SiteThemeExtractor.extractFromFavicon(copy)?.let { colorArgb ->
                updateSiteThemeColor(tabId, colorArgb)
            }
        }
    }

    override fun onSiteThemeColorChanged(tabId: String, argb: Long) {
        updateSiteThemeColor(tabId, argb)
    }

    override fun onDownloadStarted(
        url: String,
        fileName: String,
        mimeType: String,
        contentLength: Long,
        systemDownloadId: Long,
    ) {
        viewModelScope.launch {
            repository.recordDownload(
                url = url,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = contentLength,
                systemDownloadId = systemDownloadId,
            )
        }
    }

    fun recordForegroundSecond(isAlreadyDefault: Boolean) {
        if (isAlreadyDefault) {
            if (preferences.defaultBrowserPromptPending.value) {
                preferences.setDefaultBrowserPromptPending(false)
                _uiState.update { it.copy(defaultBrowserPromptPending = false) }
            }
            if (!preferences.defaultBrowserPromptDismissed.value) {
                preferences.setDefaultBrowserPromptDismissed(true)
            }
            return
        }
        if (preferences.defaultBrowserPromptDismissed.value || preferences.defaultBrowserPromptPending.value) {
            return
        }
        val nextSeconds = preferences.usageSecondsTotal.value + 1L
        val reachedThreshold = nextSeconds >= DEFAULT_BROWSER_PROMPT_THRESHOLD_SECONDS
        preferences.setUsageSecondsTotal(
            seconds = nextSeconds,
            flushToDisk = reachedThreshold || nextSeconds % 5L == 0L,
        )
        if (reachedThreshold) {
            preferences.setDefaultBrowserPromptPending(true)
            _uiState.update { it.copy(defaultBrowserPromptPending = true) }
        }
    }

    fun checkDefaultBrowserStatus(isAlreadyDefault: Boolean) {
        if (isAlreadyDefault && preferences.defaultBrowserPromptPending.value) {
            preferences.setDefaultBrowserPromptPending(false)
            preferences.setDefaultBrowserPromptDismissed(true)
            _uiState.update { it.copy(defaultBrowserPromptPending = false) }
        }
    }

    fun dismissDefaultBrowserPrompt() {
        preferences.setDefaultBrowserPromptPending(false)
        preferences.setDefaultBrowserPromptDismissed(true)
        _uiState.update { it.copy(defaultBrowserPromptPending = false) }
    }

    fun persistSession() {
        val state = _uiState.value
        preferences.saveTabsSession(state.tabs, state.activeTabId)
        preferences.setUsageSecondsTotal(preferences.usageSecondsTotal.value, flushToDisk = true)
    }

    private companion object {
        const val DEFAULT_BROWSER_PROMPT_THRESHOLD_SECONDS = 600L
        const val UNDO_CLOSE_DURATION_SECONDS = 5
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
