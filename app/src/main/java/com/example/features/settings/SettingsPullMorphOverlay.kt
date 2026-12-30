package com.example.features.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.data.AppUpdateChecker
import com.example.core.model.BrowserSettings
import com.example.core.model.TranslateLanguage
import com.example.core.permissions.BrowserPermissionType
import com.example.core.ui.PullMorphSheet

/**
 * Вытягиваемое меню настроек — сначала полностью завершается анимация раскрытия самой панели,
 * и только после этого плавно появляются все папки. При свайпе вниз (в портрете) или вправо к доку
 * (в горизонтальном режиме) меню плавно закрывается обратно в кнопку настроек без прерывания жеста.
 */
@Composable
fun SettingsPullMorphOverlay(
    settings: BrowserSettings,
    progress: Float,
    buttonCenterInRoot: Offset,
    fallbackAlignment: Alignment.Horizontal,
    isHomeOrigin: Boolean = false,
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
    onDismiss: () -> Unit,
    snapshotBackdrop: androidx.compose.ui.graphics.ImageBitmap? = null,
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

    LaunchedEffect(isHomeOrigin, isSheetFullyOpen, isSheetClosed, isDraggingSheet) {
        when {
            isSheetClosed && !isDraggingSheet -> {
                hasRevealed = false
                itemsReveal.snapTo(0f)
            }
            isSheetFullyOpen && !hasRevealed -> {
                hasRevealed = true
                itemsReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = if (isHomeOrigin) {
                        // 1-to-1 match with HOME_PLUS -> SEARCH content spring
                        spring(dampingRatio = 0.72f, stiffness = 310f)
                    } else {
                        tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    },
                )
            }
        }
    }

    val closeFade = if (hasRevealed) {
        ((progress - 0.28f) / 0.62f).coerceIn(0f, 1f)
    } else {
        1f
    }
    val visualReveal = (itemsReveal.value * closeFade).coerceIn(0f, 1f)
    val ghostAlpha = if (progress <= 0.004f) {
        0f
    } else {
        (1f - visualReveal).coerceIn(0f, 1f)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        PullMorphSheet(
            progress = progress,
            originButtonCenterInRoot = buttonCenterInRoot,
            originIcon = Icons.Rounded.Settings,
            fallbackStartAlignment = fallbackAlignment,
            desiredHeight = 520.dp,
            testTag = "settings_pull_overlay",
            anchorToBottom = isHomeOrigin,
            ghostIconAlphaOverride = ghostAlpha,
            alwaysKeepContentMounted = hasRevealed || isDraggingSheet,
            snapshotBackdrop = snapshotBackdrop,
        ) { _, _ ->
            val horizontalCloseDrag = Modifier.pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDraggingSheet = true
                        velocityTracker.resetTracking()
                    },
                    onDragEnd = {
                        val vX = velocityTracker.calculateVelocity().x
                        isDraggingSheet = false
                        currentOnDragEnd(vX)
                    },
                    onDragCancel = {
                        isDraggingSheet = false
                        currentOnDragEnd(0f)
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        currentOnDragDelta(dragAmount)
                    },
                )
            }
            val verticalCloseDrag = Modifier.pointerInput(Unit) {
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
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = visualReveal
                            val shift = (1f - visualReveal) * with(density) { 16.dp.toPx() }
                            if (isLandscape) {
                                translationX = shift
                            } else {
                                translationY = shift
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsPanelContent(
                        settings = settings,
                        dragHandleModifier = if (isLandscape) horizontalCloseDrag else verticalCloseDrag,
                        showDragPill = !isLandscape,
                        revealProgress = visualReveal,
                        isSheetClosed = isSheetClosed && !isDraggingSheet,
                        sheetProgressProvider = if (isLandscape) null else ({ currentProgress }),
                        onSheetDragStart = if (isLandscape) null else ({ isDraggingSheet = true }),
                        onSheetDragDelta = if (isLandscape) null else ({ delta -> currentOnDragDelta(delta) }),
                        onSheetDragEnd = if (isLandscape) {
                            null
                        } else {
                            { vY ->
                                isDraggingSheet = false
                                currentOnDragEnd(vY)
                            }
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
                        onDismiss = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    if (isLandscape) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(40.dp)
                                .then(horizontalCloseDrag)
                                .testTag("settings_landscape_close_handle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)),
                            )
                        }
                    }
                }
            }
        }
    }
}
