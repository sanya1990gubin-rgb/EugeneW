package com.example.features.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.media.ImageDownloadResult
import com.example.core.media.ImageDownloader
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal const val GOOGLE_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

internal data class GoogleShortcut(
    val label: String,
    val url: String,
    val icon: ImageVector,
)

internal val GOOGLE_SERVICE_SHORTCUTS = listOf(
    GoogleShortcut("Gmail", "https://mail.google.com/", Icons.Rounded.Mail),
    GoogleShortcut("Диск", "https://drive.google.com/", Icons.Rounded.Folder),
    GoogleShortcut("YouTube", "https://m.youtube.com/", Icons.Rounded.PlayCircle),
    GoogleShortcut("Карты", "https://maps.google.com/", Icons.Rounded.Map),
    GoogleShortcut("Переводчик", "https://translate.google.com/", Icons.Rounded.Translate),
    GoogleShortcut("Фото", "https://photos.google.com/", Icons.Rounded.Image),
    GoogleShortcut("Новости", "https://news.google.com/", Icons.Rounded.Newspaper),
    GoogleShortcut("Документы", "https://docs.google.com/", Icons.Rounded.Description),
)

internal sealed class GoogleActionMenuTarget {
    data class WebResult(val result: GoogleSearchResult) : GoogleActionMenuTarget()
    data class ImageResult(val item: GoogleImageResult, val index: Int) : GoogleActionMenuTarget()
}

private fun decodeImageBytesToBitmap(bytes: ByteArray, maxDimPx: Int): ImageBitmap? {
    if (bytes.isEmpty()) return null
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    var sample = 1
    while (opts.outWidth / sample > maxDimPx || opts.outHeight / sample > maxDimPx) {
        sample *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )?.asImageBitmap()
}

private fun fetchSingleGoogleImage(imageUrl: String, maxDimPx: Int): ImageBitmap? {
    return try {
        val bytes: ByteArray = when {
            GoogleSearchUrlHelper.isSafeInlineImageUrl(imageUrl) -> {
                val b64 = imageUrl.substringAfter("base64,", "")
                if (b64.isBlank()) return null
                Base64.decode(b64, Base64.DEFAULT)
            }
            imageUrl.startsWith("https://", ignoreCase = true) ||
                imageUrl.startsWith("http://", ignoreCase = true) -> {
                val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", GOOGLE_MOBILE_UA)
                    setRequestProperty("Referer", "https://www.google.com/")
                    setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                }
                try {
                    if (conn.responseCode !in 200..299) return null
                    conn.inputStream.use { it.readBytes() }
                } finally {
                    conn.disconnect()
                }
            }
            else -> return null
        }
        decodeImageBytesToBitmap(bytes, maxDimPx)
    } catch (_: Exception) {
        null
    }
}

