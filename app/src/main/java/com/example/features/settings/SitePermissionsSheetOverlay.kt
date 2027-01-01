package com.example.features.settings

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserSettings
import com.example.core.model.SiteSecurityPolicy
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.permissions.BrowserPermissionType
import com.example.core.permissions.BrowserPermissionsHelper
import kotlinx.coroutines.launch

/**
 * Вычисленные эффективные правила безопасности для конкретного домена
 * (с учётом глобальных настроек браузера и локальных переопределений сайта).
 */
data class EffectiveSitePolicy(
    val blockAds: Boolean,
    val blockTrackers: Boolean,
    val httpsOnly: Boolean,
    val javaScriptEnabled: Boolean,
    val thirdPartyCookies: Boolean,
    val allowCamera: Boolean,
    val allowMic: Boolean,
    val allowLocation: Boolean,
    val permissionsRevoked: Boolean,
    val hasCustomOverrides: Boolean,
)

fun resolveEffectiveSitePolicy(
    settings: BrowserSettings,
    policy: SiteSecurityPolicy?,
): EffectiveSitePolicy {
    val p = policy ?: SiteSecurityPolicy()
    val hasOverrides = p.blockAdsOverride != null ||
        p.blockTrackersOverride != null ||
        p.httpsOnlyOverride != null ||
        p.javaScriptEnabledOverride != null ||
        p.thirdPartyCookiesOverride != null ||
        p.allowCamera ||
        p.allowMic ||
        p.allowLocation ||
        p.permissionsRevoked
    return EffectiveSitePolicy(
        blockAds = p.blockAdsOverride ?: settings.blockAds,
        blockTrackers = p.blockTrackersOverride ?: settings.blockTrackers,
        httpsOnly = p.httpsOnlyOverride ?: settings.httpsOnlyMode,
        javaScriptEnabled = p.javaScriptEnabledOverride ?: settings.javaScriptEnabled,
        thirdPartyCookies = p.thirdPartyCookiesOverride ?: settings.thirdPartyCookies,
        allowCamera = p.allowCamera && !p.permissionsRevoked,
        allowMic = p.allowMic && !p.permissionsRevoked,
        allowLocation = p.allowLocation && !p.permissionsRevoked,
        permissionsRevoked = p.permissionsRevoked,
        hasCustomOverrides = hasOverrides,
    )
}

/**
 * Монохромное матовое меню разрешений сайта, открывающееся свайпом двумя пальцами вверх по домену.
 * Позволяет управлять реальными правилами безопасности домена, правами камеры/микрофона/геопозиции
 * и переходить к системным разрешениям приложения.
 */
