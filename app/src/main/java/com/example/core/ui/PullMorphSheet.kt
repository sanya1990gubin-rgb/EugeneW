package com.example.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import kotlin.math.pow
import kotlin.math.roundToInt

private class OriginHolder {
    var value: Offset = Offset.Zero
}

/**
 * Общий бесшовный морфинг-контейнер для вытягиваемых меню (Недавние вкладки, Закрепы, Настройки).
 *
 * В отличие от GPU-масштабирования (scaleX/scaleY), контейнер анимирует реальные [width], [height]
 * и скругление углов [RoundedCornerShape], полностью повторяя морфинг кнопки «+» -> Поиск:
 * сама кнопка непрерывно превращается в окно без двойного блюра и искажённых углов.
 * Содержимое внутри измеряется один раз в финальном размере (requiredWidth/requiredHeight) и
 * мягко раскрывается после расширения подложки, пока силуэт исходной иконки остаётся по центру.
 */
@Composable
fun PullMorphSheet(
    progress: Float,
    originButtonCenterInRoot: Offset,
    originIcon: ImageVector,
    fallbackStartAlignment: Alignment.Horizontal,
    desiredHeight: Dp,
    testTag: String,
    modifier: Modifier = Modifier,
    anchorToBottom: Boolean = false,
    sheetAlphaMultiplier: Float = 1f,
    sheetScaleMultiplier: Float = 1f,
    ghostIconAlphaOverride: Float? = null,
    alwaysKeepContentMounted: Boolean = false,
    snapshotBackdrop: androidx.compose.ui.graphics.ImageBitmap? = null,
    content: @Composable BoxScope.(contentEase: Float, panelWidth: Dp) -> Unit,
) {
    val density = LocalDensity.current
    val containerOrigin = remember { OriginHolder() }

    // Always keep the coordinate tracker mounted so containerOrigin is exact on frame 0 of opening
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerOrigin.value = coords.positionInRoot()
                }
            },
    ) {
        if (progress <= 0.004f || sheetAlphaMultiplier <= 0.004f) return@BoxWithConstraints

        val totalWidth = maxWidth
        val totalHeight = maxHeight
        val isTablet = LocalDeviceLayoutInfo.current.isTablet
        val isLandscape = totalWidth > totalHeight
        val useBottomAnchor = anchorToBottom && !isLandscape

        val clamped = progress.coerceIn(0f, 1f)
        val overscroll = (progress - 1f).coerceIn(0f, 0.22f)
        val dampedOverscroll = overscroll / (1f + overscroll * 2.6f)

        // Соответствует темпу SpatialSpringDp (ширина чуть быстрее) и SpatialHeightSpringDp (высота)
        val widthT = 1f - (1f - clamped).pow(2.15f)
        val heightT = clamped.pow(0.92f)
        val centerXT = clamped * clamped * (3f - 2f * clamped)
        val radiusDp = lerp(29.dp, 32.dp, clamped)

        // На главном экране подложка сразу полностью непрозрачна — мгновенная бесшовная передача кнопки
        val baseSurfaceAlpha = if (useBottomAnchor) {
            1f
        } else {
            (clamped / 0.10f).coerceIn(0f, 1f)
        }
        val surfaceAlpha = baseSurfaceAlpha * sheetAlphaMultiplier.coerceIn(0f, 1f)

        val defaultGhostAlpha = (1f - ((clamped - 0.52f) / 0.36f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val ghostIconAlpha = (ghostIconAlphaOverride ?: defaultGhostAlpha) *
            sheetAlphaMultiplier.coerceIn(0f, 1f)

        val rawReveal = ((clamped - 0.32f) / 0.58f).coerceIn(0f, 1f)
        val contentEase = 1f - (1f - rawReveal).pow(2.2f)

        // На главном экране закрепляем низ строго на 10.dp (один в один как HOME_PLUS -> SEARCH);
        // на открытых сайтах — над доком (82.dp) и клавиатурой (imePadding).
        val dockSpaceBelow = when {
            isLandscape -> 12.dp
            useBottomAnchor -> 10.dp
            else -> 82.dp
        }
        val maxAllowedHeight = (totalHeight - dockSpaceBelow - if (isLandscape) 12.dp else 14.dp)
            .coerceAtLeast(if (isLandscape) 150.dp else 160.dp)
        val endWidth = when {
            isTablet -> 460.dp.coerceAtMost(totalWidth - 44.dp)
            isLandscape -> (totalWidth - 96.dp).coerceIn(320.dp, 620.dp)
            else -> (totalWidth - 20.dp).coerceAtMost(580.dp)
        }
        val endHeight = desiredHeight.coerceAtMost(maxAllowedHeight)

        val startWidth = if (isLandscape) 58.dp else 88.dp
        val startHeight = 58.dp

        val stretchY = 26.dp * dampedOverscroll
        val pinchX = 6.dp * dampedOverscroll

        val curWidth = (lerp(startWidth, endWidth, widthT) - pinchX).coerceAtLeast(1.dp)
        val curHeight = (lerp(startHeight, endHeight, heightT) + stretchY).coerceAtLeast(1.dp)

        val fallbackStartX = when {
            isLandscape -> totalWidth - 39.dp
            fallbackStartAlignment == Alignment.Start -> 62.dp
            fallbackStartAlignment == Alignment.End -> totalWidth - 62.dp
            else -> totalWidth / 2
        }
        // Exact vertical center of HomeSideShortcutButton: bottom padding 10.dp + half height 29.dp = 39.dp
        val fallbackStartY = if (isLandscape) totalHeight / 2 else totalHeight - 39.dp

        val localStartX = with(density) {
            if (originButtonCenterInRoot != Offset.Zero) {
                (originButtonCenterInRoot.x - containerOrigin.value.x).toDp()
            } else {
                fallbackStartX
            }
        }
        val localStartBottomY = with(density) {
            if (originButtonCenterInRoot != Offset.Zero) {
                (originButtonCenterInRoot.y - containerOrigin.value.y).toDp() + startHeight / 2
            } else {
                fallbackStartY + startHeight / 2
            }
        }

        val tabletSideMargin = 22.dp
        val isOriginOnLeft = if (originButtonCenterInRoot != Offset.Zero) {
            localStartX < totalWidth / 2
        } else {
            fallbackStartAlignment == Alignment.Start
        }
        val endCenterX = when {
            isTablet && isOriginOnLeft -> endWidth / 2 + tabletSideMargin
            isTablet -> totalWidth - endWidth / 2 - tabletSideMargin
            isLandscape -> ((totalWidth - 68.dp) / 2).coerceAtLeast(endWidth / 2 + 12.dp)
            else -> totalWidth / 2
        }
        val endBottomY = when {
            isLandscape -> (totalHeight + endHeight) / 2
            useBottomAnchor -> totalHeight - dockSpaceBelow
            else -> totalHeight - dockSpaceBelow - (8.dp * dampedOverscroll)
        }

        val curCenterX = lerp(localStartX, endCenterX, centerXT)
        val curBottomY = lerp(localStartBottomY, endBottomY, heightT)

        val curLeftPx = with(density) { (curCenterX - curWidth / 2).toPx() }
        val curTopPx = with(density) { (curBottomY - curHeight).toPx() }

        val surfaceShape = RoundedCornerShape(radiusDp)
        val iconTintAlpha = (1f - clamped * 0.16f).coerceIn(0.84f, 1f)

        NaturalBlurSurface(
            shape = surfaceShape,
            elevation = NaturalBlurElevation.Primary,
            snapshotBackdrop = snapshotBackdrop,
            modifier = Modifier
                .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                .width(curWidth)
                .height(curHeight)
                .graphicsLayer {
                    scaleX = sheetScaleMultiplier.coerceAtLeast(0.05f)
                    scaleY = sheetScaleMultiplier.coerceAtLeast(0.05f)
                    alpha = surfaceAlpha
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag(testTag),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (alwaysKeepContentMounted || contentEase > 0.01f) {
                    Box(
                        modifier = Modifier
                            .requiredWidth(endWidth)
                            .requiredHeight(endHeight),
                    ) {
                        content(contentEase, endWidth)
                    }
                }

                // Силуэт исходной иконки остаётся строго по центру растущей подложки,
                // один в один как иконка лупы при раскрытии кнопки «+» -> Поиск.
                if (ghostIconAlpha > 0.01f) {
                    Icon(
                        imageVector = originIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = iconTintAlpha),
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer {
                                alpha = ghostIconAlpha
                            },
                    )
                }
            }
        }
    }
}
