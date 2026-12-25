package com.example.features.settings

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.EwMotion
import com.example.core.motion.ewTactilePress
import com.example.core.ui.FrostedOverlayDialog
import kotlinx.coroutines.delay

/**
 * Окно с предложением сделать EugeneW браузером по умолчанию (показывается после 10 минут
 * активного использования). Кнопка «Закрыть» активируется только через 10 секунд просмотра.
 */
@Composable
fun DefaultBrowserPromptDialog(
    visible: Boolean,
    hapticsEnabled: Boolean,
    onSelectDefaultBrowser: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backdropSnapshot: ImageBitmap? = null,
) {
    val view = LocalView.current
    var remainingSeconds by remember { mutableIntStateOf(10) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        remainingSeconds = 10
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
        }
    }

    // Не даём закрыть системной кнопкой «Назад», пока не истекут 10 секунд просмотра
    BackHandler(enabled = visible) {
        if (remainingSeconds == 0) {
            onDismiss()
        }
    }

    FrostedOverlayDialog(
        visible = visible,
        onDismiss = {
            if (remainingSeconds == 0) onDismiss()
        },
        maxWidth = 400.dp,
        cornerRadius = 32.dp,
        backdropSnapshot = backdropSnapshot,
        dismissOnBackdropClick = false,
        testTag = "default_browser_prompt_dialog",
        modifier = modifier,
    ) {
        val selectInteraction = remember { MutableInteractionSource() }
        val closeInteraction = remember { MutableInteractionSource() }
        val pulseTx = rememberInfiniteTransition(label = "default_browser_pulse")
        val ringScale by pulseTx.animateFloat(
            initialValue = 1f,
            targetValue = 1.24f,
            animationSpec = infiniteRepeatable(
                animation = EwMotion.pulseTween(1850),
                repeatMode = RepeatMode.Restart,
            ),
            label = "db_ring_scale",
        )
        val ringAlpha by pulseTx.animateFloat(
            initialValue = 0.30f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = EwMotion.pulseTween(1850),
                repeatMode = RepeatMode.Restart,
            ),
            label = "db_ring_alpha",
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(80.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = ringScale
                            scaleY = ringScale
                            alpha = ringAlpha
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.default_browser_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.default_browser_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onSelectDefaultBrowser()
                },
                interactionSource = selectInteraction,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .ewTactilePress(selectInteraction, pressedScale = 0.96f)
                    .height(52.dp)
                    .testTag("default_browser_select_button"),
            ) {
                Text(
                    text = stringResource(R.string.default_browser_select),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDismiss()
                },
                enabled = remainingSeconds == 0,
                interactionSource = closeInteraction,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .ewTactilePress(closeInteraction, pressedScale = 0.97f, enabled = remainingSeconds == 0)
                    .height(52.dp)
                    .testTag("default_browser_close_button"),
            ) {
                AnimatedContent(
                    targetState = remainingSeconds,
                    transitionSpec = {
                        (fadeIn(EwMotion.enterTween(160)) + slideInVertically(EwMotion.enterTween(180)) { it / 2 })
                            .togetherWith(fadeOut(EwMotion.exitTween(120)) + slideOutVertically(EwMotion.exitTween(140)) { -it / 2 })
                    },
                    label = "default_browser_countdown_tick",
                ) { sec ->
                    Text(
                        text = if (sec > 0) {
                            stringResource(R.string.default_browser_close_countdown, sec)
                        } else {
                            stringResource(R.string.default_browser_close)
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
    }
}
