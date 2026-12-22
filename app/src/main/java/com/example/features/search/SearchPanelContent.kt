package com.example.features.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BookmarkItem
import com.example.core.model.HistoryItem
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay

private data class SuggestionRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val isBookmark: Boolean,
)

/**
 * Содержимое панели поиска внутри единого [MorphingDock].
 * В верхней части расположена пилюля поиска от края до края подложки.
 */
@Composable
fun SearchPanelContent(
    query: String,
    tabsCount: Int,
    history: List<HistoryItem>,
    bookmarks: List<BookmarkItem>,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    dragHandleModifier: Modifier,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onCycleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val fieldInteraction = remember { MutableInteractionSource() }
    val isFieldFocused by fieldInteraction.collectIsFocusedAsState()

    val searchPillFocusScale by animateFloatAsState(
        targetValue = if (isFieldFocused) 1.012f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "search_pill_focus_scale",
    )

    LaunchedEffect(Unit) {
        delay(170)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    val suggestions = remember(query, history, bookmarks) {
        val trimmed = query.trim().lowercase()
        val bookmarkRows = bookmarks
            .filter {
                trimmed.isEmpty() ||
                    it.title.lowercase().contains(trimmed) ||
                    it.url.lowercase().contains(trimmed)
            }
            .take(if (trimmed.isEmpty()) 4 else 5)
            .map {
                SuggestionRow(
                    key = "bm_${it.id}",
                    title = it.title.ifBlank { it.displayDomain },
                    subtitle = it.displayDomain,
                    url = it.url,
                    isBookmark = true,
                )
            }
        val historyRows = history
            .filter { item ->
                bookmarks.none { it.url == item.url } &&
                    (trimmed.isEmpty() ||
                        item.title.lowercase().contains(trimmed) ||
                        item.url.lowercase().contains(trimmed))
            }
            .take(if (trimmed.isEmpty()) 6 else 8)
            .map {
                SuggestionRow(
                    key = "hi_${it.id}",
                    title = it.title.ifBlank { it.displayDomain },
                    subtitle = it.displayDomain,
                    url = it.url,
                    isBookmark = false,
                )
            }
        bookmarkRows + historyRows
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        // Верхняя пилюля поиска от края до края подложки (+ жест смахивания вниз)
        NaturalBlurSurface(
            shape = EwShapes.Pill,
            elevation = NaturalBlurElevation.Nested,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .graphicsLayer {
                    scaleX = searchPillFocusScale
                    scaleY = searchPillFocusScale
                }
                .then(dragHandleModifier),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (isFieldFocused) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = query.isEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        interactionSource = fieldInteraction,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (query.isNotBlank()) {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onSubmit(query)
                                }
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("search_bar_input"),
                    )
                }

                AnimatedContent(
                    targetState = query.isNotEmpty(),
                    transitionSpec = {
                        (fadeIn() + scaleIn(initialScale = 0.8f, animationSpec = EwMotion.TactilePressSpring))
                            .togetherWith(fadeOut() + scaleOut(targetScale = 0.8f))
                    },
                    label = "search_trailing_action",
                ) { hasText ->
                    if (hasText) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val clearInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onQueryChange("")
                                },
                                interactionSource = clearInteraction,
                                modifier = Modifier
                                    .ewPressScale(clearInteraction, pressedScale = 0.86f)
                                    .testTag("search_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.clear_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            val goInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .ewPressScale(goInteraction, pressedScale = 0.88f)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable(
                                        interactionSource = goInteraction,
                                        indication = null,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                            onSubmit(query)
                                        },
                                    )
                                    .testTag("search_go_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = stringResource(R.string.go_cd),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    } else {
                        val pasteInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = {
                                val clip = readClipboardText(context)
                                if (!clip.isNullOrBlank()) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onQueryChange(clip)
                                }
                            },
                            interactionSource = pasteInteraction,
                            modifier = Modifier
                                .ewPressScale(pasteInteraction, pressedScale = 0.86f)
                                .testTag("search_paste_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.paste_and_go),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Быстрые действия в минималистичных пилюлях
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
        ) {
            item {
                SearchQuickChip(
                    icon = Icons.Rounded.Add,
                    label = stringResource(R.string.new_tab),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onNewTab()
                    },
                    testTag = "quick_new_tab_chip",
                )
            }
            item {
                SearchQuickChip(
                    icon = Icons.Rounded.Tab,
                    label = "${stringResource(R.string.tabs_cd)} · $tabsCount",
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onOpenTabs()
                    },
                    testTag = "quick_tabs_chip",
                )
            }
            item {
                SearchQuickChip(
                    icon = Icons.Rounded.Bookmark,
                    label = stringResource(R.string.bookmarks_title),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onOpenBookmarks()
                    },
                    testTag = "quick_bookmarks_chip",
                )
            }
            item {
                SearchQuickChip(
                    icon = Icons.Rounded.History,
                    label = stringResource(R.string.history_title),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onOpenHistory()
                    },
                    testTag = "quick_history_chip",
                )
            }
            item {
                val themeLabel = when (themeMode) {
                    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                    ThemeMode.DARK -> stringResource(R.string.theme_dark)
                }
                SearchQuickChip(
                    icon = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    label = themeLabel,
                    animateIcon = true,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onCycleTheme()
                    },
                    testTag = "quick_theme_chip",
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Подсказки, закладки и недавние сайты
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(bottom = 6.dp),
        ) {
            if (query.isNotBlank()) {
                item(key = "direct_query") {
                    SearchSuggestionRow(
                        icon = Icons.Rounded.Search,
                        title = query.trim(),
                        subtitle = searchEngine.displayName,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            onSubmit(query)
                        },
                        testTag = "direct_search_suggestion",
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (suggestions.isNotEmpty()) {
                items(suggestions, key = { it.key }) { item ->
                    SearchSuggestionRow(
                        icon = if (item.isBookmark) Icons.Rounded.Bookmark else Icons.Rounded.Language,
                        title = item.title,
                        subtitle = item.subtitle,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSubmit(item.url)
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            } else if (query.isBlank()) {
                item(key = "empty_hint") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.empty_suggestions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchQuickChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    animateIcon: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.92f)
            .height(40.dp)
            .clip(EwShapes.Pill)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (animateIcon) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.6f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.6f))
                },
                label = "chip_icon_swap",
            ) { targetIcon ->
                Icon(
                    imageVector = targetIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
}

@Composable
private fun SearchSuggestionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.97f)
            .clip(EwShapes.Card)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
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
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun readClipboardText(context: Context): String? {
    return try {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip: ClipData = manager?.primaryClip ?: return null
        if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(context).toString().trim() else null
    } catch (_: Exception) {
        null
    }
}
