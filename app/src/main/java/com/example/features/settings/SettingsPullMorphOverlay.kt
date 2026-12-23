package com.example.features.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.core.data.AppUpdateChecker
import com.example.core.model.BrowserSettings
import com.example.core.model.TranslateLanguage
import com.example.core.permissions.BrowserPermissionType
import com.example.core.ui.PullMorphSheet

/**
 * Вытягиваемое меню настроек — сначала полностью завершается анимация раскрытия самой панели,
 * и только после этого плавно появляются все папки. При свайпе вниз (за шапку или из верхней
 * точки списка) меню плавно закрывается обратно в кнопку настроек без прерывания жеста.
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
    updateState: AppUpdateChecker.UpdateState = AppUpdateChecker.UpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    permissionStatuses: Map<BrowserPermissionType, Boolean> = emptyMap(),
    onRequestPermission: (BrowserPermissionType) -> Unit = {},
    isFaceTrackingActive: Boolean = false,
    onRequestCameraForFaceDepth: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val itemsReveal = remember { Animatable(0f) }
    var hasRevealed by remember { mutableStateOf(false) }
    var isDraggingSheet by remember { mutableStateOf(false) }

    val currentProgress by rememberUpdatedState(progress)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val isSheetFullyOpen = progress >= 0.92f
    val isSheetClosed = progress <= 0.02f

    LaunchedEffect(isSheetFullyOpen, isSheetClosed, isDraggingSheet) {
        when {
            isSheetClosed && !isDraggingSheet -> {
                hasRevealed = false
                itemsReveal.snapTo(0f)
            }
            isSheetFullyOpen -> {
                hasRevealed = true
                itemsReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    val closeFade = if (hasRevealed) {
        ((progress - 0.25f) / 0.67f).coerceIn(0f, 1f)
    } else {
        1f
    }
    val visualReveal = (itemsReveal.value * closeFade).coerceIn(0f, 1f)
    val ghostAlpha = if (progress <= 0.004f) {
        0f
    } else {
        (1f - visualReveal).coerceIn(0f, 1f)
    }

    PullMorphSheet(
        progress = progress,
        originButtonCenterInRoot = buttonCenterInRoot,
        originIcon = Icons.Rounded.Settings,
        fallbackStartAlignment = fallbackAlignment,
        desiredHeight = 520.dp,
        testTag = "settings_pull_overlay",
        ghostIconAlphaOverride = ghostAlpha,
        alwaysKeepContentMounted = hasRevealed || isDraggingSheet,
        modifier = modifier,
    ) { _, _ ->
        val headerDragModifier = Modifier.pointerInput(Unit) {
            val velocityTracker = VelocityTracker()
            detectVerticalDragGestures(
                onDragStart = {
                    isDraggingSheet = true
                    velocityTracker.resetTracking()
                },
                onDragEnd = {
                    val vY = velocityTracker.calculateVelocity().y
                    isDraggingSheet = false
                    currentOnDragEnd(vY)
                },
                onDragCancel = {
                    isDraggingSheet = false
                    currentOnDragEnd(0f)
                },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    currentOnDragDelta(dragAmount)
                },
            )
        }

        if (hasRevealed || isSheetFullyOpen || isDraggingSheet) {
            SettingsPanelContent(
                settings = settings,
                dragHandleModifier = headerDragModifier,
                showDragPill = true,
                revealProgress = visualReveal,
                isSheetClosed = isSheetClosed && !isDraggingSheet,
                sheetProgressProvider = { currentProgress },
                onSheetDragStart = { isDraggingSheet = true },
                onSheetDragDelta = { delta -> currentOnDragDelta(delta) },
                onSheetDragEnd = { vY ->
                    isDraggingSheet = false
                    currentOnDragEnd(vY)
                },
                onUpdateSettings = onUpdateSettings,
                onSelectTranslateLanguage = onSelectTranslateLanguage,
                onClearSiteData = onClearSiteData,
                onReplayTutorial = onReplayTutorial,
                updateState = updateState,
                onCheckForUpdates = onCheckForUpdates,
                onOpenExternalUrl = onOpenExternalUrl,
                permissionStatuses = permissionStatuses,
                onRequestPermission = onRequestPermission,
                isFaceTrackingActive = isFaceTrackingActive,
                onRequestCameraForFaceDepth = onRequestCameraForFaceDepth,
                onDismiss = onDismiss,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = visualReveal
                        val lift = (1f - visualReveal) * with(density) { 16.dp.toPx() }
                        translationY = lift
                    },
            )
        }
    }
}
