package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.ewPressScale
import com.example.engine.ChromiumWebViewHost
import com.example.engine.ChromiumWebViewPool
import com.example.engine.EngineCommand
import java.util.UUID
import kotlin.math.roundToInt

enum class WindowSnapZone {
    FLOATING,
    LEFT_HALF,
    RIGHT_HALF,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    MAXIMIZED,
}

@Immutable
data class NormalizedWindowRect(
    val xFrac: Float,
    val yFrac: Float,
    val wFrac: Float,
    val hFrac: Float,
)

@Immutable
data class WindowPixelRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

@Immutable
data class TabletFloatingWindow(
    val id: String = UUID.randomUUID().toString(),
    val tabId: String,
    val bounds: NormalizedWindowRect,
    val snapZone: WindowSnapZone = WindowSnapZone.FLOATING,
    val prevFloatingBounds: NormalizedWindowRect = bounds,
    val zIndex: Int = 0,
    val isMinimized: Boolean = false,
)

/**
 * Определяет целевую зону прилипания Windows-стиля по положению пальца при перетаскивании заголовка.
 * Чистая функция для простого unit-тестирования.
 */
fun detectSnapZone(
    pointerX: Float,
    pointerY: Float,
    containerW: Float,
    containerH: Float,
    edgeThresholdPx: Float,
    cornerThresholdPx: Float,
): WindowSnapZone {
    if (containerW <= 1f || containerH <= 1f) return WindowSnapZone.FLOATING
    val edge = edgeThresholdPx.coerceAtLeast(1f)
    val corner = cornerThresholdPx.coerceAtLeast(edge)

    val nearLeft = pointerX <= edge
    val nearRight = pointerX >= containerW - edge
    val nearTop = pointerY <= edge
    val nearBottom = pointerY >= containerH - edge

    val inTopBand = pointerY <= corner
    val inBottomBand = pointerY >= containerH - corner
    val inLeftBand = pointerX <= corner
    val inRightBand = pointerX >= containerW - corner

    return when {
        (nearLeft && inTopBand) || (nearTop && inLeftBand) -> WindowSnapZone.TOP_LEFT
        (nearRight && inTopBand) || (nearTop && inRightBand) -> WindowSnapZone.TOP_RIGHT
        (nearLeft && inBottomBand) || (nearBottom && inLeftBand) -> WindowSnapZone.BOTTOM_LEFT
        (nearRight && inBottomBand) || (nearBottom && inRightBand) -> WindowSnapZone.BOTTOM_RIGHT
        nearTop -> WindowSnapZone.MAXIMIZED
        nearLeft -> WindowSnapZone.LEFT_HALF
        nearRight -> WindowSnapZone.RIGHT_HALF
        else -> WindowSnapZone.FLOATING
    }
}

/**
 * Вычисляет пиксельный прямоугольник окна для выбранной зоны прилипания
 * с аккуратными внешними отступами и меж­оконным зазором.
 */
