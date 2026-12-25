package com.example.core.blur

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.roundToInt

/**
 * ЕДИНЫЙ МОДУЛЬ НАТУРАЛЬНОГО БЛЮРА ДЛЯ ВСЕГО ИНТЕРФЕЙСА EugeneW brauzer.
 *
 * Все подложки, пилюли, панель поиска, тулбар, вкладки и меню используют только
 * этот файл. Никакого эффекта стекла, бликов, обводок или градиентов — только
 * чистый нативный Gaussian Blur и спокойная матовая тональная поверхность M3.
 */
@Immutable
data class NaturalBlurSpec(
    val blurRadius: Dp = 14.dp,
    val surfaceBlurRadius: Dp = 16.dp,
    val lightSurfaceAlpha: Float = 0.80f,
    val darkSurfaceAlpha: Float = 0.76f,
    val lightNestedSurfaceAlpha: Float = 0.88f,
    val darkNestedSurfaceAlpha: Float = 0.84f,
    val lightFallbackAlpha: Float = 0.94f,
    val darkFallbackAlpha: Float = 0.92f,
    val lightScrimAlpha: Float = 0.16f,
    val darkScrimAlpha: Float = 0.36f,
)

enum class NaturalBlurElevation {
    /** Основная плавающая подложка (кнопка "+", тулбар, листы, панель поиска). */
    Primary,

    /** Вложенная подложка поверх уже размытой панели (например, пилюля поиска). */
    Nested,
}

object NaturalBlurDefaults {
    /** Единственная точка настройки блюра для всего приложения. */
    val Spec = NaturalBlurSpec()

    val supportsHardwareBlur: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @Composable
    fun containerColor(
        elevation: NaturalBlurElevation = NaturalBlurElevation.Primary,
        isDark: Boolean = isSurfaceDark(),
        hasLiveBackdrop: Boolean = supportsHardwareBlur,
    ): Color {
        val base = when (elevation) {
            NaturalBlurElevation.Primary -> MaterialTheme.colorScheme.surfaceContainerHigh
            NaturalBlurElevation.Nested -> MaterialTheme.colorScheme.surfaceContainerLowest
        }
        val alpha = when {
            !hasLiveBackdrop -> if (isDark) Spec.darkFallbackAlpha else Spec.lightFallbackAlpha
            elevation == NaturalBlurElevation.Nested -> {
                if (isDark) Spec.darkNestedSurfaceAlpha else Spec.lightNestedSurfaceAlpha
            }
            else -> if (isDark) Spec.darkSurfaceAlpha else Spec.lightSurfaceAlpha
        }
        return base.copy(alpha = alpha)
    }

