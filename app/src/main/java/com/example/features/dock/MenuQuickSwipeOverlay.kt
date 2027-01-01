package com.example.features.dock

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.EwMotion
import kotlin.math.abs
import kotlin.math.roundToInt

enum class QuickMenuAction(val testTag: String) {
    SETTINGS("quick_menu_settings"),
    HISTORY("quick_menu_history"),
    DOWNLOADS("quick_menu_downloads"),
    SPLIT_SCREEN("quick_menu_split_screen"),
    TOGGLE_BOOKMARK("quick_menu_bookmark"),
    RELOAD("quick_menu_reload"),
    NEW_TAB("quick_menu_new_tab"),
}

data class QuickMenuItem(
    val action: QuickMenuAction,
    val labelRes: Int,
    val icon: ImageVector,
)

/**
 * Список быстрых действий для свайпа вверх по кнопке «три точки».
 * Порядок сверху вниз: самые частые действия расположены ближе всего к кнопке снизу,
 * чтобы до них было удобно дотянуться одним движением пальца.
 */
fun buildQuickMenuItems(
    isHome: Boolean,
    isBookmarked: Boolean,
): List<QuickMenuItem> = buildList {
    add(QuickMenuItem(QuickMenuAction.SETTINGS, R.string.settings_title, Icons.Rounded.Settings))
    add(QuickMenuItem(QuickMenuAction.HISTORY, R.string.history_title, Icons.Rounded.History))
    add(QuickMenuItem(QuickMenuAction.DOWNLOADS, R.string.downloads_title, Icons.Rounded.Download))
    add(QuickMenuItem(QuickMenuAction.SPLIT_SCREEN, R.string.quick_menu_split_screen, Icons.Rounded.VerticalSplit))
    if (!isHome) {
        add(
            QuickMenuItem(
                action = QuickMenuAction.TOGGLE_BOOKMARK,
                labelRes = if (isBookmarked) R.string.bookmark_remove else R.string.bookmark_add,
                icon = if (isBookmarked) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
            ),
        )
        add(QuickMenuItem(QuickMenuAction.RELOAD, R.string.reload_cd, Icons.Rounded.Refresh))
    }
    add(QuickMenuItem(QuickMenuAction.NEW_TAB, R.string.new_tab, Icons.Rounded.Add))
}

/**
 * Определяет индекс пункта быстрого меню под пальцем в координатах окна.
 */
fun resolveQuickMenuHoveredIndex(
    rootPos: Offset,
    itemBounds: List<Rect>,
    horizontalTolerancePx: Float = 150f,
): Int? {
    val valid = itemBounds.filter { it != Rect.Zero }
    if (valid.isEmpty()) return null
    val minLeft = valid.minOf { it.left }
    val maxRight = valid.maxOf { it.right }
    if (rootPos.x < minLeft - horizontalTolerancePx || rootPos.x > maxRight + horizontalTolerancePx) {
        return null
    }
    val found = itemBounds.indexOfFirst { rect ->
        rect != Rect.Zero &&
            rootPos.y >= rect.top - 6f &&
            rootPos.y <= rect.bottom + 6f
    }
    return if (found >= 0) found else null
}

/**
 * Детерминированные границы пунктов быстрого меню на случай мгновенного свайпа вверх,
 * пока Compose ещё не завершил первый кадр layout и масштабирования.
 */
fun computeQuickMenuFallbackBounds(
    itemCount: Int,
    cardLeftPx: Float,
    cardTopPx: Float,
    cardWidthPx: Float,
    rowHeightPx: Float,
    innerPaddingPx: Float,
): List<Rect> = List(itemCount.coerceAtLeast(0)) { index ->
    val top = cardTopPx + innerPaddingPx + rowHeightPx * index
    Rect(
        left = cardLeftPx + innerPaddingPx,
        top = top,
        right = cardLeftPx + cardWidthPx - innerPaddingPx,
        bottom = top + rowHeightPx,
    )
}

/**
 * Жест кнопки «три точки»:
 * - Короткое нажатие -> обычное полное меню.
 * - Свайп ВВЕРХ (или ВЛЕВО в боковом рейле) -> сразу открывает быстрое меню,
 *   дальше можно вести палец по пунктам и отпустить на нужном действии.
 */