@Composable
internal fun rememberGoogleImageBitmap(
    imageUrl: String,
    maxDimPx: Int = 480,
    fallbackUrl: String = "",
): ImageBitmap? {
    var bitmap by remember(imageUrl, fallbackUrl, maxDimPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(imageUrl, fallbackUrl, maxDimPx) {
        bitmap = withContext(Dispatchers.IO) {
            fetchSingleGoogleImage(imageUrl, maxDimPx)
                ?: if (fallbackUrl.isNotBlank() && fallbackUrl != imageUrl) {
                    fetchSingleGoogleImage(fallbackUrl, maxDimPx)
                } else {
                    null
                }
        }
    }
    return bitmap
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal fun shareTextLink(context: Context, title: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, "Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Компактная горизонтальная лента фотографий на вкладке «Все» с переходом к полной сетке.
 */
@Composable
internal fun GooglePhotoStripSection(
    images: List<GoogleImageResult>,
    onPhotoClick: (Int) -> Unit,
    onShowAllPhotos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewImages = remember(images) { images.take(12) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("google_photo_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Фото",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .clip(EwShapes.Pill)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = images.size.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val allInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .ewPressScale(allInteraction, pressedScale = 0.92f)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable(
                        interactionSource = allInteraction,
                        indication = null,
                        onClick = onShowAllPhotos,
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("google_photo_strip_all_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Все фото",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            itemsIndexed(previewImages) { index, item ->
                val bmp = rememberGoogleImageBitmap(item.imageUrl, maxDimPx = 360)
                val interaction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .width(132.dp)
                        .ewPressScale(interaction, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onPhotoClick(index) },
                        )
                        .testTag("google_photo_strip_item_$index"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.18f)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = item.title.ifBlank { item.sourceDomain },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = item.sourceDomain,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Раскрывающееся подменю фильтров поиска: время, язык, точное совпадение, безопасный поиск,
 * а на вкладке «Картинки» — размер, тип и тон изображения.
 */
@Composable
internal fun GoogleFilterSubmenuStrip(
    activeTab: GoogleSearchTab,
    timeFilter: GoogleTimeFilter,
    languageFilter: GoogleLanguageFilter,
    imageSizeFilter: GoogleImageSizeFilter,
    imageTypeFilter: GoogleImageTypeFilter,
    imageColorFilter: GoogleImageColorFilter,
    safeSearch: Boolean,
    verbatim: Boolean,
    hasAnyFilter: Boolean,
    onTimeChange: (GoogleTimeFilter) -> Unit,
    onLanguageChange: (GoogleLanguageFilter) -> Unit,
    onImageSizeChange: (GoogleImageSizeFilter) -> Unit,
    onImageTypeChange: (GoogleImageTypeFilter) -> Unit,
    onImageColorChange: (GoogleImageColorFilter) -> Unit,
    onToggleSafeSearch: () -> Unit,
    onToggleVerbatim: () -> Unit,
    onResetAll: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(18.dp),
            )
            .testTag("google_filter_submenu"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Строка 1: Время
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoogleTimeFilter.entries.forEach { filter ->
                    GoogleSubmenuFilterChip(
                        label = filter.label,
                        selected = filter == timeFilter,
                        testTag = "google_filter_${filter.name.lowercase()}",
                        onClick = { onTimeChange(filter) },
                    )
                }
            }

            // Строка 2: Язык, Точно, Безопасный поиск, Сброс
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoogleLanguageFilter.entries.forEach { lang ->
                    GoogleSubmenuFilterChip(
                        label = lang.label,
                        selected = lang == languageFilter,
                        testTag = "google_lang_${lang.name.lowercase()}",
                        onClick = { onLanguageChange(lang) },
                    )
                }
                GoogleSubmenuFilterChip(
                    label = "Точно",
                    selected = verbatim,
                    testTag = "google_verbatim_chip",
                    onClick = onToggleVerbatim,
                )
                GoogleSubmenuFilterChip(
                    label = "Безопасный",
                    selected = safeSearch,
                    testTag = "google_safe_chip",
                    onClick = onToggleSafeSearch,
                )
                if (hasAnyFilter) {
                    GoogleSubmenuFilterChip(
                        label = "Сбросить",
                        selected = false,
                        testTag = "google_filters_reset",
                        onClick = onResetAll,
                        outlinedOnly = true,
                    )
                }
            }

            // Строка 3: Спецфильтры для вкладки «Картинки»
            if (activeTab == GoogleSearchTab.IMAGES) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GoogleImageSizeFilter.entries.forEach { sz ->
                        GoogleSubmenuFilterChip(
                            label = sz.label,
                            selected = sz == imageSizeFilter,
                            testTag = "google_img_size_${sz.name.lowercase()}",
                            onClick = { onImageSizeChange(sz) },
                        )
                    }
                    GoogleImageTypeFilter.entries.drop(1).forEach { tp ->
                        GoogleSubmenuFilterChip(
                            label = tp.label,
                            selected = tp == imageTypeFilter,
                            testTag = "google_img_type_${tp.name.lowercase()}",
                            onClick = {
                                onImageTypeChange(if (tp == imageTypeFilter) GoogleImageTypeFilter.ANY else tp)
                            },
                        )
                    }
                    GoogleImageColorFilter.entries.drop(1).forEach { col ->
                        GoogleSubmenuFilterChip(
                            label = col.label,
                            selected = col == imageColorFilter,
                            testTag = "google_img_color_${col.name.lowercase()}",
                            onClick = {
                                onImageColorChange(if (col == imageColorFilter) GoogleImageColorFilter.ANY else col)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleSubmenuFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    outlinedOnly: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.onSurface
            outlinedOnly -> Color.Transparent
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
        },
        animationSpec = EwMotion.enterTween(160),
        label = "chip_bg_$testTag",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = EwMotion.enterTween(160),
        label = "chip_fg_$testTag",
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.92f)
            .height(34.dp)
            .clip(EwShapes.Pill)
            .border(
                width = if (outlinedOnly || selected) 1.dp else 0.75.dp,
                color = if (selected || outlinedOnly) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                },
                shape = EwShapes.Pill,
            )
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected || outlinedOnly) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Полноэкранный монохромный просмотрщик фотографий свайпами, зумом, сохранением и отправкой.
 */
@Composable
internal fun GooglePhotoViewerOverlay(
    images: List<GoogleImageResult>,
    initialIndex: Int,
    pageUrl: String,
    hapticsEnabled: Boolean,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (images.isEmpty()) return
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { images.size })
    val currentItem = images[pagerState.currentPage.coerceIn(0, images.lastIndex)]

    var isSaving by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2200L)
            statusMessage = null
        }
    }

    val scrimColor = Color.Black.copy(alpha = 0.96f)
    val fgColor = Color.White
    val mutedFg = Color.White.copy(alpha = 0.68f)
    val pillBg = Color.White.copy(alpha = 0.14f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .testTag("google_photo_viewer"),
    ) {
        // Свайпаемая галерея фото с двойным тапом и щипковым зумом
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val item = images[pageIdx]
            var scale by remember(pageIdx) { mutableFloatStateOf(1f) }
            var offsetX by remember(pageIdx) { mutableFloatStateOf(0f) }
            var offsetY by remember(pageIdx) { mutableFloatStateOf(0f) }
            val animatedScale by animateFloatAsState(
                targetValue = scale,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                label = "viewer_scale_$pageIdx",
            )
            LaunchedEffect(pagerState.currentPage) {
                if (pagerState.currentPage != pageIdx && scale != 1f) {
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                }
            }
            val bitmap = rememberGoogleImageBitmap(
                imageUrl = item.bestImageUrl,
                maxDimPx = 1440,
                fallbackUrl = item.imageUrl,
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pageIdx) {
                        detectTapGestures(
                            onDoubleTap = {
                                tick()
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.4f
                                }
                            },
                        )
                    }
                    .then(
                        if (scale > 1.02f) {
                            Modifier.pointerInput(pageIdx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = nextScale
                                    if (nextScale <= 1.02f) {
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        val limitX = size.width * (nextScale - 1f) * 0.5f
                                        val limitY = size.height * (nextScale - 1f) * 0.5f
                                        offsetX = (offsetX + pan.x).coerceIn(-limitX, limitX)
                                        offsetY = (offsetY + pan.y).coerceIn(-limitY, limitY)
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = item.title.ifBlank { item.sourceDomain },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 92.dp)
                            .graphicsLayer {
                                scaleX = animatedScale
                                scaleY = animatedScale
                                translationX = offsetX
                                translationY = offsetY
                            },
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = fgColor,
                            trackColor = pillBg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = "Загрузка фото…",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedFg,
                        )
                    }
                }
            }
        }

        // Верхняя панель: закрыть, заголовок/домен, счётчик
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val closeInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = {
                    tick()
                    onDismiss()
                },
                interactionSource = closeInteraction,
                modifier = Modifier
                    .ewPressScale(closeInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(pillBg)
                    .testTag("google_photo_viewer_close"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть просмотр фото",
                    tint = fgColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentItem.title.ifBlank { currentItem.sourceDomain },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = currentItem.sourceDomain,
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .clip(EwShapes.Pill)
                    .background(pillBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fgColor,
                )
            }
        }

        // Кнопки Назад / Вперёд по краям для удобства на планшетах и одной рукой
        if (images.size > 1) {
            if (pagerState.currentPage > 0) {
                val prevInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        tick()
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                        }
                    },
                    interactionSource = prevInteraction,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 8.dp)
                        .ewPressScale(prevInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .background(pillBg)
                        .testTag("google_photo_viewer_prev"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Предыдущее фото",
                        tint = fgColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (pagerState.currentPage < images.lastIndex) {
                val nextInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        tick()
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(images.lastIndex))
                        }
                    },
                    interactionSource = nextInteraction,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .ewPressScale(nextInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .background(pillBg)
                        .testTag("google_photo_viewer_next"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Следующее фото",
                        tint = fgColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Статусное уведомление о сохранении / копировании
        AnimatedVisibility(
            visible = statusMessage != null,
            enter = fadeIn(EwMotion.enterTween(160)) + slideInVertically { it / 2 },
            exit = fadeOut(EwMotion.exitTween(140)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(EwShapes.Pill)
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.Black,
                    )
                }
            }
        }

        // Нижняя панель действий
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(EwShapes.Pill)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), EwShapes.Pill)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoogleViewerActionPill(
                    icon = Icons.Rounded.Download,
                    label = "Сохранить",
                    loading = isSaving,
                    fgColor = fgColor,
                    testTag = "google_photo_save_button",
                    onClick = {
                        if (isSaving) return@GoogleViewerActionPill
                        tick()
                        isSaving = true
                        scope.launch {
                            val res = ImageDownloader.saveImageToGallery(
                                context = context,
                                imageUrl = currentItem.bestImageUrl,
                                pageUrl = pageUrl,
                                userAgent = GOOGLE_MOBILE_UA,
                            ).let { first ->
                                if (first is ImageDownloadResult.Error &&
                                    currentItem.fullImageUrl.isNotBlank() &&
                                    currentItem.fullImageUrl != currentItem.imageUrl
                                ) {
                                    ImageDownloader.saveImageToGallery(
                                        context = context,
                                        imageUrl = currentItem.imageUrl,
                                        pageUrl = pageUrl,
                                        userAgent = GOOGLE_MOBILE_UA,
                                    )
                                } else {
                                    first
                                }
                            }
                            isSaving = false
                            statusMessage = when (res) {
                                is ImageDownloadResult.Success -> "Сохранено в галерею"
                                is ImageDownloadResult.Error -> "Не удалось сохранить"
                            }
                        }
                    },
                )
                GoogleViewerActionPill(
                    icon = Icons.Rounded.Share,
                    label = "Отправить",
                    loading = isSharing,
                    fgColor = fgColor,
                    testTag = "google_photo_share_button",
                    onClick = {
                        if (isSharing) return@GoogleViewerActionPill
                        tick()
                        isSharing = true
                        scope.launch {
                            val pair = ImageDownloader.prepareShareImageUri(
                                context = context,
                                imageUrl = currentItem.bestImageUrl,
                                pageUrl = pageUrl,
                                userAgent = GOOGLE_MOBILE_UA,
                            ) ?: if (currentItem.fullImageUrl.isNotBlank() &&
                                currentItem.fullImageUrl != currentItem.imageUrl
                            ) {
                                ImageDownloader.prepareShareImageUri(
                                    context = context,
                                    imageUrl = currentItem.imageUrl,
                                    pageUrl = pageUrl,
                                    userAgent = GOOGLE_MOBILE_UA,
                                )
                            } else {
                                null
                            }
                            isSharing = false
                            if (pair != null) {
                                val (uri, mime) = pair
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(send, "Поделиться фото")
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            } else {
                                shareTextLink(
                                    context = context,
                                    title = currentItem.title.ifBlank { currentItem.sourceDomain },
                                    url = currentItem.sourceUrl,
                                )
                            }
                        }
                    },
                )
                GoogleViewerActionPill(
                    icon = Icons.Rounded.OpenInBrowser,
                    label = "Сайт",
                    loading = false,
                    fgColor = fgColor,
                    testTag = "google_photo_open_site_button",
                    onClick = {
                        tick()
                        onDismiss()
                        onOpenUrl(currentItem.sourceUrl)
                    },
                )
                GoogleViewerActionPill(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Ссылка",
                    loading = false,
                    fgColor = fgColor,
                    testTag = "google_photo_copy_button",
                    onClick = {
                        tick()
                        val target = currentItem.bestImageUrl.takeIf { it.startsWith("http", true) }
                            ?: currentItem.sourceUrl
                        copyToClipboard(context, "Ссылка на фото", target)
                        statusMessage = "Ссылка скопирована"
                    },
                )
            }
        }
    }
}

