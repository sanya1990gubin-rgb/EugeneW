package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.ewPressScale
import com.example.features.home.InteractiveLogoCanvas

/**
 * Полноценный главный экран внутри разделённого окна (логотип EugeneW + кнопки
 * Настройки, «+» Поиск/Новая вкладка и Недавние вкладки), адаптирующийся под высоту панели.
 */
@Composable
fun SplitHomePane(
    tabsCount: Int,
    showBackgroundDots: Boolean,
    animationsEnabled: Boolean,
    gyroPerspectiveEnabled: Boolean,
    hapticsEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTabs: () -> Unit,
    isBackgroundPaused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val tick = {
        if (hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("split_home_pane"),
    ) {
        val compact = maxHeight < 260.dp
        val btnW = if (compact) 68.dp else 80.dp
        val btnH = if (compact) 46.dp else 52.dp
        val iconSize = if (compact) 21.dp else 24.dp

        InteractiveLogoCanvas(
            showBackgroundDots = showBackgroundDots,
            animationsEnabled = animationsEnabled,
            gyroPerspectiveEnabled = gyroPerspectiveEnabled,
            isBackgroundPaused = isBackgroundPaused,
            applySystemBarInsets = false,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (compact) 46.dp else 60.dp),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SplitHomePillButton(
                width = btnW,
                height = btnH,
                testTag = "split_home_settings_button",
                onClick = {
                    tick()
                    onOpenSettings()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(iconSize),
                )
            }

            SplitHomePillButton(
                width = btnW,
                height = btnH,
                testTag = "split_home_search_button",
                onClick = {
                    tick()
                    onOpenSearch()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.new_search_button_cd),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                )
            }

            Box {
                SplitHomePillButton(
                    width = btnW,
                    height = btnH,
                    testTag = "split_home_tabs_button",
                    onClick = {
                        tick()
                        onOpenTabs()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderCopy,
                        contentDescription = stringResource(R.string.folders_cd),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(iconSize),
                    )
                }
                if (tabsCount > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 2.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (tabsCount > 9) "9+" else tabsCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitHomePillButton(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .ewPressScale(interaction, pressedScale = 0.88f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        val isDark = NaturalBlurDefaults.isSurfaceDark()
        val glassTint = if (isDark) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.44f)
        }
        val pillShape = RoundedCornerShape(height / 2)
        NaturalBlurSurface(
            shape = pillShape,
            elevation = NaturalBlurElevation.Primary,
            tintColor = glassTint,
            blurRadiusOverride = 12.dp,
            modifier = Modifier
                .width(width)
                .height(height),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
