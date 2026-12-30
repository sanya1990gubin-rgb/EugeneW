package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val EwDarkColorScheme = darkColorScheme(
    primary = EwDarkPrimary,
    onPrimary = EwDarkOnPrimary,
    primaryContainer = EwDarkPrimaryContainer,
    onPrimaryContainer = EwDarkOnPrimaryContainer,
    secondary = EwDarkSecondary,
    onSecondary = EwDarkOnSecondary,
    secondaryContainer = EwDarkSecondaryContainer,
    onSecondaryContainer = EwDarkOnSecondaryContainer,
    background = EwDarkBackground,
    onBackground = EwDarkOnBackground,
    surface = EwDarkSurface,
    onSurface = EwDarkOnSurface,
    surfaceVariant = EwDarkSurfaceContainerHigh,
    onSurfaceVariant = EwDarkOnSurfaceVariant,
    surfaceContainerLowest = EwDarkSurfaceContainerLowest,
    surfaceContainerLow = EwDarkSurfaceContainerLow,
    surfaceContainer = EwDarkSurfaceContainer,
    surfaceContainerHigh = EwDarkSurfaceContainerHigh,
    surfaceContainerHighest = EwDarkSurfaceContainerHighest,
    outline = EwDarkOutline,
    outlineVariant = EwDarkOutlineVariant,
    error = EwDarkError,
    onError = EwDarkOnError,
    errorContainer = EwDarkErrorContainer,
    onErrorContainer = EwDarkOnErrorContainer,
)

private val EwLightColorScheme = lightColorScheme(
    primary = EwLightPrimary,
    onPrimary = EwLightOnPrimary,
    primaryContainer = EwLightPrimaryContainer,
    onPrimaryContainer = EwLightOnPrimaryContainer,
    secondary = EwLightSecondary,
    onSecondary = EwLightOnSecondary,
    secondaryContainer = EwLightSecondaryContainer,
    onSecondaryContainer = EwLightOnSecondaryContainer,
    background = EwLightBackground,
    onBackground = EwLightOnBackground,
    surface = EwLightSurface,
    onSurface = EwLightOnSurface,
    surfaceVariant = EwLightSurfaceContainerHigh,
    onSurfaceVariant = EwLightOnSurfaceVariant,
    surfaceContainerLowest = EwLightSurfaceContainerLowest,
    surfaceContainerLow = EwLightSurfaceContainerLow,
    surfaceContainer = EwLightSurfaceContainer,
    surfaceContainerHigh = EwLightSurfaceContainerHigh,
    surfaceContainerHighest = EwLightSurfaceContainerHighest,
    outline = EwLightOutline,
    outlineVariant = EwLightOutlineVariant,
    error = EwLightError,
    onError = EwLightOnError,
    errorContainer = EwLightErrorContainer,
    onErrorContainer = EwLightOnErrorContainer,
)

@Composable
fun EugeneWTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) EwDarkColorScheme else EwLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EugeneWTypography,
        shapes = EugeneWShapes,
        content = content,
    )
}
