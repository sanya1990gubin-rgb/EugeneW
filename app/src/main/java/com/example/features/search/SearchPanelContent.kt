package com.example.features.search

import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Nfc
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.R
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BookmarkItem
import com.example.core.model.BrowserSettings
import com.example.core.model.HistoryItem
import com.example.core.model.UrlResolver
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.EwWaveRevealRow
import com.example.core.motion.ewPressScale
import com.example.core.security.BrowserSecurity
import com.example.core.share.LinkContextAction
import com.example.core.share.LinkHoldActionMenuCard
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
    val deviceName: String = "",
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
    currentUrl: String = "",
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
    revealProgress: Float = 1f,
    revealProgressProvider: (() -> Float)? = null,
    isRevealed: Boolean = true,
    skipTopPillWave: Boolean = false,
    onSearchPillBoundsChanged: (Rect) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onDeleteHistoryItem: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onFavoriteButtonClick: (Offset) -> Unit,
    onCopyCurrentUrl: () -> Unit = {},
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onTranslatePage: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenNearbyReceive: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    isLinkHoldMenuOpen: Boolean = false,
    linkHoldHoveredIndex: Int? = null,
    onLinkHoldMenuStart: (url: String, anchorBoundsInRoot: Rect) -> Unit = { _, _ -> },
    onLinkHoldDragPosition: (rootPosition: Offset) -> Unit = {},
    onLinkHoldRelease: (rootPosition: Offset) -> Unit = {},
    onLinkHoldMenuBoundsChanged: (List<Rect>) -> Unit = {},
    onLinkHoldActionSelected: (LinkContextAction) -> Unit = {},
    onLinkHoldMenuDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val linkCopiedMsg = stringResource(R.string.link_copied)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var searchPillBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var urlBoxOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val currentQuery by rememberUpdatedState(query)
    val currentActiveUrl by rememberUpdatedState(currentUrl)
    val currentHapticsEnabled by rememberUpdatedState(settings.hapticsEnabled)
    val currentOnLinkHoldMenuStart by rememberUpdatedState(onLinkHoldMenuStart)
    val currentOnLinkHoldDragPosition by rememberUpdatedState(onLinkHoldDragPosition)
    val currentOnLinkHoldRelease by rememberUpdatedState(onLinkHoldRelease)
    val currentIsLinkHoldMenuOpen by rememberUpdatedState(isLinkHoldMenuOpen)
    val isKeyboardOpenNow: () -> Boolean = {
        ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    }
    val currentIsKeyboardOpen by rememberUpdatedState(isKeyboardOpenNow)
    val fieldInteraction = remember { MutableInteractionSource() }
    val isFieldFocused by fieldInteraction.collectIsFocusedAsState()
    var favoriteCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var showCopyInGoSlot by remember { mutableStateOf(false) }
    var goSwipeDragY by remember { mutableFloatStateOf(0f) }
    var swapDirection by remember { mutableIntStateOf(1) } // 1 = вниз (выход вниз, вход сверху), -1 = вверх (выход вверх, вход снизу)
    LaunchedEffect(query.isEmpty()) {
        if (query.isEmpty()) {
            showCopyInGoSlot = false
            goSwipeDragY = 0f
            swapDirection = 1
        }
    }
    val tick = {
        if (settings.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val searchPillFocusScale by animateFloatAsState(
        targetValue = when {
            isLinkHoldMenuOpen -> 1.03f
            isFieldFocused -> 1.015f
            else -> 1f
        },
        animationSpec = EwMotion.SpatialSpringFloat,
        label = "search_pill_focus_scale",
    )

    val panelBackdropBlurDp by animateDpAsState(
        targetValue = if (isLinkHoldMenuOpen && !settings.lowEndDeviceMode) 12.dp else 0.dp,
        animationSpec = tween(durationMillis = 160),
        label = "search_link_menu_backdrop_blur",
    )
    val panelBackdropBlurPx = ((with(density) { panelBackdropBlurDp.toPx() } / 2f).toInt() * 2).toFloat()
    val panelBackdropBlurEffect = remember(panelBackdropBlurPx, settings.lowEndDeviceMode) {
        if (!settings.lowEndDeviceMode &&
            NaturalBlurDefaults.supportsHardwareBlur &&
            panelBackdropBlurPx >= 2f
        ) {
            android.graphics.RenderEffect.createBlurEffect(
                panelBackdropBlurPx,
                panelBackdropBlurPx,
                Shader.TileMode.CLAMP,
            ).asComposeRenderEffect()
        } else {
            null
        }
    }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (isLinkHoldMenuOpen) 0.24f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "search_link_menu_scrim_alpha",
    )

    LaunchedEffect(isLinkHoldMenuOpen) {
        if (isLinkHoldMenuOpen) {
            try {
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(isRevealed) {
        if (isRevealed && !currentIsLinkHoldMenuOpen) {
            kotlinx.coroutines.delay(130L)
            try {
                focusRequester.requestFocus()
                keyboardController?.show()
            } catch (_: Exception) {
            }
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
                    deviceName = it.deviceName,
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

    val hasHistory = history.isNotEmpty()
    val quickActions = remember(
        settingsStr,
        themeMode,
        themeStr,
        hasHistory,
        clearHistoryStr,
        isHomeTab,
        translateStr,
        downloadsStr,
        historyStr,
        tabsStr,
        newTabStr,
        bookmarksStr,
    ) {
        buildList {
            add(QuickDeckAction("settings", Icons.Rounded.Settings, settingsStr, "quick_settings_chip") {
                tick(); onOpenSettings()
            })
            add(
                QuickDeckAction(
                    key = "theme",
                    icon = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    label = themeStr,
                    testTag = "quick_theme_chip",
                ) { tick(); onCycleTheme() },
            )
            if (hasHistory) {
                add(QuickDeckAction("clear_history", Icons.Rounded.DeleteOutline, clearHistoryStr, "search_clear_history_chip") {
                    tick(); onClearHistory()
                })
            }
            if (!isHomeTab) {
                add(QuickDeckAction("translate", Icons.Rounded.Translate, translateStr, "quick_translate_chip") {
                    tick(); onTranslatePage()
                })
            }
            add(QuickDeckAction("downloads", Icons.Rounded.Download, downloadsStr, "quick_downloads_chip") {
                tick(); onOpenDownloads()
            })
            add(QuickDeckAction("history", Icons.Rounded.History, historyStr, "quick_history_chip") {
                tick(); onOpenHistory()
            })
            add(QuickDeckAction("tabs", Icons.Rounded.Tab, tabsStr, "quick_tabs_chip") {
                tick(); onOpenTabs()
            })
            add(QuickDeckAction("new_tab", Icons.Rounded.Add, newTabStr, "quick_new_tab_chip") {
                tick(); onNewTab()
            })
            add(QuickDeckAction("groups", Icons.Rounded.Group, "Группы", "quick_groups_chip") {
                tick(); onOpenGroups()
            })
            add(QuickDeckAction("nearby", Icons.Rounded.Nfc, "Рядом", "quick_nearby_share_chip") {
                tick(); onOpenNearbyReceive()
            })
            add(QuickDeckAction("bookmarks", Icons.Rounded.Bookmark, bookmarksStr, "quick_bookmarks_chip") {
                tick(); onOpenBookmarks()
            })
        }
    }

    val newTabIndex = quickActions.indexOfFirst { it.key == "new_tab" }.coerceAtLeast(0)

    val sideActionBlurEffect = NaturalBlurDefaults.rememberCardBlurEffect(3.5.dp)
    val cardBlurEnabled = LocalBlurEnabled.current &&
        !settings.lowEndDeviceMode &&
        NaturalBlurDefaults.supportsHardwareBlur &&
        sideActionBlurEffect != null

    val pagerState = rememberPagerState(
        initialPage = newTabIndex,
        pageCount = { quickActions.size },
    )

    // Гарантируем, что при каждом открытии «+» карусель мгновенно стоит на «Новая вкладка»
    // (даже если история подгрузилась чуть позже), но не мешаем пользователю, как только он начал листать.
    var userHasScrolledDeck by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .collect { inProgress ->
                if (inProgress) userHasScrolledDeck = true
            }
    }
    LaunchedEffect(newTabIndex, quickActions.size) {
        if (!userHasScrolledDeck && pagerState.currentPage != newTabIndex) {
            pagerState.scrollToPage(newTabIndex)
        }
    }

    LaunchedEffect(pagerState, settings.hapticsEnabled) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .drop(1)
            .collect {
                if (settings.hapticsEnabled && userHasScrolledDeck) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = (revealProgressProvider?.invoke() ?: revealProgress).coerceIn(0f, 1f)
                alpha = (p * 1.4f).coerceIn(0f, 1f)
            }
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .then(dragHandleModifier)
                .graphicsLayer {
                    renderEffect = panelBackdropBlurEffect
                    alpha = if (isLinkHoldMenuOpen) 0.45f else 1f
                }
                .padding(top = 2.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)),
            )
        }
        // Заголовок собирается из частиц со стороны нижней кнопки "+"
        if (isRevealed || !settings.particleAnimationsEnabled) {
            ParticleRevealText(
                text = if (isHomeTab) {
                    stringResource(R.string.new_tab_header)
                } else {
                    stringResource(R.string.search_header)
                },
                animate = settings.particleAnimationsEnabled && settings.animationsEnabled,
                triggerKey = isHomeTab,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp)
                    .graphicsLayer {
                        renderEffect = panelBackdropBlurEffect
                        alpha = if (isLinkHoldMenuOpen) 0.45f else 1f
                    }
                    .then(dragHandleModifier),
            )
        } else {
            Spacer(modifier = Modifier.height(34.dp))
        }

        // Верхняя пилюля поиска — плавно расширяется по высоте под длинный текст и ссылки
        var searchTextLineCount by remember { androidx.compose.runtime.mutableIntStateOf(1) }
        LaunchedEffect(query.isEmpty()) {
            if (query.isEmpty()) searchTextLineCount = 1
        }
        val isSearchMultiline = searchTextLineCount > 1 && query.isNotEmpty()
        val searchPillCornerDp by animateDpAsState(
            targetValue = if (isSearchMultiline) 20.dp else 24.dp,
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
            label = "search_pill_corner_morph",
        )
        val searchPillShape = RoundedCornerShape(searchPillCornerDp)
        val searchFieldVerticalPad by animateDpAsState(
            targetValue = if (isSearchMultiline) 11.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            label = "search_field_vertical_pad",
        )
        val topPillModifier = Modifier.zIndex(if (isLinkHoldMenuOpen) 25f else 1f)
        val topPillContent: @Composable () -> Unit = {
            NaturalBlurSurface(
                shape = searchPillShape,
                elevation = if (isLinkHoldMenuOpen) NaturalBlurElevation.Primary else NaturalBlurElevation.Nested,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .heightIn(min = 48.dp, max = 148.dp)
                    .animateContentSize(
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
                    )
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            val bounds = coords.boundsInRoot()
                            searchPillBoundsInRoot = bounds
                            onSearchPillBoundsChanged(bounds)
                        }
                    }
                    .graphicsLayer {
                        alpha = searchPillAlpha
                        scaleX = searchPillFocusScale
                        scaleY = searchPillFocusScale
                    }
                    .border(
                        width = 1.dp,
                        color = if (isLinkHoldMenuOpen) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                        } else {
                            Color.Transparent
                        },
                        shape = searchPillShape,
                    ),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(start = 14.dp, end = 0.dp),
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
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                urlBoxOriginInRoot = coords.boundsInRoot().topLeft
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                val targetUrl = currentQuery.ifBlank { currentActiveUrl }.trim()
                                val canOpenMenu = !currentIsKeyboardOpen() &&
                                    targetUrl.isNotBlank() &&
                                    BrowserSecurity.isSafeWebUrl(targetUrl)
                                if (!canOpenMenu) return@awaitEachGesture

                                val slop = viewConfiguration.touchSlop * 1.4f
                                var lastPos = down.position
                                var cancelled = false

                                val completedHold = withTimeoutOrNull(280L) {
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed || currentIsKeyboardOpen()) {
                                            cancelled = true
                                            break
                                        }
                                        lastPos = change.position
                                        if ((lastPos - down.position).getDistance() > slop) {
                                            cancelled = true
                                            break
                                        }
                                    }
                                    !cancelled
                                }

                                if (completedHold != null || currentIsKeyboardOpen()) {
                                    // Finger lifted/moved or keyboard opened before hold threshold: let BasicTextField handle normally.
                                    return@awaitEachGesture
                                }

                                // Hold threshold reached with keyboard closed — launch iOS-style floating link preview + menu!
                                if (currentHapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                                focusManager.clearFocus(force = true)

                                val anchor = searchPillBoundsInRoot
                                currentOnLinkHoldMenuStart(targetUrl, anchor)
                                var lastRootPos = urlBoxOriginInRoot + lastPos
                                currentOnLinkHoldDragPosition(lastRootPos)

                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null) break
                                    change.consume()
                                    lastRootPos = urlBoxOriginInRoot + change.position
                                    if (!change.pressed) {
                                        break
                                    }
                                    currentOnLinkHoldDragPosition(lastRootPos)
                                }
                                currentOnLinkHoldRelease(lastRootPos)
                            }
                        },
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
                        onValueChange = { next ->
                            if (!currentIsLinkHoldMenuOpen) {
                                // Убираем только невидимые/управляющие символы из буфера обмена, не мешая вводу пробелов
                                val hasBadChars = next.any {
                                    it == '\r' || it == '\n' || it == '\t' || it == '\u00A0' ||
                                        it == '\u200B' || it == '\u200C' || it == '\u200D' ||
                                        it == '\u2060' || it == '\uFEFF' || it.isISOControl()
                                }
                                val sanitized = if (hasBadChars) {
                                    buildString(next.length) {
                                        for (ch in next) {
                                            when {
                                                ch == '\r' || ch == '\n' || ch == '\t' || ch == '\u00A0' -> append(' ')
                                                ch == '\u200B' || ch == '\u200C' || ch == '\u200D' ||
                                                    ch == '\u2060' || ch == '\uFEFF' || ch.isISOControl() -> Unit
                                                else -> append(ch)
                                            }
                                        }
                                    }
                                } else {
                                    next
                                }
                                onQueryChange(sanitized)
                            }
                        },
                        enabled = true,
                        readOnly = isLinkHoldMenuOpen,
                        singleLine = false,
                        maxLines = 5,
                        onTextLayout = { layoutResult ->
                            searchTextLineCount = layoutResult.lineCount.coerceAtLeast(1)
                        },
                        interactionSource = fieldInteraction,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(
                            if (isLinkHoldMenuOpen) Color.Transparent else MaterialTheme.colorScheme.primary,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (!isLinkHoldMenuOpen && query.isNotBlank()) {
                                    if (settings.hapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                    onSubmit(query)
                                }
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = searchFieldVerticalPad)
                            .focusRequester(focusRequester)
                            .onFocusChanged { focusState ->
                                if (currentIsLinkHoldMenuOpen && focusState.isFocused) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                }
                            }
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-4).dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isHomeTab) {
                                val inlineFavInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) {
                                                favoriteCenterInRoot = coords.boundsInRoot().center
                                            }
                                        }
                                        .clickable(
                                            interactionSource = inlineFavInteraction,
                                            indication = null,
                                            role = Role.Button,
                                            onClick = {
                                                if (settings.hapticsEnabled) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                }
                                                keyboardController?.hide()
                                                onFavoriteButtonClick(favoriteCenterInRoot)
                                            },
                                        )
                                        .testTag("search_inline_favorite_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .ewPressScale(inlineFavInteraction, pressedScale = 0.88f)
                                            .clip(CircleShape)
                                            .background(
                                                if (isCurrentBookmarked) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = stringResource(R.string.favorites_cd),
                                            tint = if (isCurrentBookmarked) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            val clearInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(
                                        interactionSource = clearInteraction,
                                        indication = null,
                                        role = Role.Button,
                                        onClick = {
                                            tick()
                                            onQueryChange("")
                                        },
                                    )
                                    .testTag("search_clear_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .ewPressScale(clearInteraction, pressedScale = 0.88f)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.clear_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            val slotDragThresholdPx = with(density) { 12.dp.toPx() }
                            val animatedGoDragY by animateFloatAsState(
                                targetValue = goSwipeDragY.coerceIn(-22f, 22f),
                                animationSpec = EwMotion.TactilePressSpring,
                                label = "go_copy_swipe_offset",
                            )
                            val goBlurPx = with(density) { 4.dp.toPx().coerceAtLeast(1f) }
                            val goVerticalOnlyBlur = remember(goBlurPx, cardBlurEnabled) {
                                if (cardBlurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    android.graphics.RenderEffect.createBlurEffect(
                                        0.2f, // минимально по X — боковые края остаются чёткими!
                                        goBlurPx,
                                        Shader.TileMode.DECAL,
                                    ).asComposeRenderEffect()
                                } else {
                                    null
                                }
                            }
                            val goTopBottomBlurBandMask = remember {
                                Brush.verticalGradient(
                                    0.00f to Color.White,
                                    0.18f to Color.White,
                                    0.34f to Color.Transparent,
                                    0.66f to Color.Transparent,
                                    0.82f to Color.White,
                                    1.00f to Color.White,
                                )
                            }
                            val goEdgeMaskBrush = remember {
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.02f to Color.White,
                                    0.98f to Color.White,
                                    1.00f to Color.Transparent,
                                )
                            }
                            val goDragBlurAlpha = (kotlin.math.abs(animatedGoDragY) / 14f).coerceIn(0f, 0.72f)
                            val slotInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(width = 48.dp, height = 48.dp)
                                    .graphicsLayer {
                                        compositingStrategy = if (goDragBlurAlpha > 0.01f) {
                                            CompositingStrategy.Offscreen
                                        } else {
                                            CompositingStrategy.Auto
                                        }
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = goEdgeMaskBrush,
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                    .pointerInput(Unit) {
                                        val velocityTracker = VelocityTracker()
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                velocityTracker.resetTracking()
                                                goSwipeDragY = 0f
                                            },
                                            onDragEnd = {
                                                val vY = velocityTracker.calculateVelocity().y
                                                if (kotlin.math.abs(goSwipeDragY) >= slotDragThresholdPx ||
                                                    kotlin.math.abs(vY) > 220f
                                                ) {
                                                    val moveDown = if (kotlin.math.abs(vY) > 220f) {
                                                        vY > 0f
                                                    } else {
                                                        goSwipeDragY > 0f
                                                    }
                                                    swapDirection = if (moveDown) 1 else -1
                                                    tick()
                                                    showCopyInGoSlot = !showCopyInGoSlot
                                                }
                                                goSwipeDragY = 0f
                                            },
                                            onDragCancel = { goSwipeDragY = 0f },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                                goSwipeDragY += dragAmount
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = showCopyInGoSlot,
                                    contentAlignment = Alignment.Center,
                                    transitionSpec = {
                                        val dir = swapDirection
                                        val enter = slideInVertically(
                                            animationSpec = EwMotion.SheetEnterSpring,
                                        ) { height -> -dir * (height * 1.25f).toInt() } +
                                            scaleIn(
                                                initialScale = 0.62f,
                                                animationSpec = EwMotion.SpatialSpringFloat,
                                            ) +
                                            fadeIn(animationSpec = tween(durationMillis = 150))
                                        val exit = slideOutVertically(
                                            animationSpec = EwMotion.SheetEnterSpring,
                                        ) { height -> dir * (height * 1.25f).toInt() } +
                                            scaleOut(
                                                targetScale = 0.62f,
                                                animationSpec = EwMotion.SpatialSpringFloat,
                                            ) +
                                            fadeOut(animationSpec = tween(durationMillis = 120))
                                        enter.togetherWith(exit) using SizeTransform(clip = false)
                                    },
                                    label = "go_copy_circle_swap",
                                ) { isCopyMode ->
                                    val swapBlurAlpha by animateFloatAsState(
                                        targetValue = if (transition.isRunning) 0.72f else goDragBlurAlpha,
                                        animationSpec = tween(durationMillis = 110),
                                        label = "go_copy_motion_blur",
                                    )
                                    val circleIcon = if (isCopyMode) {
                                        Icons.Rounded.ContentCopy
                                    } else {
                                        Icons.AutoMirrored.Rounded.ArrowForward
                                    }
                                    val circleCd = if (isCopyMode) {
                                        stringResource(R.string.copy_link)
                                    } else {
                                        stringResource(R.string.go_cd)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer { translationY = animatedGoDragY * 0.45f }
                                            .ewPressScale(slotInteraction, pressedScale = 1.09f)
                                            .size(40.dp)
                                            .clickable(
                                                interactionSource = slotInteraction,
                                                indication = null,
                                                onClick = {
                                                    if (isCopyMode) {
                                                        val toCopy = query.ifBlank { currentUrl }
                                                        if (toCopy.isNotBlank()) {
                                                            tick()
                                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                            clipboard?.setPrimaryClip(ClipData.newPlainText("url", toCopy))
                                                            Toast.makeText(context, linkCopiedMsg, Toast.LENGTH_SHORT).show()
                                                            onCopyCurrentUrl()
                                                        }
                                                    } else {
                                                        if (settings.hapticsEnabled) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                        }
                                                        onSubmit(query)
                                                    }
                                                },
                                            )
                                            .testTag(if (isCopyMode) "search_copy_circle_button" else "search_go_button"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        // Основная чёткая кнопка — боковые стороны всегда резкие
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = circleIcon,
                                                contentDescription = circleCd,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        // Вертикальный мини-блюр строго по верхнему и нижнему краям
                                        if (goVerticalOnlyBlur != null && swapBlurAlpha > 0.02f) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .graphicsLayer {
                                                        compositingStrategy = CompositingStrategy.Offscreen
                                                        alpha = swapBlurAlpha
                                                    }
                                                    .drawWithContent {
                                                        drawContent()
                                                        drawRect(
                                                            brush = goTopBottomBlurBandMask,
                                                            blendMode = BlendMode.DstIn,
                                                        )
                                                    },
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .matchParentSize()
                                                        .graphicsLayer {
                                                            renderEffect = goVerticalOnlyBlur
                                                        }
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = circleIcon,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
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
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        if (skipTopPillWave) {
            Box(modifier = topPillModifier) {
                topPillContent()
            }
        } else {
            EwWaveRevealRow(
                bottomOrder = 2,
                animationsEnabled = settings.animationsEnabled,
                replayKey = isRevealed,
                isActive = isRevealed,
                modifier = topPillModifier,
            ) {
                topPillContent()
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = panelBackdropBlurEffect
                    },
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                // Иммерсивная стопка карточек быстрых действий на всю ширину панели с мягким растворением у краёв
                val deckEdgeFadeBrush = remember {
                    Brush.horizontalGradient(
                        0.00f to Color.Transparent,
                        0.09f to Color.White,
                        0.91f to Color.White,
                        1.00f to Color.Transparent,
                    )
                }
                EwWaveRevealRow(
                    bottomOrder = 1,
                    animationsEnabled = settings.animationsEnabled,
                    replayKey = isRevealed,
                    isActive = isRevealed,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 92.dp),
                            pageSpacing = if (settings.immersiveCardsEnabled) (-8).dp else 10.dp,
                            beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = deckEdgeFadeBrush,
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) { page ->
                val action = quickActions[page]
                val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)

                val stackScale = if (settings.immersiveCardsEnabled) {
                    (1f - absOffset * 0.14f).coerceAtLeast(0.76f)
                } else {
                    1f
                }
                val tuckX = if (settings.immersiveCardsEnabled) {
                    pageOffset * with(density) { 18.dp.toPx() }
                } else {
                    0f
                }
                val tuckY = if (settings.immersiveCardsEnabled) {
                    absOffset * with(density) { 4.dp.toPx() }
                } else {
                    0f
                }
                val tiltZ = if (settings.immersiveCardsEnabled) pageOffset * -2.8f else 0f
                val cardEdgeAlpha = (1f - (absOffset - 0.85f).coerceAtLeast(0f) * 0.72f).coerceIn(0.24f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(-absOffset)
                        .graphicsLayer {
                            scaleX = stackScale
                            scaleY = stackScale
                            translationX = tuckX
                            translationY = tuckY
                            rotationZ = tiltZ
                            alpha = cardEdgeAlpha
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    SearchDeckActionCard(
                        icon = action.icon,
                        label = action.label,
                        absOffset = absOffset,
                        blurEnabled = cardBlurEnabled,
                        sideBlurEffect = sideActionBlurEffect,
                        onClick = action.onClick,
                        testTag = action.testTag,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(quickActions.size.coerceAtMost(10)) { idx ->
                    val isActive = idx == pagerState.currentPage.coerceAtMost(9)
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
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Подсказки, закладки и недавние сайты — вылетают первыми в волне снизу вверх
        EwWaveRevealRow(
            bottomOrder = 0,
            animationsEnabled = settings.animationsEnabled,
            replayKey = isRevealed,
            isActive = isRevealed,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
            if (query.isNotBlank()) {
                item(key = "direct_query") {
                    val detectedDirectUrl = remember(query) { UrlResolver.extractDirectUrlOrNull(query) }
                    val directTitle = detectedDirectUrl ?: query.trim()
                    val directSubtitle = if (detectedDirectUrl != null) {
                        stringResource(R.string.open_site_label)
                    } else {
                        searchEngine.displayName
                    }
                    SearchSuggestionRow(
                        icon = if (detectedDirectUrl != null) Icons.Rounded.Language else Icons.Rounded.Search,
                        title = directTitle,
                        subtitle = directSubtitle,
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                            onSubmit(detectedDirectUrl ?: query)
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
                            deviceName = item.deviceName,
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

            if (isLinkHoldMenuOpen || scrimAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha))
                        .then(
                            if (isLinkHoldMenuOpen) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onLinkHoldMenuDismiss,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .testTag("link_hold_menu_backdrop"),
                )
            }

            // Frosted concentric action menu card anchored directly below the exact same URL pill
            LinkHoldActionMenuCard(
                visible = isLinkHoldMenuOpen,
                hoveredIndex = linkHoldHoveredIndex,
                hapticsEnabled = settings.hapticsEnabled,
                blurEnabled = !settings.lowEndDeviceMode,
                onMenuBoundsChanged = onLinkHoldMenuBoundsChanged,
                onActionSelected = onLinkHoldActionSelected,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .zIndex(30f),
            )
        }
    }
}

@Composable
private fun SearchDeckActionCard(
    icon: ImageVector,
    label: String,
    absOffset: Float,
    blurEnabled: Boolean,
    sideBlurEffect: RenderEffect?,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val blurAmount = absOffset.coerceIn(0f, 1f)
    val focusT = 1f - blurAmount

    val centerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val sideBg = if (blurEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val bg = lerp(sideBg, centerBg, focusT)
    val fgColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        focusT,
    )

    Box(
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
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        if (!blurEnabled || sideBlurEffect == null) {
            SearchDeckActionInnerRow(icon = icon, label = label, fgColor = fgColor)
        } else {
            if (blurAmount < 0.99f) {
                SearchDeckActionInnerRow(
                    icon = icon,
                    label = label,
                    fgColor = fgColor,
                    modifier = Modifier.graphicsLayer { alpha = (1f - blurAmount).coerceIn(0f, 1f) },
                )
            }
            if (blurAmount > 0.01f) {
                SearchDeckActionInnerRow(
                    icon = icon,
                    label = label,
                    fgColor = fgColor,
                    modifier = Modifier.graphicsLayer {
                        clip = true
                        renderEffect = sideBlurEffect
                        alpha = blurAmount
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchDeckActionInnerRow(
    icon: ImageVector,
    label: String,
    fgColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = fgColor,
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