@Composable
private fun GoogleViewerActionPill(
    icon: ImageVector,
    label: String,
    loading: Boolean,
    fgColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.88f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = fgColor,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = fgColor.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
}

/**
 * Подменю сервисов и быстрых действий Google (открывается по кнопке меню в шапке).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GoogleServicesSubmenuOverlay(
    visible: Boolean,
    origin: String,
    currentUrl: String,
    onNavigateUrl: (String) -> Unit,
    onCopySearchUrl: () -> Unit,
    onRefresh: () -> Unit,
    onShowOriginalWeb: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(EwMotion.enterTween(160)),
        exit = fadeOut(EwMotion.exitTween(130)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .testTag("google_services_submenu"),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(EwMotion.enterTween(180)) +
                    scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)),
                exit = fadeOut(EwMotion.exitTween(120)) + scaleOut(targetScale = 0.94f),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(28.dp),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Сервисы и меню Google",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val closeInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = onDismiss,
                                interactionSource = closeInteraction,
                                modifier = Modifier
                                    .ewPressScale(closeInteraction, pressedScale = 0.88f)
                                    .testTag("google_services_close"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Закрыть меню",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Сетка 4×2 сервисов Google
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            maxItemsInEachRow = 4,
                        ) {
                            GOOGLE_SERVICE_SHORTCUTS.forEach { shortcut ->
                                val interaction = remember { MutableInteractionSource() }
                                Column(
                                    modifier = Modifier
                                        .width(74.dp)
                                        .minimumInteractiveComponentSize()
                                        .ewPressScale(interaction, pressedScale = 0.90f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = {
                                                onDismiss()
                                                onNavigateUrl(shortcut.url)
                                            },
                                        )
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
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
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // Действия подменю
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GoogleSubmenuRow(
                                icon = Icons.Rounded.Tune,
                                label = "Расширенный поиск",
                                testTag = "google_menu_advanced_search",
                                onClick = {
                                    onDismiss()
                                    onNavigateUrl("$origin/advanced_search")
                                },
                            )
                            GoogleSubmenuRow(
                                icon = Icons.Rounded.Settings,
                                label = "Настройки Google",
                                testTag = "google_menu_settings",
                                onClick = {
                                    onDismiss()
                                    onNavigateUrl("$origin/preferences")
                                },
                            )
                            GoogleSubmenuRow(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Копировать ссылку поиска",
                                testTag = "google_menu_copy_url",
                                onClick = {
                                    onDismiss()
                                    onCopySearchUrl()
                                },
                            )
                            GoogleSubmenuRow(
                                icon = Icons.Rounded.Refresh,
                                label = "Обновить выдачу",
                                testTag = "google_menu_refresh",
                                onClick = {
                                    onDismiss()
                                    onRefresh()
                                },
                            )
                            GoogleSubmenuRow(
                                icon = Icons.Rounded.OpenInBrowser,
                                label = "Обычный вид Google",
                                testTag = "google_show_original_button",
                                highlighted = true,
                                onClick = {
                                    onDismiss()
                                    onShowOriginalWeb()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Контекстное подменю для отдельного результата поиска или фотографии.
 */