fun computeSnappedRect(
    zone: WindowSnapZone,
    containerW: Float,
    containerH: Float,
    marginPx: Float,
    gapPx: Float,
    floatingBounds: NormalizedWindowRect? = null,
): WindowPixelRect {
    val safeW = containerW.coerceAtLeast(120f)
    val safeH = containerH.coerceAtLeast(120f)
    val m = marginPx.coerceIn(0f, minOf(safeW, safeH) * 0.1f)
    val g = gapPx.coerceIn(0f, minOf(safeW, safeH) * 0.08f)

    val innerW = (safeW - m * 2f).coerceAtLeast(64f)
    val innerH = (safeH - m * 2f).coerceAtLeast(64f)
    val halfW = ((innerW - g) / 2f).coerceAtLeast(48f)
    val halfH = ((innerH - g) / 2f).coerceAtLeast(48f)

    return when (zone) {
        WindowSnapZone.MAXIMIZED -> WindowPixelRect(m, m, innerW, innerH)
        WindowSnapZone.LEFT_HALF -> WindowPixelRect(m, m, halfW, innerH)
        WindowSnapZone.RIGHT_HALF -> WindowPixelRect(m + halfW + g, m, halfW, innerH)
        WindowSnapZone.TOP_LEFT -> WindowPixelRect(m, m, halfW, halfH)
        WindowSnapZone.TOP_RIGHT -> WindowPixelRect(m + halfW + g, m, halfW, halfH)
        WindowSnapZone.BOTTOM_LEFT -> WindowPixelRect(m, m + halfH + g, halfW, halfH)
        WindowSnapZone.BOTTOM_RIGHT -> WindowPixelRect(m + halfW + g, m + halfH + g, halfW, halfH)
        WindowSnapZone.FLOATING -> {
            val b = clampFloatingBounds(
                floatingBounds ?: NormalizedWindowRect(0.10f, 0.10f, 0.48f, 0.60f),
            )
            val w = (safeW * b.wFrac).coerceIn(120f.coerceAtMost(innerW), innerW)
            val h = (safeH * b.hFrac).coerceIn(120f.coerceAtMost(innerH), innerH)
            val x = (safeW * b.xFrac).coerceIn(0f, (safeW - w).coerceAtLeast(0f))
            val y = (safeH * b.yFrac).coerceIn(0f, (safeH - h).coerceAtLeast(0f))
            WindowPixelRect(x, y, w, h)
        }
    }
}

fun clampFloatingBounds(
    bounds: NormalizedWindowRect,
    minWFrac: Float = 0.28f,
    minHFrac: Float = 0.28f,
): NormalizedWindowRect {
    val w = bounds.wFrac.coerceIn(minWFrac, 0.94f)
    val h = bounds.hFrac.coerceIn(minHFrac, 0.90f)
    val x = bounds.xFrac.coerceIn(0.01f, (0.99f - w).coerceAtLeast(0.01f))
    val y = bounds.yFrac.coerceIn(0.01f, (0.99f - h).coerceAtLeast(0.01f))
    return NormalizedWindowRect(x, y, w, h)
}

fun computeDefaultFloatingBounds(existingCount: Int): NormalizedWindowRect {
    val step = (existingCount % 5) * 0.045f
    return clampFloatingBounds(
        NormalizedWindowRect(
            xFrac = 0.06f + step,
            yFrac = 0.07f + step,
            wFrac = 0.50f,
            hFrac = 0.64f,
        ),
    )
}

/**
 * Рабочее пространство плавающих окон для планшетов в стиле Windows 11:
 * - свободное перетаскивание за заголовок и изменение размера за правый нижний угол;
 * - автоматический магнитный снап в левую/правую половину, 4 угла или во весь экран
 *   с анимированным призраком-подсказкой;
 * - кнопка выбора макета (как Snap Layouts в Windows);
 * - сворачивание в компактный нижний док и плавное восстановление;
 * - строгая монохромная чёрно-белая тема с матовым стеклом.
 */
