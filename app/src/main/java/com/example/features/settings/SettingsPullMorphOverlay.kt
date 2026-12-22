package com.example.features.settings

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.core.model.BrowserSettings
import com.example.core.model.TranslateLanguage
import com.example.core.ui.PullMorphSheet

/**
 * Вытягиваемое меню настроек — открывается и закрывается тем же плавным
 * свайпом вверх/вниз прямо из кнопки Настроек, что и недавние вкладки.
 */
@Composable
fun SettingsPullMorphOverlay(
    settings: BrowserSettings,
    progress: Float,
    buttonCenterInRoot: Offset,
    fallbackAlignment: Alignment.Horizontal,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (velocityY: Float) -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSelectTranslateLanguage: (TranslateLanguage) -> Unit,
    onClearSiteData: () -> Unit,
    onReplayTutorial: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    PullMorphSheet(
        progress = progress,
        originButtonCenterInRoot = buttonCenterInRoot,
        originIcon = Icons.Rounded.Settings,
        fallbackStartAlignment = fallbackAlignment,
        desiredHeight = 520.dp,
        testTag = "settings_pull_overlay",
        modifier = modifier,
    ) { contentEase, _ ->
        val headerDragModifier = Modifier.pointerInput(Unit) {
            val velocityTracker = VelocityTracker()
            detectVerticalDragGestures(
                onDragStart = { velocityTracker.resetTracking() },
                onDragEnd = { onDragEnd(velocityTracker.calculateVelocity().y) },
                onDragCancel = { onDragEnd(0f) },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    onDragDelta(dragAmount)
                },
            )
        }

        SettingsPanelContent(
            settings = settings,
            dragHandleModifier = headerDragModifier,
            showDragPill = true,
            revealProgress = contentEase,
            onUpdateSettings = onUpdateSettings,
            onSelectTranslateLanguage = onSelectTranslateLanguage,
            onClearSiteData = onClearSiteData,
            onReplayTutorial = onReplayTutorial,
            onDismiss = onDismiss,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentEase
                    val lift = (1f - contentEase) * with(density) { 24.dp.toPx() }
                    translationY = lift
                    val scale = 0.94f + 0.06f * contentEase
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}
