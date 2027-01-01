package com.example

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.ActiveSheet
import com.example.core.model.LibrarySection
import com.example.core.model.ThemeMode
import com.example.core.security.BiometricLockHelper
import com.example.core.security.BiometricLockOverlay
import com.example.core.security.BrowserSecurity
import com.example.core.security.ProxyAndDiagnostics
import com.example.ui.theme.EugeneWTheme
import com.example.widget.SearchBarWidgetProvider

class MainActivity : FragmentActivity() {

    private val viewModel: BrowserViewModel by viewModels {
        val app = application as EugeneWApplication
        BrowserViewModel.Factory(app.repository, app.preferences)
    }

    private var isAppLocked by mutableStateOf(false)
    private var lockErrorMessage by mutableStateOf<String?>(null)
    private var leftForeground = false
    internal var fourFingerPinchInterceptor: com.example.features.effects.FourFingerPinchInterceptor? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val interceptor = fourFingerPinchInterceptor
        if (!isAppLocked && interceptor != null) {
            if (interceptor.onDispatchTouchEvent(ev) { cancelEv -> super.dispatchTouchEvent(cancelEv) }) {
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as EugeneWApplication
        val initialSettings = app.preferences.settings.value

        // Apply FLAG_SECURE synchronously BEFORE setContent so no cold-start frame leaks
        applyScreenShield(initialSettings.privacyScreenShield)

        // Apply ProxyController configuration before WebView creates network traffic
        ProxyAndDiagnostics.applyProxyConfiguration(
            mode = initialSettings.proxyMode,
            customProxyAddress = initialSettings.customProxyAddress,
        )

        if (initialSettings.biometricLockEnabled && BiometricLockHelper.canAuthenticate(this)) {
            isAppLocked = true
        }

        enableEdgeToEdge()
        requestHighRefreshRate()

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
                applyScreenShield(state.settings.privacyScreenShield)
            }

            LaunchedEffect(state.settings.proxyMode, state.settings.customProxyAddress) {
                ProxyAndDiagnostics.applyProxyConfiguration(
                    mode = state.settings.proxyMode,
                    customProxyAddress = state.settings.customProxyAddress,
                )
            }

            EugeneWTheme(darkTheme = darkTheme) {
                if (isAppLocked) {
                    BiometricLockOverlay(
                        errorMessage = lockErrorMessage,
                        onUnlockClick = { promptBiometricUnlock() },
                    )
                } else {
                    BrowserApp(viewModel = viewModel)
                }
            }
        }

        if (isAppLocked) {
            window.decorView.post { promptBiometricUnlock() }
        }
    }

    override fun onStart() {
        super.onStart()
        requestHighRefreshRate()
        val settings = viewModel.uiState.value.settings
        if (leftForeground && settings.biometricLockEnabled && BiometricLockHelper.canAuthenticate(this)) {
            isAppLocked = true
            lockErrorMessage = null
            window.decorView.post { promptBiometricUnlock() }
        }
        leftForeground = false
    }

    private fun requestHighRefreshRate() {
        try {
            val dm = getSystemService(android.hardware.display.DisplayManager::class.java) ?: return
            val currentDisplay = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY) ?: return
            val activeMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter { it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: currentDisplay.supportedModes.maxByOrNull { it.refreshRate }
                ?: return
            val params = window.attributes
            if (params.preferredDisplayModeId != bestMode.modeId || params.preferredRefreshRate != bestMode.refreshRate) {
                params.preferredDisplayModeId = bestMode.modeId
                params.preferredRefreshRate = bestMode.refreshRate
                window.attributes = params
            }
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        leftForeground = true
        if (isFinishing && viewModel.uiState.value.settings.clearOnExit) {
            try {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.CookieManager.getInstance().flush()
                android.webkit.WebStorage.getInstance().deleteAllData()
            } catch (_: Exception) {
            }
            viewModel.performClearOnExit()
        } else {
            viewModel.persistSession()
        }
    }

    private fun applyScreenShield(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun promptBiometricUnlock() {
        BiometricLockHelper.showPrompt(
            activity = this,
            onSuccess = {
                lockErrorMessage = null
                isAppLocked = false
            },
            onError = { err ->
                lockErrorMessage = err
            },
        )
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
