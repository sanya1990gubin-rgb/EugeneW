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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlin.math.roundToInt

/**
 * ЕДИНЫЙ МОДУЛЬ НАТУРАЛЬНОГО БЛЮРА ДЛЯ ВСЕГО ИНТЕРФЕЙСА EugeneW brauzer.
 *
 * Все подложки, пилюли, панель поиска, тулбар, вкладки и меню используют только
 * этот файл. Никакого эффекта стекла, бликов, обводок или градиентов — только
 * чистый нативный Gaussian Blur и спокойная матовая тональная поверхность M3.
 *
 * Для стабильных 120 Гц размытый фон записывается ОДИН раз на кадр в уменьшенный
 * общий буфер (1/4 разрешения = в 16 раз меньше пикселей для Gaussian Blur),
 * а все плавающие пилюли просто читают этот готовый буфер без повторных RenderEffect-проходов.
 */
private const val BACKDROP_BLUR_DOWNSCALE = 0.25f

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
        val blurPx = with(density) { radius.toPx().coerceAtLeast(1f) }.roundToInt()
        return remember(blurPx, blurEnabled) {
            createBlurEffectOrNull(blurPx.toFloat(), blurEnabled)
        }
    }

    internal fun createBlurEffectOrNull(
        blurPx: Float,
        enabled: Boolean,
    ): androidx.compose.ui.graphics.RenderEffect? {
        if (!enabled || !supportsHardwareBlur || blurPx < 0.5f) return null
        return android.graphics.RenderEffect
            .createBlurEffect(
                blurPx,
                blurPx,
                android.graphics.Shader.TileMode.CLAMP,
            )
            .asComposeRenderEffect()
    }
}

/**
 * Контекст общего источника размываемого фона без лишних рекомпозиций во время анимаций.
 * Хранит как исходный слой, так и ОДИН общий уменьшенный уже размытый слой для всех пилюль.
 */
@Stable
class NaturalBlurBackdropState(
    val layer: GraphicsLayer?,
    val blurredLayer: GraphicsLayer?,
) {
    var originInRoot: Offset = Offset.Zero
    var rootSizePx: IntSize = IntSize.Zero
    var hasRecordedFrame: Boolean = false
    var isBackdropCaptured: Boolean = false
    var isOverlayBlurActiveProvider: () -> Boolean = { false }
    val isOverlayBlurActive: Boolean
        get() = isOverlayBlurActiveProvider()

    // Переиспользуемый кэш последнего размытого снапшота WebView (для режима открытого сайта)
    var cachedSnapshotRef: ImageBitmap? = null
    var cachedSnapshotBlurPx: Int = -1
    var cachedSnapshotDirty: Boolean = true
}

val LocalNaturalBlurBackdrop = compositionLocalOf<NaturalBlurBackdropState?> { null }
val LocalNaturalBlurSpec = compositionLocalOf { NaturalBlurDefaults.Spec }
val LocalBlurEnabled = compositionLocalOf { true }

/**
 * Корневой контейнер экрана с единым натуральным блюром:
 * 1. Записывает Compose-фон в [GraphicsLayer] (если [captureForPills] = true и API 31+)
 *    и ОДИН раз размывает его в уменьшенный буфер (1/4 разрешения), чтобы все плавающие пилюли
 *    и шторки читали готовый мягкий блюр без дублирования дорогих Gaussian Blur проходов.
 * 2. При открытии панели поиска или шторки плавно размывает весь фон (включая WebView)
 *    с отложенным чтением прогресса (0 рекомпозиций во время перетаскивания и анимаций).
 */
