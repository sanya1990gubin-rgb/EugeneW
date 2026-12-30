package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale

/**
 * Левый вертикальный рейл навигации для планшета в альбомной ориентации:
 * все основные кнопки находятся прямо под левым большим пальцем.
 */
@Composable
fun TabletLeftEdgeNavRail(
    tab: BrowserTab,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NaturalBlurSurface(
        shape = RoundedCornerShape(29.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = modifier
            .width(58.dp)
            .testTag("tablet_left_nav_rail"),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TabletEdgeIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back_cd),
                enabled = tab.canGoBack,
                hapticsEnabled = hapticsEnabled,
                onClick = onBack,
                testTag = "tablet_rail_back",
            )
            TabletEdgeIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = stringResource(R.string.forward_cd),
                enabled = tab.canGoForward,
                hapticsEnabled = hapticsEnabled,
                onClick = onForward,
                testTag = "tablet_rail_forward",
            )
            TabletEdgeIconButton(
                icon = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                contentDescription = if (tab.isLoading) {
                    stringResource(R.string.stop_cd)
                } else {
                    stringResource(R.string.reload_cd)
                },
                enabled = !tab.isHome,
                hapticsEnabled = hapticsEnabled,
                onClick = onReloadOrStop,
                testTag = "tablet_rail_reload",
            )
            TabletEdgeIconButton(
                icon = Icons.Rounded.Home,
                contentDescription = stringResource(R.string.home_cd),
                enabled = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onHome,
                testTag = "tablet_rail_home",
            )
            TabletEdgeIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.settings_title),
                enabled = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onOpenSettings,
                testTag = "tablet_rail_settings",
            )
        }
    }
}

/**
 * Левый нижний блок навигации для планшета в портретной ориентации:
 * парная пилюля к правому доку, освобождающая центр экрана.
 */
@Composable
fun TabletLeftEdgeNavBar(
    tab: BrowserTab,
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NaturalBlurSurface(
        shape = RoundedCornerShape(30.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = modifier
            .height(60.dp)
            .testTag("tablet_left_nav_bar"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TabletEdgeIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back_cd),
                enabled = tab.canGoBack,
                hapticsEnabled = hapticsEnabled,
                onClick = onBack,
                testTag = "tablet_bar_back",
            )
            TabletEdgeIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = stringResource(R.string.forward_cd),
                enabled = tab.canGoForward,
                hapticsEnabled = hapticsEnabled,
                onClick = onForward,
                testTag = "tablet_bar_forward",
            )
            TabletEdgeIconButton(
                icon = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                contentDescription = if (tab.isLoading) {
                    stringResource(R.string.stop_cd)
                } else {
                    stringResource(R.string.reload_cd)
                },
                enabled = !tab.isHome,
                hapticsEnabled = hapticsEnabled,
                onClick = onReloadOrStop,
                testTag = "tablet_bar_reload",
            )
            TabletEdgeIconButton(
                icon = Icons.Rounded.Home,
                contentDescription = stringResource(R.string.home_cd),
                enabled = true,
                hapticsEnabled = hapticsEnabled,
                onClick = onHome,
                testTag = "tablet_bar_home",
            )
        }
    }
}

@Composable
private fun TabletEdgeIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    IconButton(
        onClick = {
            if (hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            onClick()
        },
        enabled = enabled,
        interactionSource = interaction,
        modifier = Modifier
            .ewPressScale(interaction, pressedScale = 0.86f, enabled = enabled)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
            },
            modifier = Modifier.size(22.dp),
        )
    }
}
