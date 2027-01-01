package com.example.features.clippings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.model.ClippingItem
import com.example.core.motion.EwMotion
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.MotionProfile
import kotlinx.coroutines.launch

data class ClippingFlyEvent(
    val id: Long = System.nanoTime(),
    val originInRoot: Offset,
)

/**
 * №3 «Полка вырезок»: визуальный перелёт — сминающаяся в точку копия текста/картинки
 * летит по дуге вниз к полке вырезок.
 */
@Composable
fun ClippingFlyOverlay(
    event: ClippingFlyEvent,
    accentColor: Color,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationMode = LocalEffectiveAnimationMode.current
    val progress = remember(event.id) { Animatable(0f) }

    LaunchedEffect(event.id, animationMode) {
        if (animationMode == AnimationMode.OFF) {
            onFinished()
            return@LaunchedEffect
        }
        val duration = (520 * MotionProfile.durationScale(animationMode)).toInt().coerceAtLeast(220)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        )
        onFinished()
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = progress.value
        val start = if (event.originInRoot != Offset.Zero) {
            event.originInRoot
        } else {
            Offset(size.width * 0.5f, size.height * 0.42f)
        }
        val end = Offset(size.width * 0.5f, size.height - 54f)
        val control = Offset(
            x = (start.x + end.x) * 0.5f + if (start.x < size.width * 0.5f) -60f else 60f,
            y = minOf(start.y, end.y) - 90f,
        )
        val inv = 1f - t
        val px = inv * inv * start.x + 2 * inv * t * control.x + t * t * end.x
        val py = inv * inv * start.y + 2 * inv * t * control.y + t * t * end.y
        val radius = 26f * (1f - t * 0.72f)
        val alpha = (1f - t * 0.35f).coerceIn(0f, 1f)

        drawCircle(
            color = accentColor.copy(alpha = alpha * 0.28f),
            radius = radius * 1.9f,
            center = Offset(px, py),
        )
        drawCircle(
            color = accentColor.copy(alpha = alpha),
            radius = radius,
            center = Offset(px, py),
        )
    }
}

/**
 * №3 «Полка вырезок»: матовая шторка с карточками сохранённых цитат и картинок,
 * каждая хранит ссылку на источник.
 */
@Composable
fun ClippingsShelfOverlay(
    clippings: List<ClippingItem>,
    accentColor: Color,
    snapshotBackdrop: ImageBitmap? = null,
    onCopyText: (String) -> Unit,
    onOpenSource: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val animationMode = LocalEffectiveAnimationMode.current
    val sheetProgress = remember { Animatable(if (animationMode == AnimationMode.OFF) 1f else 0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(animationMode) {
        if (animationMode == AnimationMode.OFF) {
            sheetProgress.snapTo(1f)
        } else {
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
            )
        }
    }

    val animateDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            if (animationMode == AnimationMode.OFF) {
                onDismiss()
            } else {
                scope.launch {
                    sheetProgress.animateTo(0f, EwMotion.exitTween(150))
                    onDismiss()
                }
            }
        }
    }

    BackHandler(enabled = true) {
        animateDismiss()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f * sheetProgress.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = animateDismiss,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding(),
        contentAlignment = if (com.example.core.ui.LocalDeviceLayoutInfo.current.isTablet) {
            Alignment.BottomEnd
        } else {
            Alignment.BottomCenter
        },
    ) {
        val isTabletShelf = com.example.core.ui.LocalDeviceLayoutInfo.current.isTablet
        val sheetHeight = (maxHeight * 0.72f).coerceIn(280.dp, 620.dp)
        val risePx = with(density) { 46.dp.toPx() }
        NaturalBlurSurface(
            shape = RoundedCornerShape(32.dp),
            elevation = NaturalBlurElevation.Primary,
            snapshotBackdrop = snapshotBackdrop,
            modifier = Modifier
                .widthIn(max = if (isTabletShelf) 460.dp else 580.dp)
                .fillMaxWidth()
                .padding(horizontal = if (isTabletShelf) 22.dp else 10.dp, vertical = if (isTabletShelf) 20.dp else 12.dp)
                .height(sheetHeight)
                .graphicsLayer {
                    val p = sheetProgress.value
                    alpha = p.coerceIn(0f, 1f)
                    val s = 0.90f + 0.10f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * risePx
                    transformOrigin = if (isTabletShelf) TransformOrigin(0.8f, 1f) else TransformOrigin(0.5f, 1f)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("clippings_shelf_sheet"),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Полка вырезок",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (clippings.isEmpty()) {
                                "Зажмите картинку или выделите текст на сайте"
                            } else {
                                "${clippings.size} сохран."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (clippings.isNotEmpty()) {
                        IconButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("clippings_clear_all"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Очистить полку",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = animateDismiss,
                        modifier = Modifier.testTag("clippings_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть полку вырезок",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                if (clippings.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = "Полка пока пуста",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Зажмите изображение на странице, нажмите «На полку» в меню или сохраните фрагмент из режима чтения.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.widthIn(max = 300.dp),
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(clippings, key = { it.id }) { item ->
                            ClippingCard(
                                item = item,
                                accentColor = accentColor,
                                onCopyText = onCopyText,
                                onOpenSource = onOpenSource,
                                onDelete = { onDelete(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClippingCard(
    item: ClippingItem,
    accentColor: Color,
    onCopyText: (String) -> Unit,
    onOpenSource: (String) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.84f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clipping_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (item.imageUrl.isNotBlank()) {
                ClippingThumbnailImage(
                    imageUrl = item.imageUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                if (item.text.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
            if (item.text.isNotBlank()) {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    onClick = {
                        if (item.sourceUrl.isNotBlank()) onOpenSource(item.sourceUrl)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = item.sourceDomain.ifBlank { "Источник" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.text.isNotBlank()) {
                        IconButton(onClick = { onCopyText(item.text) }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Скопировать вырезку",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Удалить вырезку",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClippingThumbnailImage(
    imageUrl: String,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(imageUrl) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                if (!imageUrl.startsWith("https://", ignoreCase = true) &&
                    !imageUrl.startsWith("http://", ignoreCase = true)
                ) {
                    return@withContext null
                }
                val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 6000
                    instanceFollowRedirects = true
                }
                try {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    var sample = 1
                    while (opts.outWidth / sample > 960 || opts.outHeight / sample > 960) {
                        sample *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "Сохранённое изображение",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.BookmarkBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
