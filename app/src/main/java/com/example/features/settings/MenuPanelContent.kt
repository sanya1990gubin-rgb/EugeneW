package com.example.features.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.core.model.BrowserTab
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MenuWaveSpring = spring<Float>(
    dampingRatio = 0.56f,
    stiffness = 360f,
)

/**
 * Переработанное меню управления внутри единого морфирующегося [com.example.features.dock.MorphingDock]:
 * - Сгруппированная, незагромождённая сетка (не более 3 плиток в ряд, ровные отступы 12.dp).
 * - Пружинное волновое появление снизу вверх: нижний ряд вылетает первым,
 *   за ним с минимальной задержкой всплывают верхние ряды.
 */
@Composable
fun MenuPanelContent(
    tab: BrowserTab,
    isBookmarked: Boolean,
    themeMode: ThemeMode,
    searchEngine: SearchEngine,
    hapticsEnabled: Boolean,
    animationsEnabled: Boolean = true,
    dragHandleModifier: Modifier,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onNewTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onTogglePinTab: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onTranslatePage: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGroups: () -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    settings: com.example.core.model.BrowserSettings = com.example.core.model.BrowserSettings(),
    sitePolicies: Map<String, com.example.core.model.SiteSecurityPolicy> = emptyMap(),
    blockedAdsCount: Int = 0,
    onUpdateSitePolicy: (String, (com.example.core.model.SiteSecurityPolicy) -> com.example.core.model.SiteSecurityPolicy) -> Unit = { _, _ -> },
    onResetSitePolicy: (String) -> Unit = {},
    clippingsCount: Int = 0,
    canSplitScreen: Boolean = false,
    onOpenReaderMode: () -> Unit = {},
    onOpenClippings: () -> Unit = {},
    onQuickClip: () -> Unit = {},
    onOpenSplitScreen: () -> Unit = {},
    onOpenFloatingWindows: (() -> Unit)? = null,
    onOpenPageImages: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val copiedMsg = stringResource(R.string.link_copied)
    val bookmarkAddedMsg = stringResource(R.string.added_to_favorites)
    val bookmarkRemovedMsg = stringResource(R.string.bookmark_removed)
    val bookmarkBounce = remember { Animatable(1f) }
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    // Индексы волны снизу вверх: 0 — самый нижний ряд (появляется первым)
    val engineWave = 0
    val themeWave = 1
    val pageShareWave = 2
    val pageModeWave = 3
    val toolsWave = if (!tab.isHome) 4 else 2
    val hubsWave = if (!tab.isHome) 5 else 3
    val navWave = if (!tab.isHome) 6 else 4

    val minContentHeight = if (tab.isHome) 372.dp else 476.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(dragHandleModifier),
    ) {
        val isLandscapeMenu = maxWidth >= 480.dp && maxHeight < 460.dp

        val primaryContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Ряд навигации (появляется последним в волне снизу вверх)
                MenuWaveRevealRow(bottomOrder = navWave, animationsEnabled = animationsEnabled) {
                    NaturalBlurSurface(
                        shape = EwShapes.Pill,
                        elevation = NaturalBlurElevation.Nested,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DockMenuIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                cd = stringResource(R.string.back_cd),
                                enabled = tab.canGoBack,
                                onClick = {
                                    tick()
                                    onBack()
                                    onDismiss()
                                },
                            )
                            DockMenuIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                cd = stringResource(R.string.forward_cd),
                                enabled = tab.canGoForward,
                                onClick = {
                                    tick()
                                    onForward()
                                    onDismiss()
                                },
                            )
                            DockMenuIconButton(
                                icon = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                cd = if (tab.isLoading) stringResource(R.string.stop_cd) else stringResource(R.string.reload_cd),
                                enabled = !tab.isHome,
                                onClick = {
                                    tick()
                                    onReloadOrStop()
                                    onDismiss()
                                },
                            )
                            DockMenuIconButton(
                                icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                cd = if (isBookmarked) stringResource(R.string.bookmark_remove) else stringResource(R.string.bookmark_add),
                                enabled = !tab.isHome,
                                iconScale = bookmarkBounce.value,
                                animateIcon = true,
                                onClick = {
                                    tick()
                                    if (animationsEnabled) {
                                        scope.launch {
                                            bookmarkBounce.snapTo(0.72f)
                                            bookmarkBounce.animateTo(1f, EwMotion.BounceSpringFloat)
                                        }
                                    }
                                    onToggleBookmark()
                                    Toast.makeText(
                                        context,
                                        if (isBookmarked) bookmarkRemovedMsg else bookmarkAddedMsg,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                            DockMenuIconButton(
                                icon = Icons.Rounded.Home,
                                cd = stringResource(R.string.home_cd),
                                enabled = true,
                                onClick = {
                                    tick()
                                    onHome()
                                },
                            )
                        }
                    }
                }

                // Основные разделы (3 чистые плитки)
                MenuWaveRevealRow(bottomOrder = hubsWave, animationsEnabled = animationsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DockMenuActionTile(
                            icon = Icons.Rounded.Add,
                            label = stringResource(R.string.new_tab),
                            onClick = {
                                tick()
                                onNewTab()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DockMenuActionTile(
                            icon = Icons.Rounded.Bookmark,
                            label = stringResource(R.string.bookmarks_title),
                            onClick = {
                                tick()
                                onOpenBookmarks()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DockMenuActionTile(
                            icon = Icons.Rounded.History,
                            label = stringResource(R.string.history_title),
                            onClick = {
                                tick()
                                onOpenHistory()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Инструменты (3 чистые плитки)
                MenuWaveRevealRow(bottomOrder = toolsWave, animationsEnabled = animationsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DockMenuActionTile(
                            icon = Icons.Rounded.Download,
                            label = stringResource(R.string.downloads_title),
                            onClick = {
                                tick()
                                onOpenDownloads()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_downloads_tile"),
                        )
                        DockMenuActionTile(
                            icon = Icons.Rounded.Translate,
                            label = if (tab.isTranslated) {
                                stringResource(R.string.translate_original)
                            } else {
                                stringResource(R.string.translate_title)
                            },
                            enabled = !tab.isHome,
                            onClick = {
                                tick()
                                onTranslatePage()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_translate_tile"),
                        )
                        DockMenuActionTile(
                            icon = Icons.Rounded.Settings,
                            label = stringResource(R.string.settings_title),
                            onClick = {
                                tick()
                                onOpenSettings()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_settings_tile"),
                        )
                    }
                }

                MenuWaveRevealRow(bottomOrder = toolsWave, animationsEnabled = animationsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DockMenuCompactActionPill(
                            icon = Icons.Rounded.Bookmarks,
                            label = if (clippingsCount > 0) "Полка · $clippingsCount" else "Полка",
                            onClick = {
                                tick()
                                onOpenClippings()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_clippings_tile"),
                        )
                        DockMenuCompactActionPill(
                            icon = Icons.Rounded.Group,
                            label = stringResource(R.string.groups_title),
                            onClick = {
                                tick()
                                onOpenGroups()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_groups_tile"),
                        )
                    }
                }
            }
        }

        val secondaryContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Действия текущей страницы (только на сайтах, по 2 удобные кнопки в ряд)
                if (!tab.isHome) {
                    MenuWaveRevealRow(bottomOrder = pageModeWave, animationsEnabled = animationsEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.PushPin,
                                label = if (tab.isPinned) {
                                    stringResource(R.string.unpin_tab)
                                } else {
                                    stringResource(R.string.pin_tab)
                                },
                                highlighted = tab.isPinned,
                                onClick = {
                                    tick()
                                    onTogglePinTab()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("menu_pin_tab_tile"),
                            )
                            DockMenuCompactActionPill(
                                icon = if (tab.isDesktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows,
                                label = if (tab.isDesktopMode) {
                                    stringResource(R.string.mobile_mode)
                                } else {
                                    stringResource(R.string.desktop_mode)
                                },
                                onClick = {
                                    tick()
                                    onToggleDesktopMode()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    MenuWaveRevealRow(bottomOrder = pageModeWave, animationsEnabled = animationsEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.MenuBook,
                                label = "Чтение",
                                onClick = {
                                    tick()
                                    onOpenReaderMode()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("menu_reader_mode_tile"),
                            )
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.ContentCut,
                                label = "На полку",
                                onClick = {
                                    tick()
                                    onQuickClip()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("menu_quick_clip_tile"),
                            )
                        }
                    }

                    MenuWaveRevealRow(bottomOrder = pageShareWave, animationsEnabled = animationsEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.PhotoLibrary,
                                label = "Все фото",
                                onClick = {
                                    tick()
                                    onOpenPageImages()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("menu_page_images_tile"),
                            )
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.VerticalSplit,
                                label = "Две вкладки",
                                onClick = {
                                    tick()
                                    onOpenSplitScreen()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("menu_split_screen_tile"),
                            )
                        }
                    }

                    if (onOpenFloatingWindows != null) {
                        MenuWaveRevealRow(bottomOrder = pageShareWave, animationsEnabled = animationsEnabled) {
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.DesktopWindows,
                                label = "Плавающие окна",
                                onClick = {
                                    tick()
                                    onOpenFloatingWindows()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("menu_floating_windows_tile"),
                            )
                        }
                    }

                    MenuWaveRevealRow(bottomOrder = pageShareWave, animationsEnabled = animationsEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.ContentCopy,
                                label = stringResource(R.string.copy_link),
                                onClick = {
                                    tick()
                                    copyUrlToClipboard(context, tab.url)
                                    Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DockMenuCompactActionPill(
                                icon = Icons.Rounded.Share,
                                label = stringResource(R.string.share_cd),
                                onClick = {
                                    tick()
                                    sharePageUrl(context, tab.url, tab.title)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Компактные правила защиты для текущего сайта (Реклама, Трекеры, HTTPS, JS, Cookie)
                    val siteDomain = remember(tab.url) {
                        com.example.core.security.BrowserSecurity.extractRegistrableDomain(tab.url).orEmpty()
                    }
                    if (siteDomain.isNotBlank()) {
                        val sitePolicy = sitePolicies[siteDomain] ?: com.example.core.model.SiteSecurityPolicy()
                        val siteHttps = sitePolicy.httpsOnlyOverride ?: settings.httpsOnlyMode
                        val siteJs = sitePolicy.javaScriptEnabledOverride ?: settings.javaScriptEnabled
                        val siteAds = sitePolicy.blockAdsOverride ?: settings.blockAds
                        val siteTrackers = sitePolicy.blockTrackersOverride ?: settings.blockTrackers
                        val site3pCookies = if (sitePolicy.permissionsRevoked) false else (sitePolicy.thirdPartyCookiesOverride ?: settings.thirdPartyCookies)

                        MenuWaveRevealRow(bottomOrder = pageShareWave, animationsEnabled = animationsEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = when {
                                        sitePolicy.permissionsRevoked -> "$siteDomain · права отозваны"
                                        blockedAdsCount > 0 -> stringResource(
                                            R.string.blocked_ads_shield_label,
                                            siteDomain,
                                            blockedAdsCount,
                                        )
                                        else -> "Щит: $siteDomain"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sitePolicy.permissionsRevoked) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DockSelectorPill(
                                        label = "Реклама",
                                        selected = siteAds,
                                        onClick = {
                                            tick()
                                            onUpdateSitePolicy(siteDomain) { it.copy(blockAdsOverride = !siteAds) }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("site_shield_ads"),
                                    )
                                    DockSelectorPill(
                                        label = "Трекеры",
                                        selected = siteTrackers,
                                        onClick = {
                                            tick()
                                            onUpdateSitePolicy(siteDomain) { it.copy(blockTrackersOverride = !siteTrackers) }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("site_shield_trackers"),
                                    )
                                    DockSelectorPill(
                                        label = "HTTPS",
                                        selected = siteHttps,
                                        onClick = {
                                            tick()
                                            onUpdateSitePolicy(siteDomain) { it.copy(httpsOnlyOverride = !siteHttps) }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("site_shield_https"),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    DockSelectorPill(
                                        label = if (siteJs) "JS: Вкл" else "JS: Выкл",
                                        selected = siteJs,
                                        onClick = {
                                            tick()
                                            onUpdateSitePolicy(siteDomain) { it.copy(javaScriptEnabledOverride = !siteJs) }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("site_shield_js"),
                                    )
                                    DockSelectorPill(
                                        label = if (site3pCookies) "3P Cookie: Вкл" else "3P Cookie: Нет",
                                        selected = !site3pCookies,
                                        onClick = {
                                            tick()
                                            onUpdateSitePolicy(siteDomain) {
                                                it.copy(
                                                    thirdPartyCookiesOverride = !site3pCookies,
                                                    permissionsRevoked = false,
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("site_shield_cookies"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Выбор темы
                MenuWaveRevealRow(bottomOrder = themeWave, animationsEnabled = animationsEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.theme_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DockSelectorPill(
                                label = stringResource(R.string.theme_system),
                                selected = themeMode == ThemeMode.SYSTEM,
                                onClick = {
                                    tick()
                                    onSelectTheme(ThemeMode.SYSTEM)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DockSelectorPill(
                                label = stringResource(R.string.theme_light),
                                selected = themeMode == ThemeMode.LIGHT,
                                onClick = {
                                    tick()
                                    onSelectTheme(ThemeMode.LIGHT)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DockSelectorPill(
                                label = stringResource(R.string.theme_dark),
                                selected = themeMode == ThemeMode.DARK,
                                onClick = {
                                    tick()
                                    onSelectTheme(ThemeMode.DARK)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Выбор поисковой системы (самый нижний ряд — появляется первым!)
                MenuWaveRevealRow(bottomOrder = engineWave, animationsEnabled = animationsEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.search_engine_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SearchEngine.entries.forEach { engine ->
                                DockSelectorPill(
                                    label = engine.displayName,
                                    selected = engine == searchEngine,
                                    onClick = {
                                        tick()
                                        onSelectSearchEngine(engine)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isLandscapeMenu) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(modifier = Modifier.weight(1f)) { primaryContent() }
                Box(modifier = Modifier.weight(1f)) { secondaryContent() }
            }
        } else {
            val needsScroll = maxHeight < minContentHeight
            val scrollMod = if (needsScroll) {
                Modifier.verticalScroll(rememberScrollState())
            } else {
                Modifier
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(scrollMod)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                primaryContent()
                secondaryContent()
            }
        }
    }
}

@Composable
private fun MenuWaveRevealRow(
    bottomOrder: Int,
    animationsEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val risePx = with(LocalDensity.current) { 26.dp.toPx() }

    LaunchedEffect(animationsEnabled) {
        if (!animationsEnabled) {
            progress.snapTo(1f)
        } else {
            delay(bottomOrder * 38L)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = MenuWaveSpring,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                val s = 0.80f + 0.20f * p
                scaleX = s
                scaleY = s
                translationY = (1f - p) * risePx
                alpha = p.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
    ) {
        content()
    }
}

@Composable
private fun DockMenuIconButton(
    icon: ImageVector,
    cd: String,
    enabled: Boolean,
    onClick: () -> Unit,
    iconScale: Float = 1f,
    animateIcon: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 1.12f, enabled = enabled)
            .size(48.dp)
            .clip(EwShapes.Pill)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
        }
        if (animateIcon) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.6f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.6f))
                },
                label = "menu_icon_swap",
            ) { target ->
                Icon(
                    imageVector = target,
                    contentDescription = cd,
                    tint = tint,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = cd,
                tint = tint,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
        }
    }
}

@Composable
private fun DockMenuActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = when {
            highlighted -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.065f else 0.03f)
        },
        label = "menu_tile_bg",
    )
    val contentColor = when {
        highlighted -> MaterialTheme.colorScheme.onPrimary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    }
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 1.06f, enabled = enabled)
            .height(64.dp)
            .clip(EwShapes.Card)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DockMenuCompactActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f)
        },
        label = "menu_compact_pill_bg",
    )
    val contentColor = if (highlighted) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 1.05f)
            .height(42.dp)
            .clip(EwShapes.Card)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DockSelectorPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f)
        },
        label = "selector_pill_bg",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "selector_pill_text",
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interactionSource, pressedScale = 1.06f)
            .height(38.dp)
            .clip(EwShapes.Pill)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun copyUrlToClipboard(context: Context, text: String) {
    val clean = com.example.core.security.BrowserSecurity.stripTrackingParams(text)
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("url", clean))
}

private fun sharePageUrl(context: Context, url: String, title: String) {
    val clean = com.example.core.security.BrowserSecurity.stripTrackingParams(url)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, clean)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
