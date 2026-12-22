package com.example.features.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserSettings
import com.example.core.model.BrowserTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.engine.ChromiumWebViewHost
import com.example.engine.ChromiumWebViewPool
import com.example.engine.EngineCommand
import com.example.ui.theme.EwShapes

/**
 * Экран активной веб-вкладки на движке Chromium WebView.
 * Нижний док вынесен в единый морфирующийся контейнер [com.example.features.dock.MorphingDock].
 */
@Composable
fun BrowserScreen(
    tab: BrowserTab,
    settings: BrowserSettings,
    pool: ChromiumWebViewPool,
    pendingCommand: EngineCommand?,
    onCommandHandled: () -> Unit,
    onRetry: () -> Unit,
    isDockVisible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = tab.progress.coerceIn(0f, 1f),
        animationSpec = EwMotion.GentleSpringFloat,
        label = "browser_load_progress",
    )

    val progressBarHeight by animateDpAsState(
        targetValue = if (tab.isLoading && animatedProgress > 0f && animatedProgress < 1f) 2.5.dp else 0.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "browser_progress_height",
    )

    val bottomDockPadding by animateDpAsState(
        targetValue = if (isDockVisible) 80.dp else 0.dp,
        animationSpec = EwMotion.SpatialSpringDp,
        label = "browser_bottom_dock_padding",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        ChromiumWebViewHost(
            tabId = tab.id,
            url = tab.url,
            isDesktopMode = tab.isDesktopMode,
            settings = settings,
            pool = pool,
            pendingCommand = pendingCommand,
            onCommandHandled = onCommandHandled,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = bottomDockPadding.coerceAtLeast(0.dp)),
        )

        // Минималистичная полоса загрузки сверху с мягким появлением/схлопыванием
        if (progressBarHeight > 0.1.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(progressBarHeight)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .align(Alignment.TopCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(progressBarHeight)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }

        // Спокойное сообщение об ошибке загрузки страницы
        AnimatedVisibility(
            visible = tab.errorMessage != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f, animationSpec = EwMotion.SpatialSpringFloat),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val retryInteraction = remember { MutableInteractionSource() }
            NaturalBlurSurface(
                shape = EwShapes.Sheet,
                elevation = NaturalBlurElevation.Primary,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 380.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.page_load_error),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (tab.displayDomain.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tab.displayDomain,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onRetry,
                        interactionSource = retryInteraction,
                        shape = EwShapes.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .ewPressScale(retryInteraction, pressedScale = 0.93f)
                            .testTag("error_retry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.retry))
                    }
                }
            }
        }
    }
}
