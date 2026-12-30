package com.example.features.tutorial

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.features.home.DROPLET_MODE_BRIDGE
import com.example.features.home.DROPLET_MODE_TENDRILS
import com.example.features.home.computeDropletLinkMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val INTRO_TOTAL_SEC = 9.45f

private class IntroDroplet(
    val startX: Float, // normalized -1..2
    val startY: Float,
    val targetX: Float, // px relative to center or screen
    val targetY: Float,
    val delayFrac: Float,
    val radiusPx: Float,
    val depthFactor: Float,
    val isContour: Boolean = true,
)

private class ScratchMark(
    val x: Float, // normalized -0.8..1.8
    val y: Float,
    val len: Float,
    val angleRad: Float,
    val alpha: Float,
    val widthPx: Float,
    val depth: Float, // 0.35..1.8 for 3D camera parallax
)

private class DustSpeck(
    val x: Float,
    val y: Float,
    val radiusPx: Float,
    val alpha: Float,
    val depth: Float,
)

/**
 * Кинематографичное вступление при первом запуске (чистый монохром, 3D-камера, 0 аллокаций на кадр):
 * 1. Темнота -> едва заметные тёмно-серые царапины-текстуры для ощущения движения камеры.
 * 2. Появляется одна светящаяся капля-семя; 3D-камера летит за ней.
 * 3. Со всех сторон слетаются «липкие» капли и сливаются в единый силуэт настоящего лого EW.
 * 4. Силуэт заполняется деталями оригинального логотипа и мягко встаёт на своё место.
 * 5. Из краёв вылетают капли и собираются в реальные кнопки (Настройки, +, Вкладки).
 * 6. Вспышка в конце открывает приветствие и привычный туториал.
 */