@Composable
fun SitePermissionsSheetOverlay(
    visible: Boolean,
    domain: String,
    isSecure: Boolean,
    settings: BrowserSettings,
    policy: SiteSecurityPolicy?,
    anchorBoundsInRoot: Rect = Rect.Zero,
    backdropSnapshot: ImageBitmap? = null,
    hapticsEnabled: Boolean,
    blurEnabled: Boolean,
    onUpdateSitePolicy: (String, (SiteSecurityPolicy) -> SiteSecurityPolicy) -> Unit,
    onResetSitePolicy: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val hasHardwareBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur

    val progress = remember(domain) { Animatable(0f) }
    var isDismissing by remember(domain) { mutableStateOf(false) }

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val animateDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                progress.animateTo(0f, EwMotion.exitTween(150))
                onDismiss()
            }
        }
    }

    LaunchedEffect(domain) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.70f, stiffness = 360f),
        )
    }

    BackHandler(enabled = true) {
        animateDismiss()
    }

    val effective = remember(settings, policy) {
        resolveEffectiveSitePolicy(settings = settings, policy = policy)
    }
    val systemStatuses = remember(visible, domain) {
        BrowserPermissionsHelper.snapshotStatuses(context)
    }

    val sheetShape = remember { RoundedCornerShape(30.dp) }
    val cardTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = when {
            hasHardwareBlur && isDark -> 0.74f
            hasHardwareBlur -> 0.82f
            isDark -> 0.96f
            else -> 0.98f
        },
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (if (isDark) 0.42f else 0.24f) * progress.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    tick()
                    animateDismiss()
                },
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val screenH = with(density) { maxHeight.toPx() }
        val maxSheetHeight = (maxHeight * 0.78f).coerceIn(300.dp, 640.dp)
        val originX = if (anchorBoundsInRoot != Rect.Zero && with(density) { maxWidth.toPx() } > 1f) {
            (anchorBoundsInRoot.center.x / with(density) { maxWidth.toPx() }).coerceIn(0.2f, 0.8f)
        } else {
            0.5f
        }
        val risePx = with(density) { 42.dp.toPx() }

        NaturalBlurSurface(
            shape = sheetShape,
            elevation = NaturalBlurElevation.Primary,
            tintColor = cardTint,
            snapshotBackdrop = backdropSnapshot,
            blurEnabledOverride = blurEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .heightIn(max = maxSheetHeight)
                .graphicsLayer {
                    val p = progress.value
                    val clampedAlpha = p.coerceIn(0f, 1f)
                    alpha = clampedAlpha
                    val s = 0.86f + 0.14f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * (risePx + screenH * 0.04f)
                    transformOrigin = TransformOrigin(originX, 1f)
                }
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.11f),
                    shape = sheetShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("site_permissions_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                // Шапка: иконка + домен + кнопка закрытия
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isSecure) Icons.Rounded.Lock else Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = domain,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isSecure) {
                                "Защищённое соединение · настройки сайта"
                            } else {
                                "Незащищённое соединение · настройки сайта"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val closeInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            tick()
                            animateDismiss()
                        },
                        interactionSource = closeInteraction,
                        modifier = Modifier
                            .ewPressScale(closeInteraction, pressedScale = 0.88f)
                            .testTag("site_perm_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть настройки сайта",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (effective.permissionsRevoked) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Разрешения этого сайта были автоматически отозваны из-за цепочки перенаправлений.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    SectionLabel("Защита и контент")

                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Block,
                        title = "Блокировка рекламы",
                        checked = effective.blockAds,
                        testTag = "site_perm_toggle_ads",
                        onToggle = {
                            tick()
                            val next = !effective.blockAds
                            onUpdateSitePolicy(domain) { it.copy(blockAdsOverride = next) }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Shield,
                        title = "Защита от трекеров",
                        checked = effective.blockTrackers,
                        testTag = "site_perm_toggle_trackers",
                        onToggle = {
                            tick()
                            val next = !effective.blockTrackers
                            onUpdateSitePolicy(domain) { it.copy(blockTrackersOverride = next) }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "Только HTTPS",
                        checked = effective.httpsOnly,
                        testTag = "site_perm_toggle_https",
                        onToggle = {
                            tick()
                            val next = !effective.httpsOnly
                            onUpdateSitePolicy(domain) { it.copy(httpsOnlyOverride = next) }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Code,
                        title = "JavaScript",
                        checked = effective.javaScriptEnabled,
                        testTag = "site_perm_toggle_js",
                        onToggle = {
                            tick()
                            val next = !effective.javaScriptEnabled
                            onUpdateSitePolicy(domain) { it.copy(javaScriptEnabledOverride = next) }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Cookie,
                        title = "Сторонние cookie",
                        checked = effective.thirdPartyCookies,
                        testTag = "site_perm_toggle_cookies",
                        onToggle = {
                            tick()
                            val next = !effective.thirdPartyCookies
                            onUpdateSitePolicy(domain) { it.copy(thirdPartyCookiesOverride = next) }
                        },
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    SectionLabel("Доступ сайта к устройству")

                    SitePermissionToggleRow(
                        icon = Icons.Rounded.CameraAlt,
                        title = "Камера",
                        subtitle = if (systemStatuses[BrowserPermissionType.CAMERA] == true) "Разрешено в системе" else "Нужен доступ в Android",
                        checked = effective.allowCamera,
                        testTag = "site_perm_toggle_camera",
                        onToggle = {
                            tick()
                            val next = !effective.allowCamera
                            onUpdateSitePolicy(domain) {
                                it.copy(
                                    allowCamera = next,
                                    permissionsRevoked = if (next) false else it.permissionsRevoked,
                                )
                            }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.Mic,
                        title = "Микрофон",
                        subtitle = if (systemStatuses[BrowserPermissionType.MICROPHONE] == true) "Разрешено в системе" else "Нужен доступ в Android",
                        checked = effective.allowMic,
                        testTag = "site_perm_toggle_mic",
                        onToggle = {
                            tick()
                            val next = !effective.allowMic
                            onUpdateSitePolicy(domain) {
                                it.copy(
                                    allowMic = next,
                                    permissionsRevoked = if (next) false else it.permissionsRevoked,
                                )
                            }
                        },
                    )
                    SitePermissionToggleRow(
                        icon = Icons.Rounded.LocationOn,
                        title = "Геопозиция",
                        subtitle = if (systemStatuses[BrowserPermissionType.LOCATION] == true) "Разрешено в системе" else "Нужен доступ в Android",
                        checked = effective.allowLocation,
                        testTag = "site_perm_toggle_location",
                        onToggle = {
                            tick()
                            val next = !effective.allowLocation
                            onUpdateSitePolicy(domain) {
                                it.copy(
                                    allowLocation = next,
                                    permissionsRevoked = if (next) false else it.permissionsRevoked,
                                )
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    SectionLabel("Системные разрешения браузера")

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SystemPermChip(
                            icon = Icons.Rounded.CameraAlt,
                            label = "Камера",
                            granted = systemStatuses[BrowserPermissionType.CAMERA] == true,
                            modifier = Modifier.weight(1f),
                        )
                        SystemPermChip(
                            icon = Icons.Rounded.Mic,
                            label = "Звук",
                            granted = systemStatuses[BrowserPermissionType.MICROPHONE] == true,
                            modifier = Modifier.weight(1f),
                        )
                        SystemPermChip(
                            icon = Icons.Rounded.LocationOn,
                            label = "Гео",
                            granted = systemStatuses[BrowserPermissionType.LOCATION] == true,
                            modifier = Modifier.weight(1f),
                        )
                        SystemPermChip(
                            icon = Icons.Rounded.Notifications,
                            label = "Увед.",
                            granted = systemStatuses[BrowserPermissionType.NOTIFICATIONS] == true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val settingsInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .ewPressScale(settingsInteraction, pressedScale = 0.96f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .clickable(
                                    interactionSource = settingsInteraction,
                                    indication = null,
                                    onClick = {
                                        tick()
                                        try {
                                            context.startActivity(BrowserPermissionsHelper.createAppSettingsIntent(context))
                                        } catch (_: Exception) {
                                        }
                                    },
                                )
                                .padding(horizontal = 12.dp)
                                .testTag("site_perm_open_system_settings"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "В Android",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        val resetInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .ewPressScale(
                                    resetInteraction,
                                    pressedScale = 0.96f,
                                    enabled = effective.hasCustomOverrides,
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (effective.hasCustomOverrides) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                    },
                                )
                                .clickable(
                                    interactionSource = resetInteraction,
                                    indication = null,
                                    enabled = effective.hasCustomOverrides,
                                    onClick = {
                                        tick()
                                        onResetSitePolicy(domain)
                                    },
                                )
                                .padding(horizontal = 12.dp)
                                .testTag("site_perm_reset_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = if (effective.hasCustomOverrides) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Сбросить",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (effective.hasCustomOverrides) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun SitePermissionToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    testTag: String,
    subtitle: String? = null,
    onToggle: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        },
        animationSpec = EwMotion.enterTween(180),
        label = "site_perm_track_$testTag",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "site_perm_thumb_$testTag",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = EwMotion.enterTween(180),
        label = "site_perm_thumb_color_$testTag",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

@Composable
private fun SystemPermChip(
    icon: ImageVector,
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (granted) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
                },
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            },
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (granted) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (granted) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
