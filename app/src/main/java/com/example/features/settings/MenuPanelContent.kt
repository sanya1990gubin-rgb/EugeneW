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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.model.SearchEngine
import com.example.core.model.ThemeMode
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.launch

/**
 * Содержимое меню управления внутри единого морфирующегося [com.example.features.dock.MorphingDock].
 */
@Composable
fun MenuPanelContent(
    tab: BrowserTab,
    isBookmarked: Boolean,
    themeMode: ThemeMode,
    searchEngine: SearchEngine,
    hapticsEnabled: Boolean,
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
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val copiedMsg = stringResource(R.string.link_copied)
    val bookmarkBounce = remember { Animatable(1f) }
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(dragHandleModifier)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Верхний ряд навигации в одной пилюле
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
                    .padding(horizontal = 6.dp),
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
                        scope.launch {
                            bookmarkBounce.snapTo(0.72f)
                            bookmarkBounce.animateTo(1f, EwMotion.BounceSpringFloat)
                        }
                        onToggleBookmark()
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

        // Основные разделы и функции сеткой
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            if (!tab.isHome) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DockMenuActionTile(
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
                    DockMenuActionTile(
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
                    DockMenuActionTile(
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
                    DockMenuActionTile(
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
        }

        // Выбор темы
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

        // Выбор поисковой системы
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
            .ewPressScale(interactionSource, pressedScale = 0.84f, enabled = enabled)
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
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.06f else 0.03f)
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
            .ewPressScale(interactionSource, pressedScale = 0.92f, enabled = enabled)
            .clip(EwShapes.Card)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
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
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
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
            .ewPressScale(interactionSource, pressedScale = 0.92f)
            .height(40.dp)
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
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("url", text))
}

private fun sharePageUrl(context: Context, url: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