fun Modifier.menuQuickSwipeOrTapGesture(
    hapticsEnabled: Boolean,
    isLandscape: Boolean = false,
    onTap: () -> Unit,
    onQuickSwipeStart: (rootPos: Offset) -> Unit,
    onQuickSwipeMove: (rootPos: Offset) -> Unit,
    onQuickSwipeEnd: (rootPos: Offset, cancelled: Boolean) -> Unit,
    onPressedChange: (Boolean) -> Unit = {},
): Modifier = composed {
    val view = LocalView.current
    var buttonOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentIsLandscape by rememberUpdatedState(isLandscape)
    val currentOrigin by rememberUpdatedState(buttonOriginInRoot)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnStart by rememberUpdatedState(onQuickSwipeStart)
    val currentOnMove by rememberUpdatedState(onQuickSwipeMove)
    val currentOnEnd by rememberUpdatedState(onQuickSwipeEnd)
    val currentOnPressed by rememberUpdatedState(onPressedChange)

    this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                buttonOriginInRoot = coords.positionInRoot()
            }
        }
        .pointerInput(isLandscape) {
            val touchSlopPx = viewConfiguration.touchSlop
            val cancelSlopPx = 32.dp.toPx()

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downId = down.id
                val downPos = down.position
                currentOnPressed(true)

                var releasedBeforeDrag = false
                var enteredQuickSwipe = false
                var ignoredOffAxis = false
                var cancelled = false
                var lastRootPos = currentOrigin + downPos

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == downId }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        val rootPos = currentOrigin + change.position
                        lastRootPos = rootPos

                        if (!change.pressed) {
                            if (!enteredQuickSwipe) releasedBeforeDrag = true
                            break
                        }
                        if (change.isConsumed && !enteredQuickSwipe) {
                            ignoredOffAxis = true
                            break
                        }

                        val dxFromDown = change.position.x - downPos.x
                        val dyFromDown = change.position.y - downPos.y

                        if (!enteredQuickSwipe) {
                            val absDx = abs(dxFromDown)
                            val absDy = abs(dyFromDown)
                            if (currentIsLandscape) {
                                if (dxFromDown < -touchSlopPx && absDx >= absDy) {
                                    enteredQuickSwipe = true
                                    change.consume()
                                    if (currentHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    currentOnStart(rootPos)
                                } else if (
                                    (dxFromDown > touchSlopPx && absDx >= absDy) ||
                                    (absDy > touchSlopPx && absDy > absDx)
                                ) {
                                    ignoredOffAxis = true
                                    break
                                }
                            } else {
                                if (dyFromDown < -touchSlopPx && absDy >= absDx) {
                                    enteredQuickSwipe = true
                                    change.consume()
                                    if (currentHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    currentOnStart(rootPos)
                                } else if (
                                    (dyFromDown > touchSlopPx && absDy >= absDx) ||
                                    (absDx > touchSlopPx && absDx > absDy)
                                ) {
                                    ignoredOffAxis = true
                                    break
                                }
                            }
                        } else {
                            change.consume()
                            val shouldCancel = if (currentIsLandscape) {
                                dxFromDown >= cancelSlopPx
                            } else {
                                dyFromDown >= cancelSlopPx
                            }
                            if (shouldCancel) {
                                cancelled = true
                                break
                            }
                            currentOnMove(rootPos)
                        }
                    }
                } finally {
                    currentOnPressed(false)
                }

                when {
                    enteredQuickSwipe -> currentOnEnd(lastRootPos, cancelled)
                    releasedBeforeDrag && !ignoredOffAxis && !cancelled -> {
                        if (currentHaptics) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        currentOnTap()
                    }
                }
            }
        }
}

private val QuickMenuRowHeight = 48.dp
private val QuickMenuInnerPadding = 8.dp
private val QuickMenuCardWidth = 228.dp

/**
 * Монохромное всплывающее меню с блюром над кнопкой «три точки»,
 * открывающееся свайпом вверх с плавной подсветкой пункта под пальцем.
 */
