package com.example.features.settings

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.ewPressScale
import com.example.core.permissions.BrowserPermissionType
import com.example.ui.theme.EwShapes

/**
 * Диалог первого запуска с удобным меню разрешений браузера.
 * Позволяет сразу выдать нужные права или пропустить и настроить их позже в Настройках.
 */
@Composable
fun PermissionsPromptDialog(
    visible: Boolean,
    statuses: Map<BrowserPermissionType, Boolean>,
    hapticsEnabled: Boolean,
    onRequestPermission: (BrowserPermissionType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val view = LocalView.current
    val appear = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.64f, stiffness = 340f),
        )
    }

    BackHandler(enabled = true) {
        onDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * appear.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        NaturalBlurSurface(
            shape = EwShapes.Panel,
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    val p = appear.value
                    val s = 0.90f + 0.10f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 32f
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("permissions_prompt_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.permissions_prompt_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.permissions_prompt_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                BrowserPermissionType.entries.forEach { type ->
                    val granted = statuses[type] == true
                    PermissionEntryRow(
                        type = type,
                        isSystemGranted = granted,
                        siteToggleEnabled = null,
                        hapticsEnabled = hapticsEnabled,
                        onRequestClick = { onRequestPermission(type) },
                        onToggleSiteAccess = null,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDismiss()
                    },
                    shape = EwShapes.Card,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("permissions_prompt_continue_button"),
                ) {
                    Text(
                        text = stringResource(R.string.permissions_prompt_continue),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                TextButton(
                    onClick = {
                        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDismiss()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("permissions_prompt_skip_button"),
                ) {
                    Text(
                        text = stringResource(R.string.permissions_prompt_skip),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Единая карточка разрешения, используемая и в стартовом окне, и в папке «Разрешения» в Настройках.
 */
@Composable
fun PermissionEntryRow(
    type: BrowserPermissionType,
    isSystemGranted: Boolean,
    siteToggleEnabled: Boolean?,
    hapticsEnabled: Boolean,
    onRequestClick: () -> Unit,
    onToggleSiteAccess: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val isSafeAlwaysActive = type == BrowserPermissionType.FILES_SAFE_PICKER
    val interaction = remember { MutableInteractionSource() }

    val icon: ImageVector = when (type) {
        BrowserPermissionType.CAMERA -> Icons.Rounded.CameraAlt
        BrowserPermissionType.MICROPHONE -> Icons.Rounded.Mic
        BrowserPermissionType.LOCATION -> Icons.Rounded.LocationOn
        BrowserPermissionType.NOTIFICATIONS -> Icons.Rounded.Notifications
        BrowserPermissionType.FILES_SAFE_PICKER -> Icons.Rounded.FolderOpen
    }
    val title = when (type) {
        BrowserPermissionType.CAMERA -> stringResource(R.string.permission_camera_title)
        BrowserPermissionType.MICROPHONE -> stringResource(R.string.permission_mic_title)
        BrowserPermissionType.LOCATION -> stringResource(R.string.permission_location_title)
        BrowserPermissionType.NOTIFICATIONS -> stringResource(R.string.permission_notifications_title)
        BrowserPermissionType.FILES_SAFE_PICKER -> stringResource(R.string.permission_files_title)
    }
    val desc = when (type) {
        BrowserPermissionType.CAMERA -> stringResource(R.string.permission_camera_desc)
        BrowserPermissionType.MICROPHONE -> stringResource(R.string.permission_mic_desc)
        BrowserPermissionType.LOCATION -> stringResource(R.string.permission_location_desc)
        BrowserPermissionType.NOTIFICATIONS -> stringResource(R.string.permission_notifications_desc)
        BrowserPermissionType.FILES_SAFE_PICKER -> stringResource(R.string.permission_files_desc)
    }

    val badgeBg by animateColorAsState(
        targetValue = if (isSystemGranted || isSafeAlwaysActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
        },
        label = "perm_badge_bg",
    )
    val badgeFg by animateColorAsState(
        targetValue = if (isSystemGranted || isSafeAlwaysActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "perm_badge_fg",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 1.02f, enabled = !isSystemGranted && !isSafeAlwaysActive)
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !isSystemGranted && !isSafeAlwaysActive,
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onRequestClick()
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("permission_row_${type.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeFg,
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        when {
            isSafeAlwaysActive -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(EwShapes.Pill)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.permission_status_always_safe),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            isSystemGranted && onToggleSiteAccess != null && siteToggleEnabled != null -> {
                Switch(
                    checked = siteToggleEnabled,
                    onCheckedChange = {
                        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onToggleSiteAccess(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    ),
                )
            }
            isSystemGranted -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(EwShapes.Pill)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.permission_status_granted),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            else -> {
                val btnInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .ewPressScale(btnInteraction, pressedScale = 1.07f)
                        .clip(EwShapes.Pill)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(
                            interactionSource = btnInteraction,
                            indication = null,
                            onClick = {
                                if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onRequestClick()
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("permission_allow_button_${type.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.permission_action_allow),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
