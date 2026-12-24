package com.example.features.tabs

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.ui.PullMorphSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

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
    openingTabId: String? = null,
    openingProgress: Float = 0f,
    isQuickScrubbing: Boolean = false,
    quickScrubStartPage: Int = 0,
    quickScrubDeltaX: Float = 0f,
    onQuickScrubPageChanged: (Int) -> Unit = {},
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
    val openP = openingProgress.coerceIn(0f, 1f)
    val sheetAlphaMult = (1f - openP * 1.45f).coerceIn(0f, 1f)
    val sheetScaleMult = 1f + openP * 0.06f

    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo
    val sideCardBlurEffect = NaturalBlurDefaults.rememberCardBlurEffect(5.5.dp)
    val cardBlurEnabled = LocalBlurEnabled.current &&
        NaturalBlurDefaults.supportsHardwareBlur &&
        sideCardBlurEffect != null
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val scope = rememberCoroutineScope()
    var isDotScrubbing by remember { mutableStateOf(false) }

    val totalPages = if (isPinnedMode) tabs.size else tabs.size + 1
    val safeMaxPage = (totalPages - 1).coerceAtLeast(0)
    val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, safeMaxPage),
        pageCount = { totalPages.coerceAtLeast(1) },
    )

    val currentOnQuickScrubPageChanged by rememberUpdatedState(onQuickScrubPageChanged)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    var activeScrubPage by remember { mutableIntStateOf(activeIndex.coerceIn(0, safeMaxPage)) }
    val scrubStepPx = with(density) { 44.dp.toPx() }

    LaunchedEffect(isQuickScrubbing, quickScrubStartPage, safeMaxPage) {
        if (isQuickScrubbing) {
            val start = quickScrubStartPage.coerceIn(0, safeMaxPage)
            activeScrubPage = start
            currentOnQuickScrubPageChanged(start)
            pagerState.scrollToPage(start, 0f)
        }
    }

    LaunchedEffect(isQuickScrubbing, quickScrubStartPage, quickScrubDeltaX, totalPages) {
        if (!isQuickScrubbing) return@LaunchedEffect
        if (totalPages <= 1) {
            activeScrubPage = 0
            currentOnQuickScrubPageChanged(0)
            return@LaunchedEffect
        }
        val clamped = (quickScrubStartPage + quickScrubDeltaX / scrubStepPx)
            .coerceIn(0f, safeMaxPage.toFloat())
        val page = clamped.roundToInt().coerceIn(0, safeMaxPage)
        val offsetFraction = (clamped - page).coerceIn(-0.5f, 0.5f)
        pagerState.scrollToPage(page = page, pageOffsetFraction = offsetFraction)
        if (page != activeScrubPage) {
            activeScrubPage = page
            currentOnQuickScrubPageChanged(page)
            if (currentHapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    LaunchedEffect(pagerState, hapticsEnabled, isDotScrubbing, isQuickScrubbing) {
        if (!isDotScrubbing && !isQuickScrubbing) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .drop(1)
                .collect { tick() }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PullMorphSheet(
            progress = progress,
            originButtonCenterInRoot = tabsButtonCenterInRoot,
            originIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FolderCopy,
            fallbackStartAlignment = if (isPinnedMode) Alignment.Start else Alignment.End,
            desiredHeight = 340.dp,
            testTag = if (isPinnedMode) "pinned_tabs_pull_overlay" else "tabs_pull_overlay",
            sheetAlphaMultiplier = sheetAlphaMult,
            sheetScaleMultiplier = sheetScaleMult,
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
                .padding(top = 12.dp, bottom = 4.dp),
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
                        val tabEdgeFadeBrush = remember {
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.06f to Color.White,
                                0.94f to Color.White,
                                1.00f to Color.Transparent,
                            )
                        }
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = horizontalPeek),
                            pageSpacing = if (immersiveCardsEnabled) (-12).dp else 10.dp,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = openingTabId == null && !isDotScrubbing && !isQuickScrubbing,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = tabEdgeFadeBrush,
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                        ) { page ->
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 2f)

                            val stackScale = if (immersiveCardsEnabled) {
                                (1f - absOffset * 0.13f).coerceAtLeast(0.78f)
                            } else {
                                1f
                            }
                            val fanEase = 0.55f + 0.45f * contentEase
                            val tuckTranslationX = if (immersiveCardsEnabled) {
                                pageOffset * with(density) { 24.dp.toPx() } * fanEase +
                                    (1f - contentEase) * pageOffset * with(density) { -20.dp.toPx() }
                            } else {
                                (1f - contentEase) * pageOffset * with(density) { -18.dp.toPx() }
                            }
                            val tuckTranslationY = if (immersiveCardsEnabled) {
                                absOffset * with(density) { 8.dp.toPx() }
                            } else {
                                0f
                            }
                            val tiltZ = if (immersiveCardsEnabled) pageOffset * -3.6f * fanEase else 0f

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(-absOffset)
                                    .graphicsLayer {
                                        scaleX = stackScale
                                        scaleY = stackScale
                                        translationX = tuckTranslationX
                                        translationY = tuckTranslationY
                                        rotationZ = tiltZ
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (page < tabs.size) {
                                    val tab = tabs[page]
                                    TabWindowFolderCard(
                                        tab = tab,
                                        favicon = favicons[tab.id],
                                        isSelected = tab.id == activeTabId,
                                        isQuickScrubHighlighted = isQuickScrubbing && page == activeScrubPage,
                                        absOffset = absOffset,
                                        blurEnabled = cardBlurEnabled,
                                        sideBlurEffect = sideCardBlurEffect,
                                        ewLogoRes = logoRes,
                                        onClick = {
                                            if (openingTabId == null) {
                                                tick()
                                                onSelectTab(tab.id)
                                            }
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
                                        isQuickScrubHighlighted = isQuickScrubbing && page == activeScrubPage,
                                        absOffset = absOffset,
                                        blurEnabled = cardBlurEnabled,
                                        sideBlurEffect = sideCardBlurEffect,
                                        onClick = {
                                            tick()
                                            onNewTab()
                                        },
                                    )
                                }
                            }
                        }

                        TabStackDotScrubber(
                            totalPages = totalPages,
                            pagerState = pagerState,
                            hapticsEnabled = hapticsEnabled,
                            forceScrubVisual = isQuickScrubbing,
                            forcedActivePage = activeScrubPage,
                            onScrubActiveChange = { active -> isDotScrubbing = active },
                            onTapPage = { targetPage ->
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            },
                            onCommitPage = { finalPage ->
                                if (openingTabId != null) return@TabStackDotScrubber
                                if (finalPage < tabs.size) {
                                    onSelectTab(tabs[finalPage].id)
                                } else if (!isPinnedMode) {
                                    onNewTab()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
            }
        }

        // Плавное раскрытие выбранной вкладки поверх растворяющегося меню
        val openingTab = if (openingTabId != null && openP > 0.004f) {
            tabs.firstOrNull { it.id == openingTabId }
        } else {
            null
        }
        if (openingTab != null) {
            val expandScale = 1f + openP * 1.45f
            val liftY = -openP * with(density) { 88.dp.toPx() }
            val cardAlpha = (1f - ((openP - 0.18f) / 0.82f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 86.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 42.dp)
                        .width(196.dp)
                        .height(228.dp)
                        .graphicsLayer {
                            scaleX = expandScale
                            scaleY = expandScale
                            translationY = liftY
                            alpha = cardAlpha
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center,
                ) {
                    val openingFavicon = favicons[openingTab.id]
                    val openingFaviconImg = remember(openingFavicon) {
                        if (openingFavicon != null && !openingFavicon.isRecycled) {
                            try {
                                openingFavicon.asImageBitmap()
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            null
                        }
                    }
                    val openingLabel = if (openingTab.isHome) {
                        stringResource(R.string.home_tab_title)
                    } else {
                        openingTab.displayDomain.ifBlank { openingTab.title }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                openingTab.isHome -> Image(
                                    painter = painterResource(id = logoRes),
                                    contentDescription = openingLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(42.dp),
                                )
                                openingFaviconImg != null -> Image(
                                    bitmap = openingFaviconImg,
                                    contentDescription = openingLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                else -> Text(
                                    text = openingLabel.firstOrNull()?.uppercaseChar()?.toString() ?: "E",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = openingLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp),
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
    isQuickScrubHighlighted: Boolean,
    absOffset: Float,
    blurEnabled: Boolean,
    sideBlurEffect: RenderEffect?,
    ewLogoRes: Int,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val blurAmount = absOffset.coerceIn(0f, 1f)
    val focusT = 1f - blurAmount
    val cardShape = RoundedCornerShape(20.dp)
    val glowAlpha by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "tab_card_scrub_glow",
    )
    val scrubScale by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1.04f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "tab_card_scrub_scale",
    )

    // Непрозрачная карточка: по центру чёткая, по бокам — блюр (обычный режим) или спокойный серый (слабые устройства)
    val centerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val sideBg = if (blurEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val folderBg = lerp(sideBg, centerBg, focusT)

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
            .graphicsLayer {
                scaleX = scrubScale
                scaleY = scrubScale
            }
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier.shadow(
                        elevation = (14f * glowAlpha).dp,
                        shape = cardShape,
                        ambientColor = Color.White,
                        spotColor = Color.White,
                    )
                } else {
                    Modifier
                },
            )
            .ewPressScale(cardInteraction, pressedScale = 0.95f)
            .clip(cardShape)
            .background(folderBg)
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier
                        .border(4.5.dp, Color.White.copy(alpha = 0.28f * glowAlpha), cardShape)
                        .border(2.5.dp, Color.White.copy(alpha = glowAlpha), cardShape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            )
            .testTag("tab_folder_${tab.id}"),
    ) {
        if (!blurEnabled || sideBlurEffect == null) {
            TabFolderCardInnerContent(
                tab = tab,
                label = label,
                faviconImage = faviconImage,
                isSelected = isSelected,
                focusT = focusT,
                ewLogoRes = ewLogoRes,
                isInteractive = true,
                buttonsEnabled = blurAmount < 0.45f,
                onTogglePin = onTogglePin,
                onClose = onClose,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (blurAmount < 0.99f) {
                TabFolderCardInnerContent(
                    tab = tab,
                    label = label,
                    faviconImage = faviconImage,
                    isSelected = isSelected,
                    focusT = focusT,
                    ewLogoRes = ewLogoRes,
                    isInteractive = true,
                    buttonsEnabled = blurAmount < 0.45f,
                    onTogglePin = onTogglePin,
                    onClose = onClose,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (1f - blurAmount).coerceIn(0f, 1f) },
                )
            }
            if (blurAmount > 0.01f) {
                TabFolderCardInnerContent(
                    tab = tab,
                    label = label,
                    faviconImage = faviconImage,
                    isSelected = isSelected,
                    focusT = focusT,
                    ewLogoRes = ewLogoRes,
                    isInteractive = false,
                    buttonsEnabled = false,
                    onTogglePin = {},
                    onClose = {},
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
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
private fun TabFolderCardInnerContent(
    tab: BrowserTab,
    label: String,
    faviconImage: androidx.compose.ui.graphics.ImageBitmap?,
    isSelected: Boolean,
    focusT: Float,
    ewLogoRes: Int,
    isInteractive: Boolean,
    buttonsEnabled: Boolean,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        focusT,
    )
    Box(modifier = modifier) {
        if (isInteractive) {
            val pinInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onTogglePin,
                enabled = buttonsEnabled,
                interactionSource = pinInteraction,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .ewPressScale(pinInteraction, pressedScale = 0.82f)
                    .testTag("pin_tab_${tab.id}"),
            ) {
                TabPinBadge(isPinned = tab.isPinned)
            }
            val closeInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onClose,
                enabled = buttonsEnabled,
                interactionSource = closeInteraction,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .ewPressScale(closeInteraction, pressedScale = 0.82f)
                    .testTag("close_tab_${tab.id}"),
            ) {
                TabCloseBadge()
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                TabPinBadge(isPinned = tab.isPinned)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                TabCloseBadge()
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
                        contentDescription = if (isInteractive) label else null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(42.dp),
                    )
                }
                faviconImage != null -> {
                    Image(
                        bitmap = faviconImage,
                        contentDescription = if (isInteractive) label else null,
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
                        color = labelColor,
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
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
        )
    }
}

@Composable
private fun TabPinBadge(isPinned: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (isPinned) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.PushPin,
            contentDescription = if (isPinned) {
                stringResource(R.string.unpin_tab)
            } else {
                stringResource(R.string.pin_tab)
            },
            tint = if (isPinned) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun TabCloseBadge() {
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

@Composable
private fun NewTabFolderCard(
    isQuickScrubHighlighted: Boolean,
    absOffset: Float,
    blurEnabled: Boolean,
    sideBlurEffect: RenderEffect?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val blurAmount = absOffset.coerceIn(0f, 1f)
    val focusT = 1f - blurAmount
    val cardShape = RoundedCornerShape(20.dp)
    val glowAlpha by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "new_tab_card_scrub_glow",
    )
    val scrubScale by animateFloatAsState(
        targetValue = if (isQuickScrubHighlighted) 1.04f else 1f,
        animationSpec = EwMotion.TactilePressSpring,
        label = "new_tab_card_scrub_scale",
    )
    val centerBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val sideBg = if (blurEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val cardBg = lerp(sideBg, centerBg, focusT)
    val fgColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        focusT,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scrubScale
                scaleY = scrubScale
            }
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier.shadow(
                        elevation = (14f * glowAlpha).dp,
                        shape = cardShape,
                        ambientColor = Color.White,
                        spotColor = Color.White,
                    )
                } else {
                    Modifier
                },
            )
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.95f)
            .clip(cardShape)
            .background(cardBg)
            .then(
                if (glowAlpha > 0.02f) {
                    Modifier
                        .border(4.5.dp, Color.White.copy(alpha = 0.28f * glowAlpha), cardShape)
                        .border(2.5.dp, Color.White.copy(alpha = glowAlpha), cardShape)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("tabs_new_tab_folder_button"),
        contentAlignment = Alignment.Center,
    ) {
        if (!blurEnabled || sideBlurEffect == null) {
            NewTabFolderInnerContent(fgColor = fgColor, isPrimary = true)
        } else {
            if (blurAmount < 0.99f) {
                NewTabFolderInnerContent(
                    fgColor = fgColor,
                    isPrimary = true,
                    modifier = Modifier.graphicsLayer { alpha = (1f - blurAmount).coerceIn(0f, 1f) },
                )
            }
            if (blurAmount > 0.01f) {
                NewTabFolderInnerContent(
                    fgColor = fgColor,
                    isPrimary = false,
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
private fun NewTabFolderInnerContent(
    fgColor: androidx.compose.ui.graphics.Color,
    isPrimary: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (isPrimary) stringResource(R.string.new_tab) else null,
                tint = fgColor,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.new_tab),
            style = MaterialTheme.typography.labelLarge,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
