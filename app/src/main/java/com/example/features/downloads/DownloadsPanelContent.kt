package com.example.features.downloads

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.DownloadProgressState
import com.example.core.model.DownloadItem
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes

/**
 * Меню загрузок внутри единого морфирующегося [com.example.features.dock.MorphingDock].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsPanelContent(
    downloads: List<DownloadItem>,
    downloadProgressMap: Map<Long, DownloadProgressState> = emptyMap(),
    hapticsEnabled: Boolean,
    dragHandleModifier: Modifier,
    onDeleteDownload: (Long) -> Unit,
    onClearDownloads: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
    ) {
        // Заголовок + открыть системную папку загрузок + закрыть
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(dragHandleModifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.downloads_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
            )
            val openFolderInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    openSystemDownloads(context)
                },
                interactionSource = openFolderInteraction,
                modifier = Modifier
                    .ewPressScale(openFolderInteraction, pressedScale = 0.85f)
                    .testTag("downloads_open_folder_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = stringResource(R.string.open_downloads_folder),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            val closeInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDismiss()
                },
                interactionSource = closeInteraction,
                modifier = Modifier
                    .ewPressScale(closeInteraction, pressedScale = 0.85f)
                    .testTag("downloads_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.empty_downloads),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            val activeCount = downloads.count { downloadProgressMap[it.systemDownloadId]?.isRunning == true }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val countLabel = if (activeCount > 0) {
                    "${downloads.size} · ${stringResource(R.string.download_status_running)} ($activeCount)"
                } else {
                    "${downloads.size}"
                }
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activeCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
                val clearInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .ewPressScale(clearInteraction, pressedScale = 0.92f)
                        .height(38.dp)
                        .clip(EwShapes.Pill)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = null,
                            onClick = {
                                if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onClearDownloads()
                            },
                        )
                        .padding(horizontal = 14.dp)
                        .testTag("clear_downloads_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.clear_downloads),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                items(downloads, key = { it.id }) { item ->
                    val progressState = downloadProgressMap[item.systemDownloadId]
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                                if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onDeleteDownload(item.id)
                                true
                            } else {
                                false
                            }
                        },
                        positionalThreshold = { total -> total * 0.34f },
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clip(EwShapes.Card),
                        backgroundContent = {
                            val isStart = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                            val isTriggered = dismissState.targetValue != SwipeToDismissBoxValue.Settled
                            val bg by animateColorAsState(
                                targetValue = if (isTriggered) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                },
                                label = "dl_swipe_bg",
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (isTriggered) 1.15f else 0.85f,
                                animationSpec = EwMotion.TactilePressSpring,
                                label = "dl_swipe_icon",
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bg)
                                    .padding(horizontal = 18.dp),
                                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.clear_cd),
                                    tint = if (isTriggered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        },
                                )
                            }
                        },
                    ) {
                        val rowInteraction = remember { MutableInteractionSource() }
                        val statusIcon = when {
                            progressState?.isRunning == true -> Icons.Rounded.Download
                            progressState?.isSuccess == true -> Icons.Rounded.CheckCircle
                            progressState?.isFailed == true -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.InsertDriveFile
                        }
                        val statusTint = when {
                            progressState?.isRunning == true -> MaterialTheme.colorScheme.primary
                            progressState?.isSuccess == true -> MaterialTheme.colorScheme.primary
                            progressState?.isFailed == true -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .ewPressScale(rowInteraction, pressedScale = 0.97f)
                                .clip(EwShapes.Card)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                .clickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    onClick = {
                                        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        openDownloadedItem(context, item.systemDownloadId, item.mimeType)
                                    },
                                )
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(statusTint.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = statusIcon,
                                        contentDescription = null,
                                        tint = statusTint,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.fileName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val statusLabel = when {
                                        progressState?.status == DownloadManager.STATUS_PAUSED ->
                                            stringResource(R.string.download_status_paused)
                                        progressState?.isRunning == true ->
                                            if (progressState.progressFraction >= 0f) {
                                                "${(progressState.progressFraction * 100).toInt()}%"
                                            } else {
                                                stringResource(R.string.download_status_running)
                                            }
                                        progressState?.isSuccess == true ->
                                            stringResource(R.string.download_status_done)
                                        progressState?.isFailed == true ->
                                            stringResource(R.string.download_status_failed)
                                        else -> null
                                    }
                                    val sizeLabel = if (progressState != null && progressState.bytesDownloaded > 0L) {
                                        if (progressState.totalBytes > 0L) {
                                            "${formatBytes(progressState.bytesDownloaded)} / ${formatBytes(progressState.totalBytes)}"
                                        } else {
                                            formatBytes(progressState.bytesDownloaded)
                                        }
                                    } else {
                                        item.formattedSize.takeIf { it.isNotBlank() }
                                    }
                                    val meta = listOfNotNull(
                                        statusLabel,
                                        sizeLabel,
                                        item.displayDomain.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (progressState?.isFailed == true) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val deleteInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = {
                                        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onDeleteDownload(item.id)
                                    },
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
                            if (progressState?.isActive == true) {
                                Spacer(modifier = Modifier.height(6.dp))
                                if (progressState.progressFraction >= 0f) {
                                    LinearProgressIndicator(
                                        progress = { progressState.progressFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 10.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 10.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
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

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 Б"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format("%.1f МБ", mb)
        kb >= 1.0 -> String.format("%.0f КБ", kb)
        else -> "$bytes Б"
    }
}

private fun openDownloadedItem(context: Context, systemDownloadId: Long, mimeType: String) {
    if (systemDownloadId > 0L) {
        try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            val uri = dm?.getUriForDownloadedFile(systemDownloadId)
            if (uri != null) {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                return
            }
        } catch (_: Exception) {
        }
    }
    openSystemDownloads(context)
}

private fun openSystemDownloads(context: Context) {
    try {
        val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
