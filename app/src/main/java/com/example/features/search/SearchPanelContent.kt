package com.example.features.search

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BookmarkItem
import com.example.core.model.BrowserSettings
import com.example.core.model.HistoryItem
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.features.library.SwipeToDeleteHistoryRow
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.absoluteValue

private data class SuggestionRow(
    val key: String,
    val historyId: Long?,
    val title: String,
    val subtitle: String,
    val url: String,
    val isBookmark: Boolean,
)

private data class QuickDeckAction(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val testTag: String,
    val onClick: () -> Unit,
)

/**
 * Содержимое панели поиска и новой вкладки внутри единого [com.example.features.dock.MorphingDock]:
 * - Анимация сборки заголовка из частиц со стороны нижней кнопки.
 * - Кнопка избранного на месте кнопки вставки (с передачей координат для волны и перелёта).
 * - Объёмная горизонтальная стопка карточек-действий под строкой поиска (как у вкладок).
 * - Кнопка очистки всей истории и смахивание любого отдельного запроса в сторону.
 */
@Composable
fun SearchPanelContent(
    query: String,
    isHomeTab: Boolean,
    isCurrentBookmarked: Boolean,
    isCurrentTranslated: Boolean,
    tabsCount: Int,
    history: List<HistoryItem>,
    bookmarks: List<BookmarkItem>,
    searchEngine: SearchEngine,
    themeMode: ThemeMode,
    settings: BrowserSettings,
    dragHandleModifier: Modifier,
    searchPillAlpha: Float = 1f,
    onSearchPillBoundsChanged: (Rect) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onFavoriteButtonClick: (Offset) -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onTranslatePage: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val fieldInteraction = remember { MutableInteractionSource() }
    val isFieldFocused by fieldInteraction.collectIsFocusedAsState()
    var favoriteCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    val tick = {
        if (settings.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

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
                    historyId = null,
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
                    historyId = it.id,
                    title = it.title.ifBlank { it.displayDomain },
                    subtitle = it.displayDomain,
                    url = it.url,
                    isBookmark = false,
                )
            }
        bookmarkRows + historyRows
    }

    val newTabStr = stringResource(R.string.new_tab)
    val tabsStr = "${stringResource(R.string.tabs_cd)} · $tabsCount"
    val bookmarksStr = stringResource(R.string.bookmarks_title)
    val historyStr = stringResource(R.string.history_title)
    val downloadsStr = stringResource(R.string.downloads_title)
    val translateStr = if (isCurrentTranslated) {
        stringResource(R.string.translate_original)
    } else {
        stringResource(R.string.translate_title)
    }
    val clearHistoryStr = stringResource(R.string.clear_history)
    val settingsStr = stringResource(R.string.settings_title)
    val themeStr = when (themeMode) {
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
    }

    val quickActions = buildList {
        add(QuickDeckAction("new_tab", Icons.Rounded.Add, newTabStr, "quick_new_tab_chip") {
            tick(); onNewTab()
        })
        add(QuickDeckAction("tabs", Icons.Rounded.Tab, tabsStr, "quick_tabs_chip") {
            tick(); onOpenTabs()
        })
        add(QuickDeckAction("bookmarks", Icons.Rounded.Bookmark, bookmarksStr, "quick_bookmarks_chip") {
            tick(); onOpenBookmarks()
        })
        add(QuickDeckAction("history", Icons.Rounded.History, historyStr, "quick_history_chip") {
            tick(); onOpenHistory()
        })
        add(QuickDeckAction("downloads", Icons.Rounded.Download, downloadsStr, "quick_downloads_chip") {
            tick(); onOpenDownloads()
        })
        if (!isHomeTab) {
            add(QuickDeckAction("translate", Icons.Rounded.Translate, translateStr, "quick_translate_chip") {
                tick(); onTranslatePage()
            })
        }
        if (history.isNotEmpty()) {
            add(QuickDeckAction("clear_history", Icons.Rounded.DeleteOutline, clearHistoryStr, "search_clear_history_chip") {
                tick(); onClearHistory()
            })
        }
        add(
            QuickDeckAction(
                key = "theme",
                icon = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                label = themeStr,
                testTag = "quick_theme_chip",
            ) { tick(); onCycleTheme() },
        )
        add(QuickDeckAction("settings", Icons.Rounded.Settings, settingsStr, "quick_settings_chip") {
            tick(); onOpenSettings()
        })
    }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { quickActions.size },
    )

    LaunchedEffect(pagerState, settings.hapticsEnabled) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect {
                if (settings.hapticsEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        // Заголовок собирается из частиц со стороны нижней кнопки "+"
        ParticleRevealText(
            text = if (isHomeTab) {
                stringResource(R.string.new_tab_header)
            } else {
                stringResource(R.string.search_header)
            },
            animate = settings.particleAnimationsEnabled,
            triggerKey = isHomeTab,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .then(dragHandleModifier),
        )

        // Верхняя пилюля поиска (+ кнопка избранного на месте кнопки вставки)
        NaturalBlurSurface(
            shape = EwShapes.Pill,
            elevation = NaturalBlurElevation.Nested,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onSearchPillBoundsChanged(coords.boundsInRoot())
                    }
                }
                .graphicsLayer {
                    alpha = searchPillAlpha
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
                                    if (settings.hapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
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
                                    tick()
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
                                            if (settings.hapticsEnabled) {
                                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                            }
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
                        // Кнопка избранного на месте кнопки "Вставить"
                        val favInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = {
                                if (settings.hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                                keyboardController?.hide()
                                onFavoriteButtonClick(favoriteCenterInRoot)
                            },
                            interactionSource = favInteraction,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        favoriteCenterInRoot = coords.boundsInRoot().center
                                    }
                                }
                                .ewPressScale(favInteraction, pressedScale = 0.84f)
                                .testTag("search_favorite_button"),
                        ) {
                            AnimatedContent(
                                targetState = isCurrentBookmarked,
                                transitionSpec = {
                                    (fadeIn() + scaleIn(initialScale = 0.65f))
                                        .togetherWith(fadeOut() + scaleOut(targetScale = 0.65f))
                                },
                                label = "search_fav_icon",
                            ) { bookmarked ->
                                Icon(
                                    imageVector = if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = stringResource(R.string.favorites_cd),
                                    tint = if (bookmarked) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Иммерсивная стопка карточек быстрых действий (такое же пролистывание, как во вкладках)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 82.dp),
                pageSpacing = if (settings.immersiveCardsEnabled) (-10).dp else 8.dp,
                beyondViewportPageCount = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) { page ->
                val action = quickActions[page]
                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)

                val stackScale = if (settings.immersiveCardsEnabled) {
                    (1f - absOffset * 0.14f).coerceAtLeast(0.76f)
                } else {
                    1f
                }
                val stackAlpha = if (settings.immersiveCardsEnabled) {
                    (1f - absOffset * 0.28f).coerceAtLeast(0.36f)
                } else {
                    1f
                }
                val tuckX = if (settings.immersiveCardsEnabled) {
                    pageOffset * with(density) { 18.dp.toPx() }
                } else {
                    0f
                }
                val tuckY = if (settings.immersiveCardsEnabled) {
                    absOffset * with(density) { 5.dp.toPx() }
                } else {
                    0f
                }
                val tiltZ = if (settings.immersiveCardsEnabled) pageOffset * -3.5f else 0f
                val tiltY = if (settings.immersiveCardsEnabled) pageOffset * 9f else 0f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(-absOffset)
                        .graphicsLayer {
                            cameraDistance = 12f * density.density
                            scaleX = stackScale
                            scaleY = stackScale
                            alpha = stackAlpha
                            translationX = tuckX
                            translationY = tuckY
                            rotationZ = tiltZ
                            rotationY = tiltY
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    SearchDeckActionCard(
                        icon = action.icon,
                        label = action.label,
                        isFocused = absOffset < 0.35f,
                        onClick = action.onClick,
                        testTag = action.testTag,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(quickActions.size.coerceAtMost(9)) { idx ->
                    val isActive = idx == pagerState.currentPage.coerceAtMost(8)
                    val dotWidth by animateDpAsState(
                        targetValue = if (isActive) 16.dp else 5.dp,
                        animationSpec = EwMotion.SpatialSpringDp,
                        label = "search_deck_dot_w",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                        },
                        label = "search_deck_dot_c",
                    )
                    Box(
                        modifier = Modifier
                            .width(dotWidth.coerceAtLeast(1.dp))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Подсказки, закладки и недавние сайты (любой запрос из истории можно смахнуть в сторону)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 6.dp),
        ) {
            if (query.isNotBlank()) {
                item(key = "direct_query") {
                    SearchSuggestionRow(
                        icon = Icons.Rounded.Search,
                        title = query.trim(),
                        subtitle = searchEngine.displayName,
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            onSubmit(query)
                        },
                        testTag = "direct_search_suggestion",
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            if (suggestions.isNotEmpty()) {
                items(suggestions, key = { it.key }) { item ->
                    if (item.historyId != null) {
                        SwipeToDeleteHistoryRow(
                            icon = Icons.Rounded.Language,
                            title = item.title,
                            subtitle = item.subtitle,
                            onClick = {
                                tick()
                                onSubmit(item.url)
                            },
                            onSwipeDelete = {
                                tick()
                                onDeleteHistoryItem(item.historyId)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    } else {
                        SearchSuggestionRow(
                            icon = Icons.Rounded.Bookmark,
                            title = item.title,
                            subtitle = item.subtitle,
                            onClick = {
                                tick()
                                onSubmit(item.url)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            } else if (query.isBlank()) {
                item(key = "empty_hint") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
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
private fun SearchDeckActionCard(
    icon: ImageVector,
    label: String,
    isFocused: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        },
        label = "search_deck_card_bg",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.94f)
            .height(46.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isFocused) 0.96f else 0.72f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isFocused) 0.96f else 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
