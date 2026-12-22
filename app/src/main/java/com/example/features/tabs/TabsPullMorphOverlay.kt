package com.example.features.tabs

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.ui.PullMorphSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.absoluteValue

/**
 * Прямоугольник папок-вкладок (работает и для недавних вкладок, и для закреплённых),
 * который плавно вырастает из круглой кнопки над полосой дока и раскрывается веером карточек.
 */
@Composable
fun TabsPullMorphOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    favicons: Map<String, Bitmap>,
    progress: Float,
    tabsButtonCenterInRoot: Offset,
    isPinnedMode: Boolean = false,
    immersiveCardsEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (velocityY: Float) -> Unit,
    onSelectTab: (String) -> Unit,
    onTogglePinTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (progress <= 0.004f) return

    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val totalPages = if (isPinnedMode) tabs.size else tabs.size + 1
    val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
        pageCount = { totalPages.coerceAtLeast(1) },
    )

    LaunchedEffect(pagerState, hapticsEnabled) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { tick() }
    }

    PullMorphSheet(
        progress = progress,
        originButtonCenterInRoot = tabsButtonCenterInRoot,
        originIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FolderCopy,
        fallbackStartAlignment = if (isPinnedMode) Alignment.Start else Alignment.End,
        desiredHeight = 316.dp,
        testTag = if (isPinnedMode) "pinned_tabs_pull_overlay" else "tabs_pull_overlay",
        modifier = modifier,
    ) { contentEase, endWidth ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = contentEase
                    val lift = (1f - contentEase) * with(density) { 22.dp.toPx() }
                    translationY = lift
                    val scale = 0.93f + 0.07f * contentEase
                    scaleX = scale
                    scaleY = scale
                }
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Хэндл + заголовок с перетаскиванием вниз обратно в кнопку (с учётом скорости)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .pointerInput(Unit) {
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
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 4.dp)
                        .width(34.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val titleText = if (isPinnedMode) {
                        stringResource(R.string.pinned_tabs_title)
                    } else {
                        stringResource(R.string.open_tabs_title)
                    }
                            Text(
                                text = "$titleText · ${tabs.size}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            val closeInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    tick()
                                    onDismiss()
                                },
                                interactionSource = closeInteraction,
                                modifier = Modifier
                                    .ewPressScale(closeInteraction, pressedScale = 0.85f)
                                    .testTag("tabs_close_overlay_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.close_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (isPinnedMode && tabs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f),
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.empty_pinned_tabs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        val horizontalPeek = ((endWidth - 196.dp) / 2).coerceIn(36.dp, 120.dp)
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = horizontalPeek),
                            pageSpacing = if (immersiveCardsEnabled) (-12).dp else 10.dp,
                            beyondViewportPageCount = 2,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) { page ->
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)

                            val stackScale = if (immersiveCardsEnabled) {
                                (1f - absOffset * 0.14f).coerceAtLeast(0.76f)
                            } else {
                                1f
                            }
                            val stackAlpha = if (immersiveCardsEnabled) {
                                (1f - absOffset * 0.30f).coerceAtLeast(0.32f)
                            } else {
                                1f
                            }
                            val fanEase = 0.55f + 0.45f * contentEase
                            val tuckTranslationX = if (immersiveCardsEnabled) {
                                pageOffset * with(density) { 26.dp.toPx() } * fanEase +
                                    (1f - contentEase) * pageOffset * with(density) { -22.dp.toPx() }
                            } else {
                                (1f - contentEase) * pageOffset * with(density) { -18.dp.toPx() }
                            }
                            val tuckTranslationY = if (immersiveCardsEnabled) {
                                absOffset * with(density) { 8.dp.toPx() }
                            } else {
                                0f
                            }
                            val tiltZ = if (immersiveCardsEnabled) pageOffset * -4.2f * fanEase else 0f
                            val tiltY = if (immersiveCardsEnabled) pageOffset * 11f * fanEase else 0f

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(-absOffset)
                                    .graphicsLayer {
                                        cameraDistance = 12f * density.density
                                        scaleX = stackScale
                                        scaleY = stackScale
                                        alpha = stackAlpha
                                        translationX = tuckTranslationX
                                        translationY = tuckTranslationY
                                        rotationZ = tiltZ
                                        rotationY = tiltY
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (page < tabs.size) {
                                    val tab = tabs[page]
                                    TabWindowFolderCard(
                                        tab = tab,
                                        favicon = favicons[tab.id],
                                        isSelected = tab.id == activeTabId,
                                        isFocusedInDeck = absOffset < 0.35f,
                                        ewLogoRes = logoRes,
                                        onClick = {
                                            tick()
                                            onSelectTab(tab.id)
                                        },
                                        onTogglePin = {
                                            tick()
                                            onTogglePinTab(tab.id)
                                        },
                                        onClose = {
                                            tick()
                                            onCloseTab(tab.id)
                                        },
                                    )
                                } else {
                                    NewTabFolderCard(
                                        onClick = {
                                            tick()
                                            onNewTab()
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(totalPages.coerceIn(1, 8)) { idx ->
                                val isActive = idx == pagerState.currentPage.coerceAtMost(7)
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isActive) 18.dp else 6.dp,
                                    animationSpec = EwMotion.SpatialSpringDp,
                                    label = "tab_stack_dot_width",
                                )
                                val dotColor by animateColorAsState(
                                    targetValue = if (isActive) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                                    },
                                    label = "tab_stack_dot_color",
                                )
                                Box(
                                    modifier = Modifier
                                        .width(dotWidth.coerceAtLeast(1.dp))
                                        .height(5.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                            }
                        }
                    }
                }
            }
        }