@Composable
fun CinematicIntroOverlay(
    visible: Boolean,
    settingsButtonBounds: Rect,
    plusButtonBounds: Rect,
    tabsButtonBounds: Rect,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var logoPoints by remember { mutableStateOf<List<LogoSamplePoint>>(emptyList()) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(context) {
        logoPoints = withContext(Dispatchers.Default) {
            sampleEwLogoPoints(context, R.drawable.ew_logo_light, targetCount = 172)
        }
    }

    val scratches = remember(density) {
        val rng = Random(1337L)
        val list = ArrayList<ScratchMark>(76)
        repeat(76) {
            list.add(
                ScratchMark(
                    x = -0.7f + rng.nextFloat() * 2.4f,
                    y = -0.7f + rng.nextFloat() * 2.4f,
                    len = with(density) { (18f + rng.nextFloat() * 110f).dp.toPx() },
                    angleRad = (rng.nextFloat() - 0.5f) * 0.65f + if (rng.nextFloat() > 0.72f) PI.toFloat() * 0.48f else 0f,
                    alpha = 0.045f + rng.nextFloat() * 0.085f,
                    widthPx = with(density) { (0.6f + rng.nextFloat() * 0.9f).dp.toPx() },
                    depth = 0.35f + rng.nextFloat() * 1.45f,
                ),
            )
        }
        list
    }

    val dustSpecks = remember(density) {
        val rng = Random(4242L)
        val list = ArrayList<DustSpeck>(60)
        repeat(60) {
            list.add(
                DustSpeck(
                    x = -0.6f + rng.nextFloat() * 2.2f,
                    y = -0.6f + rng.nextFloat() * 2.2f,
                    radiusPx = with(density) { (0.8f + rng.nextFloat() * 1.5f).dp.toPx() },
                    alpha = 0.05f + rng.nextFloat() * 0.09f,
                    depth = 0.30f + rng.nextFloat() * 1.65f,
                ),
            )
        }
        list
    }

    val drawPaints = remember {
        object {
            val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = Paint.Style.FILL
            }
            val scratch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(66, 66, 70)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val dust = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(74, 74, 78)
                style = Paint.Style.FILL
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            val bridgePath = Path()
            val glowShader = RadialGradient(
                0f,
                0f,
                1f,
                intArrayOf(0x99FFFFFF.toInt(), 0x33FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            val mat = Matrix()
        }
    }

    LaunchedEffect(lifecycleOwner, logoPoints.isNotEmpty()) {
        if (logoPoints.isEmpty()) return@LaunchedEffect
        var lastNanos = 0L
        var localElapsed = elapsedSec
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                var done = false
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) * 1e-9f).coerceIn(0.001f, 0.04f)
                    lastNanos = nanos
                    localElapsed += dt
                    elapsedSec = localElapsed
                    if (localElapsed >= INTRO_TOTAL_SEC) {
                        done = true
                    }
                }
                if (done) {
                    onComplete()
                    break
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .testTag("cinematic_intro_overlay"),
    ) {
        val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val logoWidthDp = (maxWidth * 0.48f).coerceAtMost(224.dp).coerceAtLeast(120.dp)
        // Точное соотношение сторон ew_logo_light.png (768x454)
        val logoHeightDp = logoWidthDp * (454f / 768f)
        val logoWidthPx = with(density) { logoWidthDp.toPx() }
        val logoHeightPx = with(density) { logoHeightDp.toPx() }
        val homeLogoCenterX = wPx * 0.5f
        val homeLogoCenterY = hPx * 0.45f

        val logoDroplets = remember(logoPoints, logoWidthPx, logoHeightPx) {
            val rng = Random(2025L)
            val contourBaseR = logoWidthPx * 0.0175f
            val interiorBaseR = logoWidthPx * 0.0255f
            logoPoints.mapIndexed { idx, p ->
                val edgeAng = (idx * 2.39996f) + rng.nextFloat() * 0.5f
                val distNorm = 0.72f + rng.nextFloat() * 0.55f
                val jitter = 0.92f + rng.nextFloat() * 0.16f
                val baseR = if (p.isContour) contourBaseR else interiorBaseR
                IntroDroplet(
                    startX = 0.5f + cos(edgeAng) * distNorm,
                    startY = 0.45f + sin(edgeAng) * distNorm,
                    targetX = p.nx * logoWidthPx,
                    targetY = p.ny * logoHeightPx,
                    delayFrac = (idx.toFloat() / logoPoints.size.coerceAtLeast(1).toFloat()) * 0.62f,
                    radiusPx = baseR * jitter,
                    depthFactor = 0.7f + rng.nextFloat() * 0.6f,
                    isContour = p.isContour,
                )
            }
        }
        val logoPosCache = remember(logoDroplets.size) {
            Triple(
                FloatArray(logoDroplets.size),
                FloatArray(logoDroplets.size),
                FloatArray(logoDroplets.size),
            )
        }

        // Реальные целевые координаты трёх кнопок главного экрана
        val resolvedButtons = remember(settingsButtonBounds, plusButtonBounds, tabsButtonBounds, wPx, hPx, density) {
            val btnH = with(density) { 54.dp.toPx() }
            val fallbackY = hPx - with(density) { 56.dp.toPx() }
            val settingsRect = if (settingsButtonBounds != Rect.Zero) {
                settingsButtonBounds
            } else {
                val bw = with(density) { 78.dp.toPx() }
                Rect(with(density) { 24.dp.toPx() }, fallbackY - btnH / 2f, with(density) { 24.dp.toPx() } + bw, fallbackY + btnH / 2f)
            }
            val plusRect = if (plusButtonBounds != Rect.Zero) {
                plusButtonBounds
            } else {
                val bw = with(density) { 104.dp.toPx() }
                Rect(wPx / 2f - bw / 2f, fallbackY - btnH / 2f, wPx / 2f + bw / 2f, fallbackY + btnH / 2f)
            }
            val tabsRect = if (tabsButtonBounds != Rect.Zero) {
                tabsButtonBounds
            } else {
                val bw = with(density) { 78.dp.toPx() }
                Rect(wPx - with(density) { 24.dp.toPx() } - bw, fallbackY - btnH / 2f, wPx - with(density) { 24.dp.toPx() }, fallbackY + btnH / 2f)
            }
            listOf(settingsRect, plusRect, tabsRect)
        }

        val buttonDropletGroups = remember(resolvedButtons, density) {
            val rng = Random(9090L)
            resolvedButtons.mapIndexed { btnIdx, rect ->
                val list = ArrayList<IntroDroplet>(12)
                val cx = rect.center.x
                val cy = rect.center.y
                val halfW = (rect.width * 0.42f).coerceAtLeast(16f)
                val halfH = (rect.height * 0.34f).coerceAtLeast(12f)
                for (i in 0 until 12) {
                    val t = i / 12f
                    val ang = t * (2f * PI.toFloat())
                    val spawnAngle = when (btnIdx) {
                        0 -> PI.toFloat() * (0.70f + rng.nextFloat() * 0.70f)
                        1 -> PI.toFloat() * (0.20f + rng.nextFloat() * 0.60f)
                        else -> PI.toFloat() * (-0.30f + rng.nextFloat() * 0.70f)
                    }
                    list.add(
                        IntroDroplet(
                            startX = (cx / wPx) + cos(spawnAngle) * (0.45f + rng.nextFloat() * 0.35f),
                            startY = (cy / hPx) + sin(spawnAngle) * (0.42f + rng.nextFloat() * 0.30f),
                            targetX = cx + cos(ang) * halfW,
                            targetY = cy + sin(ang) * halfH,
                            delayFrac = (i % 6) * 0.06f + btnIdx * 0.06f,
                            radiusPx = with(density) { (5.4f + rng.nextFloat() * 2.4f).dp.toPx() },
                            depthFactor = 0.8f + rng.nextFloat() * 0.4f,
                        ),
                    )
                }
                list
            }
        }

        val t = elapsedSec
        val bgFadeOut = phaseProgress(t, 8.85f, 9.45f)
        val scratchFadeIn = smoothEaseOutCubic(phaseProgress(t, 0.15f, 1.0f))
        val scratchFadeOut = smoothEaseInOut(phaseProgress(t, 7.65f, 8.85f))
        val scratchAlpha = (scratchFadeIn * (1f - scratchFadeOut)).coerceIn(0f, 1f)

        // Траектория первой точки-семени, за которой следит 3D-камера
        val seedTrackT = smoothEaseInOut(phaseProgress(t, 0.35f, 2.25f))
        val firstLogoPt = logoDroplets.firstOrNull()
        val seedEndX = homeLogoCenterX + (firstLogoPt?.targetX ?: (-logoWidthPx * 0.42f))
        val seedEndY = homeLogoCenterY + (firstLogoPt?.targetY ?: 0f)
        val seedStartX = wPx * 0.12f
        val seedStartY = hPx * 0.78f
        val seedCurveMidX = wPx * 0.78f
        val seedCurveMidY = hPx * 0.56f
        val invSeed = 1f - seedTrackT
        val seedX = invSeed * invSeed * seedStartX + 2f * invSeed * seedTrackT * seedCurveMidX + seedTrackT * seedTrackT * seedEndX
        val seedY = invSeed * invSeed * seedStartY + 2f * invSeed * seedTrackT * seedCurveMidY + seedTrackT * seedTrackT * seedEndY

        // 3D-камера плавно следует за точкой, центрируется на логотипе, затем встаёт на место главного экрана
        val camRelease = smoothEaseInOut(phaseProgress(t, 2.20f, 5.10f))
        val camSettle = smoothEaseInOut(phaseProgress(t, 5.80f, 7.10f))
        val camFocusX = seedX * (1f - camRelease) + homeLogoCenterX * camRelease
        val camFocusY = (seedY * (1f - camRelease) + homeLogoCenterY * camRelease) * (1f - camSettle) + (hPx * 0.5f) * camSettle
        val camZoom = (1.95f * (1f - camRelease) + 1.18f * camRelease) * (1f - camSettle) + 1.0f * camSettle

        val assembleLogoT = phaseProgress(t, 2.05f, 5.05f)
        val silhouetteIn = smoothEaseInOut(phaseProgress(t, 4.75f, 5.85f))
        val dropletsFadeToLogo = 1f - smoothEaseInOut(phaseProgress(t, 5.25f, 6.20f))
        val detailsIn = smoothEaseInOut(phaseProgress(t, 5.95f, 7.05f))

        val buttonsGatherT = phaseProgress(t, 6.95f, 8.65f)
        val buttonPillSilhouetteIn = smoothEaseInOut(phaseProgress(t, 8.05f, 8.75f))
        val buttonDotsFadeOut = 1f - smoothEaseInOut(phaseProgress(t, 8.20f, 8.80f))

        // Вспышка в конце, открывающая приветствие и туториал
        val flashUp = smoothEaseOutCubic(phaseProgress(t, 8.65f, 8.95f))
        val flashDown = smoothEaseInOut(phaseProgress(t, 8.95f, 9.45f))
        val flashAlpha = (flashUp * (1f - flashDown) * 0.90f).coerceIn(0f, 0.92f)

        // Пропорциональный радиус склейки для логотипа: соединяет соседей, но не заливает просветы между буквами
        val logoConnectDistPx = logoWidthPx * 0.068f
        val buttonConnectDistPx = with(density) { 46.dp.toPx() }
        val connectDistSq = buttonConnectDistPx * buttonConnectDistPx
        val seedAppear = smoothEaseOutCubic(phaseProgress(t, 0.30f, 0.85f))
        val seedRadiusPx = with(density) { 9.5.dp.toPx() } * seedAppear

        // Позиция логотипа в экранных координатах с учётом 3D-камеры
        val logoRenderScale = camZoom
        val logoRenderOffsetX = (homeLogoCenterX - camFocusX) * camZoom
        val logoRenderOffsetY = (homeLogoCenterY - camFocusY) * camZoom

        // 1. Чёрный фон с тёмно-серыми царапинами + жидкие капли + сборка кнопок
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 1f - bgFadeOut)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvas = drawContext.canvas.nativeCanvas
                val cw = size.width
                val ch = size.height
                val camOffX = cw * 0.5f - camFocusX
                val camOffY = ch * 0.5f - camFocusY

                // Тёмно-тёмно-серые царапины и пылинки для 3D-ощущения движения камеры
                if (scratchAlpha > 0.01f) {
                    val sPaint = drawPaints.scratch
                    val dPaint = drawPaints.dust
                    for (i in 0 until scratches.size) {
                        val s = scratches[i]
                        val px = ((s.x * cw) + camOffX * s.depth * 1.15f)
                        val py = ((s.y * ch) + camOffY * s.depth * 1.15f)
                        val sx = (px - cw * 0.5f) * (1f + (camZoom - 1f) * s.depth * 0.65f) + cw * 0.5f
                        val sy = (py - ch * 0.5f) * (1f + (camZoom - 1f) * s.depth * 0.65f) + ch * 0.5f
                        val dx = cos(s.angleRad) * s.len * 0.5f
                        val dy = sin(s.angleRad) * s.len * 0.5f
                        if (sx + s.len < 0f || sx - s.len > cw || sy + s.len < 0f || sy - s.len > ch) continue
                        sPaint.strokeWidth = s.widthPx
                        sPaint.alpha = (s.alpha * scratchAlpha * 255f).toInt().coerceIn(0, 60)
                        canvas.drawLine(sx - dx, sy - dy, sx + dx, sy + dy, sPaint)
                    }
                    for (i in 0 until dustSpecks.size) {
                        val d = dustSpecks[i]
                        val px = (d.x * cw) + camOffX * d.depth * 1.10f
                        val py = (d.y * ch) + camOffY * d.depth * 1.10f
                        val sx = (px - cw * 0.5f) * (1f + (camZoom - 1f) * d.depth * 0.60f) + cw * 0.5f
                        val sy = (py - ch * 0.5f) * (1f + (camZoom - 1f) * d.depth * 0.60f) + ch * 0.5f
                        if (sx < -8f || sx > cw + 8f || sy < -8f || sy > ch + 8f) continue
                        dPaint.alpha = (d.alpha * scratchAlpha * 255f).toInt().coerceIn(0, 56)
                        canvas.drawCircle(sx, sy, d.radiusPx * (0.85f + 0.15f * camZoom), dPaint)
                    }
                }

                // Мягкое свечение за точкой-семенем в начале пути камеры
                if (seedAppear > 0.02f && dropletsFadeToLogo > 0.02f) {
                    val sx = (seedX - camFocusX) * camZoom + cw * 0.5f
                    val sy = (seedY - camFocusY) * camZoom + ch * 0.5f
                    val haloR = seedRadiusPx * 5.2f * camZoom
                    drawPaints.mat.setScale(haloR, haloR)
                    drawPaints.mat.postTranslate(sx, sy)
                    drawPaints.glowShader.setLocalMatrix(drawPaints.mat)
                    drawPaints.glowPaint.shader = drawPaints.glowShader
                    drawPaints.glowPaint.alpha = (0.55f * seedAppear * dropletsFadeToLogo * 255f).toInt().coerceIn(0, 180)
                    canvas.drawCircle(sx, sy, haloR, drawPaints.glowPaint)
                }

                // 2. Единая жидкая субстанция, собирающаяся в форму реального логотипа EW
                if (logoDroplets.isNotEmpty() && dropletsFadeToLogo > 0.01f && seedAppear > 0.01f) {
                    val layerAlphaInt = (dropletsFadeToLogo * 255f).toInt().coerceIn(0, 255)
                    val saveId = canvas.saveLayerAlpha(0f, 0f, cw, ch, layerAlphaInt)
                    val pSolid = drawPaints.solid
                    val bridgePath = drawPaints.bridgePath
                    pSolid.alpha = 255

                    val count = logoDroplets.size
                    val pxArr = logoPosCache.first
                    val pyArr = logoPosCache.second
                    val prArr = logoPosCache.third
                    val effConnect = logoConnectDistPx * camZoom
                    val effConnectSq = effConnect * effConnect

                    for (i in 0 until count) {
                        val d = logoDroplets[i]
                        if (i == 0) {
                            pxArr[0] = (seedX - camFocusX) * camZoom + cw * 0.5f
                            pyArr[0] = (seedY - camFocusY) * camZoom + ch * 0.5f
                            val settleSeed = smoothEaseInOut(phaseProgress(t, 2.05f, 3.65f))
                            val swell = 1f + silhouetteIn * (if (d.isContour) 0.14f else 0.35f)
                            val targetR = d.radiusPx * swell
                            prArr[0] = (seedRadiusPx * (1f - settleSeed) + targetR * settleSeed) * camZoom
                        } else {
                            val localP = smoothEaseOutCubic(((assembleLogoT - d.delayFrac) / (1f - d.delayFrac)).coerceIn(0f, 1f))
                            if (localP <= 0.005f) {
                                prArr[i] = 0f
                                continue
                            }
                            val wx = d.startX * cw * (1f - localP) + (homeLogoCenterX + d.targetX) * localP
                            val wy = d.startY * ch * (1f - localP) + (homeLogoCenterY + d.targetY) * localP
                            pxArr[i] = (wx - camFocusX) * camZoom + cw * 0.5f
                            pyArr[i] = (wy - camFocusY) * camZoom + ch * 0.5f
                            val swell = 1f + silhouetteIn * (if (d.isContour) 0.14f else 0.35f)
                            prArr[i] = d.radiusPx * localP * swell * camZoom
                        }
                    }

                    // Сплошные перемычки между сближающимися каплями логотипа (без швов и без заливки просветов!)
                    for (i in 0 until count) {
                        val rA = prArr[i]
                        if (rA <= 0.4f) continue
                        val ax = pxArr[i]
                        val ay = pyArr[i]
                        for (j in i + 1 until count) {
                            val rB = prArr[j]
                            if (rB <= 0.4f) continue
                            val dx = pxArr[j] - ax
                            val dy = pyArr[j] - ay
                            val dSq = dx * dx + dy * dy
                            if (dSq >= effConnectSq || dSq < 0.01f) continue
                            val dist = sqrt(dSq)
                            val metrics = computeDropletLinkMetrics(
                                dist = dist,
                                radiusA = rA,
                                radiusB = rB,
                                connectDist = effConnect,
                                linkStrength = 1f,
                            )
                            if (metrics.mode == DROPLET_MODE_BRIDGE) {
                                val invD = 1f / dist
                                val ux = dx * invD
                                val uy = dy * invD
                                val nx = -uy
                                val ny = ux
                                val cosA = cos(metrics.baseHalfAngleA)
                                val sinA = sin(metrics.baseHalfAngleA)
                                val cosB = cos(metrics.baseHalfAngleB)
                                val sinB = sin(metrics.baseHalfAngleB)
                                val aTopX = ax + (ux * cosA + nx * sinA) * rA
                                val aTopY = ay + (uy * cosA + ny * sinA) * rA
                                val aBotX = ax + (ux * cosA - nx * sinA) * rA
                                val aBotY = ay + (uy * cosA - ny * sinA) * rA
                                val bTopX = pxArr[j] + (-ux * cosB + nx * sinB) * rB
                                val bTopY = pyArr[j] + (-uy * cosB + ny * sinB) * rB
                                val bBotX = pxArr[j] + (-ux * cosB - nx * sinB) * rB
                                val bBotY = pyArr[j] + (-uy * cosB - ny * sinB) * rB
                                val gapMid = (rA + (dist - rA - rB) * 0.5f).coerceIn(0f, dist)
                                val mx = ax + ux * gapMid
                                val my = ay + uy * gapMid
                                val rimHalf = 0.5f * (rA * sinA + rB * sinB)
                                val ctrlOff = (metrics.waistHalfWidth * 1.48f - 0.48f * rimHalf)
                                    .coerceIn(-rimHalf * 0.12f, rimHalf)
                                bridgePath.rewind()
                                bridgePath.moveTo(aTopX, aTopY)
                                bridgePath.quadTo(mx + nx * ctrlOff, my + ny * ctrlOff, bTopX, bTopY)
                                bridgePath.lineTo(bBotX, bBotY)
                                bridgePath.quadTo(mx - nx * ctrlOff, my - ny * ctrlOff, aBotX, aBotY)
                                bridgePath.close()
                                canvas.drawPath(bridgePath, pSolid)
                            } else if (metrics.mode == DROPLET_MODE_TENDRILS && metrics.tendrilReach > 0.35f) {
                                val invD = 1f / dist
                                val ux = dx * invD
                                val uy = dy * invD
                                val nx = -uy
                                val ny = ux
                                val cosT = cos(metrics.baseHalfAngleA)
                                val sinT = sin(metrics.baseHalfAngleA)
                                val reach = metrics.tendrilReach
                                val aTopX = ax + (ux * cosT + nx * sinT) * rA
                                val aTopY = ay + (uy * cosT + ny * sinT) * rA
                                val aBotX = ax + (ux * cosT - nx * sinT) * rA
                                val aBotY = ay + (uy * cosT - ny * sinT) * rA
                                bridgePath.rewind()
                                bridgePath.moveTo(aTopX, aTopY)
                                bridgePath.quadTo(
                                    ax + ux * (rA + reach * 0.42f) + nx * (rA * sinT * 0.22f),
                                    ay + uy * (rA + reach * 0.42f) + ny * (rA * sinT * 0.22f),
                                    ax + ux * (rA + reach),
                                    ay + uy * (rA + reach),
                                )
                                bridgePath.quadTo(
                                    ax + ux * (rA + reach * 0.42f) - nx * (rA * sinT * 0.22f),
                                    ay + uy * (rA + reach * 0.42f) - ny * (rA * sinT * 0.22f),
                                    aBotX,
                                    aBotY,
                                )
                                bridgePath.close()
                                canvas.drawPath(bridgePath, pSolid)
                            }
                        }
                    }
                    for (i in 0 until count) {
                        if (prArr[i] > 0.4f) {
                            canvas.drawCircle(pxArr[i], pyArr[i], prArr[i], pSolid)
                        }
                    }
                    canvas.restoreToCount(saveId)
                }

                // 3. Капли слетаются со всех сторон и собираются в реальные кнопки нижнего бара
                if (buttonsGatherT > 0.01f && buttonDotsFadeOut > 0.01f) {
                    val saveId = canvas.saveLayerAlpha(0f, 0f, cw, ch, (buttonDotsFadeOut * 255f).toInt().coerceIn(0, 255))
                    val pSolid = drawPaints.solid
                    val bridgePath = drawPaints.bridgePath
                    pSolid.alpha = 255

                    for (g in 0 until buttonDropletGroups.size) {
                        val group = buttonDropletGroups[g]
                        val gc = group.size
                        val bxArr = FloatArray(gc)
                        val byArr = FloatArray(gc)
                        val brArr = FloatArray(gc)
                        for (i in 0 until gc) {
                            val d = group[i]
                            val localP = smoothEaseOutCubic(((buttonsGatherT - d.delayFrac) / (1f - d.delayFrac)).coerceIn(0f, 1f))
                            if (localP <= 0.01f) continue
                            bxArr[i] = d.startX * cw * (1f - localP) + d.targetX * localP
                            byArr[i] = d.startY * ch * (1f - localP) + d.targetY * localP
                            brArr[i] = d.radiusPx * localP * (1f + buttonPillSilhouetteIn * 0.65f)
                        }
                        for (i in 0 until gc) {
                            if (brArr[i] <= 0.4f) continue
                            for (j in i + 1 until gc) {
                                if (brArr[j] <= 0.4f) continue
                                val dx = bxArr[j] - bxArr[i]
                                val dy = byArr[j] - byArr[i]
                                val dSq = dx * dx + dy * dy
                                if (dSq >= connectDistSq || dSq < 0.01f) continue
                                val dist = sqrt(dSq)
                                val metrics = computeDropletLinkMetrics(dist, brArr[i], brArr[j], buttonConnectDistPx, 1f)
                                if (metrics.mode == DROPLET_MODE_BRIDGE) {
                                    val invD = 1f / dist
                                    val ux = dx * invD
                                    val uy = dy * invD
                                    val nx = -uy
                                    val ny = ux
                                    val cosA = cos(metrics.baseHalfAngleA)
                                    val sinA = sin(metrics.baseHalfAngleA)
                                    val gapMid = (brArr[i] + (dist - brArr[i] - brArr[j]) * 0.5f).coerceIn(0f, dist)
                                    val mx = bxArr[i] + ux * gapMid
                                    val my = byArr[i] + uy * gapMid
                                    val rimHalf = 0.5f * (brArr[i] + brArr[j]) * sinA
                                    val ctrlOff = (metrics.waistHalfWidth * 1.48f - 0.48f * rimHalf).coerceIn(-rimHalf * 0.1f, rimHalf)
                                    bridgePath.rewind()
                                    bridgePath.moveTo(bxArr[i] + (ux * cosA + nx * sinA) * brArr[i], byArr[i] + (uy * cosA + ny * sinA) * brArr[i])
                                    bridgePath.quadTo(mx + nx * ctrlOff, my + ny * ctrlOff, bxArr[j] + (-ux * cosA + nx * sinA) * brArr[j], byArr[j] + (-uy * cosA + ny * sinA) * brArr[j])
                                    bridgePath.lineTo(bxArr[j] + (-ux * cosA - nx * sinA) * brArr[j], byArr[j] + (-uy * cosA - ny * sinA) * brArr[j])
                                    bridgePath.quadTo(mx - nx * ctrlOff, my - ny * ctrlOff, bxArr[i] + (ux * cosA - nx * sinA) * brArr[i], byArr[i] + (uy * cosA - ny * sinA) * brArr[i])
                                    bridgePath.close()
                                    canvas.drawPath(bridgePath, pSolid)
                                }
                            }
                            canvas.drawCircle(bxArr[i], byArr[i], brArr[i], pSolid)
                        }
                    }
                    canvas.restoreToCount(saveId)
                }

                // Силуэты кнопок-пилюль, проявляющиеся из собранных капель
                if (buttonPillSilhouetteIn > 0.01f && bgFadeOut < 0.99f) {
                    val pSolid = drawPaints.solid
                    val effA = buttonPillSilhouetteIn * (1f - bgFadeOut) * 0.92f
                    pSolid.alpha = (effA * 255f).toInt().coerceIn(0, 240)
                    for (rect in resolvedButtons) {
                        val cr = rect.height * 0.5f
                        canvas.drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, cr, cr, pSolid)
                    }
                }
            }

            // Силуэт настоящего логотипа EW -> плавно проявляются оригинальные детали
            if (silhouetteIn > 0.01f && bgFadeOut < 0.99f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = logoRenderOffsetX
                            translationY = logoRenderOffsetY
                            scaleX = logoRenderScale
                            scaleY = logoRenderScale
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ew_logo_light),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(Color.White),
                        modifier = Modifier
                            .width(logoWidthDp)
                            .height(logoHeightDp)
                            .graphicsLayer {
                                alpha = (silhouetteIn * (1f - detailsIn) * (1f - bgFadeOut)).coerceIn(0f, 1f)
                            },
                    )
                    // Точный размер оригинального логотипа поверх силуэта
                    Image(
                        painter = painterResource(id = R.drawable.ew_logo_light),
                        contentDescription = stringResource(R.string.logo_content_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(logoWidthDp)
                            .height(logoHeightDp)
                            .graphicsLayer {
                                alpha = (detailsIn * (1f - bgFadeOut)).coerceIn(0f, 1f)
                            },
                    )
                }
            }
        }

        // Финальная мягкая монохромная вспышка перед приветствием и туториалом
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha)),
            )
        }

        // Кнопка пропуска интро в правом верхнем углу
        if (t > 0.7f && t < 8.6f) {
            val skipInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 16.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(
                        interactionSource = skipInteraction,
                        indication = null,
                        onClick = onComplete,
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("intro_skip_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.tutorial_skip),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }
    }
}
