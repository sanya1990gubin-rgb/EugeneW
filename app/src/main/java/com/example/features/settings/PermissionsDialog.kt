package com.example.features.settings

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.ImageBitmap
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
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.motion.ewTactilePress
import com.example.core.permissions.BrowserPermissionType
import com.example.core.ui.FrostedOverlayDialog
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay

/**
 * Диалог первого запуска с удобным меню разрешений браузера.
 * Позволяет сразу выдать нужные права или пропустить и настроить их позже в Настройках.
 * Оснащён выразительными графиками скорости, каскадным появлением строк, тактильными
 * откликами нажатий и живой анимацией подтверждения выданных прав.
 */
@Composable
fun PermissionsPromptDialog(
    visible: Boolean,
    statuses: Map<BrowserPermissionType, Boolean>,
    hapticsEnabled: Boolean,
    onRequestPermission: (BrowserPermissionType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backdropSnapshot: ImageBitmap? = null,
) {
    val view = LocalView.current

    BackHandler(enabled = visible) {
        onDismiss()
    }

    FrostedOverlayDialog(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 420.dp,
        cornerRadius = 28.dp,
        backdropSnapshot = backdropSnapshot,
        dismissOnBackdropClick = false,
        testTag = "permissions_prompt_dialog",
        modifier = modifier,
    ) {
        val grantedCount = remember(statuses) {
            BrowserPermissionType.entries.count { statuses[it] == true }
        }
        val shieldPop = remember { Animatable(1f) }
        LaunchedEffect(grantedCount) {
            if (grantedCount > 0) {
                shieldPop.snapTo(1.22f)
                shieldPop.animateTo(1f, EwMotion.BounceSpringFloat)
            }
        }
        val breatheTx = rememberInfiniteTransition(label = "perm_shield_breathe")
        val ringScale by breatheTx.animateFloat(
            initialValue = 1f,
            targetValue = 1.24f,
            animationSpec = infiniteRepeatable(
                animation = EwMotion.pulseTween(1800),
                repeatMode = RepeatMode.Restart,
            ),
            label = "perm_shield_ring_scale",
        )
        val ringAlpha by breatheTx.animateFloat(
            initialValue = 0.34f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = EwMotion.pulseTween(1800),
                repeatMode = RepeatMode.Restart,
            ),
            label = "perm_shield_ring_alpha",
        )

        val continueInteraction = remember { MutableInteractionSource() }
        val skipInteraction = remember { MutableInteractionSource() }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Hero shield icon with breathing aura ring + celebratory pop on grant
            Box(
                modifier = Modifier.size(72.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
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
                        .size(56.dp)
                        .graphicsLayer {
                            scaleX = shieldPop.value
                            scaleY = shieldPop.value
                        }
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

            BrowserPermissionType.entries.forEachIndexed { index, type ->
                val granted = statuses[type] == true
                val rowReveal = remember(type) { Animatable(0f) }
                LaunchedEffect(visible, type) {
                    if (visible) {
                        rowReveal.snapTo(0f)
                        delay(55L * index)
                        rowReveal.animateTo(
                            targetValue = 1f,
                            animationSpec = EwMotion.enterTween(320),
                        )
                    }
                }
                PermissionEntryRow(
                    type = type,
                    isSystemGranted = granted,
                    siteToggleEnabled = null,
                    hapticsEnabled = hapticsEnabled,
                    onRequestClick = { onRequestPermission(type) },
                    onToggleSiteAccess = null,
                    modifier = Modifier.graphicsLayer {
                        val p = rowReveal.value
                        alpha = p.coerceIn(0f, 1f)
                        translationY = (1f - p) * 28f
                        val s = 0.94f + 0.06f * p
                        scaleX = s
                        scaleY = s
                    },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onDismiss()
                },
                interactionSource = continueInteraction,
                shape = EwShapes.Card,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .ewTactilePress(continueInteraction, pressedScale = 0.96f)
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
                interactionSource = skipInteraction,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .ewPressScale(skipInteraction, pressedScale = 1.06f)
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
    val grantFlash = remember(type) { Animatable(0f) }

    LaunchedEffect(isSystemGranted) {
        if (isSystemGranted && !isSafeAlwaysActive) {
            grantFlash.snapTo(1f)
            grantFlash.animateTo(0f, EwMotion.enterTween(520))
        }
    }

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
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
        },
        animationSpec = EwMotion.standardTween(260),
        label = "perm_badge_bg",
    )
    val badgeFg by animateColorAsState(
        targetValue = if (isSystemGranted || isSafeAlwaysActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = EwMotion.standardTween(260),
        label = "perm_badge_fg",
    )

    val rowBorderAlpha = grantFlash.value * 0.65f
    val rowBgColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)
    val primaryColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewTactilePress(interaction, pressedScale = 0.975f, enabled = !isSystemGranted && !isSafeAlwaysActive)
            .clip(EwShapes.Card)
            .background(rowBgColor)
            .then(
                if (rowBorderAlpha > 0.02f) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = primaryColor.copy(alpha = rowBorderAlpha),
                        shape = EwShapes.Card,
                    )
                } else {
                    Modifier
                },
            )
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
                .graphicsLayer {
                    val pop = 1f + grantFlash.value * 0.18f
                    scaleX = pop
                    scaleY = pop
                }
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
            else -> {
                AnimatedContent(
                    targetState = isSystemGranted,
                    transitionSpec = {
                        (fadeIn(EwMotion.enterTween(180)) + scaleIn(initialScale = 0.72f, animationSpec = EwMotion.overshootTween(320)))
                            .togetherWith(fadeOut(EwMotion.exitTween(130)) + scaleOut(targetScale = 0.75f, animationSpec = EwMotion.exitTween(130)))
                    },
                    label = "perm_action_morph_${type.name}",
                ) { granted ->
                    if (granted) {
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
                    } else {
                        val btnInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .ewPressScale(btnInteraction, pressedScale = 1.09f)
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
    }
}