@Composable
internal fun GoogleResultActionSubmenu(
    target: GoogleActionMenuTarget?,
    currentQuery: String,
    pageUrl: String,
    onOpenUrl: (String) -> Unit,
    onSearchOnSite: (String) -> Unit,
    onOpenPhotoViewer: (Int) -> Unit,
    onFeedback: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (target != null) {
        BackHandler(onBack = onDismiss)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(EwMotion.enterTween(150)),
        exit = fadeOut(EwMotion.exitTween(120)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .testTag("google_result_action_submenu"),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (target != null) {
                AnimatedVisibility(
                    visible = true,
                    enter = slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
                    ) + fadeIn(EwMotion.enterTween(160)),
                    exit = slideOutVertically { it / 2 } + fadeOut(EwMotion.exitTween(120)),
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            )
                            .navigationBarsPadding(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(EwShapes.Pill)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                            )
                            Spacer(modifier = Modifier.height(2.dp))

                            when (target) {
                                is GoogleActionMenuTarget.WebResult -> {
                                    val r = target.result
                                    val domain = GoogleSearchUrlHelper.formatDomainFromUrl(r.url)
                                    Column(
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = r.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = domain,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.OpenInBrowser,
                                        label = "Открыть страницу",
                                        testTag = "google_action_open",
                                        highlighted = true,
                                        onClick = {
                                            onDismiss()
                                            onOpenUrl(r.url)
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.Search,
                                        label = "Искать на $domain",
                                        testTag = "google_action_site_search",
                                        onClick = {
                                            onDismiss()
                                            val siteQuery = if (currentQuery.isNotBlank()) {
                                                "site:$domain $currentQuery"
                                            } else {
                                                "site:$domain"
                                            }
                                            onSearchOnSite(siteQuery)
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.ContentCopy,
                                        label = "Скопировать ссылку",
                                        testTag = "google_action_copy",
                                        onClick = {
                                            copyToClipboard(context, r.title, r.url)
                                            onDismiss()
                                            onFeedback("Ссылка скопирована")
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.Share,
                                        label = "Поделиться",
                                        testTag = "google_action_share",
                                        onClick = {
                                            onDismiss()
                                            shareTextLink(context, r.title, r.url)
                                        },
                                    )
                                }

                                is GoogleActionMenuTarget.ImageResult -> {
                                    val img = target.item
                                    val preview = rememberGoogleImageBitmap(img.imageUrl, maxDimPx = 240)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (preview != null) {
                                                Image(
                                                    bitmap = preview,
                                                    contentDescription = img.title.ifBlank { img.sourceDomain },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Image,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = img.title.ifBlank { "Изображение" },
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = img.sourceDomain,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.Fullscreen,
                                        label = "Открыть во весь экран",
                                        testTag = "google_img_action_fullscreen",
                                        highlighted = true,
                                        onClick = {
                                            onDismiss()
                                            onOpenPhotoViewer(target.index)
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.Download,
                                        label = "Сохранить в галерею",
                                        testTag = "google_img_action_save",
                                        onClick = {
                                            onDismiss()
                                            scope.launch {
                                                val res = ImageDownloader.saveImageToGallery(
                                                    context = context,
                                                    imageUrl = img.bestImageUrl,
                                                    pageUrl = pageUrl,
                                                    userAgent = GOOGLE_MOBILE_UA,
                                                )
                                                onFeedback(
                                                    if (res is ImageDownloadResult.Success) {
                                                        "Сохранено в галерею"
                                                    } else {
                                                        "Не удалось сохранить фото"
                                                    },
                                                )
                                            }
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.OpenInBrowser,
                                        label = "Открыть сайт",
                                        testTag = "google_img_action_open_site",
                                        onClick = {
                                            onDismiss()
                                            onOpenUrl(img.sourceUrl)
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.ContentCopy,
                                        label = "Скопировать ссылку",
                                        testTag = "google_img_action_copy",
                                        onClick = {
                                            val link = img.bestImageUrl.takeIf { it.startsWith("http", true) }
                                                ?: img.sourceUrl
                                            copyToClipboard(context, "Ссылка на фото", link)
                                            onDismiss()
                                            onFeedback("Ссылка скопирована")
                                        },
                                    )
                                    GoogleSubmenuRow(
                                        icon = Icons.Rounded.Share,
                                        label = "Поделиться",
                                        testTag = "google_img_action_share",
                                        onClick = {
                                            onDismiss()
                                            shareTextLink(
                                                context,
                                                img.title.ifBlank { img.sourceDomain },
                                                img.sourceUrl,
                                            )
                                        },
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
private fun GoogleSubmenuRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (highlighted) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (highlighted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
