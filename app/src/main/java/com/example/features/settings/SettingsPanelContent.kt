package com.example.features.settings

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.BrowserSettings
import com.example.core.model.HomeShortcut
import com.example.core.model.TranslateLanguage
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes

/**
 * Меню настроек: персонализация кнопок главного экрана, производительность (режим без блюра),
 * протоколы безопасности, очистка cookie/кэша, язык перевода и переключатели всех функций браузера.
 */
@Composable
fun SettingsPanelContent(
    settings: BrowserSettings,
    dragHandleModifier: Modifier,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSelectTranslateLanguage: (TranslateLanguage) -> Unit,
    onClearSiteData: () -> Unit,
    onReplayTutorial: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showDragPill: Boolean = false,
    revealProgress: Float = 1f,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val clearedMsg = stringResource(R.string.site_data_cleared)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = if (showDragPill) 10.dp else 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(dragHandleModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showDragPill) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 4.dp)
                        .width(34.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                )
                val closeInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        if (settings.hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onDismiss()
                    },
                    interactionSource = closeInteraction,
                    modifier = Modifier
                        .ewPressScale(closeInteraction, pressedScale = 0.85f)
                        .testTag("settings_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    translationY = (1f - revealProgress) * 18f
                }
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 1. Персонализация кнопок главного экрана
            SettingsSectionLabel(stringResource(R.string.home_buttons_title))
            ShortcutSelectorRow(
                label = stringResource(R.string.home_slot_left),
                selected = settings.homeLeftButton,
                hapticsEnabled = settings.hapticsEnabled,
                tagPrefix = "home_left",
                onSelect = { shortcut ->
                    onUpdateSettings { it.copy(homeLeftButton = shortcut) }
                },
            )
            ShortcutSelectorRow(
                label = stringResource(R.string.home_slot_right),
                selected = settings.homeRightButton,
                hapticsEnabled = settings.hapticsEnabled,
                tagPrefix = "home_right",
                onSelect = { shortcut ->
                    onUpdateSettings { it.copy(homeRightButton = shortcut) }
                },
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 2. Производительность (режим для слабых устройств без блюра)
            SettingsSectionLabel(stringResource(R.string.performance_section_title))
            SettingToggleRow(
                icon = Icons.Rounded.Speed,
                title = stringResource(R.string.settings_low_end_mode),
                description = stringResource(R.string.settings_low_end_mode_desc),
                checked = settings.lowEndDeviceMode,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_low_end_mode",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(lowEndDeviceMode = enabled) }
                },
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 3. Протоколы безопасности
            SettingsSectionLabel(stringResource(R.string.security_section_title))
            SettingToggleRow(
                icon = Icons.Rounded.Https,
                title = stringResource(R.string.settings_https_only),
                description = stringResource(R.string.settings_https_only_desc),
                checked = settings.httpsOnlyMode,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_https_only",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(httpsOnlyMode = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.Security,
                title = stringResource(R.string.settings_safe_browsing),
                description = stringResource(R.string.settings_safe_browsing_desc),
                checked = settings.safeBrowsingEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_safe_browsing",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(safeBrowsingEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.Block,
                title = stringResource(R.string.settings_block_popups),
                description = stringResource(R.string.settings_block_popups_desc),
                checked = settings.blockPopups,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_block_popups",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(blockPopups = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.Cookie,
                title = stringResource(R.string.settings_cookies),
                description = stringResource(R.string.settings_cookies_desc),
                checked = settings.thirdPartyCookies,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_cookies",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(thirdPartyCookies = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.PrivacyTip,
                title = stringResource(R.string.settings_screen_shield),
                description = stringResource(R.string.settings_screen_shield_desc),
                checked = settings.privacyScreenShield,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_screen_shield",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(privacyScreenShield = enabled) }
                },
            )

            // Кнопка очистки cookie и кэша
            val clearDataInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .ewPressScale(clearDataInteraction, pressedScale = 0.97f)
                    .clip(EwShapes.Card)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .clickable(
                        interactionSource = clearDataInteraction,
                        indication = null,
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            onClearSiteData()
                            Toast.makeText(context, clearedMsg, Toast.LENGTH_SHORT).show()
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("clear_site_data_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.clear_site_data),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 3. Язык перевода
            SettingsSectionLabel(stringResource(R.string.translate_lang_label))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TranslateLanguage.entries.forEach { lang ->
                    val selected = lang == settings.translateLanguage
                    val bg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                        },
                        label = "lang_pill_bg",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "lang_pill_fg",
                    )
                    val pillInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .ewPressScale(pillInteraction, pressedScale = 0.92f)
                            .height(38.dp)
                            .clip(EwShapes.Pill)
                            .background(bg)
                            .clickable(
                                interactionSource = pillInteraction,
                                indication = null,
                                onClick = {
                                    if (settings.hapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    onSelectTranslateLanguage(lang)
                                },
                            )
                            .testTag("translate_lang_${lang.code}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = lang.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = fg,
                        )
                    }
                }
            }

            // 4. Функции браузера и интерфейса
            SettingToggleRow(
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.settings_js),
                description = stringResource(R.string.settings_js_desc),
                checked = settings.javaScriptEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_js",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(javaScriptEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.settings_history),
                description = stringResource(R.string.settings_history_desc),
                checked = settings.saveHistory,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_history",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(saveHistory = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.ZoomIn,
                title = stringResource(R.string.settings_zoom),
                description = stringResource(R.string.settings_zoom_desc),
                checked = settings.zoomEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_zoom",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(zoomEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.DesktopWindows,
                title = stringResource(R.string.settings_desktop_default),
                description = stringResource(R.string.settings_desktop_default_desc),
                checked = settings.desktopByDefault,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_desktop_default",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(desktopByDefault = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.Vibration,
                title = stringResource(R.string.settings_haptics),
                description = stringResource(R.string.settings_haptics_desc),
                checked = settings.hapticsEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_haptics",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(hapticsEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.settings_particles),
                description = stringResource(R.string.settings_particles_desc),
                checked = settings.particleAnimationsEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_particles",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(particleAnimationsEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.TouchApp,
                title = stringResource(R.string.settings_hold_dock),
                description = stringResource(R.string.settings_hold_dock_desc),
                checked = settings.holdToHideDockEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_hold_dock",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(holdToHideDockEnabled = enabled) }
                },
            )
            SettingToggleRow(
                icon = Icons.Rounded.Layers,
                title = stringResource(R.string.settings_immersive_cards),
                description = stringResource(R.string.settings_immersive_cards_desc),
                checked = settings.immersiveCardsEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "toggle_immersive_cards",
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(immersiveCardsEnabled = enabled) }
                },
            )
            Spacer(modifier = Modifier.height(6.dp))
            val replayInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .ewPressScale(replayInteraction, pressedScale = 0.97f)
                    .clip(EwShapes.Card)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .clickable(
                        interactionSource = replayInteraction,
                        indication = null,
                        onClick = {
                            if (settings.hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            onReplayTutorial()
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("replay_tutorial_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.tutorial_replay),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
    )
}

@Composable
private fun ShortcutSelectorRow(
    label: String,
    selected: HomeShortcut,
    hapticsEnabled: Boolean,
    tagPrefix: String,
    onSelect: (HomeShortcut) -> Unit,
) {
    val view = LocalView.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.padding(start = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HomeShortcut.entries.forEach { shortcut ->
                val isSelected = shortcut == selected
                val bg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                    },
                    label = "shortcut_bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "shortcut_fg",
                )
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .ewPressScale(interaction, pressedScale = 0.92f)
                        .height(38.dp)
                        .clip(EwShapes.Pill)
                        .background(bg)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                if (hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                onSelect(shortcut)
                            },
                        )
                        .padding(horizontal = 12.dp)
                        .testTag("${tagPrefix}_${shortcut.storageValue}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = shortcut.icon(),
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = shortcut.label(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeShortcut.label(): String = when (this) {
    HomeShortcut.SETTINGS -> stringResource(R.string.shortcut_settings)
    HomeShortcut.RECENT_TABS -> stringResource(R.string.shortcut_recent)
    HomeShortcut.PINNED_TABS -> stringResource(R.string.shortcut_pinned)
    HomeShortcut.BOOKMARKS -> stringResource(R.string.shortcut_bookmarks)
    HomeShortcut.DOWNLOADS -> stringResource(R.string.shortcut_downloads)
    HomeShortcut.HISTORY -> stringResource(R.string.shortcut_history)
}

private fun HomeShortcut.icon(): ImageVector = when (this) {
    HomeShortcut.SETTINGS -> Icons.Rounded.Settings
    HomeShortcut.RECENT_TABS -> Icons.Rounded.FolderCopy
    HomeShortcut.PINNED_TABS -> Icons.Rounded.PushPin
    HomeShortcut.BOOKMARKS -> Icons.Rounded.Bookmark
    HomeShortcut.DOWNLOADS -> Icons.Rounded.Download
    HomeShortcut.HISTORY -> Icons.Rounded.History
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    hapticsEnabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 0.98f)
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCheckedChange(!checked)
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(17.dp),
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
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = {
                if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onCheckedChange(it)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            ),
        )
    }
}
