package com.example.features.home

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PHASE_FREE = 0
private const val PHASE_SINKING = 1
private const val PHASE_LAUNCHING = 2
private const val MAX_NODES_CAP = 88

private inline fun fastLen(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)

private class ConstellationNode(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val baseSpeed: Float,
    val radius: Float,
    val baseAlpha: Float,
    var energy: Float = 0f,
    // Состояние взаимодействия с мягким свечением под пальцем:
    // 0 = свободный полёт, 1 = вязкое «угрузание» (плавная остановка), 2 = ускоренный вылет
    var glowPhase: Int = PHASE_FREE,
    var glowTimer: Float = 0f,
    var entrySpeed: Float = 0f,
    var launchDirX: Float = 0f,
    var launchDirY: Float = 0f,
    var glowCooldown: Float = 0f,
    // Физика жидкой капли: упругий «хлопок» при отрыве и вытягивание к ближайшему соседу
    var wobble: Float = 0f,
    var wobbleVel: Float = 0f,
    var pullDx: Float = 0f,
    var pullDy: Float = 0f,
    var pullWeight: Float = 0f,
    // 3D-глубина: 0f = дальний слой, 0.5f = средний, 1f = ближний
    var z: Float = 0.5f,
    var targetZ: Float = 0.5f,
    var layerTimer: Float = 8f,
    // Плавное появление / исчезновение без резкого пропадания точек
    var lifeScale: Float = 1f,
    var retiring: Boolean = false,
)

private class ActiveGlowPointer(
    var x: Float,
    var y: Float,
    var prevX: Float,
    var prevY: Float,
    var smoothedVx: Float = 0f,
    var smoothedVy: Float = 0f,
    var intensity: Float = 0f,
)

private class CollapsingGlow(
    var x: Float,
    var y: Float,
    val releaseVx: Float,
    val releaseVy: Float,
    val targetRadius: Float,
    val baseAlpha: Float,
    var progress: Float = 0f, // 0 -> свечение, 1 -> сжалось в полноценную летающую точку
)

/**
 * Актуальная физическая геометрия логотипа в координатах фона (в пикселях).
 * Обновляется без рекомпозиции при каждом кадре/перетаскивании.
 */
class LogoColliderState(
    var centerX: Float = 0f,
    var centerY: Float = 0f,
    var halfWidth: Float = 0f,
    var halfHeight: Float = 0f,
    var rotationDeg: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
) {
    val isActive: Boolean get() = halfWidth > 1f && halfHeight > 1f
}

/**
 * Предвыделенные нативные объекты рисования для нулевых GC-аллокаций на 120 Гц.
 */
