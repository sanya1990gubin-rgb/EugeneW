package com.example.features.library

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BookmarkItem
import com.example.core.model.HistoryItem
import com.example.core.model.LibrarySection
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes

/**
 * Содержимое Закладок и Истории внутри единого морфирующегося [MorphingDock].
 * В истории доступна очистка одной кнопкой и смахивание любого отдельного запроса в сторону.
 */
@Composable
fun LibraryPanelContent(
    section: LibrarySection,
    bookmarks: List<BookmarkItem>,
    history: List<HistoryItem>,
    dragHandleModifier: Modifier,
    onSelectSection: (LibrarySection) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    canSaveCurrentPage: Boolean = false,
    currentPageDomain: String = "",
    onSaveCurrentPage: () -> Unit = {},
) {
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
    ) {
        // Скользящий пилюльный переключатель Закладки / История
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(dragHandleModifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NaturalBlurSurface(
                shape = EwShapes.Pill,
                elevation = NaturalBlurElevation.Nested,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                ) {
                    val segmentWidth = maxWidth / 2
                    val indicatorOffset by animateDpAsState(
                        targetValue = if (section == LibrarySection.BOOKMARKS) 0.dp else segmentWidth,
                        animationSpec = EwMotion.SpatialSpringDp,
                        label = "library_pill_thumb",
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(segmentWidth)
                            .fillMaxHeight()
                            .clip(EwShapes.Pill)
                            .background(MaterialTheme.colorScheme.primary),
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        LibraryPillLabel(
                            label = stringResource(R.string.bookmarks_title),
                            selected = section == LibrarySection.BOOKMARKS,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectSection(LibrarySection.BOOKMARKS)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_tab_bookmarks"),
                        )
                        LibraryPillLabel(
                            label = stringResource(R.string.history_title),
                            selected = section == LibrarySection.HISTORY,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectSection(LibrarySection.HISTORY)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_tab_history"),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            val closeInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDismiss()
                },
                interactionSource = closeInteraction,
                modifier = Modifier
                    .ewPressScale(closeInteraction, pressedScale = 0.85f)
                    .testTag("library_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        AnimatedContent(
            targetState = section,
            transitionSpec = {
                val dir = if (targetState == LibrarySection.HISTORY) 1 else -1
                (slideInHorizontally { it / 5 * dir } + fadeIn())
                    .togetherWith(slideOutHorizontally { -it / 5 * dir } + fadeOut())
            },
            label = "library_section_switch",
            modifier = Modifier.weight(1f),
        ) { currentSection ->
            when (currentSection) {
                LibrarySection.BOOKMARKS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (canSaveCurrentPage) {
                            val saveInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .minimumInteractiveComponentSize()
                                    .ewPressScale(saveInteraction, pressedScale = 0.96f)
                                    .clip(EwShapes.Pill)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .clickable(
                                        interactionSource = saveInteraction,
                                        indication = null,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onSaveCurrentPage()
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("library_save_current_bookmark"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (currentPageDomain.isNotBlank()) {
                                        "${stringResource(R.string.bookmark_save_current)} · $currentPageDomain"
                                    } else {
                                        stringResource(R.string.bookmark_save_current)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (bookmarks.isEmpty()) {
                            LibraryEmptyState(
                                icon = Icons.Rounded.Bookmark,
                                message = stringResource(R.string.empty_bookmarks),
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(bottom = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                items(bookmarks, key = { it.id }) { item ->
                                    LibraryItemRow(
                                        icon = Icons.Rounded.Bookmark,
                                        title = item.title,
                                        subtitle = item.displayDomain,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onOpenUrl(item.url)
                                        },
                                        onDelete = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onDeleteBookmark(item.url)
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }
                }

                LibrarySection.HISTORY -> {
                    if (history.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.History,
                            message = stringResource(R.string.empty_history),
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Кнопка очистки всей истории в одно нажатие
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${history.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                                val clearAllInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .ewPressScale(clearAllInteraction, pressedScale = 0.92f)
                                        .height(38.dp)
                                        .clip(EwShapes.Pill)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                        .clickable(
                                            interactionSource = clearAllInteraction,
                                            indication = null,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                onClearHistory()
                                            },
                                        )
                                        .padding(horizontal = 14.dp)
                                        .testTag("clear_history_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.clear_history),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(bottom = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                items(history, key = { it.id }) { item ->
                                    SwipeToDeleteHistoryRow(
                                        icon = Icons.Rounded.Language,
                                        title = item.title,
                                        subtitle = item.displayDomain,
                                        deviceName = item.deviceName,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onOpenUrl(item.url)
                                        },
                                        onSwipeDelete = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onDeleteHistoryItem(item.id)
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Переиспользуемая строка истории с плавным смахиванием в любую сторону для удаления одного запроса.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDeleteHistoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    modifier: Modifier = Modifier,
    deviceName: String = "",
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                onSwipeDelete()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.34f },
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .fillMaxWidth()
            .clip(EwShapes.Card),
        backgroundContent = {
            val isStart = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val isTriggered = dismissState.targetValue != SwipeToDismissBoxValue.Settled
            val bgColor by animateColorAsState(
                targetValue = if (isTriggered) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                },
                label = "swipe_delete_bg",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (isTriggered) 1.15f else 0.85f,
                animationSpec = EwMotion.TactilePressSpring,
                label = "swipe_delete_icon_scale",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.clear_cd),
                    tint = if (isTriggered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        },
    ) {
        LibraryItemRow(
            icon = icon,
            title = title,
            subtitle = subtitle,
            deviceName = deviceName,
            onClick = onClick,
            onDelete = onSwipeDelete,
        )
    }
}

@Composable
private fun LibraryPillLabel(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "section_pill_text",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .minimumInteractiveComponentSize()
            .clip(EwShapes.Pill)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun LibraryItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    deviceName: String = "",
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val deleteInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(rowInteraction, pressedScale = 0.97f)
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (deviceName.isNotBlank()) {
                    com.example.core.sync.DeviceNameBadge(deviceName = deviceName)
                }
            }
        }
        IconButton(
            onClick = onDelete,
            interactionSource = deleteInteraction,
            modifier = Modifier.ewPressScale(deleteInteraction, pressedScale = 0.84f),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.clear_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LibraryEmptyState(
    icon: ImageVector,
    message: String,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