    @Composable
    fun solidContainerColor(
        elevation: NaturalBlurElevation = NaturalBlurElevation.Primary,
    ): Color = when (elevation) {
        NaturalBlurElevation.Primary -> MaterialTheme.colorScheme.surfaceContainerHigh
        NaturalBlurElevation.Nested -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    @Composable
    fun isSurfaceDark(): Boolean {
        val bg = MaterialTheme.colorScheme.background
        val luminance = 0.2126f * bg.red + 0.7152f * bg.green + 0.0722f * bg.blue
        return luminance < 0.5f || (bg == Color.Unspecified && isSystemInDarkTheme())
    }

    @Composable
    fun rememberCardBlurEffect(radius: Dp): androidx.compose.ui.graphics.RenderEffect? {
        val blurEnabled = LocalBlurEnabled.current
        val density = LocalDensity.current
        val blurPx = with(density) { radius.toPx().coerceAtLeast(1f) }
        return remember(blurPx, blurEnabled) {
            if (blurEnabled && supportsHardwareBlur) {
                android.graphics.RenderEffect
                    .createBlurEffect(
                        blurPx,
                        blurPx,
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                    .asComposeRenderEffect()
            } else {
                null
            }
        }
    }
}

/**
 * Контекст общего источника размываемого фона без лишних рекомпозиций во время анимаций.
 */
@Stable
class NaturalBlurBackdropState(
    val layer: GraphicsLayer?,
) {
    var originInRoot: Offset = Offset.Zero
    var rootSizePx: IntSize = IntSize.Zero
    var hasRecordedFrame: Boolean = false
    var isBackdropCaptured: Boolean = false
    var isOverlayBlurActive: Boolean = false
}

val LocalNaturalBlurBackdrop = compositionLocalOf<NaturalBlurBackdropState?> { null }
val LocalNaturalBlurSpec = compositionLocalOf { NaturalBlurDefaults.Spec }
val LocalBlurEnabled = compositionLocalOf { true }

/**
 * Корневой контейнер экрана с единым натуральным блюром:
 * 1. Записывает Compose-фон в [GraphicsLayer] (если [captureForPills] = true и API 31+),
 *    чтобы плавающие пилюли показывали реальный размытый контент прямо под собой.
 * 2. При открытии панели поиска или шторки плавно размывает весь фон (включая WebView)
 *    с единым радиусом [NaturalBlurDefaults.Spec.blurRadius].
 */
@Composable
fun NaturalBlurHost(
    isOverlayActive: Boolean,
    onDismissOverlay: () -> Unit,
    captureForPills: Boolean,
    modifier: Modifier = Modifier,
    externalBlurProgress: Float = 0f,
    blurEnabled: Boolean = true,
    spec: NaturalBlurSpec = NaturalBlurDefaults.Spec,
    content: @Composable BoxScope.() -> Unit,
    overlayContent: @Composable BoxScope.() -> Unit,
) {
    val canCaptureBackdrop = blurEnabled && captureForPills && NaturalBlurDefaults.supportsHardwareBlur
    val graphicsLayer = if (blurEnabled && NaturalBlurDefaults.supportsHardwareBlur) rememberGraphicsLayer() else null
    val backdropState = remember(graphicsLayer) { NaturalBlurBackdropState(graphicsLayer) }
    backdropState.isBackdropCaptured = canCaptureBackdrop
    if (!canCaptureBackdrop) {
        backdropState.hasRecordedFrame = false
    }
    backdropState.isOverlayBlurActive = isOverlayActive || externalBlurProgress > 0.02f

    val isDark = NaturalBlurDefaults.isSurfaceDark()

    val overlayProgress by animateFloatAsState(
        targetValue = if (isOverlayActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "natural_blur_overlay_progress",
    )

    val effectiveBlurProgress = maxOf(overlayProgress, externalBlurProgress.coerceIn(0f, 1f))
    val density = LocalDensity.current
    val overlayBlurActive = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur && effectiveBlurProgress > 0.08f
    val overlayBlurPx = with(density) { spec.blurRadius.toPx().coerceAtLeast(1f) }
    val memoizedOverlayBlurEffect = remember(overlayBlurPx, blurEnabled) {
        if (blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.graphics.RenderEffect
                .createBlurEffect(
                    overlayBlurPx,
                    overlayBlurPx,
                    android.graphics.Shader.TileMode.CLAMP,
                )
                .asComposeRenderEffect()
        } else {
            null
        }
    }
    val targetScrimAlpha = when {
        !blurEnabled && isDark -> (spec.darkScrimAlpha + 0.14f).coerceAtMost(0.55f)
        !blurEnabled -> (spec.lightScrimAlpha + 0.12f).coerceAtMost(0.32f)
        isDark -> spec.darkScrimAlpha
        else -> spec.lightScrimAlpha
    }

    CompositionLocalProvider(
        LocalNaturalBlurBackdrop provides backdropState,
        LocalNaturalBlurSpec provides spec,
        LocalBlurEnabled provides blurEnabled,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            val contentModifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        backdropState.originInRoot = coords.positionInRoot()
                        backdropState.rootSizePx = coords.size
                    }
                }
                .then(
                    if (canCaptureBackdrop && graphicsLayer != null) {
                        Modifier.drawWithContent {
                            if (size.width > 0f && size.height > 0f) {
                                graphicsLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                backdropState.hasRecordedFrame = true
                                drawLayer(graphicsLayer)
                            } else {
                                drawContent()
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val active = overlayBlurActive && memoizedOverlayBlurEffect != null
                    clip = active
                    renderEffect = if (active) memoizedOverlayBlurEffect else null
                }

            Box(modifier = contentModifier) {
                content()
            }

            if (effectiveBlurProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = targetScrimAlpha * effectiveBlurProgress))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = isOverlayActive || externalBlurProgress > 0.25f,
                            onClick = onDismissOverlay,
                        ),
                )
            }

            overlayContent()
        }
    }
}