@Composable
fun TabletWindowWorkspaceOverlay(
    windows: List<TabletFloatingWindow>,
    tabs: List<BrowserTab>,
    activeTabId: String,
    settings: BrowserSettings,
    pool: ChromiumWebViewPool,
    pendingCommand: EngineCommand?,
    onCommandHandled: () -> Unit,
    onBringToFront: (windowId: String) -> Unit,
    onUpdateWindow: (windowId: String, (TabletFloatingWindow) -> TabletFloatingWindow) -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onAddNewWindow: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: (tabId: String) -> Unit,
    onOpenTabs: () -> Unit,
    onExitWindowMode: () -> Unit,
    snapshotBackdrop: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val animationMode = LocalEffectiveAnimationMode.current
    val animationsOn = settings.animationsEnabled && animationMode != AnimationMode.OFF

    var activeDragWindowId by remember { mutableStateOf<String?>(null) }
    var previewSnapZone by remember { mutableStateOf(WindowSnapZone.FLOATING) }
    var lastHapticZone by remember { mutableStateOf(WindowSnapZone.FLOATING) }

    val edgeThresholdPx = with(density) { 46.dp.toPx() }
    val cornerThresholdPx = with(density) { 126.dp.toPx() }
    val marginPx = with(density) { 10.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }

    val visibleWindows = remember(windows) {
        windows.filter { !it.isMinimized }.sortedBy { it.zIndex }
    }
    val minimizedWindows = remember(windows) {
        windows.filter { it.isMinimized }.sortedBy { it.zIndex }
    }
    val topWindowId = visibleWindows.lastOrNull()?.id

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
            .statusBarsPadding()
            .testTag("tablet_window_workspace"),
    ) {
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Лёгкая монохромная сетка на фоне рабочего стола окон
        if (visibleWindows.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Все окна свёрнуты",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onAddNewWindow,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("tablet_workspace_add_window"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Новое окно",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Новое окно",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    Surface(
                        onClick = onExitWindowMode,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.testTag("tablet_workspace_exit"),
                    ) {
                        Text(
                            text = "Обычный режим",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }

        // Окна, отсортированные по zIndex
        visibleWindows.forEach { win ->
            val tab = tabs.firstOrNull { it.id == win.tabId } ?: return@forEach
            val isFocused = win.id == topWindowId
            key(win.id) {
                TabletFloatingWindowFrame(
                    window = win,
                    tab = tab,
                    isFocused = isFocused,
                    tabsCount = tabs.size,
                    containerW = containerW,
                    containerH = containerH,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    edgeThresholdPx = edgeThresholdPx,
                    cornerThresholdPx = cornerThresholdPx,
                    animationsEnabled = animationsOn,
                    settings = settings,
                    pool = pool,
                    pendingCommand = if (isFocused && tab.id == activeTabId) pendingCommand else null,
                    onCommandHandled = onCommandHandled,
                    onFocus = { onBringToFront(win.id) },
                    onSnapPreview = { zone ->
                        activeDragWindowId = win.id
                        previewSnapZone = zone
                        if (zone != lastHapticZone) {
                            lastHapticZone = zone
                            if (settings.hapticsEnabled && zone != WindowSnapZone.FLOATING) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    },
                    onSnapPreviewClear = {
                        activeDragWindowId = null
                        previewSnapZone = WindowSnapZone.FLOATING
                        lastHapticZone = WindowSnapZone.FLOATING
                    },
                    onUpdateWindow = { transform -> onUpdateWindow(win.id, transform) },
                    onClose = { onCloseWindow(win.id) },
                    onOpenSettings = {
                        onBringToFront(win.id)
                        onOpenSettings()
                    },
                    onOpenSearch = {
                        onBringToFront(win.id)
                        onOpenSearch(tab.id)
                    },
                    onOpenTabs = {
                        onBringToFront(win.id)
                        onOpenTabs()
                    },
                    snapshotBackdrop = snapshotBackdrop,
                )
            }
        }

        // Анимированный призрак зоны прилипания (как в Windows 11 Snap)
        val showSnapPreview = activeDragWindowId != null && previewSnapZone != WindowSnapZone.FLOATING
        SnapPreviewGhost(
            visible = showSnapPreview,
            zone = previewSnapZone,
            containerW = containerW,
            containerH = containerH,
            marginPx = marginPx,
            gapPx = gapPx,
            animationsEnabled = animationsOn,
        )

        // Компактная нижняя панель управления рабочим пространством и свёрнутых окон
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NaturalBlurSurface(
                shape = RoundedCornerShape(24.dp),
                elevation = NaturalBlurElevation.Primary,
                snapshotBackdrop = snapshotBackdrop,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(24.dp),
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val addInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            onAddNewWindow()
                        },
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .ewPressScale(addInteraction, pressedScale = 0.88f)
                            .testTag("tablet_dock_add_window"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Открыть ещё одно окно",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    minimizedWindows.forEach { minWin ->
                        val minTab = tabs.firstOrNull { it.id == minWin.tabId }
                        val label = when {
                            minTab == null -> "Окно"
                            minTab.isHome -> "Главная"
                            else -> minTab.title.ifBlank { minTab.displayDomain.ifBlank { "Вкладка" } }
                        }
                        val restoreInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                if (settings.hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                onUpdateWindow(minWin.id) { it.copy(isMinimized = false) }
                                onBringToFront(minWin.id)
                            },
                            interactionSource = restoreInteraction,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .ewPressScale(restoreInteraction, pressedScale = 0.92f)
                                .testTag("tablet_minimized_window_${minWin.id}"),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    val exitInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            onExitWindowMode()
                        },
                        interactionSource = exitInteraction,
                        modifier = Modifier
                            .ewPressScale(exitInteraction, pressedScale = 0.88f)
                            .testTag("tablet_dock_exit_window_mode"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Выйти из режима окон",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnapPreviewGhost(
    visible: Boolean,
    zone: WindowSnapZone,
    containerW: Float,
    containerH: Float,
    marginPx: Float,
    gapPx: Float,
    animationsEnabled: Boolean,
) {
    val density = LocalDensity.current
    val rect = remember(zone, containerW, containerH, marginPx, gapPx) {
        computeSnappedRect(
            zone = if (zone == WindowSnapZone.FLOATING) WindowSnapZone.MAXIMIZED else zone,
            containerW = containerW,
            containerH = containerH,
            marginPx = marginPx,
            gapPx = gapPx,
        )
    }
    val snapSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 360f) }
    val x by animateFloatAsState(targetValue = rect.x, animationSpec = snapSpring, label = "snap_ghost_x")
    val y by animateFloatAsState(targetValue = rect.y, animationSpec = snapSpring, label = "snap_ghost_y")
    val w by animateFloatAsState(targetValue = rect.width, animationSpec = snapSpring, label = "snap_ghost_w")
    val h by animateFloatAsState(targetValue = rect.height, animationSpec = snapSpring, label = "snap_ghost_h")
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (animationsEnabled) EwMotion.enterTween(130) else spring(stiffness = Spring.StiffnessHigh),
        label = "snap_ghost_alpha",
    )

    if (alpha > 0.01f) {
        val monoInk = MaterialTheme.colorScheme.onSurface
        Box(
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .width(with(density) { w.coerceAtLeast(1f).toDp() })
                .height(with(density) { h.coerceAtLeast(1f).toDp() })
                .graphicsLayer { this.alpha = alpha }
                .clip(RoundedCornerShape(22.dp))
                .background(monoInk.copy(alpha = 0.12f))
                .border(
                    width = 2.dp,
                    color = monoInk.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(22.dp),
                ),
        )
    }
}

