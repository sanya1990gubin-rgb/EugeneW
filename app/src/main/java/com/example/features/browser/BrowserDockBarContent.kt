package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Компактное содержимое нижнего дока внутри единого [com.example.features.dock.MorphingDock].
 */
@Composable
fun BrowserDockBarContent(
    tab: BrowserTab,
    tabsCount: Int,
    tabsPullProgress: Float,
    tabsButtonBounceScale: Float = 1f,
    urlPillAlpha: Float = 1f,
    holdToHideEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onUrlPillBoundsChanged: (Rect) -> Unit = {},
    onTabsButtonPositioned: (Offset) -> Unit,
    onTabsDragDelta: (Float) -> Unit,
    onTabsDragEnd: (velocityY: Float) -> Unit,
    onBack: () -> Unit,
    onUrlBarClick: () -> Unit,
    onHoldToOrb: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val backInteraction = remember { MutableInteractionSource() }
    val urlInteraction = remember { MutableInteractionSource() }
    val tabsInteraction = remember { MutableInteractionSource() }
    val menuInteraction = remember { MutableInteractionSource() }

    val holdProgress = remember { Animatable(0f) }
    val currentOnUrlBarClick by rememberUpdatedState(onUrlBarClick)
    val currentOnHoldToOrb by rememberUpdatedState(onHoldToOrb)
    val currentHoldEnabled by rememberUpdatedState(holdToHideEnabled)
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val clampedPull = tabsPullProgress.coerceIn(0f, 1f)
    val isTabsExpanded = clampedPull > 0.55f

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = {
                tick()
                onBack()
            },
            enabled = tab.canGoBack,
            interactionSource = backInteraction,
            modifier = Modifier
                .ewPressScale(backInteraction, pressedScale = 0.85f, enabled = tab.canGoBack)
                .testTag("browser_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back_cd),
                tint = if (tab.canGoBack) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
                },
                modifier = Modifier.size(22.dp),
            )
        }

        // Центральная пилюля адреса сайта: нажатие — поиск, удержание 1 сек — кружок поиска
        NaturalBlurSurface(
            shape = EwShapes.Pill,
            elevation = NaturalBlurElevation.Nested,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .minimumInteractiveComponentSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onUrlPillBoundsChanged(coords.boundsInRoot())
                    }
                }
                .graphicsLayer {
                    alpha = urlPillAlpha
                    val pressScale = 1f - holdProgress.value * 0.065f
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .ewPressScale(urlInteraction, pressedScale = 0.96f)
                .semantics {
                    onClick {
                        currentOnUrlBarClick()
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        var triggeredHold = false
                        var cancelledByMove = false
                        val touchSlop = viewConfiguration.touchSlop

                        val holdJob = if (currentHoldEnabled) {
                            scope.launch {
                                delay(130L)
                                holdProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 870, easing = LinearEasing),
                                )
                                triggeredHold = true
                                if (hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                                currentOnHoldToOrb()
                            }
                        } else {
                            null
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    break
                                }
                                if ((change.position - downPos).getDistance() > touchSlop) {
                                    cancelledByMove = true
                                    break
                                }
                            }
                        } finally {
                            holdJob?.cancel()
                            if (!triggeredHold) {
                                scope.launch {
                                    holdProgress.animateTo(0f, tween(durationMillis = 160))
                                }
                                if (!cancelledByMove) {
                                    tick()
                                    currentOnUrlBarClick()
                                }
                            } else {
                                scope.launch { holdProgress.snapTo(0f) }
                            }
                        }
                    }
                }
                .testTag("browser_url_pill"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val fill = holdProgress.value
                if (fill > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction = fill)
                            .align(Alignment.Center)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    AnimatedContent(
                        targetState = tab.isSecure,
                        transitionSpec = {
                            (fadeIn() + scaleIn(initialScale = 0.65f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.65f))
                        },
                        label = "url_security_icon",
                    ) { secure ->
                        Icon(
                            imageVector = if (secure) Icons.Rounded.Lock else Icons.Rounded.Public,
                            contentDescription = if (secure) {
                                stringResource(R.string.secure_connection_cd)
                            } else {
                                stringResource(R.string.insecure_connection_cd)
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    AnimatedContent(
                        targetState = tab.displayDomain.ifBlank { stringResource(R.string.search_placeholder) },
                        transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                        label = "url_domain_text",
                    ) { domain ->
                        Text(
                            text = domain,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Кнопка вкладок: можно нажать ИЛИ потянуть вверх (следит за пальцем)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onTabsButtonPositioned(coords.boundsInRoot().center)
                    }
                }
                .graphicsLayer {
                    scaleX = tabsButtonBounceScale
                    scaleY = tabsButtonBounceScale
                }
                .ewPressScale(tabsInteraction, pressedScale = 0.85f)
                .size(48.dp)
                .clip(EwShapes.Pill)
                .pointerInput(Unit) {
                    val velocityTracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            tick()
                        },
                        onDragEnd = { onTabsDragEnd(velocityTracker.calculateVelocity().y) },
                        onDragCancel = { onTabsDragEnd(0f) },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            onTabsDragDelta(dragAmount)
                        },
                    )
                }
                .clickable(
                    interactionSource = tabsInteraction,
                    indication = null,
                    onClick = {
                        tick()
                        onTabsClick()
                    },
                )
                .testTag("browser_tabs_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val lift = -clampedPull * 6f
                        translationY = lift
                        val badgeScale = 1f + clampedPull * 0.12f
                        scaleX = badgeScale
                        scaleY = badgeScale
                    }
                    .size(26.dp)
                    .clip(RoundedCornerShape((8f + clampedPull * 5f).dp))
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(
                            alpha = 0.11f + clampedPull * 0.08f,
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = isTabsExpanded,
                    transitionSpec = {
                        (fadeIn() + scaleIn(initialScale = 0.7f)).togetherWith(fadeOut() + scaleOut(targetScale = 0.7f))
                    },
                    label = "tabs_badge_mode",
                ) { expanded ->
                    if (expanded) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        AnimatedContent(
                            targetState = if (tabsCount > 99) "∞" else tabsCount.toString(),
                            transitionSpec = {
                                (slideInVertically { -it } + fadeIn()).togetherWith(slideOutVertically { it } + fadeOut())
                            },
                            label = "tabs_count_flip",
                        ) { countText ->
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = {
                tick()
                onMenuClick()
            },
            interactionSource = menuInteraction,
            modifier = Modifier
                .ewPressScale(menuInteraction, pressedScale = 0.85f)
                .testTag("browser_menu_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = stringResource(R.string.menu_cd),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
