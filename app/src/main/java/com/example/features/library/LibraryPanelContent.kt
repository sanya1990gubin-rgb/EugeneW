package com.example.features.library

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
                    if (bookmarks.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.Bookmark,
                            message = stringResource(R.string.empty_bookmarks),
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 6.dp),
                            modifier = Modifier.fillMaxSize(),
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

                LibrarySection.HISTORY -> {
                    if (history.isEmpty()) {
                        LibraryEmptyState(
                            icon = Icons.Rounded.History,
                            message = stringResource(R.string.empty_history),
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                val clearAllInteraction = remember { MutableInteractionSource() }
                                TextButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onClearHistory()
                                    },
                                    interactionSource = clearAllInteraction,
                                    modifier = Modifier
                                        .ewPressScale(clearAllInteraction, pressedScale = 0.92f)
                                        .testTag("clear_history_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.clear_history),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                contentPadding = PaddingValues(bottom = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                items(history, key = { it.id }) { item ->
                                    LibraryItemRow(
                                        icon = Icons.Rounded.Language,
                                        title = item.title,
                                        subtitle = item.displayDomain,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onOpenUrl(item.url)
                                        },
                                        onDelete = {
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
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val deleteInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(rowInteraction, pressedScale = 0.97f)
            .clip(EwShapes.Card)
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
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
