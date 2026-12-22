package com.example.features.tabs

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlin.math.roundToInt

/**
 * Прямоугольник вкладок, который вырастает прямо из кнопки вкладок над полосой дока
 * и в реальном времени следит за пальцем.
 * Внутри — папки-окна вкладок с логотипом сайта по центру каждого окна.
 */
@Composable
fun TabsPullMorphOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    favicons: Map<String, Bitmap>,
    progress: Float,
    tabsButtonCenterInRoot: Offset,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (progress <= 0.005f) return

    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo

    val clamped = progress.coerceIn(0f, 1f)
    val overscroll = (progress - 1f).coerceIn(0f, 0.14f)

    // Плавное появление самого прямоугольника прямо из кнопки вкладок
    val surfaceAlpha = ((clamped - 0.01f) / 0.18f).coerceIn(0f, 1f)
    val innerAlpha = ((clamped - 0.30f) / 0.50f).coerceIn(0f, 1f)
    val innerScale = 0.86f + 0.14f * clamped

    val containerOrigin = remember { object { var value: Offset = Offset.Zero } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerOrigin.value = coords.positionInRoot()
                }
            },
    ) {
        val totalWidth = maxWidth
        val totalHeight = maxHeight

        val columns = if (totalWidth >= 520.dp) 3 else 2
        val totalItems = tabs.size + 1 // +1 для папки новой вкладки
        val rowCount = ((totalItems + columns - 1) / columns).coerceIn(1, 3)

        val dockSpaceBelow = 86.dp // 14.dp отступ + 60.dp док + 12.dp зазор
        val maxAllowedHeight = (totalHeight - dockSpaceBelow - 28.dp).coerceAtLeast(220.dp)
        val endWidth = (totalWidth - 20.dp).coerceAtMost(580.dp)
        val endHeight = (66.dp + 148.dp * rowCount)
            .coerceIn(220.dp, maxAllowedHeight.coerceAtMost(420.dp))

        val startSize = 28.dp
        val startCorner = 9.dp
        val endCorner = 30.dp

        val overscrollStretch = 36.dp * overscroll
        val curWidth = lerp(startSize, endWidth, clamped)
        val curHeight = lerp(startSize, endHeight, clamped) + overscrollStretch
        val curCorner = lerp(startCorner, endCorner, clamped)

        val endCenterX = totalWidth / 2
        val endCenterY = totalHeight - dockSpaceBelow - (curHeight / 2) - (14.dp * overscroll)

        val fallbackStartX = totalWidth - 88.dp
        val fallbackStartY = totalHeight - 44.dp

        val localStartX = with(density) {
            if (tabsButtonCenterInRoot != Offset.Zero) {
                (tabsButtonCenterInRoot.x - containerOrigin.value.x).toDp()
            } else {
                fallbackStartX
            }
        }
        val localStartY = with(density) {
            if (tabsButtonCenterInRoot != Offset.Zero) {
                (tabsButtonCenterInRoot.y - containerOrigin.value.y).toDp()
            } else {
                fallbackStartY
            }
        }

        val curCenterX = lerp(localStartX, endCenterX, clamped)
        val curCenterY = lerp(localStartY, endCenterY, clamped)

        val curLeftPx = with(density) { (curCenterX - curWidth / 2).toPx() }
        val curTopPx = with(density) { (curCenterY - curHeight / 2).toPx() }

        NaturalBlurSurface(
            shape = RoundedCornerShape(curCorner),
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                .width(curWidth)
                .height(curHeight)
                .graphicsLayer { alpha = surfaceAlpha }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("tabs_pull_overlay"),
        ) {
            if (innerAlpha > 0.02f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = innerAlpha
                            scaleX = innerScale
                            scaleY = innerScale
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    // Заголовок + хэндл для перетаскивания вниз обратно в кнопку вкладок
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = { onDragEnd() },
                                    onDragCancel = { onDragEnd() },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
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
                            Text(
                                text = "${stringResource(R.string.open_tabs_title)} · ${tabs.size}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            val closeInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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

                    // Сетка папок-окон с логотипом сайта в центре каждого окна
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(tabs, key = { it.id }) { tab ->
                            TabWindowFolderCard(
                                tab = tab,
                                favicon = favicons[tab.id],
                                isSelected = tab.id == activeTabId,
                                ewLogoRes = logoRes,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectTab(tab.id)
                                },
                                onClose = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onCloseTab(tab.id)
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        item(key = "new_tab_folder_tile") {
                            NewTabFolderCard(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onNewTab()
                                },
                            )
                        }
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
    ewLogoRes: Int,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val closeInteraction = remember { MutableInteractionSource() }

    val folderBg by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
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
            .aspectRatio(1.06f)
            .ewPressScale(cardInteraction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(22.dp))
            .background(folderBg)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            )
            .testTag("tab_folder_${tab.id}"),
    ) {
        // Верхняя минималистичная полоска окна с тремя точками слева
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (isSelected && idx == 0) 0.45f else 0.16f,
                            ),
                        ),
                )
            }
        }

        // Кнопка закрытия окна (48.dp touch target)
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
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_tab_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        // Центр папки-окна: логотип сайта или логотип EW для домашней вкладки
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 8.dp)
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                tab.isHome -> {
                    Image(
                        painter = painterResource(id = ewLogoRes),
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp),
                    )
                }
                faviconImage != null -> {
                    Image(
                        bitmap = faviconImage,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
                else -> {
                    val letter = label.firstOrNull()?.uppercaseChar()?.toString() ?: "E"
                    Text(
                        text = letter,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                    )
                }
            }
        }

        // Короткая подпись домена снизу папки-окна
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isSelected) 0.95f else 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
            .aspectRatio(1.06f)
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.94f)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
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
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.new_tab),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.new_tab),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
