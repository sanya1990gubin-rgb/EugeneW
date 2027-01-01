package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.engine.WebFileChooserRequest
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Собственное размытое меню выбора файлов для веб-сайтов (`<input type="file">`).
 * Полностью соответствует требованиям Google Play: использует системные
 * Android Photo Picker и Storage Access Framework без разрешений на чтение хранилища.
 */
@Composable
fun CustomFilePickerOverlay(
    request: WebFileChooserRequest?,
    hapticsEnabled: Boolean,
    onPickMedia: (WebFileChooserRequest) -> Unit,
    onPickDocuments: (WebFileChooserRequest) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeRequest = request ?: return
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetProgress = remember(activeRequest.id) { Animatable(0f) }
    val rowBottomProgress = remember(activeRequest.id) { Animatable(0f) }
    val rowTopProgress = remember(activeRequest.id) { Animatable(0f) }
    var isClosing by remember(activeRequest.id) { mutableStateOf(false) }

    val animateCloseThen: (() -> Unit) -> Unit = { action ->
        if (!isClosing) {
            isClosing = true
            scope.launch {
                sheetProgress.animateTo(0f, EwMotion.exitTween(140))
                action()
            }
        }
    }

    LaunchedEffect(activeRequest.id) {
        sheetProgress.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 340f))
    }
    LaunchedEffect(activeRequest.id) {
        delay(20L)
        rowBottomProgress.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 360f))
    }
    LaunchedEffect(activeRequest.id) {
        delay(60L)
        rowTopProgress.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 360f))
    }

    BackHandler(enabled = true) {
        animateCloseThen(onCancel)
    }

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f * sheetProgress.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    tick()
                    animateCloseThen(onCancel)
                },
            )
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        NaturalBlurSurface(
            shape = EwShapes.Panel,
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .graphicsLayer {
                    val p = sheetProgress.value
                    translationY = (1f - p) * with(density) { 48.dp.toPx() }
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("custom_file_picker_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.file_picker_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (activeRequest.allowMultiple) {
                                stringResource(R.string.file_picker_multiple_hint)
                            } else {
                                stringResource(R.string.file_picker_subtitle)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val closeInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            tick()
                            animateCloseThen(onCancel)
                        },
                        interactionSource = closeInteraction,
                        modifier = Modifier
                            .ewPressScale(closeInteraction, pressedScale = 1.1f)
                            .testTag("file_picker_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.file_picker_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Верхняя карточка: Фото и видео (Android Photo Picker)
                FilePickerActionCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.file_picker_media_title),
                    subtitle = stringResource(R.string.file_picker_media_desc),
                    progress = rowTopProgress.value,
                    testTag = "file_picker_media_option",
                    onClick = {
                        tick()
                        animateCloseThen { onPickMedia(activeRequest) }
                    },
                )

                // Нижняя карточка: Документы и любые файлы (SAF)
                FilePickerActionCard(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.file_picker_docs_title),
                    subtitle = stringResource(R.string.file_picker_docs_desc),
                    progress = rowBottomProgress.value,
                    testTag = "file_picker_docs_option",
                    onClick = {
                        tick()
                        animateCloseThen { onPickDocuments(activeRequest) }
                    },
                )

                // Кнопка отмены
                val cancelInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .ewPressScale(cancelInteraction, pressedScale = 1.03f)
                        .height(46.dp)
                        .clip(EwShapes.Card)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .clickable(
                            interactionSource = cancelInteraction,
                            indication = null,
                            onClick = {
                                tick()
                                animateCloseThen(onCancel)
                            },
                        )
                        .testTag("file_picker_cancel_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.file_picker_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilePickerActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    progress: Float,
    testTag: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val risePx = with(LocalDensity.current) { 20.dp.toPx() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = 0.86f + 0.14f * progress
                scaleX = s
                scaleY = s
                translationY = (1f - progress) * risePx
                alpha = progress.coerceIn(0f, 1f)
            }
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 1.03f)
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