private class ConstellationDrawCache(
    val dotArgb: Int,
    val accentArgb: Int,
    strokeWidthPx: Float,
) {
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = dotArgb
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        this.strokeWidth = strokeWidthPx
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = dotArgb
        style = Paint.Style.FILL
    }
    val bridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = dotArgb
        style = Paint.Style.FILL
    }
    val bridgePath = Path()
    val pointerShader = RadialGradient(
        0f,
        0f,
        1f,
        intArrayOf(
            (0x42 shl 24) or (dotArgb and 0x00FFFFFF),
            (0x29 shl 24) or (accentArgb and 0x00FFFFFF),
            (0x0E shl 24) or (accentArgb and 0x00FFFFFF),
            accentArgb and 0x00FFFFFF,
        ),
        floatArrayOf(0.00f, 0.28f, 0.62f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val collapseShader = RadialGradient(
        0f,
        0f,
        1f,
        intArrayOf(
            (0xFF shl 24) or (dotArgb and 0x00FFFFFF),
            (0x8C shl 24) or (accentArgb and 0x00FFFFFF),
            accentArgb and 0x00FFFFFF,
        ),
        floatArrayOf(0.00f, 0.45f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val nodeGlowShader = RadialGradient(
        0f,
        0f,
        1f,
        intArrayOf(
            (0xFF shl 24) or (dotArgb and 0x00FFFFFF),
            dotArgb and 0x00FFFFFF,
        ),
        floatArrayOf(0.00f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val shaderMatrix = Matrix()

    fun drawRadialGlow(
        canvas: android.graphics.Canvas,
        shader: RadialGradient,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha01: Float,
    ) {
        val alphaInt = (alpha01 * 255f).toInt().coerceIn(0, 255)
        if (alphaInt == 0 || radius <= 0.5f) return
        shaderMatrix.setScale(radius, radius)
        shaderMatrix.postTranslate(cx, cy)
        shader.setLocalMatrix(shaderMatrix)
        glowPaint.shader = shader
        glowPaint.alpha = alphaInt
        canvas.drawCircle(cx, cy, radius, glowPaint)
    }
}

/**
 * Интерактивный фон главного экрана (оптимизирован под 120 Гц, 0 аллокаций на кадр):
 * - Плотная сеть плавающих точек, соединённых тонкими линиями при сближении.
 * - Логотип работает как физическое тело: точки упруго отскакивают от него.
 * - Под пальцем возникает мягкое свечение с вязким захватом и ускоренным выбросом.
 * - Автоматически ставится на паузу при полном перекрытии оверлеями.
 */
@Composable
fun ConstellationNetworkBackground(
    modifier: Modifier = Modifier,
    logoCollider: LogoColliderState? = null,
    isPaused: Boolean = false,
    gyroTiltXProvider: (() -> Float)? = null,
    gyroTiltYProvider: (() -> Float)? = null,
    onLogoImpact: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dotColor = MaterialTheme.colorScheme.onBackground
    val glowAccent = MaterialTheme.colorScheme.primary

    val connectDistPx = with(density) { 126.dp.toPx() }
    val stickyDistPx = with(density) { 74.dp.toPx() }
    val maxGyroParallaxPx = with(density) { 18.dp.toPx() }
    val glowRadiusPx = with(density) { 96.dp.toPx() }
    val cutRadiusPx = with(density) { 32.dp.toPx() }
    val cutRadiusSq = cutRadiusPx * cutRadiusPx
    val strokeWidthPx = with(density) { 1.dp.toPx() }
    val minRadiusPx = with(density) { 2.4.dp.toPx() }
    val maxRadiusPx = with(density) { 4.2.dp.toPx() }
    val minBaseSpeedPx = with(density) { 16.dp.toPx() }
    val maxBaseSpeedPx = with(density) { 38.dp.toPx() }
    val maxScatterSpeedPx = with(density) { 420.dp.toPx() }
    val minLaunchSpeedPx = with(density) { 145.dp.toPx() }

    val dotArgb = dotColor.toArgb()
    val accentArgb = glowAccent.toArgb()
    val drawCache = remember(dotArgb, accentArgb, strokeWidthPx) {
        ConstellationDrawCache(dotArgb, accentArgb, strokeWidthPx)
    }

    val nodes = remember { ArrayList<ConstellationNode>(MAX_NODES_CAP) }
    val activePointers = remember { HashMap<PointerId, ActiveGlowPointer>(4) }
    val collapsingGlows = remember { ArrayList<CollapsingGlow>(8) }
    // Плоские массивы состояний пар (без boxing и без HashMap-итераторов)
    val severedUntil = remember { FloatArray(MAX_NODES_CAP * MAX_NODES_CAP) }
    val linkStrength = remember { FloatArray(MAX_NODES_CAP * MAX_NODES_CAP) }
    val wasBridged = remember { BooleanArray(MAX_NODES_CAP * MAX_NODES_CAP) }
    var baseNodeCap by remember { mutableIntStateOf(64) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val clockState = remember { floatArrayOf(0f) }

    // Плоские буферы слоёв глубины (0 аллокаций на кадр)
    val layerBuckets = remember { Array(DEPTH_LAYER_COUNT) { IntArray(MAX_NODES_CAP) } }
    val layerCounts = remember { IntArray(DEPTH_LAYER_COUNT) }
    val transitionBucket = remember { IntArray(MAX_NODES_CAP) }
    val smoothedGyro = remember { floatArrayOf(0f, 0f) }

    fun clearSevered() {
        java.util.Arrays.fill(severedUntil, 0f)
        java.util.Arrays.fill(linkStrength, 0f)
        java.util.Arrays.fill(wasBridged, false)
    }

    /**
     * Удаляет точку по индексу и аккуратно сдвигает строки/столбцы парных матриц,
     * чтобы перемычки остальных точек никогда не перепрыгивали и не пропадали.
     */
    fun removeNodeAt(removeIdx: Int) {
        val oldSize = nodes.size
        if (removeIdx < 0 || removeIdx >= oldSize) return
        nodes.removeAt(removeIdx)
        val newSize = oldSize - 1
        for (i in 0 until newSize) {
            val srcI = if (i < removeIdx) i else i + 1
            val dstRow = i * MAX_NODES_CAP
            val srcRow = srcI * MAX_NODES_CAP
            for (j in i + 1 until newSize) {
                val srcJ = if (j < removeIdx) j else j + 1
                val dstIdx = dstRow + j
                val srcIdx = srcRow + srcJ
                severedUntil[dstIdx] = severedUntil[srcIdx]
                linkStrength[dstIdx] = linkStrength[srcIdx]
                wasBridged[dstIdx] = wasBridged[srcIdx]
            }
        }
        // Чистим последний освободившийся столбец/строку
        val lastRow = newSize * MAX_NODES_CAP
        for (k in 0..newSize) {
            severedUntil[k * MAX_NODES_CAP + newSize] = 0f
            linkStrength[k * MAX_NODES_CAP + newSize] = 0f
            wasBridged[k * MAX_NODES_CAP + newSize] = false
            severedUntil[lastRow + k] = 0f
            linkStrength[lastRow + k] = 0f
            wasBridged[lastRow + k] = false
        }
    }

    fun pickInitialLayer(rng: Random): Int {
        val r = rng.nextFloat()
        return when {
            r < 0.30f -> 0
            r < 0.74f -> 1
            else -> 2
        }
    }

    fun spawnRandomNode(
        width: Int,
        height: Int,
        rng: Random,
    ): ConstellationNode {
        val angle = rng.nextFloat() * (2f * PI.toFloat())
        val speed = minBaseSpeedPx + rng.nextFloat() * (maxBaseSpeedPx - minBaseSpeedPx)
        val layer = pickInitialLayer(rng)
        val z = layerCenterZ(layer)
        return ConstellationNode(
            x = rng.nextFloat() * width,
            y = rng.nextFloat() * height,
            vx = cos(angle) * speed,
            vy = sin(angle) * speed,
            baseSpeed = speed,
            radius = minRadiusPx + rng.nextFloat() * (maxRadiusPx - minRadiusPx),
            baseAlpha = 0.36f + rng.nextFloat() * 0.42f,
            z = z,
            targetZ = z,
            layerTimer = 5f + rng.nextFloat() * 10f,
        )
    }

    fun seedNodes(width: Int, height: Int) {
        nodes.clear()
        clearSevered()
        collapsingGlows.clear()
        if (width <= 0 || height <= 0) return
        val areaDp = (width / density.density) * (height / density.density)
        val count = (areaDp / 5200f).toInt().coerceIn(44, 68)
        baseNodeCap = (count + 10).coerceAtMost(MAX_NODES_CAP)
        val rng = Random(System.nanoTime())
        val col = logoCollider
        val colActive = col != null && col.isActive
        val colCos = if (colActive) cos(-col!!.rotationDeg * (PI.toFloat() / 180f)) else 1f
        val colSin = if (colActive) sin(-col!!.rotationDeg * (PI.toFloat() / 180f)) else 0f
        repeat(count) {
            var node = spawnRandomNode(width, height, rng)
            if (colActive) {
                var attempts = 0
                while (attempts < 8 && isInsideLogoCollider(node.x, node.y, node.radius + 10f, col!!, colCos, colSin)) {
                    node = spawnRandomNode(width, height, rng)
                    attempts++
                }
            }
            nodes.add(node)
        }
    }

    LaunchedEffect(lifecycleOwner, fieldSize, isPaused) {
        if (fieldSize.width <= 0 || fieldSize.height <= 0) return@LaunchedEffect
        if (nodes.isEmpty()) {
            seedNodes(fieldSize.width, fieldSize.height)
        }
        if (isPaused) return@LaunchedEffect

        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var prevLogoX = logoCollider?.centerX ?: 0f
            var prevLogoY = logoCollider?.centerY ?: 0f
            var lastImpactCallbackSec = -10f
            val rng = Random(System.nanoTime())
            val connectDistSq = connectDistPx * connectDistPx
            val glowRadiusSq = glowRadiusPx * glowRadiusPx
            val invConnectDist = 1f / connectDistPx

            while (true) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) {
                        0.016f
                    } else {
                        ((nanos - lastNanos) * 1e-9f).coerceIn(0.001f, 0.05f)
                    }
                    lastNanos = nanos
                    val nowSec = clockState[0] + dt
                    clockState[0] = nowSec

                    val w = fieldSize.width.toFloat()
                    val h = fieldSize.height.toFloat()
                    val pad = 18f

                    val col = logoCollider
                    val colActive = col != null && col.isActive
                    var colCos = 1f
                    var colSin = 0f
                    if (colActive) {
                        val instVx = (col!!.centerX - prevLogoX) / dt
                        val instVy = (col.centerY - prevLogoY) / dt
                        col.vx = col.vx * 0.55f + instVx.coerceIn(-1200f, 1200f) * 0.45f
                        col.vy = col.vy * 0.55f + instVy.coerceIn(-1200f, 1200f) * 0.45f
                        prevLogoX = col.centerX
                        prevLogoY = col.centerY
                        val rad = -col.rotationDeg * (PI.toFloat() / 180f)
                        colCos = cos(rad)
                        colSin = sin(rad)
                    }

                    val n = nodes.size
                    val hasPointers = activePointers.isNotEmpty()

                    // 1. Обновляем активные свечения под пальцами и разрываем пересечённые связи
                    if (hasPointers) {
                        for (glow in activePointers.values) {
                            glow.intensity = (glow.intensity + dt * 6.5f).coerceAtMost(1f)
                            val instVx = (glow.x - glow.prevX) / dt
                            val instVy = (glow.y - glow.prevY) / dt
                            glow.smoothedVx = glow.smoothedVx * 0.72f + instVx * 0.28f
                            glow.smoothedVy = glow.smoothedVy * 0.72f + instVy * 0.28f

                            val px = glow.x
                            val py = glow.y

                            for (i in 0 until n) {
                                val a = nodes[i]
                                val rowOff = i * MAX_NODES_CAP
                                for (j in i + 1 until n) {
                                    val b = nodes[j]
                                    val abx = b.x - a.x
                                    if (abx >= connectDistPx || abx <= -connectDistPx) continue
                                    val aby = b.y - a.y
                                    if (aby >= connectDistPx || aby <= -connectDistPx) continue
                                    val abDistSq = abx * abx + aby * aby
                                    if (abDistSq >= connectDistSq) continue

                                    if (pointToSegmentDistanceSq(px, py, a.x, a.y, b.x, b.y, abx, aby, abDistSq) <= cutRadiusSq) {
                                        severedUntil[rowOff + j] = nowSec + 1.45f
                                    }
                                }
                            }

                            glow.prevX = glow.x
                            glow.prevY = glow.y
                        }
                    }

                    // 1.5. Обновляем 3D-слои глубины, «липкое» притяжение и отрыв капель
                    val targetGyroX = gyroTiltXProvider?.invoke()?.coerceIn(-1f, 1f) ?: 0f
                    val targetGyroY = gyroTiltYProvider?.invoke()?.coerceIn(-1f, 1f) ?: 0f
                    val gyroBlend = (dt * 8.5f).coerceAtMost(1f)
                    smoothedGyro[0] += (targetGyroX - smoothedGyro[0]) * gyroBlend
                    smoothedGyro[1] += (targetGyroY - smoothedGyro[1]) * gyroBlend
                    val gxShift = smoothedGyro[0] * maxGyroParallaxPx
                    val gyShift = smoothedGyro[1] * maxGyroParallaxPx

                    for (i in 0 until n) {
                        val node = nodes[i]
                        node.pullWeight = 0f
                        // Пружинное затухание «хлопка» капли при отрыве
                        node.wobbleVel += (-195f * node.wobble - 12.5f * node.wobbleVel) * dt
                        node.wobble = (node.wobble + node.wobbleVel * dt).coerceIn(-0.24f, 0.36f)

                        // Плавный вход без сжатия в пустоте (лишние точки физически вливаются в ближайшего соседа!)
                        if (!node.retiring && node.lifeScale < 1f) {
                            node.lifeScale = (node.lifeScale + dt * 2.4f).coerceAtMost(1f)
                        }

                        // Иногда капля плавно переплывает на соседний слой глубины для эффекта объёма
                        node.layerTimer -= dt
                        if (node.layerTimer <= 0f) {
                            val curLayer = depthToLayerIndex(node.targetZ)
                            val nextLayer = when (curLayer) {
                                0 -> 1
                                2 -> 1
                                else -> if (rng.nextBoolean()) 2 else 0
                            }
                            node.targetZ = layerCenterZ(nextLayer)
                            node.layerTimer = 6.5f + rng.nextFloat() * 10.5f
                        }
                        val zDiff = node.targetZ - node.z
                        if (abs(zDiff) > 0.002f) {
                            val zStep = (dt * 0.42f).coerceAtMost(abs(zDiff))
                            node.z += if (zDiff > 0f) zStep else -zStep
                        } else {
                            node.z = node.targetZ
                        }
                    }

                    val stickyDistSq = stickyDistPx * stickyDistPx
                    for (i in 0 until n) {
                        val a = nodes[i]
                        val rowOff = i * MAX_NODES_CAP
                        val ax = a.x + gxShift * depthParallax(a.z)
                        val ay = a.y + gyShift * depthParallax(a.z)
                        val rA = a.radius * depthScale(a.z)
                        for (j in i + 1 until n) {
                            val b = nodes[j]
                            val idx = rowOff + j
                            val depthProx = depthProximityFactor(a.z, b.z)
                            if (depthProx <= 0.02f) {
                                if (linkStrength[idx] > 0f) {
                                    linkStrength[idx] = (linkStrength[idx] - dt * 7.5f).coerceAtLeast(0f)
                                }
                                if (wasBridged[idx]) {
                                    wasBridged[idx] = false
                                    a.wobbleVel += 2.2f
                                    b.wobbleVel += 2.2f
                                }
                                continue
                            }

                            val bx = b.x + gxShift * depthParallax(b.z)
                            val by = b.y + gyShift * depthParallax(b.z)
                            val dx = bx - ax
                            if (dx >= connectDistPx || dx <= -connectDistPx) {
                                if (linkStrength[idx] > 0f) {
                                    linkStrength[idx] = (linkStrength[idx] - dt * 6.0f).coerceAtLeast(0f)
                                }
                                if (wasBridged[idx]) {
                                    wasBridged[idx] = false
                                    a.wobbleVel += 2.8f
                                    b.wobbleVel += 2.8f
                                }
                                continue
                            }
                            val dy = by - ay
                            if (dy >= connectDistPx || dy <= -connectDistPx) {
                                if (linkStrength[idx] > 0f) {
                                    linkStrength[idx] = (linkStrength[idx] - dt * 6.0f).coerceAtLeast(0f)
                                }
                                if (wasBridged[idx]) {
                                    wasBridged[idx] = false
                                    a.wobbleVel += 2.8f
                                    b.wobbleVel += 2.8f
                                }
                                continue
                            }
                            val distSq = dx * dx + dy * dy
                            if (distSq >= connectDistSq || distSq < 0.0001f) {
                                if (linkStrength[idx] > 0f) {
                                    linkStrength[idx] = (linkStrength[idx] - dt * 6.0f).coerceAtLeast(0f)
                                }
                                if (wasBridged[idx]) {
                                    wasBridged[idx] = false
                                    a.wobbleVel += 2.8f
                                    b.wobbleVel += 2.8f
                                }
                                continue
                            }

                            val dist = sqrt(distSq)
                            val invDist = 1f / dist
                            val ux = dx * invDist
                            val uy = dy * invDist
                            val closeness = (1f - dist * invConnectDist).coerceIn(0f, 1f)
                            val isSevered = severedUntil[idx] > nowSec

                            if (isSevered) {
                                if (linkStrength[idx] > 0f) {
                                    linkStrength[idx] = (linkStrength[idx] - dt * 8.2f).coerceAtLeast(0f)
                                }
                                if (wasBridged[idx]) {
                                    wasBridged[idx] = false
                                    a.wobbleVel += 4.2f
                                    b.wobbleVel += 4.2f
                                }
                            } else {
                                val lifeFactor = minOf(a.lifeScale, b.lifeScale)
                                val targetStr = depthProx * lifeFactor
                                val curStr = linkStrength[idx]
                                val nextStr = if (curStr < targetStr) {
                                    val rampSpeed = if (closeness >= DROPLET_SPLIT_CLOSENESS) 7.5f else 5.0f
                                    (curStr + dt * rampSpeed).coerceAtMost(targetStr)
                                } else {
                                    (curStr - dt * 6.8f).coerceAtLeast(targetStr)
                                }
                                linkStrength[idx] = nextStr

                                // Лёгкое «прилипание» капель на одном слое глубины
                                val rB = b.radius * depthScale(b.z)
                                val minTouchDist = (rA + rB) * 1.10f
                                if (a.glowPhase == PHASE_FREE && b.glowPhase == PHASE_FREE && depthProx > 0.45f) {
                                    if (dist < minTouchDist) {
                                        val push = (1f - dist / minTouchDist) * 28f * dt * depthProx
                                        a.vx -= ux * push
                                        a.vy -= uy * push
                                        b.vx += ux * push
                                        b.vy += uy * push
                                    } else if (distSq < stickyDistSq) {
                                        val stickyT = (1f - dist / stickyDistPx)
                                        val cohesion = stickyT * (0.45f + 0.55f * nextStr) * 26f * dt * depthProx
                                        a.vx += ux * cohesion
                                        a.vy += uy * cohesion
                                        b.vx -= ux * cohesion
                                        b.vy -= uy * cohesion
                                    }
                                }

                                val effPull = closeness * nextStr
                                if (effPull > a.pullWeight) {
                                    a.pullWeight = effPull
                                    a.pullDx = ux
                                    a.pullDy = uy
                                }
                                if (effPull > b.pullWeight) {
                                    b.pullWeight = effPull
                                    b.pullDx = -ux
                                    b.pullDy = -uy
                                }

                                // Момент отрыва капель — мягкий обратный импульс + «хлопок» радиуса
                                if (closeness * nextStr >= DROPLET_FUSE_CLOSENESS) {
                                    if (!wasBridged[idx]) {
                                        a.wobbleVel += 1.6f
                                        b.wobbleVel += 1.6f
                                    }
                                    wasBridged[idx] = true
                                } else if (wasBridged[idx] && closeness * nextStr < DROPLET_SPLIT_CLOSENESS) {
                                    wasBridged[idx] = false
                                    val snapKick = 7.5f
                                    a.vx -= ux * snapKick
                                    a.vy -= uy * snapKick
                                    b.vx += ux * snapKick
                                    b.vy += uy * snapKick
                                    a.wobbleVel += 3.6f
                                    b.wobbleVel += 3.6f
                                }
                            }
                        }
                    }

                    // 2. Физика каждой точки
                    val sinkDuration = 0.24f
                    val launchDuration = 0.34f
                    for (i in 0 until n) {
                        val node = nodes[i]
                        if (node.glowCooldown > 0f) {
                            val nextCd = node.glowCooldown - dt
                            node.glowCooldown = if (nextCd > 0f) nextCd else 0f
                        }

                        var nearestGlow: ActiveGlowPointer? = null
                        var nearestDistSq = Float.MAX_VALUE
                        if (hasPointers) {
                            for (glow in activePointers.values) {
                                val gx = node.x - glow.x
                                val gy = node.y - glow.y
                                val dSq = gx * gx + gy * gy
                                if (dSq < nearestDistSq) {
                                    nearestDistSq = dSq
                                    nearestGlow = glow
                                }
                            }
                        }

                        val insideGlow = nearestGlow != null && nearestDistSq < glowRadiusSq

                        when (node.glowPhase) {
                            PHASE_FREE -> {
                                if (insideGlow && node.glowCooldown <= 0f && nearestGlow != null) {
                                    val curSpeed = fastLen(node.vx, node.vy)
                                    val fingerSpeed = fastLen(nearestGlow.smoothedVx, nearestGlow.smoothedVy)
                                    node.entrySpeed = maxOf(
                                        curSpeed,
                                        fingerSpeed * 0.52f,
                                        node.baseSpeed * 1.4f,
                                    ).coerceIn(minLaunchSpeedPx * 0.72f, maxScatterSpeedPx)

                                    val dx = node.x - nearestGlow.x
                                    val dy = node.y - nearestGlow.y
                                    val len = sqrt(nearestDistSq)
                                    if (len > 0.001f) {
                                        val inv = 1f / len
                                        node.launchDirX = dx * inv
                                        node.launchDirY = dy * inv
                                    } else {
                                        val ang = rng.nextFloat() * (2f * PI.toFloat())
                                        node.launchDirX = cos(ang)
                                        node.launchDirY = sin(ang)
                                    }
                                    node.glowPhase = PHASE_SINKING
                                    node.glowTimer = 0f
                                }
                            }

                            PHASE_SINKING -> {
                                node.glowTimer += dt
                                val damping = (1f - 10.5f * dt).coerceAtLeast(0.55f)
                                node.vx *= damping
                                node.vy *= damping

                                if (nearestGlow != null) {
                                    val outX = node.x - nearestGlow.x
                                    val outY = node.y - nearestGlow.y
                                    val dist = sqrt(nearestDistSq).coerceAtLeast(1f)
                                    val inv = 1f / dist
                                    if (dist > glowRadiusPx * 0.14f) {
                                        val pull = 120f * dt
                                        node.vx -= outX * inv * pull
                                        node.vy -= outY * inv * pull
                                    }
                                    if (dist > 0.001f) {
                                        node.launchDirX = outX * inv
                                        node.launchDirY = outY * inv
                                    }
                                    val exitThresh = glowRadiusPx * 1.18f
                                    if (nearestDistSq > exitThresh * exitThresh || node.glowTimer >= sinkDuration) {
                                        node.glowPhase = PHASE_LAUNCHING
                                        node.glowTimer = 0f
                                    }
                                } else {
                                    node.glowPhase = PHASE_LAUNCHING
                                    node.glowTimer = 0f
                                }
                                node.energy = (node.energy + dt * 4.2f).coerceAtMost(0.85f)
                            }

                            PHASE_LAUNCHING -> {
                                node.glowTimer += dt
                                val p = (node.glowTimer / launchDuration).coerceIn(0f, 1f)
                                val accelCurve = p * p * (3f - 2f * p)
                                val targetLaunchSpeed = (node.entrySpeed * 1.38f)
                                    .coerceIn(minLaunchSpeedPx, maxScatterSpeedPx)
                                val desiredSpeed = targetLaunchSpeed * (0.20f + 0.92f * accelCurve)

                                val steerThresh = glowRadiusPx * 1.25f
                                if (nearestGlow != null && nearestDistSq < steerThresh * steerThresh) {
                                    val ox = node.x - nearestGlow.x
                                    val oy = node.y - nearestGlow.y
                                    val olen = sqrt(nearestDistSq)
                                    if (olen > 0.001f) {
                                        val invO = 1f / olen
                                        node.launchDirX = node.launchDirX * 0.72f + (ox * invO) * 0.28f
                                        node.launchDirY = node.launchDirY * 0.72f + (oy * invO) * 0.28f
                                        val nl = fastLen(node.launchDirX, node.launchDirY).coerceAtLeast(1f)
                                        val invN = 1f / nl
                                        node.launchDirX *= invN
                                        node.launchDirY *= invN
                                    }
                                }

                                val blend = (11.5f * dt).coerceAtMost(1f)
                                val tvx = node.launchDirX * desiredSpeed
                                val tvy = node.launchDirY * desiredSpeed
                                node.vx += (tvx - node.vx) * blend
                                node.vy += (tvy - node.vy) * blend
                                node.energy = 1f

                                // Разрываем связи у вылетающей точки без boxing
                                for (j in 0 until n) {
                                    if (j == i) continue
                                    val other = nodes[j]
                                    val dx = other.x - node.x
                                    if (dx >= connectDistPx || dx <= -connectDistPx) continue
                                    val dy = other.y - node.y
                                    if (dy >= connectDistPx || dy <= -connectDistPx) continue
                                    if (dx * dx + dy * dy < connectDistSq) {
                                        val a = if (i < j) i else j
                                        val b = if (i < j) j else i
                                        severedUntil[a * MAX_NODES_CAP + b] = nowSec + 0.9f
                                    }
                                }

                                if (node.glowTimer >= launchDuration) {
                                    node.glowPhase = PHASE_FREE
                                    node.glowCooldown = 0.55f
                                }
                            }
                        }

                        val spdDepthScale = depthSpeedScale(node.z)
                        node.x += node.vx * dt * spdDepthScale
                        node.y += node.vy * dt * spdDepthScale

                        if (colActive) {
                            val hit = resolveLogoCollision(
                                node = node,
                                col = col!!,
                                colCos = colCos,
                                colSin = colSin,
                                maxSpeed = maxScatterSpeedPx,
                            )
                            if (hit && onLogoImpact != null && nowSec - lastImpactCallbackSec > 0.14f) {
                                lastImpactCallbackSec = nowSec
                                onLogoImpact()
                            }
                        }

                        if (node.x < -pad) {
                            node.x = -pad
                            node.vx = abs(node.vx)
                            node.launchDirX = abs(node.launchDirX)
                        } else if (node.x > w + pad) {
                            node.x = w + pad
                            node.vx = -abs(node.vx)
                            node.launchDirX = -abs(node.launchDirX)
                        }
                        if (node.y < -pad) {
                            node.y = -pad
                            node.vy = abs(node.vy)
                            node.launchDirY = abs(node.launchDirY)
                        } else if (node.y > h + pad) {
                            node.y = h + pad
                            node.vy = -abs(node.vy)
                            node.launchDirY = -abs(node.launchDirY)
                        }

                        if (node.glowPhase == PHASE_FREE) {
                            val speedSq = node.vx * node.vx + node.vy * node.vy
                            val baseSq = node.baseSpeed * node.baseSpeed
                            if (speedSq > baseSq) {
                                val speed = sqrt(speedSq)
                                val blend = (1f - 1.55f * dt).coerceAtLeast(0.86f)
                                val target = node.baseSpeed + (speed - node.baseSpeed) * blend
                                val scale = target / speed
                                node.vx *= scale
                                node.vy *= scale
                            } else if (speedSq < baseSq * 0.5184f && speedSq > 0.0001f) {
                                val speed = sqrt(speedSq)
                                val scale = (speed + (node.baseSpeed - speed) * 0.045f) / speed
                                node.vx *= scale
                                node.vy *= scale
                            }
                            if (node.energy > 0f) {
                                val nextE = node.energy - dt * 1.25f
                                node.energy = if (nextE > 0f) nextE else 0f
                            }
                        }
                    }

                    // 3. Гаснущие свечения после отпускания (без итераторов)
                    var ci = collapsingGlows.size - 1
                    while (ci >= 0) {
                        val cg = collapsingGlows[ci]
                        cg.progress += dt / 0.58f
                        val inertia = (1f - cg.progress).coerceIn(0f, 1f)
                        cg.x += cg.releaseVx * dt * 0.22f * inertia
                        cg.y += cg.releaseVy * dt * 0.22f * inertia

                        if (cg.progress >= 1f) {
                            collapsingGlows.removeAt(ci)
                            val releaseSpeed = fastLen(cg.releaseVx, cg.releaseVy)
                            val speed = if (releaseSpeed > minBaseSpeedPx * 0.6f) {
                                releaseSpeed.coerceIn(minBaseSpeedPx, maxBaseSpeedPx * 1.6f)
                            } else {
                                minBaseSpeedPx + rng.nextFloat() * (maxBaseSpeedPx - minBaseSpeedPx)
                            }
                            val dirX: Float
                            val dirY: Float
                            if (releaseSpeed > 6f) {
                                val inv = 1f / releaseSpeed
                                dirX = cg.releaseVx * inv
                                dirY = cg.releaseVy * inv
                            } else {
                                val ang = rng.nextFloat() * (2f * PI.toFloat())
                                dirX = cos(ang)
                                dirY = sin(ang)
                            }
                            val spawnLayer = pickInitialLayer(rng)
                            val spawnZ = layerCenterZ(spawnLayer)
                            val newNode = ConstellationNode(
                                x = cg.x.coerceIn(0f, w),
                                y = cg.y.coerceIn(0f, h),
                                vx = dirX * speed,
                                vy = dirY * speed,
                                baseSpeed = minBaseSpeedPx + rng.nextFloat() * (maxBaseSpeedPx - minBaseSpeedPx),
                                radius = cg.targetRadius,
                                baseAlpha = cg.baseAlpha,
                                energy = 0.85f,
                                glowCooldown = 0.4f,
                                z = spawnZ,
                                targetZ = spawnZ,
                                layerTimer = 5f + rng.nextFloat() * 10f,
                                lifeScale = 1.0f,
                            )
                            nodes.add(newNode)
                            // Вместо исчезновения в пустоте выбираем активную точку, ближайшую к соседу,
                            // чтобы она плавно подплыла и влилась в него как жидкая капля!
                            var activeCount = 0
                            var bestCandidateIdx = -1
                            var bestPairDistSq = Float.MAX_VALUE
                            for (ni in 0 until nodes.size - 1) {
                                val cand = nodes[ni]
                                if (cand.retiring) continue
                                activeCount++
                                if (cand.glowPhase != PHASE_FREE) continue
                                for (nj in 0 until nodes.size - 1) {
                                    if (ni == nj || nodes[nj].retiring) continue
                                    val other = nodes[nj]
                                    val dxp = other.x - cand.x
                                    val dyp = other.y - cand.y
                                    val dSq = dxp * dxp + dyp * dyp
                                    if (dSq < bestPairDistSq) {
                                        bestPairDistSq = dSq
                                        bestCandidateIdx = ni
                                    }
                                }
                            }
                            if (!newNode.retiring) activeCount++
                            if (activeCount > baseNodeCap && bestCandidateIdx >= 0) {
                                nodes[bestCandidateIdx].retiring = true
                            }
                        }
                        ci--
                    }

                    // 4. Лишние точки не тают в пустоте: они притягиваются и вливаются в ближайшего соседа
                    var ri = nodes.size - 1
                    while (ri >= 0) {
                        val ret = nodes[ri]
                        if (ret.retiring) {
                            var hostIdx = -1
                            var hostDistSq = Float.MAX_VALUE
                            for (hi in 0 until nodes.size) {
                                if (hi == ri) continue
                                val cand = nodes[hi]
                                if (cand.retiring) continue
                                val dxp = cand.x - ret.x
                                val dyp = cand.y - ret.y
                                val dSq = dxp * dxp + dyp * dyp
                                if (dSq < hostDistSq) {
                                    hostDistSq = dSq
                                    hostIdx = hi
                                }
                            }
                            if (hostIdx >= 0) {
                                val host = nodes[hostIdx]
                                ret.targetZ = host.targetZ
                                val dxp = host.x - ret.x
                                val dyp = host.y - ret.y
                                val dist = sqrt(hostDistSq).coerceAtLeast(0.001f)
                                val absorbDist = (host.radius * depthScale(host.z) * 0.72f).coerceAtLeast(2.5f)
                                if (dist <= absorbDist) {
                                    // Полное слияние внутри тела соседа — даём лёгкий жидкий импульс
                                    host.wobbleVel += 3.2f
                                    host.energy = maxOf(host.energy, 0.35f)
                                    removeNodeAt(ri)
                                } else {
                                    val ux = dxp / dist
                                    val uy = dyp / dist
                                    val pullSpeed = (180f + (1f - (dist / connectDistPx).coerceIn(0f, 1f)) * 220f)
                                    val blend = (dt * 7.5f).coerceAtMost(1f)
                                    ret.vx += (ux * pullSpeed - ret.vx) * blend
                                    ret.vy += (uy * pullSpeed - ret.vy) * blend
                                    val pIdx = if (ri < hostIdx) ri * MAX_NODES_CAP + hostIdx else hostIdx * MAX_NODES_CAP + ri
                                    if (dist < connectDistPx) {
                                        severedUntil[pIdx] = 0f
                                        linkStrength[pIdx] = maxOf(linkStrength[pIdx], 0.92f)
                                    }
                                    ret.pullDx = ux
                                    ret.pullDy = uy
                                    ret.pullWeight = (1f - (dist / connectDistPx).coerceIn(0f, 1f)).coerceIn(0.25f, 1f)
                                }
                            } else {
                                // Запасной вариант: если соседей нет — плавно уводим за ближайший край экрана
                                if (ret.x < -pad || ret.x > w + pad || ret.y < -pad || ret.y > h + pad) {
                                    removeNodeAt(ri)
                                } else {
                                    ret.vx = if (ret.x < w * 0.5f) -maxBaseSpeedPx * 2f else maxBaseSpeedPx * 2f
                                }
                            }
                        }
                        ri--
                    }

                    // Сохраняем invConnectDist от unused warning при будущих оптимизациях
                    @Suppress("UNUSED_EXPRESSION")
                    invConnectDist
                    frameTick = nanos
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size != fieldSize) {
                    fieldSize = size
                    if (size.width > 0 && size.height > 0) {
                        if (nodes.isEmpty()) {
                            seedNodes(size.width, size.height)
                        } else {
                            val pad = 18f
                            val maxX = size.width.toFloat() + pad
                            val maxY = size.height.toFloat() + pad
                            for (i in 0 until nodes.size) {
                                val node = nodes[i]
                                if (node.x < -pad) node.x = -pad
                                else if (node.x > maxX) node.x = maxX
                                if (node.y < -pad) node.y = -pad
                                else if (node.y > maxY) node.y = maxY
                            }
                        }
                    }
                }
            }
            .pointerInput(isPaused) {
                if (isPaused) return@pointerInput
                val rng = Random(System.nanoTime())
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val changes = event.changes
                        for (k in 0 until changes.size) {
                            val change = changes[k]
                            if (change.pressed) {
                                val existing = activePointers[change.id]
                                if (existing == null) {
                                    activePointers[change.id] = ActiveGlowPointer(
                                        x = change.position.x,
                                        y = change.position.y,
                                        prevX = change.position.x,
                                        prevY = change.position.y,
                                        intensity = 0.25f,
                                    )
                                } else {
                                    existing.x = change.position.x
                                    existing.y = change.position.y
                                }
                            } else {
                                val removed = activePointers.remove(change.id)
                                if (removed != null) {
                                    collapsingGlows.add(
                                        CollapsingGlow(
                                            x = removed.x,
                                            y = removed.y,
                                            releaseVx = removed.smoothedVx.coerceIn(-280f, 280f),
                                            releaseVy = removed.smoothedVy.coerceIn(-280f, 280f),
                                            targetRadius = minRadiusPx + rng.nextFloat() * (maxRadiusPx - minRadiusPx),
                                            baseAlpha = 0.42f + rng.nextFloat() * 0.36f,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick

            val canvas = drawContext.canvas.nativeCanvas
            val maxDistSq = connectDistPx * connectDistPx
            val n = nodes.size
            val dotPaint = drawCache.dotPaint
            val bridgePaint = drawCache.bridgePaint
            val bridgePath = drawCache.bridgePath
            val gxShift = smoothedGyro[0] * maxGyroParallaxPx
            val gyShift = smoothedGyro[1] * maxGyroParallaxPx
            val viewW = size.width
            val viewH = size.height

            // Распределяем точки по 3 слоям глубины; переплывающие точки рисуются отдельно с плавным переходом
            layerCounts[0] = 0
            layerCounts[1] = 0
            layerCounts[2] = 0
            var transitionCount = 0
            for (i in 0 until n) {
                val node = nodes[i]
                if (isNodeSettledOnLayer(node.z, node.targetZ)) {
                    val l = depthToLayerIndex(node.targetZ)
                    val idxInLayer = layerCounts[l]
                    layerBuckets[l][idxInLayer] = i
                    layerCounts[l] = idxInLayer + 1
                } else {
                    transitionBucket[transitionCount] = i
                    transitionCount++
                }
            }

            // Мягкое свечение под удерживаемыми пальцами (под слоями единой субстанции)
            if (activePointers.isNotEmpty()) {
                for (glow in activePointers.values) {
                    val r = glowRadiusPx * (0.78f + 0.22f * glow.intensity)
                    drawCache.drawRadialGlow(canvas, drawCache.pointerShader, glow.x, glow.y, r, glow.intensity)
                }
            }

            // Рисуем 3 объёмных слоя от дальнего к ближнему.
            // Внутри каждого слоя все перемычки и точки заливаются 100% сплошным цветом (alpha=255)
            // в один общий saveLayerAlpha: при наложении и слиянии НЕТ швов и отдельных кружков —
            // они выглядят как одна цельная жидкая субстанция!
            for (layer in 0 until DEPTH_LAYER_COUNT) {
                val count = layerCounts[layer]
                if (count == 0) continue
                val bucket = layerBuckets[layer]
                val lZ = layerCenterZ(layer)
                val pShiftX = gxShift * depthParallax(lZ)
                val pShiftY = gyShift * depthParallax(lZ)
                val lAlpha = (layerAlpha(layer) * 255f).toInt().coerceIn(24, 235)

                // Считаем тесные границы слоя (быстрее для GPU) и сначала рисуем мягкие ореолы энергии
                var minX = Float.MAX_VALUE
                var minY = Float.MAX_VALUE
                var maxX = -Float.MAX_VALUE
                var maxY = -Float.MAX_VALUE
                for (bi in 0 until count) {
                    val node = nodes[bucket[bi]]
                    val nx = node.x + pShiftX
                    val ny = node.y + pShiftY
                    val dScale = depthScale(node.z) * node.lifeScale
                    val r = (node.radius * dScale * (1f + node.energy * 0.42f + node.wobble * 0.30f)).coerceAtLeast(0.1f)
                    val padR = r * 1.45f + 4f
                    if (nx - padR < minX) minX = nx - padR
                    if (ny - padR < minY) minY = ny - padR
                    if (nx + padR > maxX) maxX = nx + padR
                    if (ny + padR > maxY) maxY = ny + padR
                    if (node.energy > 0.12f) {
                        val softR = r * (2.2f + node.energy * 0.8f)
                        drawCache.drawRadialGlow(
                            canvas,
                            drawCache.nodeGlowShader,
                            nx,
                            ny,
                            softR,
                            0.20f * node.energy * layerAlpha(layer),
                        )
                    }
                }

                val clL = minX.coerceIn(0f, viewW)
                val clT = minY.coerceIn(0f, viewH)
                val clR = maxX.coerceIn(clL + 1f, viewW.coerceAtLeast(clL + 1f))
                val clB = maxY.coerceIn(clT + 1f, viewH.coerceAtLeast(clT + 1f))

                val saveId = canvas.saveLayerAlpha(clL, clT, clR, clB, lAlpha)
                bridgePaint.alpha = 255
                dotPaint.alpha = 255

                // 1) Сплошные жидкие перемычки и втягивающиеся усики внутри этого слоя
                for (bi in 0 until count) {
                    val i = bucket[bi]
                    val a = nodes[i]
                    val ax = a.x + pShiftX
                    val ay = a.y + pShiftY
                    val rA = (a.radius * depthScale(a.z) * a.lifeScale * (1f + a.energy * 0.42f + a.wobble * 0.30f)).coerceAtLeast(0.1f)
                    for (bj in bi + 1 until count) {
                        val j = bucket[bj]
                        val pairIdx = if (i < j) i * MAX_NODES_CAP + j else j * MAX_NODES_CAP + i
                        val strength = linkStrength[pairIdx]
                        if (strength <= 0.02f) continue

                        val b = nodes[j]
                        val bx = b.x + pShiftX
                        val by = b.y + pShiftY
                        val dx = bx - ax
                        if (dx >= connectDistPx || dx <= -connectDistPx) continue
                        val dy = by - ay
                        if (dy >= connectDistPx || dy <= -connectDistPx) continue
                        val distSq = dx * dx + dy * dy
                        if (distSq >= maxDistSq || distSq < 0.01f) continue

                        val dist = sqrt(distSq)
                        val rB = (b.radius * depthScale(b.z) * b.lifeScale * (1f + b.energy * 0.42f + b.wobble * 0.30f)).coerceAtLeast(0.1f)
                        val metrics = computeDropletLinkMetrics(
                            dist = dist,
                            radiusA = rA,
                            radiusB = rB,
                            connectDist = connectDistPx,
                            linkStrength = strength,
                        )
                        if (metrics.mode == DROPLET_MODE_NONE) continue

                        val invDist = 1f / dist
                        val ux = dx * invDist
                        val uy = dy * invDist
                        val nx = -uy
                        val ny = ux

                        if (metrics.mode == DROPLET_MODE_BRIDGE) {
                            val cosA = cos(metrics.baseHalfAngleA)
                            val sinA = sin(metrics.baseHalfAngleA)
                            val cosB = cos(metrics.baseHalfAngleB)
                            val sinB = sin(metrics.baseHalfAngleB)

                            val aTopX = ax + (ux * cosA + nx * sinA) * rA
                            val aTopY = ay + (uy * cosA + ny * sinA) * rA
                            val aBotX = ax + (ux * cosA - nx * sinA) * rA
                            val aBotY = ay + (uy * cosA - ny * sinA) * rA

                            val bTopX = bx + (-ux * cosB + nx * sinB) * rB
                            val bTopY = by + (-uy * cosB + ny * sinB) * rB
                            val bBotX = bx + (-ux * cosB - nx * sinB) * rB
                            val bBotY = by + (-uy * cosB - ny * sinB) * rB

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
                            canvas.drawPath(bridgePath, bridgePaint)
                        } else if (metrics.tendrilReach > 0.35f) {
                            val cosT = cos(metrics.baseHalfAngleA)
                            val sinT = sin(metrics.baseHalfAngleA)
                            val reach = metrics.tendrilReach

                            val aTopX = ax + (ux * cosT + nx * sinT) * rA
                            val aTopY = ay + (uy * cosT + ny * sinT) * rA
                            val aBotX = ax + (ux * cosT - nx * sinT) * rA
                            val aBotY = ay + (uy * cosT - ny * sinT) * rA
                            val aTipX = ax + ux * (rA + reach)
                            val aTipY = ay + uy * (rA + reach)
                            val aCtrlX = ax + ux * (rA + reach * 0.42f)
                            val aCtrlY = ay + uy * (rA + reach * 0.42f)
                            val aPinch = rA * sinT * 0.22f

                            bridgePath.rewind()
                            bridgePath.moveTo(aTopX, aTopY)
                            bridgePath.quadTo(aCtrlX + nx * aPinch, aCtrlY + ny * aPinch, aTipX, aTipY)
                            bridgePath.quadTo(aCtrlX - nx * aPinch, aCtrlY - ny * aPinch, aBotX, aBotY)
                            bridgePath.close()
                            canvas.drawPath(bridgePath, bridgePaint)

                            val bTopX = bx + (-ux * cosT + nx * sinT) * rB
                            val bTopY = by + (-uy * cosT + ny * sinT) * rB
                            val bBotX = bx + (-ux * cosT - nx * sinT) * rB
                            val bBotY = by + (-uy * cosT - ny * sinT) * rB
                            val bTipX = bx - ux * (rB + reach)
                            val bTipY = by - uy * (rB + reach)
                            val bCtrlX = bx - ux * (rB + reach * 0.42f)
                            val bCtrlY = by - uy * (rB + reach * 0.42f)
                            val bPinch = rB * sinT * 0.22f

                            bridgePath.rewind()
                            bridgePath.moveTo(bTopX, bTopY)
                            bridgePath.quadTo(bCtrlX + nx * bPinch, bCtrlY + ny * bPinch, bTipX, bTipY)
                            bridgePath.quadTo(bCtrlX - nx * bPinch, bCtrlY - ny * bPinch, bBotX, bBotY)
                            bridgePath.close()
                            canvas.drawPath(bridgePath, bridgePaint)
                        }
                    }
                }

                // 2) Сплошные капли-точки того же слоя (при наложении сливаются без единого шва!)
                for (bi in 0 until count) {
                    val node = nodes[bucket[bi]]
                    val nx = node.x + pShiftX
                    val ny = node.y + pShiftY
                    val r = node.radius * depthScale(node.z) * node.lifeScale * (1f + node.energy * 0.42f + node.wobble * 0.30f)
                    if (r <= 0.15f) continue
                    val pw = node.pullWeight
                    if (pw > 0.08f) {
                        val stretch = (pw * 0.22f).coerceAtMost(0.22f)
                        val angleDeg = atan2(node.pullDy, node.pullDx) * 57.29578f
                        canvas.save()
                        canvas.translate(nx, ny)
                        canvas.rotate(angleDeg)
                        canvas.scale(1f + stretch, 1f - stretch * 0.42f)
                        canvas.drawCircle(0f, 0f, r, dotPaint)
                        canvas.restore()
                    } else {
                        canvas.drawCircle(nx, ny, r, dotPaint)
                    }
                }

                canvas.restoreToCount(saveId)
            }

            // Капли, плавно переплывающие между слоями глубины
            for (ti in 0 until transitionCount) {
                val node = nodes[transitionBucket[ti]]
                val dPar = depthParallax(node.z)
                val nx = node.x + gxShift * dPar
                val ny = node.y + gyShift * dPar
                val dScale = depthScale(node.z) * node.lifeScale
                val r = node.radius * dScale * (1f + node.energy * 0.42f + node.wobble * 0.30f)
                if (r <= 0.15f) continue
                val alpha = ((depthAlpha(node.z) + node.energy * 0.16f) * node.lifeScale).coerceIn(0f, 0.92f)
                if (node.energy > 0.12f) {
                    val softR = r * (2.2f + node.energy * 0.8f)
                    drawCache.drawRadialGlow(canvas, drawCache.nodeGlowShader, nx, ny, softR, 0.20f * node.energy * node.lifeScale)
                }
                dotPaint.alpha = (alpha * 255f).toInt()
                canvas.drawCircle(nx, ny, r, dotPaint)
            }

            // Гаснущие свечения, сжимающиеся в точки
            for (k in 0 until collapsingGlows.size) {
                val cg = collapsingGlows[k]
                val t = cg.progress.coerceIn(0f, 1f)
                val invT = 1f - t
                val ease = 1f - invT * invT * invT
                val haloRadius = (glowRadiusPx * (1f - ease) + cg.targetRadius * 1.4f).coerceAtLeast(cg.targetRadius)
                val haloAlpha = (1f - ease) * 0.24f
                if (haloAlpha > 0.01f) {
                    drawCache.drawRadialGlow(canvas, drawCache.collapseShader, cg.x, cg.y, haloRadius, haloAlpha)
                }
                val coreRadius = cg.targetRadius * (1.85f - 0.85f * ease)
                val coreAlpha = (0.35f + (cg.baseAlpha + 0.25f - 0.35f) * ease).coerceIn(0f, 0.92f)
                dotPaint.alpha = (coreAlpha * 255f).toInt()
                canvas.drawCircle(cg.x, cg.y, coreRadius, dotPaint)
            }
        }
    }
}

private fun pointToSegmentDistanceSq(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
    abx: Float,
    aby: Float,
    lenSq: Float,
): Float {
    if (lenSq < 0.0001f) {
        val dx = px - ax
        val dy = py - ay
        return dx * dx + dy * dy
    }
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val dx = px - (ax + t * abx)
    val dy = py - (ay + t * aby)
    return dx * dx + dy * dy
}

private fun isInsideLogoCollider(
    px: Float,
    py: Float,
    margin: Float,
    col: LogoColliderState,
    c: Float,
    s: Float,
): Boolean {
    val dx = px - col.centerX
    val dy = py - col.centerY
    val lx = dx * c - dy * s
    val ly = dx * s + dy * c
    val cornerR = (minOf(col.halfWidth, col.halfHeight) * 0.58f).coerceAtLeast(1f)
    val innerW = (col.halfWidth - cornerR).coerceAtLeast(0f)
    val innerH = (col.halfHeight - cornerR).coerceAtLeast(0f)
    val qx = abs(lx) - innerW
    val qy = abs(ly) - innerH
    val outX = if (qx > 0f) qx else 0f
    val outY = if (qy > 0f) qy else 0f
    val sdf = fastLen(outX, outY) + minOf(maxOf(qx, qy), 0f) - cornerR
    return sdf < margin
}

private fun resolveLogoCollision(
    node: ConstellationNode,
    col: LogoColliderState,
    colCos: Float,
    colSin: Float,
    maxSpeed: Float,
): Boolean {
    val relX = node.x - col.centerX
    val relY = node.y - col.centerY
    val lx = relX * colCos - relY * colSin
    val ly = relX * colSin + relY * colCos

    val cornerR = (minOf(col.halfWidth, col.halfHeight) * 0.58f).coerceAtLeast(1f)
    val innerW = (col.halfWidth - cornerR).coerceAtLeast(0f)
    val innerH = (col.halfHeight - cornerR).coerceAtLeast(0f)

    val clampedX = lx.coerceIn(-innerW, innerW)
    val clampedY = ly.coerceIn(-innerH, innerH)
    val dx = lx - clampedX
    val dy = ly - clampedY
    val hitRadius = cornerR + node.radius
    val distSq = dx * dx + dy * dy

    if (distSq >= hitRadius * hitRadius) return false

    val dist = sqrt(distSq)
    val localNx: Float
    val localNy: Float
    val penetration: Float
    if (dist > 0.001f) {
        val inv = 1f / dist
        localNx = dx * inv
        localNy = dy * inv
        penetration = hitRadius - dist
    } else {
        val distToEdgeX = col.halfWidth - abs(lx)
        val distToEdgeY = col.halfHeight - abs(ly)
        if (distToEdgeX < distToEdgeY) {
            localNx = if (lx >= 0f) 1f else -1f
            localNy = 0f
            penetration = distToEdgeX + node.radius
        } else {
            localNx = 0f
            localNy = if (ly >= 0f) 1f else -1f
            penetration = distToEdgeY + node.radius
        }
    }

    val nx = localNx * colCos + localNy * colSin
    val ny = -localNx * colSin + localNy * colCos

    node.x += nx * (penetration + 0.8f)
    node.y += ny * (penetration + 0.8f)

    val rvx = node.vx - col.vx
    val rvy = node.vy - col.vy
    val vAlongNormal = rvx * nx + rvy * ny
    var hardImpact = false
    if (vAlongNormal < 0f) {
        val restitution = 0.86f
        val j = -(1f + restitution) * vAlongNormal
        node.vx += nx * j + col.vx * 0.14f
        node.vy += ny * j + col.vy * 0.14f

        val impactStrength = abs(vAlongNormal)
        if (impactStrength > 65f) {
            hardImpact = true
            node.energy = maxOf(node.energy, (impactStrength / 260f).coerceIn(0.45f, 0.95f))
        } else {
            node.energy = maxOf(node.energy, 0.35f)
        }
    } else {
        node.vx += nx * 18f + col.vx * 0.25f
        node.vy += ny * 18f + col.vy * 0.25f
    }

    val speedSq = node.vx * node.vx + node.vy * node.vy
    if (speedSq > maxSpeed * maxSpeed) {
        val k = maxSpeed / sqrt(speedSq)
        node.vx *= k
        node.vy *= k
    }
    if (node.glowPhase == PHASE_LAUNCHING && speedSq > 0.0001f) {
        val inv = 1f / sqrt(speedSq)
        node.launchDirX = node.vx * inv
        node.launchDirY = node.vy * inv
    }
    return hardImpact
}
