package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ActiveSheet
import com.example.core.model.LibrarySection
import com.example.core.model.ThemeMode
import com.example.core.security.BrowserSecurity
import com.example.ui.theme.EugeneWTheme
import com.example.widget.SearchBarWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels {
        val app = application as EugeneWApplication
        BrowserViewModel.Factory(app.repository, app.preferences)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(state.settings.privacyScreenShield) {
                if (state.settings.privacyScreenShield) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            EugeneWTheme(darkTheme = darkTheme) {
                BrowserApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistSession()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            SearchBarWidgetProvider.ACTION_OPEN_SEARCH -> {
                viewModel.openSearch(prefillCurrentUrl = false)
            }
            SearchBarWidgetProvider.ACTION_OPEN_BOOKMARKS -> {
                viewModel.openSheet(ActiveSheet.LIBRARY, LibrarySection.BOOKMARKS)
            }
            Intent.ACTION_VIEW -> {
                val data = intent.dataString ?: return
                val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(
                    rawUrl = data,
                    httpsOnly = viewModel.uiState.value.settings.httpsOnlyMode,
                ) ?: return
                viewModel.openExternalUrl(safeUrl)
            }
        }
    }
}
