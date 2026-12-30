package com.example.features.browser

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.media.ImageDownloader
import com.example.core.model.AnimationMode
import com.example.core.motion.EwMotion
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.ewPressScale
import com.example.core.security.BrowserSecurity
import com.example.core.ui.LocalDeviceLayoutInfo
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.launch

data class ImageLongPressRequest(
    val imageUrl: String,
    val thumbnailUrl: String? = null,
    val linkUrl: String? = null,
    val sourcePageUrl: String,
    val userAgent: String,
    val originInRoot: Offset = Offset.Zero,
)

data class SavedImageBannerState(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
    val count: Int = 1,
)

/**
 * Компактное анимированное меню выбора фото (вырастает из точки долгого нажатия).
 * Ровно две кнопки: «Скачать» и «Посмотреть».
 */
@Composable
fun ImageActionSheetOverlay(
    request: ImageLongPressRequest,
    accentColor: Color,
    isSaving: Boolean,
    backdropSnapshot: ImageBitmap? = null,
    onSaveToGallery: (targetUrl: String) -> Unit,
    onOpenViewer: (ImageLongPressRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val animMode = LocalEffectiveAnimationMode.current
    val device = LocalDeviceLayoutInfo.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val reveal = remember(request) { Animatable(if (animMode == AnimationMode.OFF) 1f else 0f) }
    var isClosing by remember(request) { mutableStateOf(false) }

    LaunchedEffect(request, animMode) {
        if (animMode == AnimationMode.OFF) {
            reveal.snapTo(1f)
        } else {
            val spec: androidx.compose.animation.core.AnimationSpec<Float> = if (animMode == AnimationMode.CALM) {
                EwMotion.enterTween(220)
            } else {
                spring(dampingRatio = 0.72f, stiffness = 420f)
            }
            reveal.animateTo(1f, spec)
        }
    }

    val animateDismiss: (() -> Unit) -> Unit = { after ->
        if (!isClosing) {
            if (animMode == AnimationMode.OFF) {
                after()
            } else {
                isClosing = true
                scope.launch {
                    reveal.animateTo(0f, EwMotion.exitTween(150))
                    after()
                }
            }
        }
    }

    val hasFullResAlternate = !request.thumbnailUrl.isNullOrBlank() &&
        request.thumbnailUrl != request.imageUrl &&
        ImageDownloader.isSupportedImageSource(request.thumbnailUrl)

    val activeImageUrl = request.imageUrl
    val formatBadge = remember(activeImageUrl) {
        ImageDownloader.sniffImageFormat(null, null, activeImageUrl).badge
    }
    val hostLabel = remember(activeImageUrl) {
        ImageDownloader.extractHostLabel(activeImageUrl)
    }

    var previewBitmap by remember(activeImageUrl) { mutableStateOf<ImageBitmap?>(null) }
    var previewFailed by remember(activeImageUrl) { mutableStateOf(false) }
    LaunchedEffect(activeImageUrl, request.sourcePageUrl, request.userAgent) {
        previewBitmap = null
        previewFailed = false
        val loaded = ImageDownloader.loadPreviewBitmap(
            imageUrl = activeImageUrl,
            pageUrl = request.sourcePageUrl,
            userAgent = request.userAgent,
            maxDimPx = 560,
        )
        if (loaded != null) {
            previewBitmap = loaded
        } else if (hasFullResAlternate) {
            val fallback = ImageDownloader.loadPreviewBitmap(
                imageUrl = request.thumbnailUrl.orEmpty(),
                pageUrl = request.sourcePageUrl,
                userAgent = request.userAgent,
                maxDimPx = 560,
            )
            if (fallback != null) previewBitmap = fallback else previewFailed = true
        } else {
            previewFailed = true
        }
    }

    val p = reveal.value.coerceIn(0f, 1.15f)
    val clampedAlpha = reveal.value.coerceIn(0f, 1f)
    val sheetAlignment = if (device.isTablet) Alignment.BottomEnd else Alignment.BottomCenter

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * clampedAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { animateDismiss(onDismiss) },
            )
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(
                horizontal = if (device.isTablet) 24.dp else 16.dp,
                vertical = if (device.isTablet) 24.dp else 18.dp,
            ),
        contentAlignment = sheetAlignment,
    ) {
        val origin = request.originInRoot
        val maxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val maxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val startDx = if (origin != Offset.Zero) {
            val targetX = if (device.isTablet) maxW * 0.78f else maxW * 0.5f
            (origin.x - targetX).coerceIn(-maxW * 0.55f, maxW * 0.55f)
        } else {
            0f
        }
        val startDy = if (origin != Offset.Zero) {
            (origin.y - maxH * 0.82f).coerceIn(-maxH * 0.72f, maxH * 0.2f)
        } else {
            with(density) { 48.dp.toPx() }
        }

        NaturalBlurSurface(
            shape = RoundedCornerShape(28.dp),
            elevation = NaturalBlurElevation.Primary,
            snapshotBackdrop = backdropSnapshot,
            modifier = Modifier
                .widthIn(max = if (device.isTablet) 380.dp else 440.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 0.36f + 0.64f * p
                    scaleX = s
                    scaleY = s
                    alpha = clampedAlpha
                    translationX = (1f - clampedAlpha) * startDx * 0.55f
                    translationY = (1f - clampedAlpha) * startDy * 0.55f
                    transformOrigin = if (device.isTablet) {
                        TransformOrigin(0.85f, 1f)
                    } else {
                        TransformOrigin(0.5f, 1f)
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = previewBitmap
                        when {
                            bmp != null -> Image(
                                bitmap = bmp,
                                contentDescription = "Предпросмотр изображения",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            previewFailed -> Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = "Не удалось загрузить превью",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                            else -> CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accentColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Фото",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = EwShapes.Pill,
                                color = accentColor.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = formatBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = hostLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Ровно две кнопки: «Скачать» и «Посмотреть»
                val saveInteraction = remember { MutableInteractionSource() }
                val viewInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onSaveToGallery(activeImageUrl) },
                        enabled = !isSaving,
                        interactionSource = saveInteraction,
                        shape = EwShapes.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .ewPressScale(saveInteraction, pressedScale = 0.95f, enabled = !isSaving)
                            .testTag("image_save_gallery_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "Скачать",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { animateDismiss { onOpenViewer(request) } },
                        interactionSource = viewInteraction,
                        shape = EwShapes.Pill,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .ewPressScale(viewInteraction, pressedScale = 0.95f)
                            .testTag("image_view_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Посмотреть",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Отдельное анимированное окно просмотра фотографии с зумом (щипок / двойной тап),
 * панорамированием, переключением оригинала/миниатюры и всеми дополнительными действиями.
 */
@Composable
fun ImageViewerOverlay(
    request: ImageLongPressRequest,
    accentColor: Color,
    isSaving: Boolean,
    isSharing: Boolean,
    onSaveToGallery: (targetUrl: String) -> Unit,
    onShareImage: (targetUrl: String) -> Unit,
    onOpenImageInNewTab: (targetUrl: String) -> Unit,
    onClipToShelf: (targetUrl: String) -> Unit,
    onPeekLink: (linkUrl: String) -> Unit,
    onCopyImageUrl: (targetUrl: String) -> Unit,
    onOpenAllPageImages: () -> Unit,
    onDismiss: () -> Unit,
) {
    val animMode = LocalEffectiveAnimationMode.current
    val device = LocalDeviceLayoutInfo.current
    val scope = rememberCoroutineScope()

    val reveal = remember(request) { Animatable(if (animMode == AnimationMode.OFF) 1f else 0f) }
    var isClosing by remember(request) { mutableStateOf(false) }

    LaunchedEffect(request, animMode) {
        if (animMode == AnimationMode.OFF) {
            reveal.snapTo(1f)
        } else {
            val spec: androidx.compose.animation.core.AnimationSpec<Float> = if (animMode == AnimationMode.CALM) {
                EwMotion.enterTween(240)
            } else {
                spring(dampingRatio = 0.78f, stiffness = 360f)
            }
            reveal.animateTo(1f, spec)
        }
    }

    val animateDismiss: (() -> Unit) -> Unit = { after ->
        if (!isClosing) {
            if (animMode == AnimationMode.OFF) {
                after()
            } else {
                isClosing = true
                scope.launch {
                    reveal.animateTo(0f, EwMotion.exitTween(170))
                    after()
                }
            }
        }
    }

    val hasFullResAlternate = !request.thumbnailUrl.isNullOrBlank() &&
        request.thumbnailUrl != request.imageUrl &&
        ImageDownloader.isSupportedImageSource(request.thumbnailUrl)

    var useOriginal by remember(request) { mutableStateOf(true) }
    val activeImageUrl = if (useOriginal || !hasFullResAlternate) {
        request.imageUrl
    } else {
        request.thumbnailUrl.orEmpty()
    }
    val isWebUrl = BrowserSecurity.isSafeWebUrl(activeImageUrl)
    val formatBadge = remember(activeImageUrl) {
        ImageDownloader.sniffImageFormat(null, null, activeImageUrl).badge
    }
    val hostLabel = remember(activeImageUrl) {
        ImageDownloader.extractHostLabel(activeImageUrl)
    }

    var fullBitmap by remember(activeImageUrl) { mutableStateOf<ImageBitmap?>(null) }
    var loadFailed by remember(activeImageUrl) { mutableStateOf(false) }
    var zoomScale by remember(activeImageUrl) { mutableFloatStateOf(1f) }
    var panOffset by remember(activeImageUrl) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(activeImageUrl, request.sourcePageUrl, request.userAgent) {
        fullBitmap = null
        loadFailed = false
        val loaded = ImageDownloader.loadPreviewBitmap(
            imageUrl = activeImageUrl,
            pageUrl = request.sourcePageUrl,
            userAgent = request.userAgent,
            maxDimPx = 1920,
        )
        if (loaded != null) {
            fullBitmap = loaded
        } else if (hasFullResAlternate && useOriginal) {
            val fallback = ImageDownloader.loadPreviewBitmap(
                imageUrl = request.thumbnailUrl.orEmpty(),
                pageUrl = request.sourcePageUrl,
                userAgent = request.userAgent,
                maxDimPx = 1280,
            )
            if (fallback != null) fullBitmap = fallback else loadFailed = true
        } else {
            loadFailed = true
        }
    }

    val p = reveal.value.coerceIn(0f, 1.08f)
    val clampedAlpha = reveal.value.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f * clampedAlpha))
            .graphicsLayer { alpha = clampedAlpha },
    ) {
        // Область просмотра фото с щипком и двойным тапом
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(activeImageUrl) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (zoomScale > 1.2f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.5f
                            }
                        },
                        onTap = {
                            if (zoomScale <= 1.05f) animateDismiss(onDismiss)
                        },
                    )
                }
                .pointerInput(activeImageUrl) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 5f)
                        zoomScale = nextScale
                        panOffset = if (nextScale > 1.02f) {
                            panOffset + pan
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val bmp = fullBitmap
            when {
                bmp != null -> Image(
                    bitmap = bmp,
                    contentDescription = "Просмотр фотографии",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 86.dp, horizontal = 12.dp)
                        .graphicsLayer {
                            val intro = 0.86f + 0.14f * p
                            scaleX = zoomScale * intro
                            scaleY = zoomScale * intro
                            translationX = panOffset.x
                            translationY = panOffset.y
                        },
                )
                loadFailed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "Не удалось загрузить изображение",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                else -> CircularProgressIndicator(color = accentColor)
            }
        }

        // Верхняя панель с метаданными и кнопкой закрытия
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .graphicsLayer {
                    translationY = (1f - clampedAlpha) * -28f
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NaturalBlurSurface(
                shape = EwShapes.Pill,
                elevation = NaturalBlurElevation.Primary,
                tintColor = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = EwShapes.Pill,
                        color = accentColor.copy(alpha = 0.25f),
                    ) {
                        Text(
                            text = formatBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Column {
                        Text(
                            text = hostLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val loaded = fullBitmap
                        if (loaded != null) {
                            Text(
                                text = "${loaded.width} × ${loaded.height}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (hasFullResAlternate) {
                NaturalBlurSurface(
                    shape = EwShapes.Pill,
                    elevation = NaturalBlurElevation.Primary,
                    tintColor = Color.Black.copy(alpha = 0.45f),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        ViewerToggleChip(
                            label = "HD",
                            selected = useOriginal,
                            accentColor = accentColor,
                            onClick = { useOriginal = true },
                        )
                        ViewerToggleChip(
                            label = "Мини",
                            selected = !useOriginal,
                            accentColor = accentColor,
                            onClick = { useOriginal = false },
                        )
                    }
                }
            }

            NaturalBlurSurface(
                shape = CircleShape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = Color.Black.copy(alpha = 0.48f),
            ) {
                IconButton(
                    onClick = { animateDismiss(onDismiss) },
                    modifier = Modifier.testTag("image_viewer_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть просмотр",
                        tint = Color.White,
                    )
                }
            }
        }

        // Нижняя панель действий (на планшетах прижата к правому краю под большой палец)
        Box(
            modifier = Modifier
                .align(if (device.isTablet) Alignment.BottomEnd else Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = if (device.isTablet) 24.dp else 14.dp, vertical = 18.dp)
                .graphicsLayer {
                    translationY = (1f - clampedAlpha) * 42f
                },
        ) {
            NaturalBlurSurface(
                shape = RoundedCornerShape(26.dp),
                elevation = NaturalBlurElevation.Primary,
                tintColor = Color.Black.copy(alpha = 0.52f),
                modifier = Modifier.widthIn(max = 440.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ViewerActionIcon(
                        icon = Icons.Rounded.Download,
                        label = if (isSaving) "…" else "Скачать",
                        accent = accentColor,
                        enabled = !isSaving,
                        onClick = { onSaveToGallery(activeImageUrl) },
                        testTag = "viewer_download_button",
                    )
                    ViewerActionIcon(
                        icon = Icons.Rounded.Share,
                        label = if (isSharing) "…" else "Отправить",
                        enabled = !isSharing,
                        onClick = { onShareImage(activeImageUrl) },
                        testTag = "viewer_share_button",
                    )
                    ViewerActionIcon(
                        icon = Icons.Rounded.BookmarkAdd,
                        label = "На полку",
                        onClick = { animateDismiss { onClipToShelf(activeImageUrl) } },
                        testTag = "viewer_clip_button",
                    )
                    if (isWebUrl) {
                        ViewerActionIcon(
                            icon = Icons.Rounded.OpenInNew,
                            label = "Вкладка",
                            onClick = { animateDismiss { onOpenImageInNewTab(activeImageUrl) } },
                            testTag = "viewer_open_tab_button",
                        )
                        ViewerActionIcon(
                            icon = Icons.Rounded.ContentCopy,
                            label = "URL",
                            onClick = { onCopyImageUrl(activeImageUrl) },
                            testTag = "viewer_copy_url_button",
                        )
                    }
                    if (!request.linkUrl.isNullOrBlank() && BrowserSecurity.isSafeWebUrl(request.linkUrl)) {
                        ViewerActionIcon(
                            icon = Icons.Rounded.Preview,
                            label = "Ссылка",
                            onClick = { animateDismiss { onPeekLink(request.linkUrl) } },
                            testTag = "viewer_peek_link_button",
                        )
                    }
                    ViewerActionIcon(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "Все",
                        onClick = { animateDismiss(onOpenAllPageImages) },
                        testTag = "viewer_all_images_button",
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerToggleChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(EwShapes.Pill)
            .background(if (selected) accentColor else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
    }
}

@Composable
private fun ViewerActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    accent: Color? = null,
    enabled: Boolean = true,
) {
    val fg = when {
        !enabled -> Color.White.copy(alpha = 0.4f)
        accent != null -> accent
        else -> Color.White
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.4f),
            maxLines = 1,
        )
    }
}

@Composable
fun PageImagesGallerySheet(
    images: List<String>,
    pageUrl: String,
    userAgent: String,
    accentColor: Color,
    isLoadingList: Boolean,
    isBatchSaving: Boolean,
    savedProgress: Int,
    totalToSave: Int,
    backdropSnapshot: ImageBitmap? = null,
    onDownloadSelected: (List<String>) -> Unit,
    onInspectImage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val device = LocalDeviceLayoutInfo.current
    val animMode = LocalEffectiveAnimationMode.current
    val reveal = remember { Animatable(if (animMode == AnimationMode.OFF) 1f else 0f) }

    LaunchedEffect(animMode) {
        if (animMode == AnimationMode.OFF) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 380f))
        }
    }

    var selected by remember(images) { mutableStateOf<Set<String>>(emptySet()) }
    val allSelected = images.isNotEmpty() && selected.size == images.size
    val p = reveal.value.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f * p))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(if (device.isTablet) 24.dp else 14.dp),
        contentAlignment = if (device.isTablet) Alignment.BottomEnd else Alignment.BottomCenter,
    ) {
        NaturalBlurSurface(
            shape = RoundedCornerShape(28.dp),
            elevation = NaturalBlurElevation.Primary,
            snapshotBackdrop = backdropSnapshot,
            modifier = Modifier
                .widthIn(max = if (device.isTablet) 480.dp else 600.dp)
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 580.dp)
                .graphicsLayer {
                    val s = 0.88f + 0.12f * p
                    scaleX = s
                    scaleY = s
                    alpha = p
                    translationY = (1f - p) * 60f
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isLoadingList) "Поиск фото…" else "Фото со страницы (${images.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (images.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selected = if (allSelected) emptySet() else images.toSet()
                            },
                            modifier = Modifier.testTag("page_images_select_all_button"),
                        ) {
                            Text(
                                text = if (allSelected) "Сбросить" else "Все",
                                color = accentColor,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("page_images_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                when {
                    isLoadingList -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = accentColor)
                    }
                    images.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "На этой странице не найдено подходящих изображений",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 96.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 380.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(images, key = { it }) { imgUrl ->
                                val isChecked = imgUrl in selected
                                GalleryImageCell(
                                    imageUrl = imgUrl,
                                    pageUrl = pageUrl,
                                    userAgent = userAgent,
                                    checked = isChecked,
                                    accentColor = accentColor,
                                    onToggleSelect = {
                                        selected = if (isChecked) selected - imgUrl else selected + imgUrl
                                    },
                                    onInspect = { onInspectImage(imgUrl) },
                                )
                            }
                        }

                        Button(
                            onClick = { onDownloadSelected(selected.toList()) },
                            enabled = selected.isNotEmpty() && !isBatchSaving,
                            shape = EwShapes.Pill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("page_images_download_button"),
                        ) {
                            if (isBatchSaving) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Сохранено $savedProgress из $totalToSave…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (selected.isEmpty()) {
                                        "Выберите фото для скачивания"
                                    } else {
                                        "Сохранить в галерею (${selected.size})"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryImageCell(
    imageUrl: String,
    pageUrl: String,
    userAgent: String,
    checked: Boolean,
    accentColor: Color,
    onToggleSelect: () -> Unit,
    onInspect: () -> Unit,
) {
    var bmp by remember(imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(imageUrl) { mutableStateOf(false) }
    LaunchedEffect(imageUrl, pageUrl, userAgent) {
        val loaded = ImageDownloader.loadPreviewBitmap(
            imageUrl = imageUrl,
            pageUrl = pageUrl,
            userAgent = userAgent,
            maxDimPx = 300,
        )
        if (loaded != null) bmp = loaded else failed = true
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .border(
                width = if (checked) 2.5.dp else 0.dp,
                color = if (checked) accentColor else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onToggleSelect),
    ) {
        val currentBmp = bmp
        when {
            currentBmp != null -> Image(
                bitmap = currentBmp,
                contentDescription = "Изображение со страницы",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            failed -> Icon(
                imageVector = Icons.Rounded.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.Center),
            )
            else -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = accentColor,
                modifier = Modifier
                    .size(18.dp)
                    .align(Alignment.Center),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) accentColor else Color.Black.copy(alpha = 0.45f))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Выбрано",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .minimumInteractiveComponentSize()
                .clickable(onClick = onInspect),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Box(
                modifier = Modifier
                    .padding(4.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = "Посмотреть фото",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
fun SavedImageBanner(
    banner: SavedImageBannerState?,
    accentColor: Color,
    onOpenGallery: (SavedImageBannerState) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        if (banner != null) {
            NaturalBlurSurface(
                shape = EwShapes.Pill,
                elevation = NaturalBlurElevation.Primary,
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .widthIn(max = 460.dp),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (banner.count > 1) {
                            "Сохранено фото: ${banner.count}"
                        } else {
                            "Фото сохранено в галерею"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TextButton(
                        onClick = { onOpenGallery(banner) },
                        modifier = Modifier.testTag("saved_image_open_button"),
                    ) {
                        Text(
                            text = "Открыть",
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("saved_image_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Скрыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
