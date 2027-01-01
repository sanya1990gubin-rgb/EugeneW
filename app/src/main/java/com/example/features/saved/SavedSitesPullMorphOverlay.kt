package com.example.features.saved

import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BookmarkItem
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale
import com.example.core.ui.LocalDeviceLayoutInfo
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.math.roundToInt

private class StripOriginHolder {
    var value: Offset = Offset.Zero
}

private val MonochromeLogoFilter: ColorFilter by lazy {
    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
}

private fun stripSmoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun stripEaseOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return 1f - (1f - c).pow(3f)
}

private fun stripEaseOutQuart(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return 1f - (1f - c).pow(4f)
}

/**
 * Компактная монохромная полоса сохранённых сайтов прямо над нижними кнопками.
 * Непрерывный 120 FPS морфинг без рывков и двойных фейдов:
 * стартует строго из геометрии кнопки «+» (88×58, radius 29dp), плавно поднимается на 12dp над
 * нижним рядом кнопок и раскрывается в симметричную капсулу с закруглёнными ч/б логотипами.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedSitesPullMorphOverlay(
    bookmarks: List<BookmarkItem>,
    progress: Float,
    plusButtonCenterInRoot: Offset,
    isHomeOrigin: Boolean = true,
    hapticsEnabled: Boolean = true,
    tabs: List<BrowserTab> = emptyList(),
    favicons: Map<String, Bitmap> = emptyMap(),
    onDragDelta: (Float) -> Unit,
    onDragEnd: (velocityY: Float) -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddSite: (String) -> Unit,
    onDeleteSite: (String) -> Unit,
    onDismiss: () -> Unit,
    snapshotBackdrop: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val containerOrigin = remember { StripOriginHolder() }

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    val longPressTick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    var isAddingManual by remember { mutableStateOf(false) }
    var isEditMode by remember { mutableStateOf(false) }
    var manualUrlInput by remember { mutableStateOf("") }

    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    // Чистый сброс внутренних состояний только когда полоса полностью закрыта
    val isStripHidden = progress <= 0.01f
    LaunchedEffect(isStripHidden) {
        if (isStripHidden) {
            isAddingManual = false
            isEditMode = false
            manualUrlInput = ""
        }
    }

    LaunchedEffect(bookmarks.isEmpty()) {
        if (bookmarks.isEmpty() && isEditMode) {
            isEditMode = false
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isAddingManual) {
        if (isAddingManual) {
            delay(80L)
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    val liveFaviconByHost = remember(tabs, favicons) {
        buildMap {
            for (tab in tabs) {
                val bmp = favicons[tab.id] ?: continue
                if (bmp.isRecycled) continue
                val key = SavedFaviconStore.hostKey(tab.url) ?: continue
                if (key !in this) put(key, bmp)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerOrigin.value = coords.positionInRoot()
                }
            },
    ) {
        if (progress <= 0.004f) return@BoxWithConstraints

        val totalWidth = maxWidth
        val totalHeight = maxHeight
        val isTablet = LocalDeviceLayoutInfo.current.isTablet
        val isLandscape = totalWidth > totalHeight

        val clamped = progress.coerceIn(0f, 1f)
        val overscroll = (progress - 1f).coerceIn(0f, 0.22f)
        val dampedOverscroll = overscroll / (1f + overscroll * 2.8f)

        // Единые гладкие монотонные кривые — никаких скачков и повторных затуханий
        val riseT = stripEaseOutCubic(clamped)
        val widthT = stripEaseOutQuart(stripSmoothStep(0.06f, 1.0f, clamped))
        val heightT = stripEaseOutCubic(clamped)
        val contentReveal = stripSmoothStep(0.30f, 0.90f, clamped)
        val ghostPlusAlpha = 1f - stripSmoothStep(0.06f, 0.42f, clamped)
        val ghostPlusRotate = 45f * stripSmoothStep(0f, 0.42f, clamped)
        val stripAlpha = stripSmoothStep(0f, 0.07f, clamped)

        // Нижний ряд кнопок: bottom 10.dp + height 58.dp = 68.dp → полоса ровно на 12.dp выше (80.dp)
        val buttonsGapBottom = when {
            isLandscape -> 14.dp
            isHomeOrigin -> 80.dp
            else -> 84.dp
        }
        val stripHeight = 74.dp
        val stripEndWidth = when {
            isTablet -> 460.dp.coerceAtMost(totalWidth - 44.dp)
            isLandscape -> (totalWidth - 120.dp).coerceIn(280.dp, 520.dp)
            else -> (totalWidth - 36.dp).coerceAtMost(520.dp)
        }

        // Старт — точная геометрия кнопки «+» (88×58, radius 29dp)
        val startWidth = if (isLandscape) 58.dp else 88.dp
        val startHeight = 58.dp

        val stretchY = 6.dp * dampedOverscroll
        val curWidth = (lerp(startWidth, stripEndWidth, widthT) - (4.dp * dampedOverscroll)).coerceAtLeast(1.dp)
        val curHeight = (lerp(startHeight, stripHeight, heightT) + stretchY).coerceAtLeast(1.dp)
        val cornerRadius = curHeight / 2f

        val startCenterX = with(density) {
            if (plusButtonCenterInRoot != Offset.Zero) {
                (plusButtonCenterInRoot.x - containerOrigin.value.x).toDp()
            } else {
                totalWidth / 2
            }
        }
        val startBottomY = with(density) {
            if (plusButtonCenterInRoot != Offset.Zero) {
                (plusButtonCenterInRoot.y - containerOrigin.value.y).toDp() + startHeight / 2
            } else {
                totalHeight - 10.dp
            }
        }
        val endCenterX = totalWidth / 2
        val endBottomY = totalHeight - buttonsGapBottom - (8.dp * dampedOverscroll)

        val curCenterX = lerp(startCenterX, endCenterX, widthT)
        val curBottomY = lerp(startBottomY, endBottomY, riseT)
        val curLeftPx = with(density) { (curCenterX - curWidth / 2).toPx() }
        val curTopPx = with(density) { (curBottomY - curHeight).toPx() }

        val verticalCloseDrag = Modifier.pointerInput(Unit) {
            val velocityTracker = VelocityTracker()
            detectVerticalDragGestures(
                onDragStart = { velocityTracker.resetTracking() },
                onDragEnd = { currentOnDragEnd(velocityTracker.calculateVelocity().y) },
                onDragCancel = { currentOnDragEnd(0f) },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    currentOnDragDelta(dragAmount)
                },
            )
        }

        // Прозрачная зона нажатия снаружи полосы (кнопки снизу остаются полностью видимы и кликабельны)
        if (clamped > 0.14f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = buttonsGapBottom)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (isEditMode) {
                                isEditMode = false
                            } else if (isAddingManual) {
                                isAddingManual = false
                                manualUrlInput = ""
                            } else {
                                onDismiss()
                            }
                        },
                    ),
            )
        }

        // Компактная пилюля ручного ввода URL прямо над полосой
        val inputBottomPadding = buttonsGapBottom + stripHeight + 10.dp
        AnimatedVisibility(
            visible = isAddingManual && clamped > 0.65f,
            enter = fadeIn(tween(150)) +
                slideInVertically(spring(dampingRatio = 0.80f, stiffness = 420f)) { it / 2 } +
                scaleIn(tween(160), initialScale = 0.94f),
            exit = fadeOut(tween(110)) +
                slideOutVertically(tween(120)) { it / 3 } +
                scaleOut(tween(120), targetScale = 0.95f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = inputBottomPadding),
        ) {
            val onSurface = MaterialTheme.colorScheme.onSurface
            val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
            val submitManual = {
                val trimmed = manualUrlInput.trim()
                if (trimmed.isNotEmpty()) {
                    tick()
                    onAddSite(trimmed)
                    manualUrlInput = ""
                    isAddingManual = false
                }
            }
            NaturalBlurSurface(
                shape = RoundedCornerShape(27.dp),
                elevation = NaturalBlurElevation.Primary,
                snapshotBackdrop = snapshotBackdrop,
                modifier = Modifier
                    .width(stripEndWidth)
                    .height(54.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("saved_sites_input_pill"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (manualUrlInput.isEmpty()) {
                            Text(
                                text = stringResource(R.string.saved_sites_add_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = manualUrlInput,
                            onValueChange = { manualUrlInput = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = onSurface),
                            cursorBrush = SolidColor(onSurface),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitManual() },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                                .focusRequester(focusRequester)
                                .testTag("saved_sites_url_input"),
                        )
                    }
                    val confirmInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = submitManual,
                        enabled = manualUrlInput.isNotBlank(),
                        interactionSource = confirmInteraction,
                        modifier = Modifier
                            .ewPressScale(confirmInteraction, pressedScale = 0.86f)
                            .testTag("saved_sites_confirm_add_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.saved_sites_add_action),
                            tint = onSurface.copy(alpha = if (manualUrlInput.isNotBlank()) 1f else 0.30f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Основная капсульная полоса сохранённых сайтов (чистый монохромный блюр без рамок)
        NaturalBlurSurface(
            shape = RoundedCornerShape(cornerRadius),
            elevation = NaturalBlurElevation.Primary,
            snapshotBackdrop = snapshotBackdrop,
            modifier = Modifier
                .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                .width(curWidth)
                .height(curHeight)
                .graphicsLayer {
                    alpha = stripAlpha
                }
                .then(verticalCloseDrag)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (isEditMode) isEditMode = false },
                )
                .testTag("saved_sites_pull_overlay"),
        ) {
            val onSurface = MaterialTheme.colorScheme.onSurface
            val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                // Силуэт кнопки «+» плавно морфируется в полосу логотипов
                if (ghostPlusAlpha > 0.01f) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = onSurface,
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer {
                                alpha = ghostPlusAlpha
                                rotationZ = ghostPlusRotate
                                val s = 0.78f + 0.22f * ghostPlusAlpha
                                scaleX = s
                                scaleY = s
                            },
                    )
                }

                // Фиксированный внутренний размер предотвращает ре-лейаут LazyRow во время морфинга
                Row(
                    modifier = Modifier
                        .requiredWidth(stripEndWidth)
                        .requiredHeight(stripHeight)
                        .padding(horizontal = 11.dp)
                        .graphicsLayer {
                            alpha = contentReveal
                            val rowScale = 0.94f + 0.06f * contentReveal
                            scaleX = rowScale
                            scaleY = rowScale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (bookmarks.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(onSurface.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TouchApp,
                                    contentDescription = null,
                                    tint = onSurface.copy(alpha = 0.80f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.saved_sites_strip_empty_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier
                                .weight(1f)
                                .height(stripHeight)
                                .testTag("saved_sites_grid"),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            itemsIndexed(
                                items = bookmarks,
                                key = { _, item -> item.url },
                            ) { index, item ->
                                val hostKey = remember(item.url) { SavedFaviconStore.hostKey(item.url) }
                                var diskLogo by remember(item.url) {
                                    mutableStateOf(SavedFaviconStore.peekMemory(item.url))
                                }
                                LaunchedEffect(item.url) {
                                    if (diskLogo == null) {
                                        diskLogo = SavedFaviconStore.load(context, item.url)
                                    }
                                }
                                val liveBmp = hostKey?.let { liveFaviconByHost[it] }
                                val logoBitmap: ImageBitmap? = remember(liveBmp, diskLogo) {
                                    diskLogo ?: liveBmp?.takeIf { !it.isRecycled }?.let {
                                        try { it.asImageBitmap() } catch (_: Exception) { null }
                                    }
                                }

                                val domain = remember(item.url) { extractSavedDomain(item.url) }
                                val displayTitle = item.title.ifBlank { domain.ifBlank { item.url } }
                                val monogram = remember(domain, displayTitle) {
                                    (domain.ifBlank { displayTitle }).firstOrNull()?.uppercaseChar()?.toString() ?: "•"
                                }

                                // Плавное каскадное раскрытие логотипов из единого прогресса
                                val staggerStart = (0.28f + index.coerceAtMost(5) * 0.055f)
                                val itemEase = stripEaseOutCubic(stripSmoothStep(staggerStart, (staggerStart + 0.42f).coerceAtMost(1f), clamped))
                                val shiftPx = with(density) { (1f - itemEase) * 14.dp.toPx() }
                                val logoInteraction = remember { MutableInteractionSource() }
                                val deleteBadgeScale by animateFloatAsState(
                                    targetValue = if (isEditMode) 1f else 0f,
                                    animationSpec = spring(dampingRatio = 0.70f, stiffness = 460f),
                                    label = "saved_logo_delete_badge",
                                )

                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .graphicsLayer {
                                            alpha = itemEase
                                            translationX = shiftPx
                                            val pop = 0.62f + 0.38f * itemEase
                                            scaleX = pop
                                            scaleY = pop
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .ewPressScale(logoInteraction, pressedScale = 0.86f)
                                            .clip(CircleShape)
                                            .background(onSurface.copy(alpha = 0.10f))
                                            .combinedClickable(
                                                interactionSource = logoInteraction,
                                                indication = null,
                                                onClick = {
                                                    tick()
                                                    if (isEditMode) {
                                                        isEditMode = false
                                                    } else {
                                                        onOpenUrl(item.url)
                                                    }
                                                },
                                                onLongClick = {
                                                    longPressTick()
                                                    isEditMode = !isEditMode
                                                },
                                            )
                                            .testTag("saved_site_card_$index"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (logoBitmap != null) {
                                            Image(
                                                bitmap = logoBitmap,
                                                contentDescription = displayTitle,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = MonochromeLogoFilter,
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape),
                                            )
                                        } else if (monogram == "•") {
                                            Icon(
                                                imageVector = Icons.Rounded.Public,
                                                contentDescription = displayTitle,
                                                tint = onSurface,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        } else {
                                            Text(
                                                text = monogram,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = onSurface,
                                                maxLines = 1,
                                            )
                                        }
                                    }

                                    if (deleteBadgeScale > 0.02f) {
                                        val deleteInteraction = remember { MutableInteractionSource() }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 4.dp, y = (-4).dp)
                                                .minimumInteractiveComponentSize()
                                                .size(24.dp)
                                                .graphicsLayer {
                                                    scaleX = deleteBadgeScale
                                                    scaleY = deleteBadgeScale
                                                    alpha = deleteBadgeScale
                                                }
                                                .ewPressScale(deleteInteraction, pressedScale = 0.80f)
                                                .clickable(
                                                    interactionSource = deleteInteraction,
                                                    indication = null,
                                                    onClick = {
                                                        tick()
                                                        onDeleteSite(item.url)
                                                    },
                                                )
                                                .testTag("saved_site_delete_$index"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(onSurface),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.saved_sites_remove_cd),
                                                    tint = MaterialTheme.colorScheme.surface,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(onSurface.copy(alpha = 0.14f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    // Круглая кнопка «+» справа (симметричная с логотипами слева)
                    val addInteraction = remember { MutableInteractionSource() }
                    val addIconRotation by animateFloatAsState(
                        targetValue = if (isAddingManual) 45f else 0f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                        label = "saved_strip_add_rotation",
                    )
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .ewPressScale(addInteraction, pressedScale = 0.86f)
                            .clip(CircleShape)
                            .background(onSurface.copy(alpha = if (isAddingManual) 0.18f else 0.12f))
                            .clickable(
                                interactionSource = addInteraction,
                                indication = null,
                                onClick = {
                                    tick()
                                    if (isEditMode) isEditMode = false
                                    isAddingManual = !isAddingManual
                                    if (!isAddingManual) manualUrlInput = ""
                                },
                            )
                            .testTag("saved_sites_add_toggle_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.saved_sites_add_cd),
                            tint = onSurface,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    rotationZ = addIconRotation
                                },
                        )
                    }
                }
            }
        }
    }
}

private fun extractSavedDomain(url: String): String {
    return try {
        (Uri.parse(url).host ?: "").removePrefix("www.")
    } catch (_: Exception) {
        ""
    }
}
