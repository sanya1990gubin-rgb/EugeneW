package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.BrowserTab
import com.example.core.motion.ewPressScale
import com.example.features.dock.menuQuickSwipeOrTapGesture

/**
 * Vertical frosted side rail displayed on the right edge in landscape orientation.
 * Matches the bottom dock aesthetic and supports swipe-right collapse into the edge bookmark.
 */
@Composable
fun BrowserLandscapeSideRail(
    tab: BrowserTab,
    tabsCount: Int,
    tabsPullProgress: Float,
    tabsButtonBounceScale: Float = 1f,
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
    onTwoFingerDomainSwipeUp: () -> Unit = {},
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    onMenuQuickSwipeStart: (Offset) -> Unit = {},
    onMenuQuickSwipeMove: (Offset) -> Unit = {},
    onMenuQuickSwipeEnd: (Offset, Boolean) -> Unit = { _, _ -> },
    isCustomGoogleActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentOnUrlBarClick by rememberUpdatedState(onUrlBarClick)
    val currentOnTwoFingerSwipeUp by rememberUpdatedState(onTwoFingerDomainSwipeUp)
    val backInteraction = remember { MutableInteractionSource() }
    val searchInteraction = remember { MutableInteractionSource() }
    val tabsInteraction = remember { MutableInteractionSource() }
    var isMenuPressed by remember { mutableStateOf(false) }

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val clampedPull = tabsPullProgress.coerceIn(0f, 1f)
    val isTabsExpanded = clampedPull > 0.55f
    val backCd = stringResource(R.string.back_cd)
    val searchCd = stringResource(R.string.search_placeholder)
    val tabsCd = stringResource(R.string.folders_cd)
    val menuCd = stringResource(R.string.menu_cd)

    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val hasBarBlur = LocalBlurEnabled.current && NaturalBlurDefaults.supportsHardwareBlur
    val nestedPillTint = if (hasBarBlur) {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDark) 0.18f else 0.24f)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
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
                .testTag("landscape_rail_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = backCd,
                tint = if (tab.canGoBack) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
                },
                modifier = Modifier.size(21.dp),
            )
        }

        // Compact URL / search pill button
        NaturalBlurSurface(
            shape = CircleShape,
            elevation = NaturalBlurElevation.Nested,
            tintColor = nestedPillTint,
            modifier = Modifier
                .size(44.dp)
                .minimumInteractiveComponentSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        onUrlPillBoundsChanged(coords.boundsInRoot())
                    }
                }
                .ewPressScale(searchInteraction, pressedScale = 0.88f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var multiTouch = false
                        var triggeredSwipe = false
                        var startAvgY: Float? = null
                        var cancelledByMove = false
                        val swipeThresholdPx = viewConfiguration.touchSlop * 1.4f

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                multiTouch = true
                                val avgY = pressed.map { it.position.y }.average().toFloat()
                                if (startAvgY == null) {
                                    startAvgY = avgY
                                } else if (!triggeredSwipe && startAvgY - avgY > swipeThresholdPx) {
                                    triggeredSwipe = true
                                    pressed.forEach { it.consume() }
                                    if (currentHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    currentOnTwoFingerSwipeUp()
                                }
                            } else if (!multiTouch) {
                                val c = pressed.first()
                                if ((c.position - c.previousPosition).getDistance() > viewConfiguration.touchSlop * 2f) {
                                    cancelledByMove = true
                                }
                            }
                        }

                        if (!multiTouch && !triggeredSwipe && !cancelledByMove) {
                            if (currentHaptics) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            currentOnUrlBarClick()
                        }
                    }
                }
                .semantics {
                    contentDescription = searchCd
                    role = Role.Button
                    onClick {
                        currentOnUrlBarClick()
                        true
                    }
                }
                .testTag("landscape_rail_search_button"),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        tab.isHome || (isCustomGoogleActive && GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(tab.url)) -> Icons.Rounded.Search
                        tab.isSecure -> Icons.Rounded.Lock
                        else -> Icons.Rounded.Public
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // Recent tabs badge button — swipe inward (left) to enter instant quick scrub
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
                    isLandscape = true,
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
                .testTag("landscape_rail_tabs_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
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
                    label = "landscape_tabs_badge_mode",
                ) { expanded ->
                    if (expanded) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Text(
                            text = if (tabsCount > 99) "∞" else tabsCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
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
            label = "landscape_menu_press_scale",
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
                    isLandscape = true,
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
                .testTag("landscape_rail_menu_button"),
            contentAlignment = Alignment.Center,
        ) {
            MenuDownloadMorphIcon(
                hasActiveDownloads = hasActiveDownloads,
                downloadProgress = downloadProgress,
                contentDescription = effectiveMenuCd,
                iconSize = 23.dp,
            )
        }
    }
}
