package com.example.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
 * Общий плавный морфинг-контейнер для вытягиваемых меню (Недавние вкладки, Закрепы, Настройки).
 *
 * Особенности переработанной анимации:
 * - Вырастает из точного силуэта круглой кнопки (58.dp) с раздельным раскрытием осей:
 *   сначала мягко расходится по ширине, затем плавно раскрывается вверх.
 * - Иконка исходной кнопки плавно растворяется внутри растущей капсулы (бесшовная передача).
 * - Упругое сжатие-растяжение при перетягивании пальцем (squash & stretch).
 * - Содержимое проявляется поэтапно с мягким подъёмом и масштабированием.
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
    content: @Composable BoxScope.(contentEase: Float, panelWidth: Dp) -> Unit,
) {
    if (progress <= 0.004f) return

    val density = LocalDensity.current
    val containerOrigin = remember { OriginHolder() }

    val clamped = progress.coerceIn(0f, 1f)
    val overscroll = (progress - 1f).coerceIn(0f, 0.22f)
    val dampedOverscroll = overscroll / (1f + overscroll * 2.6f)

    // Двухфазное раскрытие осей: ширина раскрывается чуть быстрее высоты
    val widthT = 1f - (1f - clamped).pow(2.15f)
    val heightT = clamped.pow(0.90f)
    val centerXT = clamped * clamped * (3f - 2f * clamped)

    val surfaceAlpha = (clamped / 0.11f).coerceIn(0f, 1f)
    val ghostIconAlpha = (1f - (clamped / 0.36f)).coerceIn(0f, 1f)
    val ghostIconScale = 1f + clamped * 0.45f

    val rawReveal = ((clamped - 0.16f) / 0.62f).coerceIn(0f, 1f)
    val contentEase = 1f - (1f - rawReveal).pow(2.5f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerOrigin.value = coords.positionInRoot()
                }
            },
    ) {
        val totalWidth = maxWidth
        val totalHeight = maxHeight

        val dockSpaceBelow = 86.dp
        val maxAllowedHeight = (totalHeight - dockSpaceBelow - 28.dp).coerceAtLeast(240.dp)
        val endWidth = (totalWidth - 20.dp).coerceAtMost(580.dp)
        val endHeight = desiredHeight.coerceAtMost(maxAllowedHeight)

        val startSize = 58.dp
        val startCorner = 29.dp
        val endCorner = 32.dp

        val stretchY = 40.dp * dampedOverscroll
        val pinchX = 9.dp * dampedOverscroll

        val curWidth = (lerp(startSize, endWidth, widthT) - pinchX).coerceAtLeast(1.dp)
        val curHeight = (lerp(startSize, endHeight, heightT) + stretchY).coerceAtLeast(1.dp)
        val curCorner = lerp(startCorner, endCorner, widthT).coerceAtLeast(0.dp)

        val fallbackStartX = when (fallbackStartAlignment) {
            Alignment.Start -> 51.dp
            Alignment.End -> totalWidth - 51.dp
            else -> totalWidth / 2
        }
        val fallbackStartY = totalHeight - 43.dp

        val localStartX = with(density) {
            if (originButtonCenterInRoot != Offset.Zero) {
                (originButtonCenterInRoot.x - containerOrigin.value.x).toDp()
            } else {
                fallbackStartX
            }
        }
        val localStartBottomY = with(density) {
            if (originButtonCenterInRoot != Offset.Zero) {
                (originButtonCenterInRoot.y - containerOrigin.value.y).toDp() + startSize / 2
            } else {
                fallbackStartY + startSize / 2
            }
        }

        val endCenterX = totalWidth / 2
        val endBottomY = totalHeight - dockSpaceBelow - (10.dp * dampedOverscroll)

        val curCenterX = lerp(localStartX, endCenterX, centerXT)
        val curBottomY = lerp(localStartBottomY, endBottomY, heightT)

        val curLeftPx = with(density) { (curCenterX - curWidth / 2).toPx() }
        val curTopPx = with(density) { (curBottomY - curHeight).toPx() }

        NaturalBlurSurface(
            shape = RoundedCornerShape(curCorner),
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                .width(curWidth)
                .height(curHeight)
                .graphicsLayer { alpha = surfaceAlpha }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag(testTag),
        ) {
            if (ghostIconAlpha > 0.02f) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = originIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                alpha = ghostIconAlpha
                                scaleX = ghostIconScale
                                scaleY = ghostIconScale
                                translationY = -clamped * with(density) { 10.dp.toPx() }
                            },
                    )
                }
            }

            if (contentEase > 0.02f) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    content(contentEase, endWidth)
                }
            }
        }
    }
}
