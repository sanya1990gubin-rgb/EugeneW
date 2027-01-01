package com.example.features.settings

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.AppUpdateChecker
import com.example.core.model.AnimationMode
import com.example.core.model.DeviceLayoutMode
import com.example.core.model.BrowserSettings
import com.example.core.model.HomeShortcut
import com.example.core.model.TranslateLanguage
import com.example.core.motion.EwMotion
import com.example.core.motion.EwWaveRevealRow
import com.example.core.motion.ewPressScale
import com.example.core.permissions.BrowserPermissionType
import com.example.core.permissions.BrowserPermissionsHelper
import com.example.core.security.BiometricLockHelper
import com.example.core.security.OrbotStatus
import com.example.core.security.PrivacyPolicyDialog
import com.example.core.security.ProxyAndDiagnostics
import com.example.core.model.ProxyMode
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.theme.EwShapes

private enum class SettingsFolder {
    INTERFACE,
    PERFORMANCE,
    SECURITY,
    PERMISSIONS,
    UPDATES_ABOUT,
    BETA,
}

/**
 * Меню настроек, структурированное по папкам (категориям):
 * - Интерфейс и кнопки
 * - Производительность и блюр
 * - Безопасность и сайты
 * - Обновления и о браузере (GitHub)
 */
@Composable
fun SettingsPanelContent(
    settings: BrowserSettings,
    dragHandleModifier: Modifier,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSelectTranslateLanguage: (TranslateLanguage) -> Unit,
    onClearSiteData: () -> Unit,
    onReplayTutorial: () -> Unit = {},
    updateState: AppUpdateChecker.UpdateState = AppUpdateChecker.UpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    permissionStatuses: Map<BrowserPermissionType, Boolean> = emptyMap(),
    onRequestPermission: (BrowserPermissionType) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showDragPill: Boolean = false,
    revealProgress: Float = 1f,
    isSheetClosed: Boolean = false,
    sheetProgressProvider: (() -> Float)? = null,
    onSheetDragStart: (() -> Unit)? = null,
    onSheetDragDelta: ((Float) -> Unit)? = null,
    onSheetDragEnd: ((Float) -> Unit)? = null,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val clearedMsg = stringResource(R.string.site_data_cleared)
    var selectedFolder by remember { mutableStateOf<SettingsFolder?>(null) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var orbotStatus by remember { mutableStateOf<OrbotStatus?>(null) }
    var proxyInput by remember(settings.customProxyAddress) { mutableStateOf(settings.customProxyAddress) }
    val webViewInfo = remember(context) { ProxyAndDiagnostics.getWebViewVersionInfo(context) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val currentProgressProvider by rememberUpdatedState(sheetProgressProvider)
    val currentOnSheetDragStart by rememberUpdatedState(onSheetDragStart)
    val currentOnSheetDragDelta by rememberUpdatedState(onSheetDragDelta)
    val currentOnSheetDragEnd by rememberUpdatedState(onSheetDragEnd)

    LaunchedEffect(isSheetClosed) {
        if (isSheetClosed) {
            selectedFolder = null
        }
    }

    LaunchedEffect(selectedFolder, settings.betaUnlocked) {
        if (!settings.betaUnlocked && selectedFolder == SettingsFolder.BETA) {
            selectedFolder = null
        }
        scrollState.scrollTo(0)
    }

    BackHandler(enabled = selectedFolder != null) {
        selectedFolder = null
    }

    val sheetNestedScroll = remember(scrollState) {
        object : NestedScrollConnection {
            private var draggingSheet = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val deltaCb = currentOnSheetDragDelta ?: return Offset.Zero
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val progressNow = currentProgressProvider?.invoke() ?: 1f
                if (draggingSheet || (progressNow < 0.995f && available.y != 0f)) {
                    if (!draggingSheet) {
                        draggingSheet = true
                        currentOnSheetDragStart?.invoke()
                    }
                    deltaCb(available.y)
                    return Offset(0f, available.y)
                }
                if (scrollState.value == 0 && available.y > 0f) {
                    draggingSheet = true
                    currentOnSheetDragStart?.invoke()
                    deltaCb(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val deltaCb = currentOnSheetDragDelta ?: return Offset.Zero
                if (source == NestedScrollSource.UserInput && scrollState.value == 0 && available.y > 0f) {
                    if (!draggingSheet) {
                        draggingSheet = true
                        currentOnSheetDragStart?.invoke()
                    }
                    deltaCb(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (draggingSheet) {
                    draggingSheet = false
                    currentOnSheetDragEnd?.invoke(available.y)
                    return available
                }
                val progressNow = currentProgressProvider?.invoke() ?: 1f
                if (progressNow < 0.995f && currentOnSheetDragEnd != null) {
                    currentOnSheetDragEnd?.invoke(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val tick = {
        if (settings.hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val headerTitle = when (selectedFolder) {
        null -> stringResource(R.string.settings_title)
        SettingsFolder.INTERFACE -> stringResource(R.string.settings_folder_interface)
        SettingsFolder.PERFORMANCE -> stringResource(R.string.settings_folder_performance)
        SettingsFolder.SECURITY -> stringResource(R.string.settings_folder_security)
        SettingsFolder.PERMISSIONS -> stringResource(R.string.settings_folder_permissions)
        SettingsFolder.UPDATES_ABOUT -> stringResource(R.string.settings_folder_updates)
        SettingsFolder.BETA -> stringResource(R.string.settings_folder_beta)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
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
                if (selectedFolder != null) {
                    val backInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            tick()
                            selectedFolder = null
                        },
                        interactionSource = backInteraction,
                        modifier = Modifier
                            .ewPressScale(backInteraction, pressedScale = 1.08f)
                            .testTag("settings_back_folder_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (selectedFolder != null) 2.dp else 6.dp),
                )
                val closeInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        tick()
                        onDismiss()
                    },
                    interactionSource = closeInteraction,
                    modifier = Modifier
                        .ewPressScale(closeInteraction, pressedScale = 1.08f)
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

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = (1f - revealProgress) * 18f
                }
                .then(
                    if (onSheetDragDelta != null) Modifier.nestedScroll(sheetNestedScroll) else Modifier,
                ),
        ) {
            AnimatedContent(
                targetState = selectedFolder,
                transitionSpec = {
                    val enteringFolder = targetState != null && initialState == null
                    val enter = slideInHorizontally(
                        animationSpec = EwMotion.SheetEnterSpring,
                    ) { width -> if (enteringFolder) width / 3 else -width / 3 } +
                        fadeIn(animationSpec = tween(durationMillis = 160))
                    val exit = slideOutHorizontally(
                        animationSpec = EwMotion.SheetEnterSpring,
                    ) { width -> if (enteringFolder) -width / 3 else width / 3 } +
                        fadeOut(animationSpec = tween(durationMillis = 120))
                    enter.togetherWith(exit)
                },
                label = "settings_folder_navigation",
            ) { folder ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (folder) {
                        null -> {
                            val hasUpdate = updateState is AppUpdateChecker.UpdateState.UpdateAvailable
                            val updatesDesc = if (updateState is AppUpdateChecker.UpdateState.UpdateAvailable) {
                                stringResource(
                                    R.string.settings_folder_updates_available_desc,
                                    updateState.latestVersion,
                                )
                            } else {
                                stringResource(
                                    R.string.settings_folder_updates_desc,
                                    AppUpdateChecker.currentVersionName,
                                )
                            }

                            val betaOffset = if (settings.betaUnlocked) 1 else 0
                            EwWaveRevealRow(
                                bottomOrder = 4 + betaOffset,
                                animationsEnabled = settings.animationsEnabled,
                                replayKey = !isSheetClosed,
                                isActive = !isSheetClosed,
                            ) {
                                SettingsFolderCard(
                                    icon = Icons.Rounded.Tune,
                                    title = stringResource(R.string.settings_folder_interface),
                                    description = stringResource(R.string.settings_folder_interface_desc),
                                    testTag = "settings_folder_interface",
                                    onClick = {
                                        tick()
                                        selectedFolder = SettingsFolder.INTERFACE
                                    },
                                )
                            }
                            EwWaveRevealRow(
                                bottomOrder = 3 + betaOffset,
                                animationsEnabled = settings.animationsEnabled,
                                replayKey = !isSheetClosed,
                                isActive = !isSheetClosed,
                            ) {
                                SettingsFolderCard(
                                    icon = Icons.Rounded.BlurOn,
                                    title = stringResource(R.string.settings_folder_performance),
                                    description = stringResource(R.string.settings_folder_performance_desc),
                                    testTag = "settings_folder_performance",
                                    onClick = {
                                        tick()
                                        selectedFolder = SettingsFolder.PERFORMANCE
                                    },
                                )
                            }
                            EwWaveRevealRow(
                                bottomOrder = 2 + betaOffset,
                                animationsEnabled = settings.animationsEnabled,
                                replayKey = !isSheetClosed,
                                isActive = !isSheetClosed,
                            ) {
                                SettingsFolderCard(
                                    icon = Icons.Rounded.Security,
                                    title = stringResource(R.string.settings_folder_security),
                                    description = stringResource(R.string.settings_folder_security_desc),
                                    testTag = "settings_folder_security",
                                    onClick = {
                                        tick()
                                        selectedFolder = SettingsFolder.SECURITY
                                    },
                                )
                            }
                            EwWaveRevealRow(
                                bottomOrder = 1 + betaOffset,
                                animationsEnabled = settings.animationsEnabled,
                                replayKey = !isSheetClosed,
                                isActive = !isSheetClosed,
                            ) {
                                SettingsFolderCard(
                                    icon = Icons.Rounded.Shield,
                                    title = stringResource(R.string.settings_folder_permissions),
                                    description = stringResource(R.string.settings_folder_permissions_desc),
                                    testTag = "settings_folder_permissions",
                                    onClick = {
                                        tick()
                                        selectedFolder = SettingsFolder.PERMISSIONS
                                    },
                                )
                            }
                            EwWaveRevealRow(
                                bottomOrder = betaOffset,
                                animationsEnabled = settings.animationsEnabled,
                                replayKey = !isSheetClosed,
                                isActive = !isSheetClosed,
                            ) {
                                SettingsFolderCard(
                                    icon = Icons.Rounded.SystemUpdate,
                                    title = stringResource(R.string.settings_folder_updates),
                                    description = updatesDesc,
                                    showBadgeDot = hasUpdate,
                                    highlightDescription = hasUpdate,
                                    testTag = "settings_folder_updates",
                                    onClick = {
                                        tick()
                                        selectedFolder = SettingsFolder.UPDATES_ABOUT
                                    },
                                )
                            }
                            if (settings.betaUnlocked) {
                                EwWaveRevealRow(
                                    bottomOrder = 0,
                                    animationsEnabled = settings.animationsEnabled,
                                    replayKey = !isSheetClosed,
                                    isActive = !isSheetClosed,
                                ) {
                                    SettingsFolderCard(
                                        icon = Icons.Rounded.Science,
                                        title = stringResource(R.string.settings_folder_beta),
                                        description = stringResource(R.string.settings_folder_beta_desc),
                                        testTag = "settings_folder_beta",
                                        onClick = {
                                            tick()
                                            selectedFolder = SettingsFolder.BETA
                                        },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        SettingsFolder.INTERFACE -> {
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

                            Spacer(modifier = Modifier.height(2.dp))
                            SettingsSectionLabel(stringResource(R.string.translate_lang_label))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                            .ewPressScale(pillInteraction, pressedScale = 1.07f)
                                            .height(38.dp)
                                            .clip(EwShapes.Pill)
                                            .background(bg)
                                            .clickable(
                                                interactionSource = pillInteraction,
                                                indication = null,
                                                onClick = {
                                                    tick()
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
                            Spacer(modifier = Modifier.height(4.dp))
                            SettingsSectionLabel("Живой браузер 1.3")
                            SettingToggleRow(
                                icon = Icons.Rounded.Palette,
                                title = "Цвет сайта в доке",
                                description = "Пилюля и акценты плавно перетекают в оттенок страницы",
                                checked = settings.siteThemeColorEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_site_theme_color",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(siteThemeColorEnabled = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Swipe,
                                title = "Жидкие свайпы от края",
                                description = "Тянущаяся капля «назад» и «вперёд» по краям экрана",
                                checked = settings.edgeGesturesEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_edge_gestures",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(edgeGesturesEnabled = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Refresh,
                                title = stringResource(R.string.pull_cord_refresh_title),
                                description = stringResource(R.string.pull_cord_refresh_desc),
                                checked = settings.dotPullRefreshEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_dot_pull_refresh",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(dotPullRefreshEnabled = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Preview,
                                title = "Заглянуть по ссылке",
                                description = "Долгое нажатие открывает живое окошко предпросмотра",
                                checked = settings.linkPeekEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_link_peek",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(linkPeekEnabled = enabled) }
                                },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        SettingsFolder.PERFORMANCE -> {
                            SettingToggleRow(
                                icon = Icons.Rounded.Grain,
                                title = stringResource(R.string.settings_background_dots),
                                description = stringResource(R.string.settings_background_dots_desc),
                                checked = settings.backgroundDotsEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_background_dots",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(backgroundDotsEnabled = enabled) }
                                },
                            )
                            SettingsSectionLabel("Режим анимаций")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val modes = listOf(
                                    AnimationMode.MAXIMUM to "Максимум",
                                    AnimationMode.CALM to "Спокойно",
                                    AnimationMode.OFF to "Выкл",
                                )
                                modes.forEach { (mode, label) ->
                                    val selected = settings.animationMode == mode &&
                                        (settings.animationsEnabled || mode == AnimationMode.OFF)
                                    val bg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                        },
                                        label = "anim_mode_bg",
                                    )
                                    val fg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        label = "anim_mode_fg",
                                    )
                                    val pillInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .ewPressScale(pillInteraction, pressedScale = 0.94f)
                                            .height(42.dp)
                                            .clip(EwShapes.Pill)
                                            .background(bg)
                                            .clickable(
                                                interactionSource = pillInteraction,
                                                indication = null,
                                                onClick = {
                                                    tick()
                                                    onUpdateSettings {
                                                        it.copy(
                                                            animationMode = mode,
                                                            animationsEnabled = mode != AnimationMode.OFF,
                                                        )
                                                    }
                                                },
                                            )
                                            .testTag("animation_mode_${mode.storageValue}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            val currentDeviceInfo = com.example.core.ui.LocalDeviceLayoutInfo.current
                            SettingsSectionLabel("Режим устройства")
                            Text(
                                text = "Определено автоматически: ${currentDeviceInfo.detectionLabelRu}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val layoutModes = listOf(
                                    DeviceLayoutMode.AUTO to "Авто",
                                    DeviceLayoutMode.PHONE to "Телефон",
                                    DeviceLayoutMode.TABLET to "Планшет",
                                )
                                layoutModes.forEach { (layoutMode, label) ->
                                    val selected = settings.deviceLayoutMode == layoutMode
                                    val bg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                        },
                                        label = "device_mode_bg",
                                    )
                                    val fg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        label = "device_mode_fg",
                                    )
                                    val pillInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .ewPressScale(pillInteraction, pressedScale = 0.94f)
                                            .height(42.dp)
                                            .clip(EwShapes.Pill)
                                            .background(bg)
                                            .clickable(
                                                interactionSource = pillInteraction,
                                                indication = null,
                                                onClick = {
                                                    tick()
                                                    onUpdateSettings {
                                                        it.copy(deviceLayoutMode = layoutMode)
                                                    }
                                                },
                                            )
                                            .testTag("device_mode_${layoutMode.storageValue}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            SettingToggleRow(
                                icon = Icons.Rounded.BatterySaver,
                                title = "Учитывать систему и батарею",
                                description = "Автоматически снижать движение при экономии заряда и системном флаге",
                                checked = settings.respectSystemMotion,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_respect_system_motion",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(respectSystemMotion = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Animation,
                                title = stringResource(R.string.settings_animations),
                                description = stringResource(R.string.settings_animations_desc),
                                checked = settings.animationsEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_animations",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings {
                                        it.copy(
                                            animationsEnabled = enabled,
                                            animationMode = if (enabled && it.animationMode == AnimationMode.OFF) {
                                                AnimationMode.MAXIMUM
                                            } else if (!enabled) {
                                                AnimationMode.OFF
                                            } else {
                                                it.animationMode
                                            },
                                        )
                                    }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.ScreenRotation,
                                title = stringResource(R.string.settings_gyro_logo),
                                description = stringResource(R.string.settings_gyro_logo_desc),
                                checked = settings.gyroLogoPerspectiveEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_gyro_logo",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(gyroLogoPerspectiveEnabled = enabled) }
                                },
                            )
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
                            SettingToggleRow(
                                icon = Icons.Rounded.BlurOn,
                                title = stringResource(R.string.settings_dock_orb_blur),
                                description = stringResource(R.string.settings_dock_orb_blur_desc),
                                checked = settings.dockOrbBlurEnabled && !settings.lowEndDeviceMode,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_dock_orb_blur",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings {
                                        it.copy(
                                            dockOrbBlurEnabled = enabled,
                                            lowEndDeviceMode = if (enabled) false else it.lowEndDeviceMode,
                                        )
                                    }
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
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        SettingsFolder.SECURITY -> {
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
                            SettingsSectionLabel("Режимы для продвинутых")
                            SettingToggleRow(
                                icon = Icons.Rounded.Shield,
                                title = stringResource(R.string.settings_block_ads),
                                description = stringResource(R.string.settings_block_ads_desc),
                                checked = settings.blockAds,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_block_ads",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(blockAds = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Shield,
                                title = stringResource(R.string.settings_block_trackers),
                                description = stringResource(R.string.settings_block_trackers_desc),
                                checked = settings.blockTrackers,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_block_trackers",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(blockTrackers = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.WarningAmber,
                                title = stringResource(R.string.settings_redirect_guard),
                                description = stringResource(R.string.settings_redirect_guard_desc),
                                checked = settings.redirectChainGuardEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_redirect_guard",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(redirectChainGuardEnabled = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.DeleteSweep,
                                title = stringResource(R.string.settings_clear_on_exit),
                                description = stringResource(R.string.settings_clear_on_exit_desc),
                                checked = settings.clearOnExit,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_clear_on_exit",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(clearOnExit = enabled) }
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.Fingerprint,
                                title = stringResource(R.string.settings_biometric_lock),
                                description = if (BiometricLockHelper.canAuthenticate(context)) {
                                    stringResource(R.string.settings_biometric_lock_desc)
                                } else {
                                    "На устройстве не настроены биометрия или пароль экрана"
                                },
                                checked = settings.biometricLockEnabled,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_biometric_lock",
                                onCheckedChange = { enabled ->
                                    if (!enabled || BiometricLockHelper.canAuthenticate(context)) {
                                        onUpdateSettings { it.copy(biometricLockEnabled = enabled) }
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Сначала включите блокировку экрана или биометрию в настройках Android",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            )

                            // Статус System WebView
                            Surface(
                                shape = EwShapes.Card,
                                color = if (webViewInfo.isOutdated) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "System WebView: ${webViewInfo.versionName}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (webViewInfo.isOutdated) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = if (webViewInfo.isOutdated) {
                                            "Версия устарела (< ${ProxyAndDiagnostics.MIN_RECOMMENDED_WEBVIEW_MAJOR}). Обновите Android System WebView в Google Play."
                                        } else {
                                            "Пакет: ${webViewInfo.packageName}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (webViewInfo.isOutdated) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }

                            // Прокси / Tor через Orbot с честными предупреждениями
                            SettingsSectionLabel("Прокси / Orbot (экспериментально)")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val modeItems = listOf(
                                    ProxyMode.OFF to "Выкл",
                                    ProxyMode.ORBOT to "Orbot",
                                    ProxyMode.CUSTOM to "Свой",
                                )
                                modeItems.forEach { (mode, label) ->
                                    val selected = settings.proxyMode == mode
                                    Surface(
                                        shape = EwShapes.Pill,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                tick()
                                                onUpdateSettings { it.copy(proxyMode = mode) }
                                            }
                                            .testTag("proxy_mode_${mode.storageValue}"),
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            if (settings.proxyMode == ProxyMode.CUSTOM) {
                                OutlinedTextField(
                                    value = proxyInput,
                                    onValueChange = { proxyInput = it },
                                    singleLine = true,
                                    label = { Text("host:port (например 127.0.0.1:8080)") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_proxy_input"),
                                )
                                SettingsActionButton(
                                    icon = Icons.Rounded.VpnKey,
                                    label = "Применить адрес прокси",
                                    isPrimary = false,
                                    testTag = "apply_custom_proxy_button",
                                    onClick = {
                                        tick()
                                        val normalized = ProxyAndDiagnostics.normalizeProxyAddress(proxyInput)
                                        if (normalized != null) {
                                            onUpdateSettings { it.copy(customProxyAddress = normalized) }
                                            Toast.makeText(context, "Прокси сохранён: $normalized", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Неверный формат host:port", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                )
                            }
                            if (settings.proxyMode != ProxyMode.OFF) {
                                Surface(
                                    shape = EwShapes.Card,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Ограничения WebView: режим прокси/Orbot не даёт анонимности уровня Tor Browser. Стандартный WebView может допускать утечки IP через WebRTC, а системный DownloadManager загружает файлы напрямую в обход прокси.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                                SettingsActionButton(
                                    icon = Icons.Rounded.Security,
                                    label = orbotStatus?.let {
                                        when {
                                            !it.installed -> "Orbot не установлен"
                                            it.httpProxyReachable -> "Orbot активен (127.0.0.1:8118)"
                                            else -> "Orbot установлен, но порт 8118 закрыт"
                                        }
                                    } ?: "Проверить статус Orbot",
                                    isPrimary = false,
                                    testTag = "check_orbot_status_button",
                                    onClick = {
                                        tick()
                                        scope.launch {
                                            orbotStatus = withContext(Dispatchers.IO) {
                                                ProxyAndDiagnostics.checkOrbotStatus(context)
                                            }
                                        }
                                    },
                                )
                            }
                            SettingsActionButton(
                                icon = Icons.Rounded.CleaningServices,
                                label = stringResource(R.string.clear_site_data),
                                isPrimary = false,
                                testTag = "clear_site_data_button",
                                onClick = {
                                    tick()
                                    onClearSiteData()
                                    Toast.makeText(context, clearedMsg, Toast.LENGTH_SHORT).show()
                                },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        SettingsFolder.PERMISSIONS -> {
                            SettingsSectionLabel(stringResource(R.string.permission_allow_sites_label))
                            BrowserPermissionType.entries.forEach { permType ->
                                val isGranted = permissionStatuses[permType] == true
                                val siteToggle: Boolean? = when (permType) {
                                    BrowserPermissionType.CAMERA -> settings.allowSiteCamera
                                    BrowserPermissionType.MICROPHONE -> settings.allowSiteMic
                                    BrowserPermissionType.LOCATION -> settings.allowSiteLocation
                                    BrowserPermissionType.NOTIFICATIONS,
                                    BrowserPermissionType.FILES_SAFE_PICKER -> null
                                }
                                val onToggle: ((Boolean) -> Unit)? = when (permType) {
                                    BrowserPermissionType.CAMERA -> { enabled ->
                                        onUpdateSettings { it.copy(allowSiteCamera = enabled) }
                                    }
                                    BrowserPermissionType.MICROPHONE -> { enabled ->
                                        onUpdateSettings { it.copy(allowSiteMic = enabled) }
                                    }
                                    BrowserPermissionType.LOCATION -> { enabled ->
                                        onUpdateSettings { it.copy(allowSiteLocation = enabled) }
                                    }
                                    BrowserPermissionType.NOTIFICATIONS,
                                    BrowserPermissionType.FILES_SAFE_PICKER -> null
                                }
                                PermissionEntryRow(
                                    type = permType,
                                    isSystemGranted = isGranted,
                                    siteToggleEnabled = siteToggle,
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onRequestClick = { onRequestPermission(permType) },
                                    onToggleSiteAccess = onToggle,
                                )
                            }
                            SettingsActionButton(
                                icon = Icons.Rounded.OpenInNew,
                                label = stringResource(R.string.permission_open_system_settings),
                                isPrimary = false,
                                testTag = "open_system_permissions_button",
                                onClick = {
                                    tick()
                                    try {
                                        context.startActivity(
                                            BrowserPermissionsHelper.createAppSettingsIntent(context),
                                        )
                                    } catch (_: Exception) {
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        SettingsFolder.UPDATES_ABOUT -> {
                            UpdatesStatusCard(
                                updateState = updateState,
                                onCheckForUpdates = {
                                    tick()
                                    onCheckForUpdates()
                                },
                                onOpenUrl = { url ->
                                    tick()
                                    onOpenExternalUrl(url)
                                },
                            )
                            SettingToggleRow(
                                icon = Icons.Rounded.SystemUpdate,
                                title = stringResource(R.string.settings_auto_check_updates),
                                description = stringResource(R.string.settings_auto_check_updates_desc),
                                checked = settings.autoCheckUpdatesOnLaunch,
                                hapticsEnabled = settings.hapticsEnabled,
                                testTag = "toggle_auto_check_updates",
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(autoCheckUpdatesOnLaunch = enabled) }
                                },
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.Policy,
                                label = stringResource(R.string.privacy_policy_title),
                                isPrimary = false,
                                testTag = "open_privacy_policy_button",
                                onClick = {
                                    tick()
                                    showPrivacyPolicy = true
                                },
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.OpenInNew,
                                label = stringResource(R.string.updates_open_github),
                                isPrimary = false,
                                testTag = "open_github_repo_button",
                                onClick = {
                                    tick()
                                    onOpenExternalUrl(AppUpdateChecker.GITHUB_REPO_URL)
                                },
                            )
                            SettingsActionButton(
                                icon = Icons.Rounded.School,
                                label = stringResource(R.string.tutorial_replay),
                                isPrimary = false,
                                testTag = "replay_tutorial_button",
                                onClick = {
                                    tick()
                                    onReplayTutorial()
                                },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        SettingsFolder.BETA -> {
                            if (settings.betaUnlocked) {
                                SettingsSectionLabel("Интерфейс Google")
                                SettingToggleRow(
                                    icon = Icons.Rounded.Science,
                                    title = "Монохром EW для Google",
                                    description = stringResource(R.string.beta_google_ui_desc),
                                    checked = settings.customGoogleUiEnabled,
                                    hapticsEnabled = settings.hapticsEnabled,
                                    testTag = "toggle_beta_google_redesign",
                                    onCheckedChange = { enabled ->
                                        onUpdateSettings { it.copy(customGoogleUiEnabled = enabled) }
                                    },
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val options = listOf(
                                        false to "Обычный Google",
                                        true to "Монохром EW",
                                    )
                                    options.forEach { (useCustom, label) ->
                                        val selected = settings.customGoogleUiEnabled == useCustom
                                        val bg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                            },
                                            animationSpec = EwMotion.enterTween(180),
                                            label = "beta_google_ui_bg_$useCustom",
                                        )
                                        val fg by animateColorAsState(
                                            targetValue = if (selected) {
                                                MaterialTheme.colorScheme.surface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            animationSpec = EwMotion.enterTween(180),
                                            label = "beta_google_ui_fg_$useCustom",
                                        )
                                        val chipInteraction = remember { MutableInteractionSource() }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .ewPressScale(chipInteraction, pressedScale = 0.94f)
                                                .height(48.dp)
                                                .clip(EwShapes.Pill)
                                                .background(bg)
                                                .clickable(
                                                    interactionSource = chipInteraction,
                                                    indication = null,
                                                    onClick = {
                                                        tick()
                                                        onUpdateSettings { it.copy(customGoogleUiEnabled = useCustom) }
                                                    },
                                                )
                                                .testTag(if (useCustom) "google_ui_mode_custom" else "google_ui_mode_classic"),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = fg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    PrivacyPolicyDialog(
        visible = showPrivacyPolicy,
        onDismiss = { showPrivacyPolicy = false },
    )
}

@Composable
private fun SettingsFolderCard(
    icon: ImageVector,
    title: String,
    description: String,
    testTag: String,
    showBadgeDot: Boolean = false,
    highlightDescription: Boolean = false,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 1.03f)
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (showBadgeDot) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (showBadgeDot) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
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
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlightDescription) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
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

@Composable
private fun UpdatesStatusCard(
    updateState: AppUpdateChecker.UpdateState,
    onCheckForUpdates: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val curVer = AppUpdateChecker.currentVersionName
    val isChecking = updateState is AppUpdateChecker.UpdateState.Checking
    val statusIcon = when (updateState) {
        is AppUpdateChecker.UpdateState.UpdateAvailable -> Icons.Rounded.SystemUpdate
        is AppUpdateChecker.UpdateState.UpToDate -> Icons.Rounded.CheckCircle
        is AppUpdateChecker.UpdateState.Error -> Icons.Rounded.ErrorOutline
        else -> Icons.Rounded.Refresh
    }
    val statusTitle = when (updateState) {
        is AppUpdateChecker.UpdateState.Checking -> stringResource(R.string.updates_checking)
        is AppUpdateChecker.UpdateState.UpdateAvailable -> stringResource(
            R.string.updates_available_title,
            updateState.latestVersion,
        )
        is AppUpdateChecker.UpdateState.UpToDate -> stringResource(
            R.string.updates_up_to_date,
            updateState.latestVersion,
        )
        is AppUpdateChecker.UpdateState.NoReleasesYet -> stringResource(
            R.string.updates_no_releases,
            updateState.currentVersion,
        )
        is AppUpdateChecker.UpdateState.Error -> stringResource(R.string.updates_error)
        AppUpdateChecker.UpdateState.Idle -> stringResource(R.string.updates_current_version, curVer)
    }
    val statusSub = when (updateState) {
        is AppUpdateChecker.UpdateState.UpdateAvailable -> stringResource(
            R.string.updates_available_desc,
            updateState.currentVersion,
        )
        is AppUpdateChecker.UpdateState.Error -> updateState.details.ifBlank {
            stringResource(R.string.updates_repo_label)
        }
        else -> stringResource(R.string.updates_repo_label)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (updateState is AppUpdateChecker.UpdateState.UpdateAvailable) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.2.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = if (updateState is AppUpdateChecker.UpdateState.UpdateAvailable) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (updateState is AppUpdateChecker.UpdateState.UpdateAvailable &&
            updateState.releaseNotes.isNotBlank()
        ) {
            Text(
                text = updateState.releaseNotes.take(260),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EwShapes.Chip)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(10.dp),
            )
        }

        if (updateState is AppUpdateChecker.UpdateState.UpdateAvailable) {
            val openUrl = updateState.assetDownloadUrl ?: updateState.releaseUrl
            SettingsActionButton(
                icon = Icons.Rounded.SystemUpdate,
                label = stringResource(R.string.updates_open_release),
                isPrimary = true,
                testTag = "open_update_release_button",
                onClick = { onOpenUrl(openUrl) },
            )
        }

        SettingsActionButton(
            icon = Icons.Rounded.Refresh,
            label = if (updateState is AppUpdateChecker.UpdateState.Idle) {
                stringResource(R.string.updates_check_button)
            } else {
                stringResource(R.string.updates_check_again)
            },
            isPrimary = updateState !is AppUpdateChecker.UpdateState.UpdateAvailable,
            enabled = !isChecking,
            testTag = "check_updates_button",
            onClick = onCheckForUpdates,
        )
    }
}

@Composable
private fun SettingsActionButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val bg = if (isPrimary) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    }
    val fg = if (isPrimary) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 1.03f)
            .clip(EwShapes.Card)
            .background(if (enabled) bg else bg.copy(alpha = 0.5f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
                        .ewPressScale(interaction, pressedScale = 1.07f)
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
            .ewPressScale(interactionSource, pressedScale = 1.02f)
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
