package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale
import com.example.features.dock.menuQuickSwipeOrTapGesture
import com.example.ui.theme.EwShapes
import kotlin.math.abs

/**
 * Общий обработчик жестов кнопки недавних вкладок:
 * - Быстрое нажатие -> открыть/закрыть оверлей вкладок.
 * - В портрете: свайп ВВЕРХ сразу включает быстрый выбор вкладки (дальше свайп влево/вправо листает).
 *   Горизонтальные свайпы на кнопке игнорируются.
 * - В горизонтальном режиме (док справа): свайп ВЛЕВО (внутрь) сразу включает быстрый выбор.
 *   Вертикальные свайпы и свайпы вправо (сворачивание рейла) не открывают меню.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.tabsQuickScrubOrPullGesture(
    hapticsEnabled: Boolean,
    isLandscape: Boolean = false,
    onTap: () -> Unit,
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: (velocityY: Float) -> Unit = {},
    onQuickScrubStart: () -> Unit,
    onQuickScrubDeltaX: (Float) -> Unit,
    onQuickScrubEnd: (cancelled: Boolean) -> Unit,
): Modifier = composed {
    val view = LocalView.current
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentIsLandscape by rememberUpdatedState(isLandscape)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnQuickScrubStart by rememberUpdatedState(onQuickScrubStart)
    val currentOnQuickScrubDeltaX by rememberUpdatedState(onQuickScrubDeltaX)
    val currentOnQuickScrubEnd by rememberUpdatedState(onQuickScrubEnd)

    pointerInput(isLandscape) {
        val touchSlopPx = viewConfiguration.touchSlop
        val cancelSlopPx = 28.dp.toPx()

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downId = down.id
            val downPos = down.position

            var releasedBeforeDrag = false
            var enteredQuickScrub = false
            var ignoredOffAxis = false
            var cancelled = false

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == downId }
                if (change == null) {
                    cancelled = true
                    break
                }
                if (!change.pressed) {
                    if (!enteredQuickScrub) releasedBeforeDrag = true
                    break
                }
                if (change.isConsumed && !enteredQuickScrub) {
                    ignoredOffAxis = true
                    break
                }

                val dxFromDown = change.position.x - downPos.x
                val dyFromDown = change.position.y - downPos.y

                if (!enteredQuickScrub) {
                    val absDx = abs(dxFromDown)
                    val absDy = abs(dyFromDown)
                    if (currentIsLandscape) {
                        // Horizontal inward swipe (LEFT from right-side rail) triggers quick-scrub immediately
                        if (dxFromDown < -touchSlopPx && absDx >= absDy) {
                            enteredQuickScrub = true
                            change.consume()
                            if (currentHaptics) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            currentOnQuickScrubStart()
                        } else if (
                            (dxFromDown > touchSlopPx && absDx >= absDy) ||
                            (absDy > touchSlopPx && absDy > absDx)
                        ) {
                            // Let right-swipe pass through to collapse the side rail; ignore vertical drags
                            ignoredOffAxis = true
                            break
                        }
                    } else {
                        // Vertical swipe (UP from bottom dock) triggers quick-scrub immediately
                        if (dyFromDown < -touchSlopPx && absDy >= absDx) {
                            enteredQuickScrub = true
                            change.consume()
                            if (currentHaptics) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            currentOnQuickScrubStart()
                        } else if (
                            (dyFromDown > touchSlopPx && absDy >= absDx) ||
                            (absDx > touchSlopPx && absDx > absDy)
                        ) {
                            // Sideways or downward drags must NOT open quick-scrub
                            ignoredOffAxis = true
                            break
                        }
                    }
                } else {
                    val deltaX = change.positionChange().x
                    change.consume()
                    val shouldCancel = if (currentIsLandscape) {
                        dxFromDown >= cancelSlopPx
                    } else {
                        dyFromDown >= cancelSlopPx
                    }
                    if (shouldCancel) {
                        cancelled = true
                        break
                    }
                    if (deltaX != 0f) {
                        currentOnQuickScrubDeltaX(deltaX)
                    }
                }
            }

            when {
                enteredQuickScrub -> currentOnQuickScrubEnd(cancelled)
                releasedBeforeDrag && !ignoredOffAxis && !cancelled -> {
                    if (currentHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    currentOnTap()
                }
            }
        }
    }
}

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
    urlHoldProgress: Float = 0f,
    isUrlPillPressed: Boolean = false,
    hasActiveDownloads: Boolean = false,
    downloadProgress: Float = -1f,
    menuImpactOffset: Offset = Offset.Zero,
    menuImpactScale: Float = 1f,
    hapticsEnabled: Boolean = true,
    onUrlPillBoundsChanged: (Rect) -> Unit = {},
    onTabsButtonPositioned: (Offset) -> Unit,
    onMenuButtonPositioned: (Offset) -> Unit = {},
    onTabsDragDelta: (Float) -> Unit,
    onTabsDragEnd: (velocityY: Float) -> Unit,
    onTabsQuickScrubStart: () -> Unit = {},
    onTabsQuickScrubDeltaX: (Float) -> Unit = {},
    onTabsQuickScrubEnd: (cancelled: Boolean) -> Unit = {},
    onBack: () -> Unit,
    onUrlBarClick: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuQuickSwipeStart: (Offset) -> Unit = {},
    onMenuQuickSwipeMove: (Offset) -> Unit = {},
    onMenuQuickSwipeEnd: (Offset, Boolean) -> Unit = { _, _ -> },
    siteAccentColor: Color? = null,
    isCustomGoogleActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val backInteraction = remember { MutableInteractionSource() }
    val tabsInteraction = remember { MutableInteractionSource() }
    var isMenuPressed by remember { mutableStateOf(false) }

    val currentOnUrlBarClick by rememberUpdatedState(onUrlBarClick)
    val urlPressScale by animateFloatAsState(
        targetValue = if (isUrlPillPressed) 1.05f else 1f,
        animationSpec = com.example.core.motion.EwMotion.TactilePressSpring,
        label = "url_pill_press_scale",
    )
    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val clampedPull = tabsPullProgress.coerceIn(0f, 1f)
    val isTabsExpanded = clampedPull > 0.55f
    val backCd = stringResource(R.string.back_cd)
    val tabsCd = stringResource(R.string.folders_cd)
    val menuCd = stringResource(R.string.menu_cd)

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
                contentDescription = backCd,
                tint = if (tab.canGoBack) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
                },
                modifier = Modifier.size(22.dp),
            )
        }

        // Центральная пилюля адреса сайта: мягко перетекает в цвет открытой страницы (#8)
        val isDark = NaturalBlurDefaults.isSurfaceDark()
        val hasBarBlur = LocalBlurEnabled.current && NaturalBlurDefaults.supportsHardwareBlur
        val basePillTint = if (hasBarBlur) {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDark) 0.18f else 0.24f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }
        val targetPillTint = if (siteAccentColor != null) {
            androidx.compose.ui.graphics.lerp(
                basePillTint,
                siteAccentColor.copy(alpha = if (isDark) 0.30f else 0.22f),
                0.72f,
            )
        } else {
            basePillTint
        }
        val animatedUrlPillTint by animateColorAsState(
            targetValue = targetPillTint,
            animationSpec = com.example.core.motion.EwMotion.enterTween(360),
            label = "url_pill_site_tint",
        )
        val animatedPillBorderColor by animateColorAsState(
            targetValue = siteAccentColor?.copy(alpha = if (isDark) 0.50f else 0.38f) ?: Color.Transparent,
            animationSpec = com.example.core.motion.EwMotion.enterTween(360),
            label = "url_pill_site_border",
        )
        val animatedSecurityTint by animateColorAsState(
            targetValue = siteAccentColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = com.example.core.motion.EwMotion.enterTween(360),
            label = "url_security_site_tint",
        )
        NaturalBlurSurface(
            shape = EwShapes.Pill,
            elevation = NaturalBlurElevation.Nested,
            tintColor = if (hasBarBlur || siteAccentColor != null) animatedUrlPillTint else null,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .minimumInteractiveComponentSize()
                .border(
                    width = if (siteAccentColor != null) 1.dp else 0.dp,
                    color = animatedPillBorderColor,
                    shape = EwShapes.Pill,
                )
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onUrlPillBoundsChanged(coords.boundsInRoot())
                    }
                }
                .graphicsLayer {
                    alpha = urlPillAlpha
                    val pressScale = urlPressScale * (1f + urlHoldProgress * 0.04f)
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .semantics {
                    onClick {
                        currentOnUrlBarClick()
                        true
                    }
                }
                .testTag("browser_url_pill"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val fill = urlHoldProgress.coerceIn(0f, 1f)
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
                    val customGoogleQuery = remember(tab.url, isCustomGoogleActive) {
                        if (isCustomGoogleActive && GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(tab.url)) {
                            GoogleSearchUrlHelper.extractQuery(tab.url).ifBlank { "Google" }
                        } else {
                            null
                        }
                    }
                    val isShowingSearchQuery = customGoogleQuery != null
                    AnimatedContent(
                        targetState = if (isShowingSearchQuery) 2 else if (tab.isSecure) 1 else 0,
                        transitionSpec = {
                            (fadeIn(com.example.core.motion.EwMotion.enterTween(180)) +
                                scaleIn(initialScale = 0.78f, animationSpec = com.example.core.motion.EwMotion.SpatialSpringFloat))
                                .togetherWith(
                                    fadeOut(com.example.core.motion.EwMotion.exitTween(120)) +
                                        scaleOut(targetScale = 0.82f, animationSpec = com.example.core.motion.EwMotion.exitTween(120)),
                                )
                        },
                        label = "url_security_icon",
                    ) { iconMode ->
                        Icon(
                            imageVector = when (iconMode) {
                                2 -> Icons.Rounded.Search
                                1 -> Icons.Rounded.Lock
                                else -> Icons.Rounded.Public
                            },
                            contentDescription = when (iconMode) {
                                2 -> stringResource(R.string.search_placeholder)
                                1 -> stringResource(R.string.secure_connection_cd)
                                else -> stringResource(R.string.insecure_connection_cd)
                            },
                            tint = animatedSecurityTint,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    val pillDisplayText = customGoogleQuery
                        ?: tab.displayDomain.ifBlank { stringResource(R.string.search_placeholder) }
                    AnimatedContent(
                        targetState = pillDisplayText,
                        transitionSpec = {
                            (fadeIn(com.example.core.motion.EwMotion.enterTween(180)) +
                                scaleIn(initialScale = 0.94f, animationSpec = com.example.core.motion.EwMotion.enterTween(180)))
                                .togetherWith(
                                    fadeOut(com.example.core.motion.EwMotion.exitTween(120)) +
                                        scaleOut(targetScale = 0.95f, animationSpec = com.example.core.motion.EwMotion.exitTween(120)),
                                )
                        },
                        label = "url_domain_text",
                    ) { labelText ->
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Кнопка недавних вкладок: тап / быстрый свайп вверх / зажатие+вверх -> выбор вбок
        Box(
            modifier = Modifier
                .size(48.dp)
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
                .clip(CircleShape)
                .tabsQuickScrubOrPullGesture(
                    hapticsEnabled = hapticsEnabled,
                    onTap = onTabsClick,
                    onDragDelta = onTabsDragDelta,
                    onDragEnd = onTabsDragEnd,
                    onQuickScrubStart = onTabsQuickScrubStart,
                    onQuickScrubDeltaX = onTabsQuickScrubDeltaX,
                    onQuickScrubEnd = onTabsQuickScrubEnd,
                )
                .semantics {
                    contentDescription = tabsCd
                    role = Role.Button
                    onClick {
                        onTabsClick()
                        true
                    }
                }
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
                            (fadeIn(com.example.core.motion.EwMotion.enterTween(160)) +
                                scaleIn(initialScale = 0.78f, animationSpec = com.example.core.motion.EwMotion.SpatialSpringFloat))
                                .togetherWith(
                                    fadeOut(com.example.core.motion.EwMotion.exitTween(110)) +
                                        scaleOut(targetScale = 0.80f, animationSpec = com.example.core.motion.EwMotion.exitTween(110)),
                                )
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
                                    (slideInVertically(animationSpec = com.example.core.motion.EwMotion.enterTween(180)) { -it } +
                                        fadeIn(com.example.core.motion.EwMotion.enterTween(160)))
                                        .togetherWith(
                                            slideOutVertically(animationSpec = com.example.core.motion.EwMotion.exitTween(140)) { it } +
                                                fadeOut(com.example.core.motion.EwMotion.exitTween(120)),
                                        )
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

        val effectiveMenuCd = if (hasActiveDownloads) {
            stringResource(R.string.active_downloads_cd)
        } else {
            menuCd
        }
        val menuPressScale by animateFloatAsState(
            targetValue = if (isMenuPressed) 0.85f else 1f,
            animationSpec = com.example.core.motion.EwMotion.TactilePressSpring,
            label = "menu_press_scale",
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onMenuButtonPositioned(coords.boundsInRoot().center)
                    }
                }
                .graphicsLayer {
                    translationX = menuImpactOffset.x
                    translationY = menuImpactOffset.y
                    scaleX = menuImpactScale * menuPressScale
                    scaleY = menuImpactScale * menuPressScale
                }
                .clip(CircleShape)
                .menuQuickSwipeOrTapGesture(
                    hapticsEnabled = hapticsEnabled,
                    isLandscape = false,
                    onTap = onMenuClick,
                    onQuickSwipeStart = onMenuQuickSwipeStart,
                    onQuickSwipeMove = onMenuQuickSwipeMove,
                    onQuickSwipeEnd = onMenuQuickSwipeEnd,
                    onPressedChange = { isMenuPressed = it },
                )
                .semantics {
                    contentDescription = effectiveMenuCd
                    role = Role.Button
                    onClick {
                        onMenuClick()
                        true
                    }
                }
                .testTag("browser_menu_button"),
            contentAlignment = Alignment.Center,
        ) {
            MenuDownloadMorphIcon(
                hasActiveDownloads = hasActiveDownloads,
                downloadProgress = downloadProgress,
                contentDescription = effectiveMenuCd,
                iconSize = 24.dp,
            )
        }
    }
}
