package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay

/**
 * Полностью перерисованный монохромный интерфейс Google Search в стиле EugeneW:
 * сохраняет все реальные ссылки, вкладки (Все, Картинки, Видео, Новости, Карты, Покупки),
 * фильтры по времени, карточки ответов, быстрые ссылки сайтов, похожие запросы,
 * сетку картинок, пагинацию и служебные ссылки Google.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoogleRedesignOverlay(
    currentUrl: String,
    isLoading: Boolean,
    isExtracting: Boolean,
    pageData: GoogleSearchPageData?,
    hapticsEnabled: Boolean,
    onNavigateUrl: (String) -> Unit,
    onEditQuery: (String) -> Unit,
    onRefresh: () -> Unit,
    onShowOriginalWeb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val origin = remember(currentUrl) { GoogleSearchUrlHelper.extractOrigin(currentUrl) }
    val isHomepage = remember(currentUrl, pageData) {
        GoogleSearchUrlHelper.isGoogleHomepageUrl(currentUrl) && (pageData == null || pageData.query.isBlank())
    }
    val urlQuery = remember(currentUrl) { GoogleSearchUrlHelper.extractQuery(currentUrl) }
    val activeTab = remember(currentUrl, pageData) {
        pageData?.tab ?: GoogleSearchUrlHelper.extractTab(currentUrl)
    }
    val activeTimeFilter = remember(currentUrl) { GoogleSearchUrlHelper.extractTimeFilter(currentUrl) }
    val activeImageSize = remember(currentUrl) { GoogleSearchUrlHelper.extractImageSizeFilter(currentUrl) }
    val activeImageType = remember(currentUrl) { GoogleSearchUrlHelper.extractImageTypeFilter(currentUrl) }
    val activeImageColor = remember(currentUrl) { GoogleSearchUrlHelper.extractImageColorFilter(currentUrl) }
    val activeLanguage = remember(currentUrl) { GoogleSearchUrlHelper.extractLanguageFilter(currentUrl) }
    val activeSafeSearch = remember(currentUrl) { GoogleSearchUrlHelper.extractSafeSearch(currentUrl) }
    val activeVerbatim = remember(currentUrl) { GoogleSearchUrlHelper.extractVerbatim(currentUrl) }
    val hasAnyFilterActive = activeTimeFilter != GoogleTimeFilter.ANY ||
        activeLanguage != GoogleLanguageFilter.ANY ||
        activeSafeSearch ||
        activeVerbatim ||
        (activeTab == GoogleSearchTab.IMAGES && (
            activeImageSize != GoogleImageSizeFilter.ANY ||
                activeImageType != GoogleImageTypeFilter.ANY ||
                activeImageColor != GoogleImageColorFilter.ANY
            ))

    var searchText by remember(urlQuery) { mutableStateOf(urlQuery) }
    var showFilters by remember { mutableStateOf(false) }
    var showServicesMenu by remember { mutableStateOf(false) }
    var actionMenuTarget by remember { mutableStateOf<GoogleActionMenuTarget?>(null) }
    var viewerImages by remember { mutableStateOf<List<GoogleImageResult>>(emptyList()) }
    var viewerInitialIndex by remember { mutableStateOf<Int?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(2000L)
            feedbackMessage = null
        }
    }

    val submitQuery: (
        String,
        GoogleSearchTab,
        Int,
        GoogleTimeFilter,
        GoogleImageSizeFilter,
        GoogleImageTypeFilter,
        GoogleImageColorFilter,
        GoogleLanguageFilter,
        Boolean,
        Boolean,
    ) -> Unit = { q, tab, start, timeF, imgSize, imgType, imgColor, lang, safe, verb ->
        val target = GoogleSearchUrlHelper.buildGoogleUrl(
            baseOrigin = origin,
            query = q,
            tab = tab,
            start = start,
            timeFilter = timeF,
            imageSize = imgSize,
            imageType = imgType,
            imageColor = imgColor,
            language = lang,
            safeSearch = safe,
            verbatim = verb,
        )
        onNavigateUrl(target)
    }

    val navigateCurrentFilters: (String, GoogleSearchTab, Int) -> Unit = { q, tab, start ->
        submitQuery(
            q,
            tab,
            start,
            activeTimeFilter,
            activeImageSize,
            activeImageType,
            activeImageColor,
            activeLanguage,
            activeSafeSearch,
            activeVerbatim,
        )
    }

    val bgTouchSink = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = bgTouchSink,
                indication = null,
                onClick = {},
            )
            .testTag("google_redesign_overlay"),
    ) {
        if (isHomepage) {
            GoogleMonochromeHomeView(
                origin = origin,
                onEditQuery = {
                    tick()
                    onEditQuery("")
                },
                onOpenTab = { tab ->
                    tick()
                    val q = searchText.trim()
                    if (q.isNotBlank()) {
                        navigateCurrentFilters(q, tab, 0)
                    } else {
                        val fallback = when (tab) {
                            GoogleSearchTab.IMAGES -> "$origin/imghp"
                            GoogleSearchTab.VIDEOS -> "$origin/videohp"
                            GoogleSearchTab.NEWS -> "https://news.google.com/"
                            GoogleSearchTab.MAPS -> "https://maps.google.com/"
                            GoogleSearchTab.SHOPPING -> "$origin/shopping"
                            GoogleSearchTab.ALL -> "$origin/"
                        }
                        onNavigateUrl(fallback)
                    }
                },
                onNavigateUrl = { url ->
                    tick()
                    onNavigateUrl(url)
                },
                onOpenServicesMenu = {
                    tick()
                    showServicesMenu = true
                },
                onShowOriginal = {
                    tick()
                    onShowOriginalWeb()
                },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // Верхняя закреплённая панель: одна строка (лого, активный запрос, фильтры, меню)
                // Ввод и редактирование выполняются в основной полосе поиска внизу — без дублирования!
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                        .padding(top = 8.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 780.dp)
                                .padding(horizontal = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Кнопка Google (на главную Google)
                                val brandInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(44.dp)
                                        .ewPressScale(brandInteraction, pressedScale = 0.88f)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface)
                                        .clickable(
                                            interactionSource = brandInteraction,
                                            indication = null,
                                            onClick = {
                                                tick()
                                                onNavigateUrl("$origin/")
                                            },
                                        )
                                        .testTag("google_brand_home_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "G",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            fontSize = 19.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.surface,
                                    )
                                }

                                // Компактная подкладка с текущим запросом (по нажатию открывает основную полосу поиска)
                                val queryChipInteraction = remember { MutableInteractionSource() }
                                val displayQuery = urlQuery.ifBlank { pageData?.query.orEmpty() }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(44.dp)
                                        .ewPressScale(queryChipInteraction, pressedScale = 0.96f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(16.dp),
                                        )
                                        .clickable(
                                            interactionSource = queryChipInteraction,
                                            indication = null,
                                            onClick = {
                                                tick()
                                                onEditQuery(displayQuery)
                                            },
                                        )
                                        .padding(horizontal = 14.dp)
                                        .testTag("google_query_chip"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = displayQuery.ifBlank { "Google" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                // Подменю фильтров
                                val filterInteraction = remember { MutableInteractionSource() }
                                Box(contentAlignment = Alignment.TopEnd) {
                                    IconButton(
                                        onClick = {
                                            tick()
                                            showFilters = !showFilters
                                        },
                                        interactionSource = filterInteraction,
                                        modifier = Modifier
                                            .ewPressScale(filterInteraction, pressedScale = 0.88f)
                                            .clip(CircleShape)
                                            .background(
                                                if (showFilters || hasAnyFilterActive) {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                                } else {
                                                    Color.Transparent
                                                },
                                            )
                                            .testTag("google_filters_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Фильтры поиска",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    if (hasAnyFilterActive) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 10.dp, end = 10.dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.onSurface),
                                        )
                                    }
                                }

                                // Подменю сервисов и настроек Google
                                val menuInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = {
                                        tick()
                                        showServicesMenu = true
                                    },
                                    interactionSource = menuInteraction,
                                    modifier = Modifier
                                        .ewPressScale(menuInteraction, pressedScale = 0.88f)
                                        .clip(CircleShape)
                                        .background(
                                            if (showServicesMenu) {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .testTag("google_services_menu_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Apps,
                                        contentDescription = "Меню и сервисы Google",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Вкладки категорий Google: Все, Картинки, Видео, Новости, Карты, Покупки
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GoogleSearchTab.entries.forEach { tab ->
                                    val selected = tab == activeTab
                                    val tabBg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                        },
                                        animationSpec = EwMotion.enterTween(180),
                                        label = "google_tab_bg_${tab.name}",
                                    )
                                    val tabFg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        animationSpec = EwMotion.enterTween(180),
                                        label = "google_tab_fg_${tab.name}",
                                    )
                                    val interaction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .ewPressScale(interaction, pressedScale = 0.92f)
                                            .height(36.dp)
                                            .clip(EwShapes.Pill)
                                            .background(tabBg)
                                            .clickable(
                                                interactionSource = interaction,
                                                indication = null,
                                                onClick = {
                                                    tick()
                                                    navigateCurrentFilters(
                                                        searchText.ifBlank { urlQuery },
                                                        tab,
                                                        0,
                                                    )
                                                },
                                            )
                                            .padding(horizontal = 14.dp)
                                            .testTag("google_tab_${tab.name.lowercase()}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = tabFg,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            // Выдвигающееся подменю фильтров (время, язык, точно, безопасный, фильтры фото)
                            AnimatedVisibility(
                                visible = showFilters,
                                enter = fadeIn(EwMotion.enterTween(150)) + expandVertically(),
                                exit = fadeOut(EwMotion.exitTween(110)) + shrinkVertically(),
                            ) {
                                GoogleFilterSubmenuStrip(
                                    activeTab = activeTab,
                                    timeFilter = activeTimeFilter,
                                    languageFilter = activeLanguage,
                                    imageSizeFilter = activeImageSize,
                                    imageTypeFilter = activeImageType,
                                    imageColorFilter = activeImageColor,
                                    safeSearch = activeSafeSearch,
                                    verbatim = activeVerbatim,
                                    hasAnyFilter = hasAnyFilterActive,
                                    onTimeChange = { nextTime ->
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            nextTime,
                                            activeImageSize,
                                            activeImageType,
                                            activeImageColor,
                                            activeLanguage,
                                            activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onLanguageChange = { nextLang ->
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            activeImageSize,
                                            activeImageType,
                                            activeImageColor,
                                            nextLang,
                                            activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onImageSizeChange = { nextSize ->
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            nextSize,
                                            activeImageType,
                                            activeImageColor,
                                            activeLanguage,
                                            activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onImageTypeChange = { nextType ->
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            activeImageSize,
                                            nextType,
                                            activeImageColor,
                                            activeLanguage,
                                            activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onImageColorChange = { nextColor ->
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            activeImageSize,
                                            activeImageType,
                                            nextColor,
                                            activeLanguage,
                                            activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onToggleSafeSearch = {
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            activeImageSize,
                                            activeImageType,
                                            activeImageColor,
                                            activeLanguage,
                                            !activeSafeSearch,
                                            activeVerbatim,
                                        )
                                    },
                                    onToggleVerbatim = {
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            activeTimeFilter,
                                            activeImageSize,
                                            activeImageType,
                                            activeImageColor,
                                            activeLanguage,
                                            activeSafeSearch,
                                            !activeVerbatim,
                                        )
                                    },
                                    onResetAll = {
                                        tick()
                                        submitQuery(
                                            searchText.ifBlank { urlQuery },
                                            activeTab,
                                            0,
                                            GoogleTimeFilter.ANY,
                                            GoogleImageSizeFilter.ANY,
                                            GoogleImageTypeFilter.ANY,
                                            GoogleImageColorFilter.ANY,
                                            GoogleLanguageFilter.ANY,
                                            false,
                                            false,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }

                // Основной список результатов
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val imgCols = when {
                        maxWidth >= 700.dp -> 4
                        maxWidth >= 500.dp -> 3
                        else -> 2
                    }
                    val showSkeleton = (isLoading || isExtracting) &&
                        (pageData == null || (pageData.results.isEmpty() && pageData.images.isEmpty()))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 780.dp),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (showSkeleton) {
                            itemsIndexed(List(5) { it }) { index, _ ->
                                GoogleResultSkeletonCard(phaseSeed = index * 0.2f)
                            }
                        } else if (pageData == null || !pageData.hasAnyContent) {
                            item {
                                val explicitEmpty = pageData?.isExplicitNoResults == true
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (explicitEmpty) {
                                                "По запросу ничего не найдено"
                                            } else {
                                                "Не удалось разобрать страницу Google"
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (explicitEmpty) {
                                                "Попробуйте упростить запрос или проверить написание."
                                            } else {
                                                "Google мог показать особую карточку, проверку или ещё не догрузил выдачу."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GoogleMonoActionButton(
                                                icon = Icons.Rounded.Refresh,
                                                label = "Обновить",
                                                filled = false,
                                                testTag = "google_retry_extract",
                                                onClick = {
                                                    tick()
                                                    onRefresh()
                                                },
                                            )
                                            GoogleMonoActionButton(
                                                icon = Icons.Rounded.OpenInBrowser,
                                                label = "Обычный Google",
                                                filled = true,
                                                testTag = "google_fallback_original",
                                                onClick = {
                                                    tick()
                                                    onShowOriginalWeb()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            if (pageData.statsText.isNotBlank()) {
                                item {
                                    Text(
                                        text = pageData.statsText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }

                            // Карточка знаний / быстрый ответ Google (с миниатюрой, если есть)
                            pageData.knowledgeCard?.let { kp ->
                                item {
                                    val kpThumb = if (kp.imageUrl.isNotBlank()) {
                                        rememberGoogleImageBitmap(kp.imageUrl)
                                    } else {
                                        null
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                shape = RoundedCornerShape(24.dp),
                                            )
                                            .clickable(enabled = kp.sourceUrl.isNotBlank()) {
                                                tick()
                                                onNavigateUrl(kp.sourceUrl)
                                            }
                                            .testTag("google_knowledge_card"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                // Подкладка под заголовок карточки
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.085f))
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                ) {
                                                    Text(
                                                        text = kp.title,
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                                if (kp.subtitle.isNotBlank()) {
                                                    // Подкладка под подзаголовок
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
                                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                                    ) {
                                                        Text(
                                                            text = kp.subtitle,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                                if (kp.description.isNotBlank()) {
                                                    // Подкладка под описание
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
                                                            .border(
                                                                width = 1.dp,
                                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                                                shape = RoundedCornerShape(14.dp),
                                                            )
                                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    ) {
                                                        Text(
                                                            text = kp.description,
                                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                                            maxLines = 6,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                                if (kp.sourceUrl.isNotBlank()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                                    ) {
                                                        Text(
                                                            text = GoogleSearchUrlHelper.formatDomainFromUrl(kp.sourceUrl),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                            if (kpThumb != null) {
                                                val kpImgInteraction = remember { MutableInteractionSource() }
                                                Image(
                                                    bitmap = kpThumb,
                                                    contentDescription = kp.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(88.dp)
                                                        .ewPressScale(kpImgInteraction, pressedScale = 0.93f)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                        .clickable(
                                                            interactionSource = kpImgInteraction,
                                                            indication = null,
                                                            onClick = {
                                                                tick()
                                                                val kpItem = GoogleImageResult(
                                                                    title = kp.title,
                                                                    imageUrl = kp.imageUrl,
                                                                    sourceUrl = kp.sourceUrl.ifBlank { currentUrl },
                                                                    sourceDomain = GoogleSearchUrlHelper.formatDomainFromUrl(
                                                                        kp.sourceUrl.ifBlank { currentUrl },
                                                                    ),
                                                                )
                                                                viewerImages = listOf(kpItem) + pageData.images.filter {
                                                                    it.imageUrl != kp.imageUrl
                                                                }
                                                                viewerInitialIndex = 0
                                                            },
                                                        )
                                                        .testTag("google_knowledge_card_image"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Компактная лента фотографий на вкладке «Все»
                            if (activeTab == GoogleSearchTab.ALL && pageData.images.isNotEmpty()) {
                                item(key = "google_photo_strip_block") {
                                    GooglePhotoStripSection(
                                        images = pageData.images,
                                        onPhotoClick = { idx ->
                                            tick()
                                            viewerImages = pageData.images
                                            viewerInitialIndex = idx
                                        },
                                        onShowAllPhotos = {
                                            tick()
                                            navigateCurrentFilters(
                                                searchText.ifBlank { pageData.query.ifBlank { urlQuery } },
                                                GoogleSearchTab.IMAGES,
                                                0,
                                            )
                                        },
                                    )
                                }
                            }

                            // Сетка картинок на вкладке «Картинки»
                            if (activeTab == GoogleSearchTab.IMAGES) {
                                if (pageData.images.isNotEmpty()) {
                                    val rows = pageData.images.chunked(imgCols)
                                    itemsIndexed(rows) { rowIndex, rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowItems.forEachIndexed { colIndex, imgItem ->
                                                val flatIndex = rowIndex * imgCols + colIndex
                                                GoogleImageTile(
                                                    item = imgItem,
                                                    testTag = "google_image_tile_$flatIndex",
                                                    onClick = {
                                                        tick()
                                                        viewerImages = pageData.images
                                                        viewerInitialIndex = flatIndex
                                                    },
                                                    onMoreClick = {
                                                        tick()
                                                        actionMenuTarget = GoogleActionMenuTarget.ImageResult(
                                                            item = imgItem,
                                                            index = flatIndex,
                                                        )
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat(imgCols - rowItems.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                } else {
                                    item {
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(20.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Image,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                                Text(
                                                    text = "Фотографии пока не найдены",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    GoogleMonoActionButton(
                                                        icon = Icons.Rounded.Refresh,
                                                        label = "Обновить",
                                                        filled = false,
                                                        testTag = "google_images_retry",
                                                        onClick = {
                                                            tick()
                                                            onRefresh()
                                                        },
                                                    )
                                                    GoogleMonoActionButton(
                                                        icon = Icons.Rounded.OpenInBrowser,
                                                        label = "Обычный Google",
                                                        filled = true,
                                                        testTag = "google_images_fallback_original",
                                                        onClick = {
                                                            tick()
                                                            onShowOriginalWeb()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Обычные результаты поиска со всеми ссылками, sitelinks и подменю действий
                            itemsIndexed(
                                items = pageData.results,
                                key = { idx, item -> "${item.url}_$idx" },
                            ) { index, result ->
                                GoogleResultCard(
                                    result = result,
                                    testTag = "google_result_$index",
                                    onOpenUrl = { url ->
                                        tick()
                                        onNavigateUrl(url)
                                    },
                                    onMoreClick = {
                                        tick()
                                        actionMenuTarget = GoogleActionMenuTarget.WebResult(result)
                                    },
                                )
                            }

                            // Похожие запросы
                            if (pageData.relatedQueries.isNotEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Похожие запросы",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            pageData.relatedQueries.forEach { rel ->
                                                val interaction = remember { MutableInteractionSource() }
                                                Row(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .ewPressScale(interaction, pressedScale = 0.94f)
                                                        .clip(EwShapes.Pill)
                                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                        .border(
                                                            width = 1.dp,
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                            shape = EwShapes.Pill,
                                                        )
                                                        .clickable(
                                                            interactionSource = interaction,
                                                            indication = null,
                                                            onClick = {
                                                                tick()
                                                                searchText = rel
                                                                navigateCurrentFilters(rel, activeTab, 0)
                                                            },
                                                        )
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Search,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                    Text(
                                                        text = rel,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Пагинация: Предыдущая / номер страницы / Следующая
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (pageData.hasPrev) {
                                        GoogleMonoActionButton(
                                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                            label = "Назад",
                                            filled = false,
                                            testTag = "google_page_prev",
                                            onClick = {
                                                tick()
                                                val target = pageData.prevUrl.ifBlank {
                                                    GoogleSearchUrlHelper.buildGoogleUrl(
                                                        baseOrigin = origin,
                                                        query = pageData.query,
                                                        tab = activeTab,
                                                        start = ((pageData.currentPage - 2).coerceAtLeast(0)) * 10,
                                                        timeFilter = activeTimeFilter,
                                                        imageSize = activeImageSize,
                                                        imageType = activeImageType,
                                                        imageColor = activeImageColor,
                                                        language = activeLanguage,
                                                        safeSearch = activeSafeSearch,
                                                        verbatim = activeVerbatim,
                                                    )
                                                }
                                                onNavigateUrl(target)
                                            },
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = pageData.currentPage.toString(),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.surface,
                                        )
                                    }

                                    if (pageData.hasNext) {
                                        Spacer(modifier = Modifier.width(10.dp))
                                        GoogleMonoActionButton(
                                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                            label = "Дальше",
                                            filled = true,
                                            testTag = "google_page_next",
                                            onClick = {
                                                tick()
                                                val target = pageData.nextUrl.ifBlank {
                                                    GoogleSearchUrlHelper.buildGoogleUrl(
                                                        baseOrigin = origin,
                                                        query = pageData.query,
                                                        tab = activeTab,
                                                        start = pageData.currentPage * 10,
                                                        timeFilter = activeTimeFilter,
                                                        imageSize = activeImageSize,
                                                        imageType = activeImageType,
                                                        imageColor = activeImageColor,
                                                        language = activeLanguage,
                                                        safeSearch = activeSafeSearch,
                                                        verbatim = activeVerbatim,
                                                    )
                                                }
                                                onNavigateUrl(target)
                                            },
                                        )
                                    }
                                }
                            }

                            // Подвал со всеми ссылками Google
                            item {
                                GoogleFooterLinks(
                                    origin = origin,
                                    onNavigateUrl = { url ->
                                        tick()
                                        onNavigateUrl(url)
                                    },
                                    onShowOriginal = {
                                        tick()
                                        onShowOriginalWeb()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Подменю сервисов и настроек Google
        GoogleServicesSubmenuOverlay(
            visible = showServicesMenu,
            origin = origin,
            currentUrl = currentUrl,
            onNavigateUrl = { url ->
                tick()
                onNavigateUrl(url)
            },
            onCopySearchUrl = {
                tick()
                copyToClipboard(context, "Ссылка поиска Google", currentUrl)
                feedbackMessage = "Ссылка скопирована"
            },
            onRefresh = {
                tick()
                onRefresh()
            },
            onShowOriginalWeb = {
                tick()
                onShowOriginalWeb()
            },
            onDismiss = { showServicesMenu = false },
        )

        // Контекстное подменю результата или фотографии
        GoogleResultActionSubmenu(
            target = actionMenuTarget,
            currentQuery = pageData?.query?.ifBlank { urlQuery } ?: urlQuery,
            pageUrl = currentUrl,
            onOpenUrl = { url ->
                tick()
                onNavigateUrl(url)
            },
            onSearchOnSite = { siteQuery ->
                tick()
                searchText = siteQuery
                navigateCurrentFilters(siteQuery, GoogleSearchTab.ALL, 0)
            },
            onOpenPhotoViewer = { idx ->
                tick()
                val imgs = pageData?.images.orEmpty()
                if (imgs.isNotEmpty()) {
                    viewerImages = imgs
                    viewerInitialIndex = idx.coerceIn(0, imgs.lastIndex)
                }
            },
            onFeedback = { msg -> feedbackMessage = msg },
            onDismiss = { actionMenuTarget = null },
        )

        // Полноэкранный просмотрщик фотографий
        val activeViewerIndex = viewerInitialIndex
        if (activeViewerIndex != null && viewerImages.isNotEmpty()) {
            GooglePhotoViewerOverlay(
                images = viewerImages,
                initialIndex = activeViewerIndex,
                pageUrl = currentUrl,
                hapticsEnabled = hapticsEnabled,
                onOpenUrl = { url ->
                    tick()
                    onNavigateUrl(url)
                },
                onDismiss = { viewerInitialIndex = null },
            )
        }

        // Монохромное уведомление (скопировано / сохранено)
        AnimatedVisibility(
            visible = feedbackMessage != null && viewerInitialIndex == null,
            enter = fadeIn(EwMotion.enterTween(160)) + slideInVertically { it / 2 },
            exit = fadeOut(EwMotion.exitTween(130)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 96.dp),
        ) {
            Surface(
                shape = EwShapes.Pill,
                color = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = feedbackMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.surface,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoogleMonochromeHomeView(
    origin: String,
    onEditQuery: () -> Unit,
    onOpenTab: (GoogleSearchTab) -> Unit,
    onNavigateUrl: (String) -> Unit,
    onOpenServicesMenu: () -> Unit,
    onShowOriginal: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        val homeMenuInteraction = remember { MutableInteractionSource() }
        IconButton(
            onClick = onOpenServicesMenu,
            interactionSource = homeMenuInteraction,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .ewPressScale(homeMenuInteraction, pressedScale = 0.88f)
                .testTag("google_home_services_menu_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = "Меню и сервисы Google",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = "Google",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoogleMonoActionButton(
                    icon = Icons.Rounded.Search,
                    label = "Поиск в Google",
                    filled = true,
                    testTag = "google_home_search_button",
                    onClick = onEditQuery,
                )
                GoogleMonoActionButton(
                    icon = Icons.Rounded.OpenInBrowser,
                    label = "Обычный вид",
                    filled = false,
                    testTag = "google_home_original_button",
                    onClick = onShowOriginal,
                )
            }

            // Категории поиска
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                listOf(
                    GoogleSearchTab.IMAGES,
                    GoogleSearchTab.VIDEOS,
                    GoogleSearchTab.NEWS,
                    GoogleSearchTab.MAPS,
                    GoogleSearchTab.SHOPPING,
                ).forEach { tab ->
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .ewPressScale(interaction, pressedScale = 0.93f)
                            .height(38.dp)
                            .clip(EwShapes.Pill)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onOpenTab(tab) },
                            )
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Все сервисы Google в монохромной сетке
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 4,
            ) {
                GOOGLE_SERVICE_SHORTCUTS.forEach { shortcut ->
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .width(72.dp)
                            .minimumInteractiveComponentSize()
                            .ewPressScale(interaction, pressedScale = 0.90f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onNavigateUrl(shortcut.url) },
                            )
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = shortcut.icon,
                                contentDescription = shortcut.label,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = shortcut.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            GoogleFooterLinks(
                origin = origin,
                onNavigateUrl = onNavigateUrl,
                onShowOriginal = onShowOriginal,
            )
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoogleResultCard(
    result: GoogleSearchResult,
    testTag: String,
    onOpenUrl: (String) -> Unit,
    onMoreClick: () -> Unit,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val domain = remember(result.url) { GoogleSearchUrlHelper.formatDomainFromUrl(result.url) }
    val monogram = remember(domain) {
        domain.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(22.dp),
            )
            .ewPressScale(cardInteraction, pressedScale = 0.985f)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = { onOpenUrl(result.url) },
            )
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Подкладка под шапку сайта (иконка, домен, бейдж, меню)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = monogram,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = result.displayUrl.ifBlank { domain },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val badge = result.videoDuration.ifBlank { result.priceText }
                if (badge.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(EwShapes.Pill)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                val moreInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onMoreClick,
                    interactionSource = moreInteraction,
                    modifier = Modifier
                        .ewPressScale(moreInteraction, pressedScale = 0.86f)
                        .testTag("${testTag}_more"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Действия с результатом",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Подкладка под заголовок сайта
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.085f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val showSourceSubtitle = result.sourceName.isNotBlank() &&
                !result.displayUrl.contains(result.sourceName, ignoreCase = true)
            if (showSourceSubtitle || result.snippet.isNotBlank()) {
                // Подкладка под подзаголовок и описание сайта
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (showSourceSubtitle) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = result.sourceName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (result.snippet.isNotBlank()) {
                        Text(
                            text = result.snippet,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (result.sitelinks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    result.sitelinks.forEach { link ->
                        val slInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .ewPressScale(slInteraction, pressedScale = 0.94f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .clickable(
                                    interactionSource = slInteraction,
                                    indication = null,
                                    onClick = { onOpenUrl(link.url) },
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = link.title,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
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

@Composable
private fun GoogleImageTile(
    item: GoogleImageResult,
    testTag: String,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberGoogleImageBitmap(item.imageUrl, maxDimPx = 480)

    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .ewPressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.22f)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = item.title.ifBlank { item.sourceDomain },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(24.dp),
                )
            }
            val moreInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onMoreClick,
                interactionSource = moreInteraction,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .ewPressScale(moreInteraction, pressedScale = 0.85f)
                    .testTag("${testTag}_more"),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Действия с фото",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (item.title.isNotBlank()) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = item.sourceDomain,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GoogleResultSkeletonCard(phaseSeed: Float) {
    val infinite = rememberInfiniteTransition(label = "google_skeleton")
    val pulse by infinite.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.13f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "google_skeleton_alpha",
    )
    val a = (pulse + phaseSeed * 0.01f).coerceIn(0.04f, 0.16f)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = 0.85f + a },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .height(12.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = a)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .height(18.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = a * 1.4f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = a)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(12.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = a)),
            )
        }
    }
}

@Composable
private fun GoogleMonoActionButton(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(44.dp)
            .ewPressScale(interaction, pressedScale = 0.94f)
            .clip(EwShapes.Pill)
            .background(
                if (filled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (filled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (filled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoogleFooterLinks(
    origin: String,
    onNavigateUrl: (String) -> Unit,
    onShowOriginal: () -> Unit,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val links = listOf(
            "Настройки" to "$origin/preferences",
            "Конфиденциальность" to "https://policies.google.com/privacy",
            "Условия" to "https://policies.google.com/terms",
            "Справка" to "https://support.google.com/websearch",
        )
        links.forEach { (label, url) ->
            val interaction = remember { MutableInteractionSource() }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .ewPressScale(interaction, pressedScale = 0.94f)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onNavigateUrl(url) },
                    )
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        val origInteraction = remember { MutableInteractionSource() }
        Text(
            text = "Обычный Google",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .ewPressScale(origInteraction, pressedScale = 0.94f)
                .clickable(
                    interactionSource = origInteraction,
                    indication = null,
                    onClick = onShowOriginal,
                )
                .padding(horizontal = 4.dp, vertical = 8.dp),
        )
    }
}