@Composable
private fun TabletFloatingWindowFrame(
    window: TabletFloatingWindow,
    tab: BrowserTab,
    isFocused: Boolean,
    tabsCount: Int,
    containerW: Float,
    containerH: Float,
    marginPx: Float,
    gapPx: Float,
    edgeThresholdPx: Float,
    cornerThresholdPx: Float,
    animationsEnabled: Boolean,
    settings: BrowserSettings,
    pool: ChromiumWebViewPool,
    pendingCommand: EngineCommand?,
    onCommandHandled: () -> Unit,
    onFocus: () -> Unit,
    onSnapPreview: (WindowSnapZone) -> Unit,
    onSnapPreviewClear: () -> Unit,
    onUpdateWindow: ((TabletFloatingWindow) -> TabletFloatingWindow) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTabs: () -> Unit,
    snapshotBackdrop: ImageBitmap? = null,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val monoInk = MaterialTheme.colorScheme.onSurface

    var isDragging by remember { mutableStateOf(false) }
    var isResizing by remember { mutableStateOf(false) }
    var liveX by remember { mutableFloatStateOf(0f) }
    var liveY by remember { mutableFloatStateOf(0f) }
    var liveW by remember { mutableFloatStateOf(0f) }
    var liveH by remember { mutableFloatStateOf(0f) }
    var lastDragSnapZone by remember { mutableStateOf(WindowSnapZone.FLOATING) }
    var showSnapMenu by remember { mutableStateOf(false) }

    val targetRect = remember(window.snapZone, window.bounds, containerW, containerH, marginPx, gapPx) {
        computeSnappedRect(
            zone = window.snapZone,
            containerW = containerW,
            containerH = containerH,
            marginPx = marginPx,
            gapPx = gapPx,
            floatingBounds = window.bounds,
        )
    }

    val motionSpring = remember {
        spring<Float>(dampingRatio = 0.72f, stiffness = 360f)
    }
    val animX by animateFloatAsState(
        targetValue = if (isDragging || isResizing) liveX else targetRect.x,
        animationSpec = if (!animationsEnabled || isDragging || isResizing) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            motionSpring
        },
        label = "win_x",
    )
    val animY by animateFloatAsState(
        targetValue = if (isDragging || isResizing) liveY else targetRect.y,
        animationSpec = if (!animationsEnabled || isDragging || isResizing) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            motionSpring
        },
        label = "win_y",
    )
    val animW by animateFloatAsState(
        targetValue = if (isDragging || isResizing) liveW else targetRect.width,
        animationSpec = if (!animationsEnabled || isDragging || isResizing) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            motionSpring
        },
        label = "win_w",
    )
    val animH by animateFloatAsState(
        targetValue = if (isDragging || isResizing) liveH else targetRect.height,
        animationSpec = if (!animationsEnabled || isDragging || isResizing) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            motionSpring
        },
        label = "win_h",
    )

    val cornerRadiusRaw by animateDpAsState(
        targetValue = if (window.snapZone == WindowSnapZone.MAXIMIZED && !isDragging) 18.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 380f),
        label = "win_corner",
    )
    val cornerRadius = cornerRadiusRaw.coerceAtLeast(12.dp)

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) monoInk.copy(alpha = 0.74f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f),
        animationSpec = EwMotion.enterTween(160),
        label = "win_border_color",
    )
    val borderWidthRaw by animateDpAsState(
        targetValue = if (isFocused) 1.5.dp else 1.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "win_border_w",
    )
    val elevationRaw by animateDpAsState(
        targetValue = when {
            isDragging -> 22.dp
            isFocused -> 14.dp
            else -> 6.dp
        },
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
        label = "win_elevation",
    )
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.015f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "win_drag_scale",
    )

    val titleLabel = if (tab.isHome) {
        "Главная"
    } else {
        tab.title.ifBlank { tab.displayDomain.ifBlank { "Окно" } }
    }

    val shape = RoundedCornerShape(cornerRadius)

    val windowDragGesture = Modifier.pointerInput(window.id, containerW, containerH) {
        detectDragGestures(
            onDragStart = { startOffset ->
                onFocus()
                showSnapMenu = false
                isDragging = true
                val current = computeSnappedRect(
                    zone = window.snapZone,
                    containerW = containerW,
                    containerH = containerH,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    floatingBounds = window.bounds,
                )
                if (window.snapZone != WindowSnapZone.FLOATING) {
                    val restored = computeSnappedRect(
                        zone = WindowSnapZone.FLOATING,
                        containerW = containerW,
                        containerH = containerH,
                        marginPx = marginPx,
                        gapPx = gapPx,
                        floatingBounds = window.prevFloatingBounds,
                    )
                    val relX = (startOffset.x / current.width.coerceAtLeast(1f)).coerceIn(0.1f, 0.9f)
                    liveW = restored.width
                    liveH = restored.height
                    liveX = (current.x + startOffset.x - restored.width * relX)
                        .coerceIn(0f, (containerW - restored.width).coerceAtLeast(0f))
                    liveY = (current.y + startOffset.y - 24f)
                        .coerceIn(0f, (containerH - restored.height).coerceAtLeast(0f))
                } else {
                    liveX = current.x
                    liveY = current.y
                    liveW = current.width
                    liveH = current.height
                }
                if (settings.hapticsEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            },
            onDrag = { change, dragAmount ->
                change.consume()
                liveX = (liveX + dragAmount.x).coerceIn(-liveW * 0.2f, containerW - liveW * 0.2f)
                liveY = (liveY + dragAmount.y).coerceIn(0f, containerH - 48f)
                val pointerX = change.position.x + liveX
                val pointerY = change.position.y + liveY
                val zone = detectSnapZone(
                    pointerX = pointerX,
                    pointerY = pointerY,
                    containerW = containerW,
                    containerH = containerH,
                    edgeThresholdPx = edgeThresholdPx,
                    cornerThresholdPx = cornerThresholdPx,
                )
                lastDragSnapZone = zone
                onSnapPreview(zone)
            },
            onDragEnd = {
                val finalZone = lastDragSnapZone
                lastDragSnapZone = WindowSnapZone.FLOATING

                val currentFloating = clampFloatingBounds(
                    NormalizedWindowRect(
                        xFrac = (liveX / containerW).coerceIn(0f, 0.9f),
                        yFrac = (liveY / containerH).coerceIn(0f, 0.9f),
                        wFrac = (liveW / containerW).coerceIn(0.28f, 0.94f),
                        hFrac = (liveH / containerH).coerceIn(0.28f, 0.90f),
                    ),
                )
                isDragging = false
                onSnapPreviewClear()
                onUpdateWindow { w ->
                    w.copy(
                        snapZone = finalZone,
                        bounds = currentFloating,
                        prevFloatingBounds = if (finalZone == WindowSnapZone.FLOATING) {
                            currentFloating
                        } else {
                            w.prevFloatingBounds
                        },
                    )
                }
                if (settings.hapticsEnabled && finalZone != WindowSnapZone.FLOATING) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            },
            onDragCancel = {
                lastDragSnapZone = WindowSnapZone.FLOATING
                isDragging = false
                onSnapPreviewClear()
            },
        )
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
            .width(with(density) { animW.coerceAtLeast(120f).toDp() })
            .height(with(density) { animH.coerceAtLeast(120f).toDp() })
            .graphicsLayer {
                scaleX = dragScale
                scaleY = dragScale
            }
            .shadow(elevation = elevationRaw.coerceAtLeast(0.dp), shape = shape, clip = false)
            .clip(shape)
            .border(width = borderWidthRaw.coerceAtLeast(0.5.dp), color = borderColor, shape = shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFocus,
            )
            .testTag("tablet_floating_window_${window.id}"),
    ) {
        // Содержимое окна на всю площадь (как в HyperOS / Windows без жирной тёмной шапки)
        Box(modifier = Modifier.fillMaxSize()) {
            key(tab.id) {
                if (tab.isHome) {
                    SplitHomePane(
                        tabsCount = tabsCount,
                        showBackgroundDots = settings.backgroundDotsEnabled,
                        animationsEnabled = settings.animationsEnabled,
                        gyroPerspectiveEnabled = settings.gyroLogoPerspectiveEnabled,
                        hapticsEnabled = settings.hapticsEnabled,
                        onOpenSettings = onOpenSettings,
                        onOpenSearch = onOpenSearch,
                        onOpenTabs = onOpenTabs,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    ChromiumWebViewHost(
                        tabId = tab.id,
                        url = tab.url,
                        isDesktopMode = tab.isDesktopMode,
                        settings = settings,
                        pool = pool,
                        pendingCommand = pendingCommand,
                        onCommandHandled = onCommandHandled,
                        pausePreviousOnAttach = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Полупрозрачные три точки сверху по центру БЕЗ чёрной подложки — тянем для переноса и снапа, тап открывает меню
        TranslucentWindowDotsHandle(
            isActive = isDragging || showSnapMenu,
            contentDescription = "Перетащить окно",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        onFocus()
                        showSnapMenu = !showSnapMenu
                    },
                )
                .then(windowDragGesture)
                .testTag("tablet_window_drag_dots_${window.id}"),
        )

        // Компактные кнопки окна в правом верхнем углу без сплошной тёмной полосы
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    onFocus()
                    showSnapMenu = !showSnapMenu
                },
                modifier = Modifier.testTag("tablet_window_snap_menu_${window.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dashboard,
                    contentDescription = "Расположение окна",
                    tint = monoInk.copy(alpha = 0.62f),
                    modifier = Modifier.size(16.dp),
                )
            }

            IconButton(
                onClick = {
                    showSnapMenu = false
                    onUpdateWindow { it.copy(isMinimized = true) }
                },
                modifier = Modifier.testTag("tablet_window_minimize_${window.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Minimize,
                    contentDescription = "Свернуть окно",
                    tint = monoInk.copy(alpha = 0.62f),
                    modifier = Modifier.size(16.dp),
                )
            }

            IconButton(
                onClick = {
                    onFocus()
                    showSnapMenu = false
                    onUpdateWindow { w ->
                        if (w.snapZone == WindowSnapZone.MAXIMIZED) {
                            w.copy(snapZone = WindowSnapZone.FLOATING, bounds = w.prevFloatingBounds)
                        } else {
                            val saveFloating = if (w.snapZone == WindowSnapZone.FLOATING) w.bounds else w.prevFloatingBounds
                            w.copy(snapZone = WindowSnapZone.MAXIMIZED, prevFloatingBounds = saveFloating)
                        }
                    }
                },
                modifier = Modifier.testTag("tablet_window_maximize_${window.id}"),
            ) {
                Icon(
                    imageVector = if (window.snapZone == WindowSnapZone.MAXIMIZED) {
                        Icons.Rounded.FilterNone
                    } else {
                        Icons.Rounded.CropFree
                    },
                    contentDescription = if (window.snapZone == WindowSnapZone.MAXIMIZED) {
                        "Восстановить размер"
                    } else {
                        "Развернуть окно"
                    },
                    tint = monoInk.copy(alpha = 0.62f),
                    modifier = Modifier.size(15.dp),
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("tablet_window_close_${window.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть окно",
                    tint = monoInk.copy(alpha = 0.62f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Выпадающее меню быстрой раскладки Windows 11 (половины, 4 угла, весь экран)
        AnimatedVisibility(
            visible = showSnapMenu,
            enter = fadeIn(EwMotion.enterTween(140)) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
            ),
            exit = fadeOut(EwMotion.exitTween(110)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 52.dp, end = 12.dp),
        ) {
            SnapLayoutPopover(
                currentZone = window.snapZone,
                snapshotBackdrop = snapshotBackdrop,
                onSelectZone = { zone ->
                    showSnapMenu = false
                    if (settings.hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onUpdateWindow { w ->
                        val savedFloating = if (w.snapZone == WindowSnapZone.FLOATING) w.bounds else w.prevFloatingBounds
                        w.copy(
                            snapZone = zone,
                            bounds = if (zone == WindowSnapZone.FLOATING) savedFloating else w.bounds,
                            prevFloatingBounds = savedFloating,
                        )
                    }
                },
            )
        }

        // Ручка изменения размера в правом нижнем углу (для плавающих окон)
        if (window.snapZone == WindowSnapZone.FLOATING && !isDragging) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .pointerInput(window.id, containerW, containerH) {
                        detectDragGestures(
                            onDragStart = {
                                onFocus()
                                isResizing = true
                                val current = computeSnappedRect(
                                    zone = WindowSnapZone.FLOATING,
                                    containerW = containerW,
                                    containerH = containerH,
                                    marginPx = marginPx,
                                    gapPx = gapPx,
                                    floatingBounds = window.bounds,
                                )
                                liveX = current.x
                                liveY = current.y
                                liveW = current.width
                                liveH = current.height
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val minW = (containerW * 0.28f).coerceAtLeast(220f)
                                val minH = (containerH * 0.28f).coerceAtLeast(200f)
                                liveW = (liveW + dragAmount.x).coerceIn(minW, (containerW - liveX).coerceAtLeast(minW))
                                liveH = (liveH + dragAmount.y).coerceIn(minH, (containerH - liveY).coerceAtLeast(minH))
                            },
                            onDragEnd = {
                                val updated = clampFloatingBounds(
                                    NormalizedWindowRect(
                                        xFrac = liveX / containerW,
                                        yFrac = liveY / containerH,
                                        wFrac = liveW / containerW,
                                        hFrac = liveH / containerH,
                                    ),
                                )
                                isResizing = false
                                onUpdateWindow { w ->
                                    w.copy(bounds = updated, prevFloatingBounds = updated)
                                }
                            },
                            onDragCancel = { isResizing = false },
                        )
                    }
                    .testTag("tablet_window_resize_${window.id}"),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Изменить размер окна",
                        tint = monoInk.copy(alpha = 0.72f),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SnapLayoutPopover(
    currentZone: WindowSnapZone,
    snapshotBackdrop: ImageBitmap? = null,
    onSelectZone: (WindowSnapZone) -> Unit,
) {
    val popShape = RoundedCornerShape(18.dp)
    NaturalBlurSurface(
        shape = popShape,
        elevation = NaturalBlurElevation.Primary,
        snapshotBackdrop = snapshotBackdrop,
        modifier = Modifier
            .shadow(elevation = 14.dp, shape = popShape, clip = false)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = popShape,
            ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Закрепить окно",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            // Ряд 1: Левая половина, Правая половина, Весь экран
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SnapPreviewTile(
                    label = "Слева",
                    selected = currentZone == WindowSnapZone.LEFT_HALF,
                    onClick = { onSelectZone(WindowSnapZone.LEFT_HALF) },
                ) {
                    Row(modifier = Modifier.fillMaxSize().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(it))
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(it.copy(alpha = 0.16f)))
                    }
                }
                SnapPreviewTile(
                    label = "Справа",
                    selected = currentZone == WindowSnapZone.RIGHT_HALF,
                    onClick = { onSelectZone(WindowSnapZone.RIGHT_HALF) },
                ) {
                    Row(modifier = Modifier.fillMaxSize().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(it.copy(alpha = 0.16f)))
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(it))
                    }
                }
                SnapPreviewTile(
                    label = "Весь экран",
                    selected = currentZone == WindowSnapZone.MAXIMIZED,
                    onClick = { onSelectZone(WindowSnapZone.MAXIMIZED) },
                ) {
                    Box(Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(3.dp)).background(it))
                }
            }
            // Ряд 2: 4 угла (как в Windows 11)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SnapCornerTile(WindowSnapZone.TOP_LEFT, "↖", currentZone, onSelectZone)
                SnapCornerTile(WindowSnapZone.TOP_RIGHT, "↗", currentZone, onSelectZone)
                SnapCornerTile(WindowSnapZone.BOTTOM_LEFT, "↙", currentZone, onSelectZone)
                SnapCornerTile(WindowSnapZone.BOTTOM_RIGHT, "↘", currentZone, onSelectZone)
            }
        }
    }
}

@Composable
private fun SnapCornerTile(
    zone: WindowSnapZone,
    label: String,
    currentZone: WindowSnapZone,
    onSelectZone: (WindowSnapZone) -> Unit,
) {
    SnapPreviewTile(
        label = label,
        selected = currentZone == zone,
        onClick = { onSelectZone(zone) },
        widthDp = 44,
    ) { ink ->
        Column(modifier = Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (zone == WindowSnapZone.TOP_LEFT) ink else ink.copy(alpha = 0.16f)))
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (zone == WindowSnapZone.TOP_RIGHT) ink else ink.copy(alpha = 0.16f)))
            }
            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (zone == WindowSnapZone.BOTTOM_LEFT) ink else ink.copy(alpha = 0.16f)))
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (zone == WindowSnapZone.BOTTOM_RIGHT) ink else ink.copy(alpha = 0.16f)))
            }
        }
    }
}

@Composable
private fun SnapPreviewTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    widthDp: Int = 62,
    preview: @Composable (ink: Color) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.9f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .width(widthDp.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) ink else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(7.dp),
                ),
        ) {
            preview(ink)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (selected) ink else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