private class SurfaceOriginHolder {
    var value: Offset = Offset.Zero
}

/**
 * Единая подложка интерфейса с натуральным блюром.
 * Используется всеми элементами UI (кнопка "+", панель поиска, пилюля поиска, тулбар, шторки).
 * Без эффекта стекла, без рамок, без бликов — только чистый блюр и матовый оттенок.
 */
@Composable
fun NaturalBlurSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevation: NaturalBlurElevation = NaturalBlurElevation.Primary,
    tintColor: Color? = null,
    blurEnabledOverride: Boolean? = null,
    snapshotBackdrop: ImageBitmap? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdropState = LocalNaturalBlurBackdrop.current
    val spec = LocalNaturalBlurSpec.current
    val blurEnabled = blurEnabledOverride ?: LocalBlurEnabled.current
    val density = LocalDensity.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()

    // Избегаем двойного RenderEffect-прохода, когда весь фон уже размыт открытым оверлеем
    // или когда включён режим для слабых устройств (полное отключение блюра)
    val useLiveLayerBlur =
        blurEnabled &&
            elevation == NaturalBlurElevation.Primary &&
            NaturalBlurDefaults.supportsHardwareBlur &&
            backdropState?.layer != null &&
            backdropState.isBackdropCaptured &&
            !backdropState.isOverlayBlurActive

    val useSnapshotBlur =
        !useLiveLayerBlur &&
            blurEnabled &&
            elevation == NaturalBlurElevation.Primary &&
            NaturalBlurDefaults.supportsHardwareBlur &&
            snapshotBackdrop != null

    val surfaceOrigin = remember { SurfaceOriginHolder() }

    val resolvedTint = when {
        tintColor != null -> if (blurEnabled) tintColor else tintColor.copy(alpha = 1f)
        !blurEnabled -> NaturalBlurDefaults.solidContainerColor(elevation = elevation)
        else -> NaturalBlurDefaults.containerColor(
            elevation = elevation,
            isDark = isDark,
            hasLiveBackdrop = NaturalBlurDefaults.supportsHardwareBlur,
        )
    }

    val blurPx = with(density) { spec.surfaceBlurRadius.toPx().coerceAtLeast(1f) }
    val memoizedBlurEffect = remember(blurPx, blurEnabled) {
        if (blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.graphics.RenderEffect
                .createBlurEffect(
                    blurPx,
                    blurPx,
                    android.graphics.Shader.TileMode.CLAMP,
                )
                .asComposeRenderEffect()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    surfaceOrigin.value = coords.positionInRoot()
                }
            }
            .clip(shape),
    ) {
        val backdropLayer = backdropState?.layer
        if (useLiveLayerBlur && backdropLayer != null && memoizedBlurEffect != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        renderEffect = memoizedBlurEffect
                    }
                    .drawWithContent {
                        if (backdropState.hasRecordedFrame && size.width > 0f && size.height > 0f) {
                            val dx = backdropState.originInRoot.x - surfaceOrigin.value.x
                            val dy = backdropState.originInRoot.y - surfaceOrigin.value.y
                            translate(left = dx, top = dy) {
                                drawLayer(backdropLayer)
                            }
                        }
                    },
            )
        } else if (useSnapshotBlur && snapshotBackdrop != null && memoizedBlurEffect != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        renderEffect = memoizedBlurEffect
                    }
                    .drawWithContent {
                        val rootW = backdropState?.rootSizePx?.width?.takeIf { it > 0 } ?: size.width.roundToInt()
                        val rootH = backdropState?.rootSizePx?.height?.takeIf { it > 0 } ?: size.height.roundToInt()
                        if (rootW > 0 && rootH > 0 && size.width > 0f && size.height > 0f) {
                            val originX = backdropState?.originInRoot?.x ?: 0f
                            val originY = backdropState?.originInRoot?.y ?: 0f
                            val dx = originX - surfaceOrigin.value.x
                            val dy = originY - surfaceOrigin.value.y
                            translate(left = dx, top = dy) {
                                drawImage(
                                    image = snapshotBackdrop,
                                    dstSize = IntSize(rootW, rootH),
                                )
                            }
                        }
                    },
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(resolvedTint),
        )

        content()
    }
}