@Composable
private fun TabWindowFolderCard(
    tab: BrowserTab,
    favicon: Bitmap?,
    isSelected: Boolean,
    isFocusedInDeck: Boolean,
    ewLogoRes: Int,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val closeInteraction = remember { MutableInteractionSource() }
    val pinInteraction = remember { MutableInteractionSource() }

    val folderBg by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
            isFocusedInDeck -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        },
        label = "tab_folder_bg",
    )

    val label = if (tab.isHome) {
        stringResource(R.string.home_tab_title)
    } else {
        tab.displayDomain.ifBlank { tab.title }
    }

    val faviconImage = remember(favicon) {
        if (favicon != null && !favicon.isRecycled) {
            try {
                favicon.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .ewPressScale(cardInteraction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(26.dp))
            .background(folderBg)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            )
            .testTag("tab_folder_${tab.id}"),
    ) {
        // Кнопка закрепления слева сверху (48.dp touch target)
        IconButton(
            onClick = onTogglePin,
            interactionSource = pinInteraction,
            modifier = Modifier
                .align(Alignment.TopStart)
                .ewPressScale(pinInteraction, pressedScale = 0.82f)
                .testTag("pin_tab_${tab.id}"),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (tab.isPinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (tab.isPinned) {
                        stringResource(R.string.unpin_tab)
                    } else {
                        stringResource(R.string.pin_tab)
                    },
                    tint = if (tab.isPinned) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        // Кнопка закрытия окна справа сверху (48.dp touch target)
        IconButton(
            onClick = onClose,
            interactionSource = closeInteraction,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .ewPressScale(closeInteraction, pressedScale = 0.82f)
                .testTag("close_tab_${tab.id}"),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_tab_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        // Центр папки-окна: логотип сайта или логотип EW для домашней вкладки
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 12.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                tab.isHome -> {
                    Image(
                        painter = painterResource(id = ewLogoRes),
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(42.dp),
                    )
                }
                faviconImage != null -> {
                    Image(
                        bitmap = faviconImage,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                else -> {
                    val letter = label.firstOrNull()?.uppercaseChar()?.toString() ?: "E"
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Подпись домена снизу папки-окна
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isSelected) 0.95f else 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun NewTabFolderCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.95f)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("tabs_new_tab_folder_button"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.new_tab),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.new_tab),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
