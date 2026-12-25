package com.example.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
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

private val SheetFinalShape = RoundedCornerShape(32.dp)

/**
 * Общий оптимизированный морфинг-контейнер для вытягиваемых меню (Недавние вкладки, Закрепы, Настройки).
 *
 * Размер содержимого фиксирован на весь жест, а раскрытие выполняется целиком на GPU через
 * [graphicsLayer] (scaleX/scaleY/translationX/translationY/alpha), чтобы HorizontalPager и списки
 * не переизмерялись и не перерисовывались на каждом кадре.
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
    sheetAlphaMultiplier: Float = 1f,
    sheetScaleMultiplier: Float = 1f,
    ghostIconAlphaOverride: Float? = null,
    alwaysKeepContentMounted: Boolean = false,
    content: @Composable BoxScope.(contentEase: Float, panelWidth: Dp) -> Unit,
) {
    if (progress <= 0.004f || sheetAlphaMultiplier <= 0.004f) return

    val density = LocalDensity.current
    val containerOrigin = remember { OriginHolder() }

    val clamped = progress.coerceIn(0f, 1f)
    val overscroll = (progress - 1f).coerceIn(0f, 0.22f)
    val dampedOverscroll = overscroll / (1f + overscroll * 2.6f)

    // Двухфазное раскрытие осей: ширина раскрывается чуть быстрее высоты
    val widthT = 1f - (1f - clamped).pow(2.15f)
    val heightT = clamped.pow(0.90f)
    val centerXT = clamped * clamped * (3f - 2f * clamped)

    val surfaceAlpha = ((clamped / 0.11f).coerceIn(0f, 1f)) * sheetAlphaMultiplier.coerceIn(0f, 1f)
    val ghostIconAlpha = (ghostIconAlphaOverride ?: (1f - (clamped / 0.34f)).coerceIn(0f, 1f)) *
        sheetAlphaMultiplier.coerceIn(0f, 1f)
    val ghostIconScale = 1f + clamped * 0.42f

    val rawReveal = ((clamped - 0.18f) / 0.58f).coerceIn(0f, 1f)
    val contentEase = 1f - (1f - rawReveal).pow(2.3f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerOrigin.value = coords.positionInRoot()
                }
            },
    ) {
        val totalWidth = maxWidth
        val totalHeight = maxHeight
        val isLandscape = totalWidth > totalHeight

        val dockSpaceBelow = if (isLandscape) 12.dp else 86.dp
        val maxAllowedHeight = (totalHeight - dockSpaceBelow - if (isLandscape) 16.dp else 28.dp)
            .coerceAtLeast(if (isLandscape) 200.dp else 240.dp)
        val endWidth = if (isLandscape) {
            (totalWidth - 96.dp).coerceIn(320.dp, 620.dp)
        } else {
            (totalWidth - 20.dp).coerceAtMost(580.dp)
        }
        val endHeight = desiredHeight.coerceAtMost(maxAllowedHeight)

        val startWidth = if (isLandscape) 58.dp else 88.dp
        val startHeight = 58.dp

        val stretchY = 34.dp * dampedOverscroll
        val pinchX = 8.dp * dampedOverscroll

        val curWidth = (lerp(startWidth, endWidth, widthT) - pinchX).coerceAtLeast(1.dp)
        val curHeight = (lerp(startHeight, endHeight, heightT) + stretchY).coerceAtLeast(1.dp)

        val fallbackStartX = when {
            isLandscape -> 39.dp
            fallbackStartAlignment == Alignment.Start -> 62.dp
            fallbackStartAlignment == Alignment.End -> totalWidth - 62.dp
            else -> totalWidth / 2
        }
        val fallbackStartY = if (isLandscape) totalHeight / 2 else totalHeight - 43.dp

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

        val endCenterX = if (isLandscape) {
            ((totalWidth + 68.dp) / 2).coerceAtMost(totalWidth - endWidth / 2 - 12.dp)
        } else {
            totalWidth / 2
        }
        val endBottomY = if (isLandscape) {
            (totalHeight + endHeight) / 2 - (6.dp * dampedOverscroll)
        } else {
            totalHeight - dockSpaceBelow - (10.dp * dampedOverscroll)
        }

        val curCenterX = lerp(localStartX, endCenterX, centerXT)
        val curBottomY = lerp(localStartBottomY, endBottomY, heightT)

        val endLeftPx = with(density) { (endCenterX - endWidth / 2).toPx() }
        val endTopPx = with(density) { (endBottomY - endHeight).toPx() }

        val targetScaleX = ((curWidth / endWidth).coerceAtLeast(0.05f)) * sheetScaleMultiplier.coerceAtLeast(0.05f)
        val targetScaleY = ((curHeight / endHeight).coerceAtLeast(0.05f)) * sheetScaleMultiplier.coerceAtLeast(0.05f)
        val transX = with(density) { (curCenterX - endCenterX).toPx() }
        val transY = with(density) { (curBottomY - endBottomY).toPx() }

        NaturalBlurSurface(
            shape = SheetFinalShape,
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .offset { IntOffset(endLeftPx.roundToInt(), endTopPx.roundToInt()) }
                .width(endWidth)
                .height(endHeight)
                .graphicsLayer {
                    transformOrigin = if (isLandscape) {
                        TransformOrigin(0.08f, 0.5f)
                    } else {
                        TransformOrigin(0.5f, 1f)
                    }
                    scaleX = targetScaleX
                    scaleY = targetScaleY
                    translationX = transX
                    translationY = transY
                    alpha = surfaceAlpha
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag(testTag),
        ) {
            if (alwaysKeepContentMounted || contentEase > 0.02f) {
                Box(modifier = Modifier.fillMaxSize()) {
                    content(contentEase, endWidth)
                }
            }
        }

        // Иконка исходной кнопки рендерится отдельно, чтобы не искажалась масштабированием панели
        if (ghostIconAlpha > 0.02f) {
            val iconBoxSize = 58.dp
            val iconX = with(density) { (curCenterX - iconBoxSize / 2).toPx() }
            val iconY = with(density) { (curBottomY - curHeight / 2 - iconBoxSize / 2).toPx() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(iconX.roundToInt(), iconY.roundToInt()) }
                    .size(iconBoxSize),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = originIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            alpha = ghostIconAlpha
                            scaleX = ghostIconScale
                            scaleY = ghostIconScale
                            translationY = -clamped * with(density) { 10.dp.toPx() }
                        },
                )
            }
        }
    }
}