@Composable
fun NaturalBlurHost(
    isOverlayActive: Boolean,
    onDismissOverlay: () -> Unit,
    captureForPills: Boolean,
    modifier: Modifier = Modifier,
    externalBlurProgress: Float = 0f,
    externalBlurProgressProvider: (() -> Float)? = null,
    blurEnabled: Boolean = true,
    spec: NaturalBlurSpec = NaturalBlurDefaults.Spec,
    content: @Composable BoxScope.() -> Unit,
    overlayContent: @Composable BoxScope.() -> Unit,
) {
    val supportsBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur
    val canCaptureBackdrop = supportsBlur && captureForPills
    val graphicsLayer = if (supportsBlur) rememberGraphicsLayer() else null
    val blurredBackdropLayer = if (supportsBlur) rememberGraphicsLayer() else null
    val backdropState = remember(graphicsLayer, blurredBackdropLayer) {
        NaturalBlurBackdropState(graphicsLayer, blurredBackdropLayer)
    }

    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val overlayProgressState = animateFloatAsState(
        targetValue = if (isOverlayActive) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "natural_blur_overlay_progress",
    )

    val readEffectiveProgress: () -> Float = remember(
        overlayProgressState,
        externalBlurProgressProvider,
        externalBlurProgress,
    ) {
        {
            val ext = (externalBlurProgressProvider?.invoke() ?: externalBlurProgress).coerceIn(0f, 1f)
            maxOf(overlayProgressState.value, ext)
        }
    }

    backdropState.isBackdropCaptured = canCaptureBackdrop
    if (!canCaptureBackdrop) {
        backdropState.hasRecordedFrame = false
    }
    backdropState.isOverlayBlurActiveProvider = {
        isOverlayActive || readEffectiveProgress() > 0.02f
    }

    val density = LocalDensity.current
    val overlayBlurPx = with(density) { spec.blurRadius.toPx().coerceAtLeast(1f) }.roundToInt()
    val memoizedOverlayBlurEffect = remember(overlayBlurPx, blurEnabled) {
        NaturalBlurDefaults.createBlurEffectOrNull(overlayBlurPx.toFloat(), blurEnabled)
    }

    // Радиус блюра для 1/4-буфера (в 4 раза меньше в пикселях буфера => визуально идентичен 16.dp!)
    val downscaledPillBlurPx = with(density) {
        (spec.surfaceBlurRadius.toPx() * BACKDROP_BLUR_DOWNSCALE).coerceAtLeast(1f)
    }
    val memoizedDownscaledPillBlur = remember(downscaledPillBlurPx, blurEnabled) {
        NaturalBlurDefaults.createBlurEffectOrNull(downscaledPillBlurPx, blurEnabled)
    }
    // Держим RenderEffect на отдельном shared blurredBackdropLayer — он обновляется 1 раз за кадр.
    if (blurredBackdropLayer != null) {
        blurredBackdropLayer.renderEffect = memoizedDownscaledPillBlur
        blurredBackdropLayer.clip = true
    }

    val targetScrimAlpha = when {
        !blurEnabled && isDark -> (spec.darkScrimAlpha + 0.14f).coerceAtMost(0.55f)
        !blurEnabled -> (spec.lightScrimAlpha + 0.12f).coerceAtMost(0.32f)
        isDark -> spec.darkScrimAlpha
        else -> spec.lightScrimAlpha
    }

    // Управляем интерактивностью scrim без чтения непрерывного прогресса в композиции
    val isScrimClickable = isOverlayActive ||
        (externalBlurProgressProvider?.let { false } ?: (externalBlurProgress > 0.25f))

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
                        val pos = coords.positionInRoot()
                        if (backdropState.originInRoot != pos) {
                            backdropState.originInRoot = pos
                        }
                        if (backdropState.rootSizePx != coords.size) {
                            backdropState.rootSizePx = coords.size
                        }
                    }
                }
                .then(
                    if (canCaptureBackdrop && graphicsLayer != null && blurredBackdropLayer != null) {
                        Modifier.drawWithContent {
                            if (size.width > 0f && size.height > 0f) {
                                // 1) Записываем исходный контент 1 раз
                                graphicsLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                // 2) Пока оверлей не активен, 1 раз рисуем уменьшенную копию в общий blur-буфер
                                if (!backdropState.isOverlayBlurActive) {
                                    val scaledW = (size.width * BACKDROP_BLUR_DOWNSCALE)
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                    val scaledH = (size.height * BACKDROP_BLUR_DOWNSCALE)
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                    blurredBackdropLayer.record(
                                        size = IntSize(scaledW, scaledH),
                                    ) {
                                        scale(
                                            scaleX = BACKDROP_BLUR_DOWNSCALE,
                                            scaleY = BACKDROP_BLUR_DOWNSCALE,
                                            pivot = Offset.Zero,
                                        ) {
                                            drawLayer(graphicsLayer)
                                        }
                                    }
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
                    val active = supportsBlur &&
                        memoizedOverlayBlurEffect != null &&
                        readEffectiveProgress() > 0.08f
                    clip = active
                    renderEffect = if (active) memoizedOverlayBlurEffect else null
                }

            Box(modifier = contentModifier) {
                content()
            }

            // Scrim с отложенным чтением прогресса в фазе рисования — 0 рекомпозиций при анимации!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = readEffectiveProgress()
                        if (p > 0.01f) {
                            drawRect(Color.Black.copy(alpha = targetScrimAlpha * p))
                        }
                    }
                    .then(
                        if (isScrimClickable) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismissOverlay,
                            )
                        } else {
                            Modifier
                        },
                    ),
            )

            overlayContent()
        }
    }
}

private class SurfaceOriginHolder {
    var value: Offset = Offset.Zero
}

private class SnapshotCacheHolder {
    var bitmap: ImageBitmap? = null
    var blurPx: Int = -1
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
    // или когда включён режим для слабых устройств (полное отключение блюра).
    val useLiveLayerBlur =
        blurEnabled &&
            elevation == NaturalBlurElevation.Primary &&
            NaturalBlurDefaults.supportsHardwareBlur &&
            backdropState?.blurredLayer != null &&
            backdropState.isBackdropCaptured &&
            !backdropState.isOverlayBlurActive

