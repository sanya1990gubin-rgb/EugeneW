package com.example.core.share

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.EwMotion

enum class LinkContextAction(val testTag: String) {
    COPY("link_action_copy"),
    QR_CODE("link_action_qr"),
    BLUETOOTH("link_action_bluetooth"),
    NFC("link_action_nfc"),
}

data class LinkActionMenuItem(
    val action: LinkContextAction,
    val labelRes: Int,
    val icon: ImageVector,
)

val LINK_CONTEXT_ACTIONS: List<LinkActionMenuItem> = listOf(
    LinkActionMenuItem(LinkContextAction.COPY, R.string.link_action_copy, Icons.Rounded.ContentCopy),
    LinkActionMenuItem(LinkContextAction.QR_CODE, R.string.link_action_qr, Icons.Rounded.QrCode2),
    LinkActionMenuItem(LinkContextAction.BLUETOOTH, R.string.link_action_bluetooth, Icons.Rounded.Bluetooth),
    LinkActionMenuItem(LinkContextAction.NFC, R.string.link_action_nfc, Icons.Rounded.Nfc),
)

/**
 * Shared concentric layout metrics for the inline iOS-style link action menu card.
 * Outer card radius (26.dp) - inner padding (8.dp) = exact inner row/pill radius (18.dp).
 */
object LinkHoldMenuMetrics {
    val RowHeight: Dp = 50.dp
    val InnerPadding: Dp = 8.dp
    val OuterRadius: Dp = 26.dp
    val InnerRadius: Dp = 18.dp
}

/**
 * Frosted blurred action card anchored directly underneath the real URL pill inside
 * `SearchPanelContent` — never creates a separate duplicate link pill.
 */
@Composable
fun LinkHoldActionMenuCard(
    visible: Boolean,
    hoveredIndex: Int?,
    hapticsEnabled: Boolean,
    blurEnabled: Boolean,
    onMenuBoundsChanged: (List<Rect>) -> Unit,
    onActionSelected: (LinkContextAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val itemBounds = remember { MutableList(LINK_CONTEXT_ACTIONS.size) { Rect.Zero } }
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val hasHardwareBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur
    val cardShape = remember { RoundedCornerShape(LinkHoldMenuMetrics.OuterRadius) }
    val rowShape = remember { RoundedCornerShape(LinkHoldMenuMetrics.InnerRadius) }

    val frostedTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = when {
            hasHardwareBlur && isDark -> 0.58f
            hasHardwareBlur -> 0.66f
            isDark -> 0.92f
            else -> 0.94f
        },
    )

    LaunchedEffect(hoveredIndex) {
        if (visible && hoveredIndex != null && hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(EwMotion.enterTween(150)) +
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.74f,
                    stiffness = 400f,
                ),
            ) +
            scaleIn(
                initialScale = 0.91f,
                transformOrigin = TransformOrigin(0.5f, 0f),
                animationSpec = EwMotion.SpatialSpringFloat,
            ),
        exit = fadeOut(EwMotion.exitTween(110)) +
            shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = EwMotion.exitTween(130),
            ) +
            scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.5f, 0f),
                animationSpec = EwMotion.exitTween(120),
            ),
        modifier = modifier,
    ) {
        NaturalBlurSurface(
            shape = cardShape,
            elevation = NaturalBlurElevation.Primary,
            tintColor = frostedTint,
            blurEnabledOverride = blurEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.14f else 0.10f),
                    shape = cardShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("link_hold_action_menu"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(LinkHoldMenuMetrics.InnerPadding),
            ) {
                val activeIdx = hoveredIndex
                val pillAlpha by animateFloatAsState(
                    targetValue = if (activeIdx != null) 1f else 0f,
                    animationSpec = tween(durationMillis = 120),
                    label = "link_menu_pill_alpha",
                )
                val pillOffsetY by animateDpAsState(
                    targetValue = LinkHoldMenuMetrics.RowHeight * (activeIdx ?: 0),
                    animationSpec = EwMotion.SpatialSpringDp,
                    label = "link_menu_pill_y",
                )

                if (pillAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(LinkHoldMenuMetrics.RowHeight)
                            .offset(y = pillOffsetY)
                            .graphicsLayer { alpha = pillAlpha }
                            .clip(rowShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.90f))
                            .testTag("link_menu_highlight_pill"),
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.Top,
                ) {
                    LINK_CONTEXT_ACTIONS.forEachIndexed { index, item ->
                        val isSelected = activeIdx == index
                        val rowScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.02f else 1f,
                            animationSpec = EwMotion.TactilePressSpring,
                            label = "link_menu_row_scale_$index",
                        )
                        val tint = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(LinkHoldMenuMetrics.RowHeight)
                                .graphicsLayer {
                                    scaleX = rowScale
                                    scaleY = rowScale
                                }
                                .clip(rowShape)
                                .onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        itemBounds[index] = coords.boundsInRoot()
                                        onMenuBoundsChanged(itemBounds.toList())
                                    }
                                }
                                .clickable {
                                    if (hapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    }
                                    onActionSelected(item.action)
                                }
                                .padding(horizontal = 14.dp)
                                .testTag(item.action.testTag),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(item.labelRes),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
