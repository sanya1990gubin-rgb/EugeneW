package com.example.core.data

import android.content.Context
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BrowserPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(ThemeMode.fromStorage(prefs.getString(KEY_THEME, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _searchEngine = MutableStateFlow(
        SearchEngine.fromStorage(prefs.getString(KEY_SEARCH_ENGINE, null)),
    )
    val searchEngine: StateFlow<SearchEngine> = _searchEngine.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.storageValue).apply()
    }

    fun setSearchEngine(engine: SearchEngine) {
        _searchEngine.value = engine
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine.storageValue).apply()
    }

    private companion object {
        const val PREFS_NAME = "eugenew_browser_prefs"
        const val KEY_THEME = "theme_mode"
        const val KEY_SEARCH_ENGINE = "search_engine"
    }
}