    val useSnapshotBlur =
        !useLiveLayerBlur &&
            blurEnabled &&
            elevation == NaturalBlurElevation.Primary &&
            NaturalBlurDefaults.supportsHardwareBlur &&
            snapshotBackdrop != null

    val surfaceOrigin = remember { SurfaceOriginHolder() }
    val snapshotCache = remember { SnapshotCacheHolder() }

    val resolvedTint = when {
        tintColor != null -> if (blurEnabled) tintColor else tintColor.copy(alpha = 1f)
        !blurEnabled -> NaturalBlurDefaults.solidContainerColor(elevation = elevation)
        else -> NaturalBlurDefaults.containerColor(
            elevation = elevation,
            isDark = isDark,
            hasLiveBackdrop = NaturalBlurDefaults.supportsHardwareBlur,
        )
    }

    // Для снапшота WebView (уже маленькое изображение ~0.16x–0.24x) блюрим в нативном размере снапшота
    // и только потом масштабируем — в 16–36 раз быстрее, чем блюр в полном разрешении экрана!
    val snapshotScaleApprox = if (snapshotBackdrop != null && backdropState != null && backdropState.rootSizePx.width > 0) {
        (snapshotBackdrop.width.toFloat() / backdropState.rootSizePx.width.toFloat()).coerceIn(0.10f, 0.50f)
    } else {
        BACKDROP_BLUR_DOWNSCALE
    }
    val snapshotBlurPx = with(density) {
        (spec.surfaceBlurRadius.toPx() * snapshotScaleApprox).coerceAtLeast(1f)
    }.roundToInt()
    val memoizedSnapshotBlurEffect = remember(snapshotBlurPx, blurEnabled) {
        NaturalBlurDefaults.createBlurEffectOrNull(snapshotBlurPx.toFloat(), blurEnabled)
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val pos = coords.positionInRoot()
                    if (surfaceOrigin.value != pos) {
                        surfaceOrigin.value = pos
                    }
                }
            }
            .clip(shape),
    ) {
        val sharedBlurredLayer = backdropState?.blurredLayer
        if (useLiveLayerBlur && sharedBlurredLayer != null) {
            // 0 собственных RenderEffect-проходов — просто масштабируем общий 1/4-буфер 1:1 под позицию кнопки!
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithContent {
                        if (backdropState.hasRecordedFrame && size.width > 0f && size.height > 0f) {
                            val dx = backdropState.originInRoot.x - surfaceOrigin.value.x
                            val dy = backdropState.originInRoot.y - surfaceOrigin.value.y
                            val upscale = 1f / BACKDROP_BLUR_DOWNSCALE
                            translate(left = dx, top = dy) {
                                scale(
                                    scaleX = upscale,
                                    scaleY = upscale,
                                    pivot = Offset.Zero,
                                ) {
                                    drawLayer(sharedBlurredLayer)
                                }
                            }
                        }
                    },
            )
        } else if (useSnapshotBlur && snapshotBackdrop != null && memoizedSnapshotBlurEffect != null) {
            val snapshotLayer = rememberGraphicsLayer()
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithContent {
                        val rootW = backdropState?.rootSizePx?.width?.takeIf { it > 0 } ?: size.width.roundToInt()
                        val rootH = backdropState?.rootSizePx?.height?.takeIf { it > 0 } ?: size.height.roundToInt()
                        val bmpW = snapshotBackdrop.width
                        val bmpH = snapshotBackdrop.height
                        if (rootW > 0 && rootH > 0 && bmpW > 0 && bmpH > 0 && size.width > 0f && size.height > 0f) {
                            if (snapshotCache.bitmap !== snapshotBackdrop || snapshotCache.blurPx != snapshotBlurPx) {
                                snapshotLayer.renderEffect = memoizedSnapshotBlurEffect
                                snapshotLayer.clip = true
                                snapshotLayer.record(size = IntSize(bmpW, bmpH)) {
                                    drawImage(image = snapshotBackdrop)
                                }
                                snapshotCache.bitmap = snapshotBackdrop
                                snapshotCache.blurPx = snapshotBlurPx
                            }
                            val originX = backdropState?.originInRoot?.x ?: 0f
                            val originY = backdropState?.originInRoot?.y ?: 0f
                            val dx = originX - surfaceOrigin.value.x
                            val dy = originY - surfaceOrigin.value.y
                            val sx = rootW.toFloat() / bmpW.toFloat()
                            val sy = rootH.toFloat() / bmpH.toFloat()
                            translate(left = dx, top = dy) {
                                scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                    drawLayer(snapshotLayer)
                                }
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
