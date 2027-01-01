package com.example.core.data

import android.content.Context
import com.example.core.model.AnimationMode
import com.example.core.model.DeviceLayoutMode
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserTab
import com.example.core.model.ClippingItem
import com.example.core.model.HomeShortcut
import com.example.core.model.ProxyMode
import com.example.core.model.SearchEngine
import com.example.core.model.SiteSecurityPolicy
import com.example.core.model.ThemeMode
import com.example.core.model.TranslateLanguage
import com.example.core.security.BrowserSecurity
import com.example.core.security.KeystoreVault
import com.example.widget.SearchBarWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SavedTabsSession(
    val tabs: List<BrowserTab>,
    val activeTabId: String,
)

class BrowserPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(ThemeMode.fromStorage(prefs.getString(KEY_THEME, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _searchEngine = MutableStateFlow(
        SearchEngine.fromStorage(prefs.getString(KEY_SEARCH_ENGINE, null)),
    )
    val searchEngine: StateFlow<SearchEngine> = _searchEngine.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<BrowserSettings> = _settings.asStateFlow()

    private val _sitePolicies = MutableStateFlow(loadSitePolicies())
    val sitePolicies: StateFlow<Map<String, SiteSecurityPolicy>> = _sitePolicies.asStateFlow()

    private val _tutorialCompleted = MutableStateFlow(prefs.getBoolean(KEY_TUTORIAL_COMPLETED, false))
    val tutorialCompleted: StateFlow<Boolean> = _tutorialCompleted.asStateFlow()

    private val _permissionsPromptShown = MutableStateFlow(prefs.getBoolean(KEY_PERMISSIONS_PROMPT_SHOWN, false))
    val permissionsPromptShown: StateFlow<Boolean> = _permissionsPromptShown.asStateFlow()

    private val _usageSecondsTotal = MutableStateFlow(prefs.getLong(KEY_USAGE_SECONDS_TOTAL, 0L))
    val usageSecondsTotal: StateFlow<Long> = _usageSecondsTotal.asStateFlow()

    private val _defaultBrowserPromptPending = MutableStateFlow(
        prefs.getBoolean(KEY_DEFAULT_BROWSER_PROMPT_PENDING, false),
    )
    val defaultBrowserPromptPending: StateFlow<Boolean> = _defaultBrowserPromptPending.asStateFlow()

    private val _defaultBrowserPromptDismissed = MutableStateFlow(
        prefs.getBoolean(KEY_DEFAULT_BROWSER_PROMPT_DISMISSED, false),
    )
    val defaultBrowserPromptDismissed: StateFlow<Boolean> = _defaultBrowserPromptDismissed.asStateFlow()

    private val _clippings = MutableStateFlow(loadClippings())
    val clippings: StateFlow<List<ClippingItem>> = _clippings.asStateFlow()

    private fun loadSettings(): BrowserSettings = BrowserSettings(
        javaScriptEnabled = prefs.getBoolean(KEY_JS_ENABLED, true),
        saveHistory = prefs.getBoolean(KEY_SAVE_HISTORY, true),
        thirdPartyCookies = prefs.getBoolean(KEY_THIRD_PARTY_COOKIES, false),
        zoomEnabled = prefs.getBoolean(KEY_ZOOM_ENABLED, true),
        desktopByDefault = prefs.getBoolean(KEY_DESKTOP_DEFAULT, false),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
        particleAnimationsEnabled = prefs.getBoolean(KEY_PARTICLES, true),
        holdToHideDockEnabled = prefs.getBoolean(KEY_HOLD_HIDE_DOCK, true),
        immersiveCardsEnabled = prefs.getBoolean(KEY_IMMERSIVE_CARDS, true),
        httpsOnlyMode = prefs.getBoolean(KEY_HTTPS_ONLY, true),
        safeBrowsingEnabled = prefs.getBoolean(KEY_SAFE_BROWSING, true),
        blockPopups = prefs.getBoolean(KEY_BLOCK_POPUPS, true),
        blockTrackers = prefs.getBoolean(KEY_BLOCK_TRACKERS, true),
        blockAds = prefs.getBoolean(KEY_BLOCK_ADS, true),
        clearOnExit = prefs.getBoolean(KEY_CLEAR_ON_EXIT, false),
        biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
        redirectChainGuardEnabled = prefs.getBoolean(KEY_REDIRECT_GUARD, true),
        proxyMode = ProxyMode.fromStorage(prefs.getString(KEY_PROXY_MODE, null)),
        customProxyAddress = prefs.getString(KEY_CUSTOM_PROXY, "") ?: "",
        autoCheckUpdatesOnLaunch = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, false),
        privacyScreenShield = prefs.getBoolean(KEY_SCREEN_SHIELD, false),
        lowEndDeviceMode = prefs.getBoolean(KEY_LOW_END_MODE, false),
        dockOrbBlurEnabled = prefs.getBoolean(KEY_DOCK_ORB_BLUR, true),
        backgroundDotsEnabled = prefs.getBoolean(KEY_BACKGROUND_DOTS, true),
        animationsEnabled = prefs.getBoolean(KEY_ANIMATIONS_ENABLED, true),
        animationMode = AnimationMode.fromStorage(prefs.getString(KEY_ANIMATION_MODE, null)),
        deviceLayoutMode = DeviceLayoutMode.fromStorage(prefs.getString(KEY_DEVICE_LAYOUT_MODE, null)),
        respectSystemMotion = prefs.getBoolean(KEY_RESPECT_SYSTEM_MOTION, true),
        siteThemeColorEnabled = prefs.getBoolean(KEY_SITE_THEME_COLOR, true),
        edgeGesturesEnabled = prefs.getBoolean(KEY_EDGE_GESTURES, true),
        dotPullRefreshEnabled = prefs.getBoolean(KEY_DOT_PULL_REFRESH, true),
        linkPeekEnabled = prefs.getBoolean(KEY_LINK_PEEK, true),
        customGoogleUiEnabled = prefs.getBoolean(KEY_CUSTOM_GOOGLE_UI, false),
        betaUnlocked = prefs.getBoolean(KEY_BETA_UNLOCKED, false),
        gyroLogoPerspectiveEnabled = prefs.getBoolean(KEY_GYRO_LOGO_PERSPECTIVE, true),
        allowSiteCamera = prefs.getBoolean(KEY_ALLOW_SITE_CAMERA, false),
        allowSiteMic = prefs.getBoolean(KEY_ALLOW_SITE_MIC, false),
        allowSiteLocation = prefs.getBoolean(KEY_ALLOW_SITE_LOCATION, false),
        homeLeftButton = HomeShortcut.fromStorage(
            prefs.getString(KEY_HOME_LEFT, null),
            fallback = HomeShortcut.SETTINGS,
        ),
        homeRightButton = HomeShortcut.fromStorage(
            prefs.getString(KEY_HOME_RIGHT, null),
            fallback = HomeShortcut.RECENT_TABS,
        ),
        translateLanguage = TranslateLanguage.fromStorage(prefs.getString(KEY_TRANSLATE_LANG, null)),
    )

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.storageValue).apply()
        SearchBarWidgetProvider.updateAllWidgets(appContext)
    }

    fun setSearchEngine(engine: SearchEngine) {
        _searchEngine.value = engine
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine.storageValue).apply()
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        val prev = _settings.value
        val next = transform(prev)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_JS_ENABLED, next.javaScriptEnabled)
            .putBoolean(KEY_SAVE_HISTORY, next.saveHistory)
            .putBoolean(KEY_THIRD_PARTY_COOKIES, next.thirdPartyCookies)
            .putBoolean(KEY_ZOOM_ENABLED, next.zoomEnabled)
            .putBoolean(KEY_DESKTOP_DEFAULT, next.desktopByDefault)
            .putBoolean(KEY_HAPTICS, next.hapticsEnabled)
            .putBoolean(KEY_PARTICLES, next.particleAnimationsEnabled)
            .putBoolean(KEY_HOLD_HIDE_DOCK, next.holdToHideDockEnabled)
            .putBoolean(KEY_IMMERSIVE_CARDS, next.immersiveCardsEnabled)
            .putBoolean(KEY_HTTPS_ONLY, next.httpsOnlyMode)
            .putBoolean(KEY_SAFE_BROWSING, next.safeBrowsingEnabled)
            .putBoolean(KEY_BLOCK_POPUPS, next.blockPopups)
            .putBoolean(KEY_BLOCK_TRACKERS, next.blockTrackers)
            .putBoolean(KEY_BLOCK_ADS, next.blockAds)
            .putBoolean(KEY_CLEAR_ON_EXIT, next.clearOnExit)
            .putBoolean(KEY_BIOMETRIC_LOCK, next.biometricLockEnabled)
            .putBoolean(KEY_REDIRECT_GUARD, next.redirectChainGuardEnabled)
            .putString(KEY_PROXY_MODE, next.proxyMode.storageValue)
            .putString(KEY_CUSTOM_PROXY, next.customProxyAddress.trim())
            .putBoolean(KEY_AUTO_CHECK_UPDATES, next.autoCheckUpdatesOnLaunch)
            .putBoolean(KEY_SCREEN_SHIELD, next.privacyScreenShield)
            .putBoolean(KEY_LOW_END_MODE, next.lowEndDeviceMode)
            .putBoolean(KEY_DOCK_ORB_BLUR, next.dockOrbBlurEnabled)
            .putBoolean(KEY_BACKGROUND_DOTS, next.backgroundDotsEnabled)
            .putBoolean(KEY_ANIMATIONS_ENABLED, next.animationsEnabled)
            .putString(KEY_ANIMATION_MODE, next.animationMode.storageValue)
            .putString(KEY_DEVICE_LAYOUT_MODE, next.deviceLayoutMode.storageValue)
            .putBoolean(KEY_RESPECT_SYSTEM_MOTION, next.respectSystemMotion)
            .putBoolean(KEY_SITE_THEME_COLOR, next.siteThemeColorEnabled)
            .putBoolean(KEY_EDGE_GESTURES, next.edgeGesturesEnabled)
            .putBoolean(KEY_DOT_PULL_REFRESH, next.dotPullRefreshEnabled)
            .putBoolean(KEY_LINK_PEEK, next.linkPeekEnabled)
            .putBoolean(KEY_CUSTOM_GOOGLE_UI, next.customGoogleUiEnabled)
            .putBoolean(KEY_BETA_UNLOCKED, next.betaUnlocked)
            .putBoolean(KEY_GYRO_LOGO_PERSPECTIVE, next.gyroLogoPerspectiveEnabled)
            .putBoolean(KEY_ALLOW_SITE_CAMERA, next.allowSiteCamera)
            .putBoolean(KEY_ALLOW_SITE_MIC, next.allowSiteMic)
            .putBoolean(KEY_ALLOW_SITE_LOCATION, next.allowSiteLocation)
            .putString(KEY_HOME_LEFT, next.homeLeftButton.storageValue)
            .putString(KEY_HOME_RIGHT, next.homeRightButton.storageValue)
            .putString(KEY_TRANSLATE_LANG, next.translateLanguage.code)
            .apply()
        if (prev.lowEndDeviceMode != next.lowEndDeviceMode) {
            SearchBarWidgetProvider.updateAllWidgets(appContext)
        }
    }

    fun updateSitePolicy(domain: String, transform: (SiteSecurityPolicy) -> SiteSecurityPolicy) {
        val key = BrowserSecurity.extractRegistrableDomainFromHost(domain)
        if (key.isBlank()) return
        val currentMap = _sitePolicies.value.toMutableMap()
        val updated = transform(currentMap[key] ?: SiteSecurityPolicy())
        currentMap[key] = updated
        _sitePolicies.value = currentMap
        saveSitePolicies(currentMap)
    }

    fun resetSitePolicy(domain: String) {
        val key = BrowserSecurity.extractRegistrableDomainFromHost(domain)
        if (key.isBlank()) return
        val currentMap = _sitePolicies.value.toMutableMap()
        if (currentMap.remove(key) != null) {
            _sitePolicies.value = currentMap
            saveSitePolicies(currentMap)
        }
    }

    fun revokePermissionsForDomains(domains: Collection<String>) {
        if (domains.isEmpty()) return
        val currentMap = _sitePolicies.value.toMutableMap()
        var changed = false
        domains.forEach { raw ->
            val key = BrowserSecurity.extractRegistrableDomainFromHost(raw)
            if (key.isNotBlank()) {
                val existing = currentMap[key] ?: SiteSecurityPolicy()
                currentMap[key] = existing.copy(
                    permissionsRevoked = true,
                    allowCamera = false,
                    allowMic = false,
                    allowLocation = false,
                    thirdPartyCookiesOverride = false,
                )
                changed = true
            }
        }
        if (changed) {
            _sitePolicies.value = currentMap
            saveSitePolicies(currentMap)
        }
    }

    fun clearSitePolicies() {
        _sitePolicies.value = emptyMap()
        prefs.edit().remove(KEY_SITE_POLICIES_JSON).apply()
    }

    private fun saveSitePolicies(map: Map<String, SiteSecurityPolicy>) {
        val root = JSONObject()
        map.forEach { (domain, policy) ->
            val obj = JSONObject().apply {
                policy.httpsOnlyOverride?.let { put("httpsOnly", it) }
                policy.javaScriptEnabledOverride?.let { put("js", it) }
                policy.blockTrackersOverride?.let { put("trackers", it) }
                policy.blockAdsOverride?.let { put("ads", it) }
                policy.thirdPartyCookiesOverride?.let { put("tpCookies", it) }
                put("revoked", policy.permissionsRevoked)
                put("cam", policy.allowCamera)
                put("mic", policy.allowMic)
                put("loc", policy.allowLocation)
            }
            root.put(domain, obj)
        }
        val encrypted = KeystoreVault.encrypt(root.toString())
        prefs.edit().putString(KEY_SITE_POLICIES_JSON, encrypted).apply()
    }

    private fun loadSitePolicies(): Map<String, SiteSecurityPolicy> {
        val rawStored = prefs.getString(KEY_SITE_POLICIES_JSON, null) ?: return emptyMap()
        val raw = KeystoreVault.decrypt(rawStored)
        if (raw.isBlank()) return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, SiteSecurityPolicy>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val domain = keys.next()
                val obj = root.optJSONObject(domain) ?: continue
                result[domain] = SiteSecurityPolicy(
                    httpsOnlyOverride = if (obj.has("httpsOnly")) obj.optBoolean("httpsOnly") else null,
                    javaScriptEnabledOverride = if (obj.has("js")) obj.optBoolean("js") else null,
                    blockTrackersOverride = if (obj.has("trackers")) obj.optBoolean("trackers") else null,
                    blockAdsOverride = if (obj.has("ads")) obj.optBoolean("ads") else null,
                    thirdPartyCookiesOverride = if (obj.has("tpCookies")) obj.optBoolean("tpCookies") else null,
                    permissionsRevoked = obj.optBoolean("revoked", false),
                    allowCamera = obj.optBoolean("cam", false),
                    allowMic = obj.optBoolean("mic", false),
                    allowLocation = obj.optBoolean("loc", false),
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun setTutorialCompleted(completed: Boolean) {
        _tutorialCompleted.value = completed
        prefs.edit().putBoolean(KEY_TUTORIAL_COMPLETED, completed).apply()
    }

    fun setPermissionsPromptShown(shown: Boolean) {
        _permissionsPromptShown.value = shown
        prefs.edit().putBoolean(KEY_PERMISSIONS_PROMPT_SHOWN, shown).apply()
    }

    fun setUsageSecondsTotal(seconds: Long, flushToDisk: Boolean = true) {
        val safe = seconds.coerceAtLeast(0L)
        _usageSecondsTotal.value = safe
        if (flushToDisk) {
            prefs.edit().putLong(KEY_USAGE_SECONDS_TOTAL, safe).apply()
        }
    }

    fun setDefaultBrowserPromptPending(pending: Boolean) {
        _defaultBrowserPromptPending.value = pending
        prefs.edit().putBoolean(KEY_DEFAULT_BROWSER_PROMPT_PENDING, pending).apply()
    }

    fun setDefaultBrowserPromptDismissed(dismissed: Boolean) {
        _defaultBrowserPromptDismissed.value = dismissed
        prefs.edit().putBoolean(KEY_DEFAULT_BROWSER_PROMPT_DISMISSED, dismissed).apply()
    }

    fun clearSavedTabs() {
        prefs.edit()
            .remove(KEY_SAVED_TABS_JSON)
            .remove(KEY_LAST_ACTIVE_TAB_ID)
            .apply()
    }

    fun saveTabsSession(tabs: List<BrowserTab>, activeTabId: String) {
        if (tabs.isEmpty()) return
        val maxTabs = 30
        val toSave = if (tabs.size <= maxTabs) {
            tabs
        } else {
            val active = tabs.firstOrNull { it.id == activeTabId }
            val pinned = tabs.filter { it.isPinned && it.id != activeTabId }
            val others = tabs.filter { !it.isPinned && it.id != activeTabId }
            val budgetForOthers = (maxTabs - pinned.size - (if (active != null) 1 else 0)).coerceAtLeast(0)
            val keptIds = buildSet {
                pinned.forEach { add(it.id) }
                others.takeLast(budgetForOthers).forEach { add(it.id) }
                if (active != null) add(active.id)
            }
            tabs.filter { it.id in keptIds }
        }

        val jsonArray = JSONArray()
        toSave.forEach { tab ->
            val obj = JSONObject().apply {
                put("id", tab.id)
                put("url", tab.url)
                put("title", tab.title)
                put("desktop", tab.isDesktopMode)
                put("pinned", tab.isPinned)
                put("secure", tab.isSecure)
            }
            jsonArray.put(obj)
        }

        val validActiveId = if (toSave.any { it.id == activeTabId }) activeTabId else toSave.last().id
        val encryptedPayload = KeystoreVault.encrypt(jsonArray.toString())
        prefs.edit()
            .putString(KEY_SAVED_TABS_JSON, encryptedPayload)
            .putString(KEY_LAST_ACTIVE_TAB_ID, validActiveId)
            .apply()
    }

    fun loadTabsSession(): SavedTabsSession? {
        val rawStored = prefs.getString(KEY_SAVED_TABS_JSON, null) ?: return null
        val raw = KeystoreVault.decrypt(rawStored)
        if (raw.isBlank()) return null
        val httpsOnly = _settings.value.httpsOnlyMode
        return try {
            val array = JSONArray(raw)
            val restored = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val rawUrl = obj.optString("url", "")
                    val safeUrl = if (rawUrl.isBlank()) {
                        ""
                    } else {
                        BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, httpsOnly = httpsOnly) ?: continue
                    }
                    val title = obj.optString("title", "")
                    val desktop = obj.optBoolean("desktop", _settings.value.desktopByDefault)
                    val pinned = obj.optBoolean("pinned", false)
                    val secure = if (safeUrl.isBlank()) false else safeUrl.startsWith("https://")
                    add(
                        BrowserTab(
                            id = id,
                            url = safeUrl,
                            title = title,
                            isLoading = false,
                            progress = 0f,
                            isSecure = secure,
                            isDesktopMode = desktop,
                            isPinned = pinned,
                        ),
                    )
                }
            }
            if (restored.isEmpty()) return null
            val savedActiveId = prefs.getString(KEY_LAST_ACTIVE_TAB_ID, null)
            val resolvedActiveId = restored.firstOrNull { it.id == savedActiveId }?.id
                ?: restored.last().id
            SavedTabsSession(tabs = restored, activeTabId = resolvedActiveId)
        } catch (_: Exception) {
            null
        }
    }

    fun addClipping(item: ClippingItem) {
        val next = (listOf(item) + _clippings.value).take(60)
        _clippings.value = next
        saveClippings(next)
    }

    fun deleteClipping(id: String) {
        val next = _clippings.value.filterNot { it.id == id }
        _clippings.value = next
        saveClippings(next)
    }

    fun clearClippings() {
        _clippings.value = emptyList()
        prefs.edit().remove(KEY_CLIPPINGS_JSON).apply()
    }

    private fun saveClippings(items: List<ClippingItem>) {
        val arr = JSONArray()
        items.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("text", c.text.take(2000))
                    put("img", c.imageUrl)
                    put("url", c.sourceUrl)
                    put("domain", c.sourceDomain)
                    put("at", c.createdAt)
                },
            )
        }
        prefs.edit().putString(KEY_CLIPPINGS_JSON, arr.toString()).apply()
    }

    private fun loadClippings(): List<ClippingItem> {
        val raw = prefs.getString(KEY_CLIPPINGS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(
                        ClippingItem(
                            id = id,
                            text = obj.optString("text", ""),
                            imageUrl = obj.optString("img", ""),
                            sourceUrl = obj.optString("url", ""),
                            sourceDomain = obj.optString("domain", ""),
                            createdAt = obj.optLong("at", 0L),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private companion object {
        const val PREFS_NAME = "eugenew_browser_prefs"
        const val KEY_THEME = "theme_mode"
        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_JS_ENABLED = "js_enabled"
        const val KEY_SAVE_HISTORY = "save_history"
        const val KEY_THIRD_PARTY_COOKIES = "third_party_cookies"
        const val KEY_ZOOM_ENABLED = "zoom_enabled"
        const val KEY_DESKTOP_DEFAULT = "desktop_default"
        const val KEY_HAPTICS = "haptics_enabled"
        const val KEY_PARTICLES = "particles_enabled"
        const val KEY_HOLD_HIDE_DOCK = "hold_hide_dock"
        const val KEY_IMMERSIVE_CARDS = "immersive_cards"
        const val KEY_HTTPS_ONLY = "https_only"
        const val KEY_SAFE_BROWSING = "safe_browsing"
        const val KEY_BLOCK_POPUPS = "block_popups"
        const val KEY_BLOCK_TRACKERS = "block_trackers"
        const val KEY_BLOCK_ADS = "block_ads"
        const val KEY_CLEAR_ON_EXIT = "clear_on_exit"
        const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        const val KEY_REDIRECT_GUARD = "redirect_chain_guard"
        const val KEY_PROXY_MODE = "proxy_mode"
        const val KEY_CUSTOM_PROXY = "custom_proxy_address"
        const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates_on_launch"
        const val KEY_SCREEN_SHIELD = "screen_shield"
        const val KEY_LOW_END_MODE = "low_end_mode"
        const val KEY_DOCK_ORB_BLUR = "dock_orb_blur_enabled"
        const val KEY_BACKGROUND_DOTS = "background_dots_enabled"
        const val KEY_ANIMATIONS_ENABLED = "animations_enabled"
        const val KEY_GYRO_LOGO_PERSPECTIVE = "gyro_logo_perspective_enabled"
        const val KEY_ALLOW_SITE_CAMERA = "allow_site_camera"
        const val KEY_ALLOW_SITE_MIC = "allow_site_mic"
        const val KEY_ALLOW_SITE_LOCATION = "allow_site_location"
        const val KEY_HOME_LEFT = "home_left_shortcut"
        const val KEY_HOME_RIGHT = "home_right_shortcut"
        const val KEY_TRANSLATE_LANG = "translate_lang"
        const val KEY_SAVED_TABS_JSON = "saved_tabs_json"
        const val KEY_SITE_POLICIES_JSON = "site_policies_json"
        const val KEY_LAST_ACTIVE_TAB_ID = "last_active_tab_id"
        const val KEY_TUTORIAL_COMPLETED = "tutorial_completed"
        const val KEY_PERMISSIONS_PROMPT_SHOWN = "permissions_prompt_shown"
        const val KEY_USAGE_SECONDS_TOTAL = "usage_seconds_total"
        const val KEY_DEFAULT_BROWSER_PROMPT_PENDING = "default_browser_prompt_pending"
        const val KEY_DEFAULT_BROWSER_PROMPT_DISMISSED = "default_browser_prompt_dismissed"
        const val KEY_ANIMATION_MODE = "animation_mode"
        const val KEY_DEVICE_LAYOUT_MODE = "device_layout_mode"
        const val KEY_RESPECT_SYSTEM_MOTION = "respect_system_motion"
        const val KEY_SITE_THEME_COLOR = "site_theme_color_enabled"
        const val KEY_EDGE_GESTURES = "edge_gestures_enabled"
        const val KEY_DOT_PULL_REFRESH = "dot_pull_refresh_enabled"
        const val KEY_LINK_PEEK = "link_peek_enabled"
        const val KEY_CUSTOM_GOOGLE_UI = "custom_google_ui_enabled"
        const val KEY_BETA_UNLOCKED = "beta_unlocked"
        const val KEY_CLIPPINGS_JSON = "clippings_shelf_json"
    }
}