@Composable
fun MenuQuickSwipeOverlay(
    visible: Boolean,
    items: List<QuickMenuItem>,
    hoveredIndex: Int?,
    anchorCenterInRoot: Offset,
    isLandscape: Boolean,
    hapticsEnabled: Boolean,
    blurEnabled: Boolean,
    onItemBoundsChanged: (List<Rect>) -> Unit,
    onActionSelected: (QuickMenuAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val hasHardwareBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur
    val cardShape = remember { RoundedCornerShape(26.dp) }
    val rowShape = remember { RoundedCornerShape(18.dp) }
    val itemBounds = remember(items.size) { MutableList(items.size) { Rect.Zero } }

    LaunchedEffect(visible) {
        if (!visible) {
            for (i in itemBounds.indices) {
                itemBounds[i] = Rect.Zero
            }
            onItemBoundsChanged(emptyList())
        }
    }

    LaunchedEffect(hoveredIndex, visible) {
        if (visible && hoveredIndex != null && hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val frostedTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = when {
            hasHardwareBlur && isDark -> 0.62f
            hasHardwareBlur -> 0.72f
            isDark -> 0.94f
            else -> 0.96f
        },
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val resolvedIsLandscape = maxWidth > maxHeight
        val cardW = with(density) { QuickMenuCardWidth.toPx() }
        val rowH = with(density) { QuickMenuRowHeight.toPx() }
        val innerPad = with(density) { QuickMenuInnerPadding.toPx() }
        val cardH = rowH * items.size + innerPad * 2f
        val edgePad = with(density) { 12.dp.toPx() }
        val gapFromBtn = with(density) { 36.dp.toPx() }

        val targetOffset = remember(anchorCenterInRoot, resolvedIsLandscape, screenW, screenH, cardW, cardH) {
            if (resolvedIsLandscape) {
                val anchorX = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.x else screenW - edgePad * 3f
                val anchorY = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.y else screenH * 0.75f
                val x = (anchorX - cardW - gapFromBtn).coerceIn(edgePad, (screenW - cardW - edgePad).coerceAtLeast(edgePad))
                val y = (anchorY - cardH + with(density) { 32.dp.toPx() })
                    .coerceIn(edgePad, (screenH - cardH - edgePad).coerceAtLeast(edgePad))
                IntOffset(x.roundToInt(), y.roundToInt())
            } else {
                val anchorX = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.x else screenW - edgePad - cardW * 0.25f
                val anchorY = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.y else screenH - with(density) { 48.dp.toPx() }
                val x = (anchorX - cardW + with(density) { 28.dp.toPx() })
                    .coerceIn(edgePad, (screenW - cardW - edgePad).coerceAtLeast(edgePad))
                val y = (anchorY - cardH - gapFromBtn)
                    .coerceIn(edgePad, (screenH - cardH - edgePad).coerceAtLeast(edgePad))
                IntOffset(x.roundToInt(), y.roundToInt())
            }
        }

        val fallbackBounds = remember(items.size, targetOffset, cardW, rowH, innerPad) {
            computeQuickMenuFallbackBounds(
                itemCount = items.size,
                cardLeftPx = targetOffset.x.toFloat(),
                cardTopPx = targetOffset.y.toFloat(),
                cardWidthPx = cardW,
                rowHeightPx = rowH,
                innerPaddingPx = innerPad,
            )
        }

        LaunchedEffect(visible, fallbackBounds) {
            if (visible) {
                if (itemBounds.all { it == Rect.Zero }) {
                    onItemBoundsChanged(fallbackBounds)
                }
            }
        }

        // Полупрозрачная вуаль позади меню — плавно проявляется вместе с морфингом (0 рекомпозиций)
        val morphProgress = remember { androidx.compose.animation.core.Animatable(if (visible) 1f else 0f) }
        LaunchedEffect(visible) {
            if (visible) {
                morphProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = 380f,
                    ),
                )
            } else {
                morphProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 140,
                        easing = androidx.compose.animation.core.FastOutLinearInEasing,
                    ),
                )
            }
        }

        val isMounted = visible || morphProgress.value > 0.004f
        if (!isMounted) return@BoxWithConstraints

        val anchorOffsetX = if (resolvedIsLandscape) {
            val ax = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.x else screenW - edgePad * 3f
            (ax - targetOffset.x.toFloat()).coerceIn(0f, cardW)
        } else {
            val ax = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.x else targetOffset.x + cardW * 0.86f
            (ax - targetOffset.x.toFloat()).coerceIn(0f, cardW)
        }
        val anchorOffsetY = if (resolvedIsLandscape) {
            val ay = if (anchorCenterInRoot != Offset.Zero) anchorCenterInRoot.y else targetOffset.y + cardH * 0.85f
            (ay - targetOffset.y.toFloat()).coerceIn(0f, cardH)
        } else {
            cardH
        }
        val pivotX = (anchorOffsetX / cardW.coerceAtLeast(1f)).coerceIn(0.12f, 0.96f)
        val pivotY = (anchorOffsetY / cardH.coerceAtLeast(1f)).coerceIn(0.15f, 1f)
        val morphOrigin = TransformOrigin(pivotX, pivotY)
        val riseFromAnchorPx = with(density) { if (resolvedIsLandscape) 0f else 28.dp.toPx() }
        val shiftFromAnchorXPx = with(density) { if (resolvedIsLandscape) 24.dp.toPx() else 0f }
        val rowWaveRisePx = with(density) { 14.dp.toPx() }
        val scrimTargetAlpha = if (isDark) 0.28f else 0.14f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = morphProgress.value.coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = scrimTargetAlpha))
                .then(
                    if (visible) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                    } else {
                        Modifier
                    },
                ),
        )

        Box(
            modifier = Modifier
                .offset { targetOffset }
                .graphicsLayer {
                    val p = morphProgress.value
                    val pClamped = p.coerceIn(0f, 1f)
                    val eased = pClamped * pClamped * (3f - 2f * pClamped)
                    val over = (p - 1f).coerceAtLeast(0f)
                    // Плавный морфинг из пилюли трёх точек в полную карточку без сплющивания и рывков
                    val sx = 0.28f + 0.72f * eased + over * 0.10f
                    val sy = 0.18f + 0.82f * eased + over * 0.10f
                    scaleX = sx
                    scaleY = sy
                    translationX = (1f - eased) * shiftFromAnchorXPx
                    translationY = (1f - eased) * riseFromAnchorPx
                    alpha = (eased * 1.45f).coerceIn(0f, 1f)
                    transformOrigin = morphOrigin
                    // Морфинг скругления: от почти круглой капсулы к спокойным 26.dp
                    val cornerDp = (26f + (1f - eased) * 26f).coerceAtLeast(20f)
                    shape = RoundedCornerShape(cornerDp.dp)
                    clip = true
                },
        ) {
            NaturalBlurSurface(
                shape = cardShape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = frostedTint,
                blurEnabledOverride = blurEnabled,
                modifier = Modifier
                    .width(QuickMenuCardWidth)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.15f else 0.10f),
                        shape = cardShape,
                    )
                    .testTag("menu_quick_swipe_overlay"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(QuickMenuInnerPadding),
                ) {
                    val activeIdx = hoveredIndex
                    val pillAlpha by animateFloatAsState(
                        targetValue = if (activeIdx != null) 1f else 0f,
                        animationSpec = tween(durationMillis = 110),
                        label = "quick_menu_pill_alpha",
                    )
                    val pillOffsetY by animateDpAsState(
                        targetValue = QuickMenuRowHeight * (activeIdx ?: 0),
                        animationSpec = EwMotion.SpatialSpringDp,
                        label = "quick_menu_pill_y",
                    )

                    if (pillAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(QuickMenuRowHeight)
                                .offset(y = pillOffsetY)
                                .graphicsLayer { alpha = pillAlpha }
                                .clip(rowShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f))
                                .testTag("quick_menu_highlight_pill"),
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        items.forEachIndexed { index, item ->
                            val isSelected = activeIdx == index
                            val revIndex = (items.size - 1) - index
                            val rowStart = (0.08f + revIndex * 0.055f).coerceAtMost(0.42f)
                            val rowScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.025f else 1f,
                                animationSpec = EwMotion.TactilePressSpring,
                                label = "quick_menu_row_scale_$index",
                            )
                            val tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(QuickMenuRowHeight)
                                    .graphicsLayer {
                                        val p = morphProgress.value.coerceIn(0f, 1.08f)
                                        val rowT = ((p - rowStart) / (1f - rowStart)).coerceIn(0f, 1f)
                                        val easedRow = rowT * rowT * (3f - 2f * rowT)
                                        scaleX = rowScale * (0.94f + 0.06f * easedRow)
                                        scaleY = rowScale * (0.94f + 0.06f * easedRow)
                                        translationY = (1f - easedRow) * rowWaveRisePx
                                        alpha = easedRow
                                    }
                                    .clip(rowShape)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            itemBounds[index] = coords.boundsInRoot()
                                            onItemBoundsChanged(itemBounds.toList())
                                        }
                                    }
                                    .clickable(enabled = visible) {
                                        if (hapticsEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        }
                                        onActionSelected(item.action)
                                    }
                                    .padding(horizontal = 14.dp)
                                    .testTag(item.action.testTag),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(item.labelRes),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
