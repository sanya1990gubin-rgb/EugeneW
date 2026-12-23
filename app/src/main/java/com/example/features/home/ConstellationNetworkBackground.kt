package com.example.features.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PHASE_FREE = 0
private const val PHASE_SINKING = 1
private const val PHASE_LAUNCHING = 2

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
 * Интерактивный фон главного экрана:
 * - Плотная, спокойная сеть плавающих точек, соединённых тонкими линиями при сближении.
 * - Логотип работает как физическое тело: точки упруго отскакивают от него и отлетают при движении.
 * - Под пальцем возникает мягкое свечение: попадающие в него точки сначала вязко
 *   «угрузают» (плавно тормозя почти до остановки), а затем с сильным ускорением
 *   вылетают наружу со скоростью, соответствующей скорости их входа (разрывая связи).
 * - При отпускании пальца свет мягко схлопывается в новую точку, которая сразу же
 *   начинает летать и соединяться со всеми остальными.
 */
@Composable
fun ConstellationNetworkBackground(
    modifier: Modifier = Modifier,
    logoCollider: LogoColliderState? = null,
    onLogoImpact: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dotColor = MaterialTheme.colorScheme.onBackground
    val glowAccent = MaterialTheme.colorScheme.primary

    val connectDistPx = with(density) { 122.dp.toPx() }
    val glowRadiusPx = with(density) { 96.dp.toPx() }
    val cutRadiusPx = with(density) { 32.dp.toPx() }
    val strokeWidthPx = with(density) { 1.dp.toPx() }
    val minRadiusPx = with(density) { 2.0.dp.toPx() }
    val maxRadiusPx = with(density) { 3.5.dp.toPx() }
    val minBaseSpeedPx = with(density) { 16.dp.toPx() }
    val maxBaseSpeedPx = with(density) { 38.dp.toPx() }
    val maxScatterSpeedPx = with(density) { 420.dp.toPx() }
    val minLaunchSpeedPx = with(density) { 145.dp.toPx() }

    val nodes = remember { mutableListOf<ConstellationNode>() }
    val activePointers = remember { mutableMapOf<PointerId, ActiveGlowPointer>() }
    val collapsingGlows = remember { mutableListOf<CollapsingGlow>() }
    // Карта временно разорванных пар (ключ (i shl 20) or j -> время окончания разрыва в секундах)
    val severedPairs = remember { HashMap<Long, Float>() }
    var baseNodeCap by remember { mutableStateOf(64) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val clockState = remember { floatArrayOf(0f) }

    fun spawnRandomNode(
        width: Int,
        height: Int,
        rng: Random,
    ): ConstellationNode {
        val angle = rng.nextFloat() * (2f * PI.toFloat())
        val speed = minBaseSpeedPx + rng.nextFloat() * (maxBaseSpeedPx - minBaseSpeedPx)
        return ConstellationNode(
            x = rng.nextFloat() * width,
            y = rng.nextFloat() * height,
            vx = cos(angle) * speed,
            vy = sin(angle) * speed,
            baseSpeed = speed,
            radius = minRadiusPx + rng.nextFloat() * (maxRadiusPx - minRadiusPx),
            baseAlpha = 0.36f + rng.nextFloat() * 0.42f,
        )
    }

    fun seedNodes(width: Int, height: Int) {
        nodes.clear()
        severedPairs.clear()
        collapsingGlows.clear()
        if (width <= 0 || height <= 0) return
        val areaDp = (width / density.density) * (height / density.density)
        // Повышенная кучность точек для более живого созвездия
        val count = (areaDp / 4800f).toInt().coerceIn(48, 76)
        baseNodeCap = count + 12
        val rng = Random(System.nanoTime())
        val col = logoCollider
        repeat(count) {
            var node = spawnRandomNode(width, height, rng)
            if (col != null && col.isActive) {
                var attempts = 0
                while (attempts < 8 && isInsideLogoCollider(node.x, node.y, node.radius + 10f, col)) {
                    node = spawnRandomNode(width, height, rng)
                    attempts++
                }
            }
            nodes.add(node)
        }
    }

    LaunchedEffect(lifecycleOwner, fieldSize) {
        if (fieldSize.width <= 0 || fieldSize.height <= 0) return@LaunchedEffect
        if (nodes.isEmpty()) {
            seedNodes(fieldSize.width, fieldSize.height)
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var prevLogoX = logoCollider?.centerX ?: 0f
            var prevLogoY = logoCollider?.centerY ?: 0f
            var lastImpactCallbackSec = -10f
            val rng = Random(System.nanoTime())
            while (true) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) {
                        0.016f
                    } else {
                        ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    }
                    lastNanos = nanos
                    val nowSec = clockState[0] + dt
                    clockState[0] = nowSec

                    val w = fieldSize.width.toFloat()
                    val h = fieldSize.height.toFloat()
                    val pad = 18f

                    // Вычисляем плавную скорость логотипа для передачи импульса при ударе
                    val col = logoCollider
                    if (col != null && col.isActive) {
                        val instVx = (col.centerX - prevLogoX) / dt
                        val instVy = (col.centerY - prevLogoY) / dt
                        col.vx = col.vx * 0.55f + instVx.coerceIn(-1200f, 1200f) * 0.45f
                        col.vy = col.vy * 0.55f + instVy.coerceIn(-1200f, 1200f) * 0.45f
                        prevLogoX = col.centerX
                        prevLogoY = col.centerY
                    }

                    if (severedPairs.isNotEmpty()) {
                        val it = severedPairs.entries.iterator()
                        while (it.hasNext()) {
                            if (it.next().value <= nowSec) it.remove()
                        }
                    }

                    // 1. Обновляем активные свечения под пальцами и разрываем пересечённые связи
                    if (activePointers.isNotEmpty()) {
                        for (glow in activePointers.values) {
                            glow.intensity = (glow.intensity + dt * 6.5f).coerceAtMost(1f)
                            val moveX = glow.x - glow.prevX
                            val moveY = glow.y - glow.prevY
                            val instVx = moveX / dt
                            val instVy = moveY / dt
                            glow.smoothedVx = glow.smoothedVx * 0.72f + instVx * 0.28f
                            glow.smoothedVy = glow.smoothedVy * 0.72f + instVy * 0.28f

                            val px = glow.x
                            val py = glow.y

                            // Разрыв линий, по которым прошёл палец
                            val n = nodes.size
                            for (i in 0 until n) {
                                val a = nodes[i]
                                for (j in i + 1 until n) {
                                    val b = nodes[j]
                                    val abx = b.x - a.x
                                    val aby = b.y - a.y
                                    val abDistSq = abx * abx + aby * aby
                                    if (abDistSq > connectDistPx * connectDistPx) continue

                                    if (pointToSegmentDistance(px, py, a.x, a.y, b.x, b.y) <= cutRadiusPx) {
                                        val key = (i.toLong() shl 20) or j.toLong()
                                        severedPairs[key] = nowSec + 1.45f
                                    }
                                }
                            }

                            glow.prevX = glow.x
                            glow.prevY = glow.y
                        }
                    }

                    // 2. Физика каждой точки:
                    //    при входе в свет -> вязко «угрузает» (тормозит почти до нуля),
                    //    затем -> плавно, но сильно ускоряется наружу со скоростью входа!
                    val sinkDuration = 0.24f
                    val launchDuration = 0.34f
                    for (i in 0 until nodes.size) {
                        val node = nodes[i]
                        if (node.glowCooldown > 0f) {
                            node.glowCooldown = (node.glowCooldown - dt).coerceAtLeast(0f)
                        }

                        var nearestGlow: ActiveGlowPointer? = null
                        var nearestDist = Float.MAX_VALUE
                        if (activePointers.isNotEmpty()) {
                            for (glow in activePointers.values) {
                                val d = hypot(node.x - glow.x, node.y - glow.y)
                                if (d < nearestDist) {
                                    nearestDist = d
                                    nearestGlow = glow
                                }
                            }
                        }

                        val insideGlow = nearestGlow != null && nearestDist < glowRadiusPx

                        when (node.glowPhase) {
                            PHASE_FREE -> {
                                if (insideGlow && node.glowCooldown <= 0f && nearestGlow != null) {
                                    val curSpeed = hypot(node.vx, node.vy)
                                    val fingerSpeed = hypot(nearestGlow.smoothedVx, nearestGlow.smoothedVy)
                                    // Запоминаем скорость, с которой точка «влетела» в свет
                                    // (учитывая и собственную скорость точки, и наезд пальцем на неё)
                                    node.entrySpeed = maxOf(
                                        curSpeed,
                                        fingerSpeed * 0.52f,
                                        node.baseSpeed * 1.4f,
                                    ).coerceIn(minLaunchSpeedPx * 0.72f, maxScatterSpeedPx)

                                    val dx = node.x - nearestGlow.x
                                    val dy = node.y - nearestGlow.y
                                    val len = hypot(dx, dy)
                                    if (len > 0.001f) {
                                        node.launchDirX = dx / len
                                        node.launchDirY = dy / len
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
                                // Вязкое торможение — точка будто угрузает в мягкий свет
                                val damping = (1f - 10.5f * dt).coerceAtLeast(0.55f)
                                node.vx *= damping
                                node.vy *= damping

                                if (nearestGlow != null) {
                                    val dx = nearestGlow.x - node.x
                                    val dy = nearestGlow.y - node.y
                                    val dist = hypot(dx, dy).coerceAtLeast(1f)
                                    // Лёгкое мягкое притяжение к центру света во время угрузания
                                    if (dist > glowRadiusPx * 0.14f) {
                                        val pull = 120f * dt
                                        node.vx += (dx / dist) * pull
                                        node.vy += (dy / dist) * pull
                                    }
                                    // Обновляем вектор вылета строго наружу от актуального положения пальца
                                    val outX = node.x - nearestGlow.x
                                    val outY = node.y - nearestGlow.y
                                    val outLen = hypot(outX, outY)
                                    if (outLen > 0.001f) {
                                        node.launchDirX = outX / outLen
                                        node.launchDirY = outY / outLen
                                    }
                                    // Если палец ушёл раньше времени — всё равно запускаем наружу
                                    if (nearestDist > glowRadiusPx * 1.18f || node.glowTimer >= sinkDuration) {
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
                                // Плавная, но мощная кривая разгона (ease-in -> уверенный выброс)
                                val accelCurve = p * p * (3f - 2f * p)
                                val targetLaunchSpeed = (node.entrySpeed * 1.38f)
                                    .coerceIn(minLaunchSpeedPx, maxScatterSpeedPx)
                                val desiredSpeed = targetLaunchSpeed * (0.20f + 0.92f * accelCurve)

                                // Если палец рядом, слегка корректируем направление строго от него
                                if (nearestGlow != null && nearestDist < glowRadiusPx * 1.25f) {
                                    val ox = node.x - nearestGlow.x
                                    val oy = node.y - nearestGlow.y
                                    val olen = hypot(ox, oy)
                                    if (olen > 0.001f) {
                                        node.launchDirX = node.launchDirX * 0.72f + (ox / olen) * 0.28f
                                        node.launchDirY = node.launchDirY * 0.72f + (oy / olen) * 0.28f
                                        val nl = hypot(node.launchDirX, node.launchDirY).coerceAtLeast(1f)
                                        node.launchDirX /= nl
                                        node.launchDirY /= nl
                                    }
                                }

                                val blend = (11.5f * dt).coerceAtMost(1f)
                                val tvx = node.launchDirX * desiredSpeed
                                val tvy = node.launchDirY * desiredSpeed
                                node.vx += (tvx - node.vx) * blend
                                node.vy += (tvy - node.vy) * blend
                                node.energy = 1f

                                // Разрываем связи у вылетающей точки
                                val myIdx = i
                                for (j in 0 until nodes.size) {
                                    if (j == myIdx) continue
                                    val a = minOf(myIdx, j)
                                    val b = maxOf(myIdx, j)
                                    val dx = nodes[j].x - node.x
                                    val dy = nodes[j].y - node.y
                                    if (dx * dx + dy * dy < connectDistPx * connectDistPx) {
                                        severedPairs[(a.toLong() shl 20) or b.toLong()] = nowSec + 0.9f
                                    }
                                }

                                if (node.glowTimer >= launchDuration) {
                                    node.glowPhase = PHASE_FREE
                                    node.glowCooldown = 0.55f
                                }
                            }
                        }

                        // Смещение и мягкий отскок от границ экрана
                        node.x += node.vx * dt
                        node.y += node.vy * dt

                        // Физическое столкновение с логотипом (ориентированный скруглённый прямоугольник)
                        if (col != null && col.isActive) {
                            val hit = resolveLogoCollision(
                                node = node,
                                col = col,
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

                        // В свободном полёте постепенно возвращаем скорость к спокойной
                        if (node.glowPhase == PHASE_FREE) {
                            val speed = hypot(node.vx, node.vy)
                            if (speed > node.baseSpeed) {
                                val blend = (1f - 1.55f * dt).coerceAtLeast(0.86f)
                                val target = node.baseSpeed + (speed - node.baseSpeed) * blend
                                val scale = target / speed
                                node.vx *= scale
                                node.vy *= scale
                            } else if (speed < node.baseSpeed * 0.72f && speed > 0.01f) {
                                val scale = (speed + (node.baseSpeed - speed) * 0.045f) / speed
                                node.vx *= scale
                                node.vy *= scale
                            }
                            if (node.energy > 0f) {
                                node.energy = (node.energy - dt * 1.25f).coerceAtLeast(0f)
                            }
                        }
                    }

                    // 3. Обновляем гаснущие свечения после отпускания:
                    //    они плавно сжимаются в точку и превращаются в полноценный летающий узел
                    if (collapsingGlows.isNotEmpty()) {
                        val it = collapsingGlows.iterator()
                        while (it.hasNext()) {
                            val cg = it.next()
                            cg.progress += dt / 0.58f
                            // Лёгкая инерция при сжатии
                            val inertia = (1f - cg.progress).coerceIn(0f, 1f)
                            cg.x += cg.releaseVx * dt * 0.22f * inertia
                            cg.y += cg.releaseVy * dt * 0.22f * inertia

                            if (cg.progress >= 1f) {
                                it.remove()
                                val releaseSpeed = hypot(cg.releaseVx, cg.releaseVy)
                                val speed = if (releaseSpeed > minBaseSpeedPx * 0.6f) {
                                    releaseSpeed.coerceIn(minBaseSpeedPx, maxBaseSpeedPx * 1.6f)
                                } else {
                                    minBaseSpeedPx + rng.nextFloat() * (maxBaseSpeedPx - minBaseSpeedPx)
                                }
                                val dirX: Float
                                val dirY: Float
                                if (releaseSpeed > 6f) {
                                    dirX = cg.releaseVx / releaseSpeed
                                    dirY = cg.releaseVy / releaseSpeed
                                } else {
                                    val ang = rng.nextFloat() * (2f * PI.toFloat())
                                    dirX = cos(ang)
                                    dirY = sin(ang)
                                }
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
                                )
                                nodes.add(newNode)
                                // Ограничиваем общее число узлов, чтобы не перегружать кадр при сотнях тапов
                                if (nodes.size > baseNodeCap) {
                                    nodes.removeAt(0)
                                }
                            }
                        }
                    }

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
                    seedNodes(size.width, size.height)
                }
            }
            // Initial-проход без consume(): логотип и кнопки сохраняют 100% отклика,
            // а мягкое свечение мгновенно появляется под пальцем.
            .pointerInput(Unit) {
                val rng = Random(System.nanoTime())
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        for (change in event.changes) {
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
                                    // При отпускании свет мягко сжимается в новую летающую точку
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

            val nowSec = clockState[0]
            val maxDistSq = connectDistPx * connectDistPx
            val n = nodes.size

            // Тонкие линии между близкими точками
            for (i in 0 until n) {
                val a = nodes[i]
                for (j in i + 1 until n) {
                    val b = nodes[j]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val distSq = dx * dx + dy * dy
                    if (distSq >= maxDistSq) continue

                    val key = (i.toLong() shl 20) or j.toLong()
                    val severedUntil = severedPairs[key]
                    if (severedUntil != null && severedUntil > nowSec) continue

                    val dist = sqrt(distSq)
                    val closeness = 1f - dist / connectDistPx
                    val lineAlpha = (closeness * closeness * 0.34f).coerceIn(0f, 0.36f)
                    if (lineAlpha < 0.015f) continue

                    drawLine(
                        color = dotColor.copy(alpha = lineAlpha),
                        start = Offset(a.x, a.y),
                        end = Offset(b.x, b.y),
                        strokeWidth = strokeWidthPx * (0.7f + 0.45f * closeness),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Мягкое свечение под удерживаемыми пальцами
            for (glow in activePointers.values) {
                val center = Offset(glow.x, glow.y)
                val r = glowRadiusPx * (0.78f + 0.22f * glow.intensity)
                val a = glow.intensity
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to dotColor.copy(alpha = 0.26f * a),
                        0.28f to glowAccent.copy(alpha = 0.16f * a),
                        0.62f to glowAccent.copy(alpha = 0.055f * a),
                        1.00f to Color.Transparent,
                        center = center,
                        radius = r,
                    ),
                    radius = r,
                    center = center,
                )
            }

            // Гаснущие свечения, которые плавно сжимаются в новые точки
            for (cg in collapsingGlows) {
                val t = cg.progress.coerceIn(0f, 1f)
                val ease = 1f - (1f - t) * (1f - t) * (1f - t)
                val center = Offset(cg.x, cg.y)
                val haloRadius = (glowRadiusPx * (1f - ease) + cg.targetRadius * 1.4f).coerceAtLeast(cg.targetRadius)
                val haloAlpha = (1f - ease) * 0.24f
                if (haloAlpha > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.00f to dotColor.copy(alpha = haloAlpha),
                            0.45f to glowAccent.copy(alpha = haloAlpha * 0.55f),
                            1.00f to Color.Transparent,
                            center = center,
                            radius = haloRadius,
                        ),
                        radius = haloRadius,
                        center = center,
                    )
                }
                // Проявляющееся ядро — будущая летающая точка
                val coreRadius = cg.targetRadius * (1.85f - 0.85f * ease)
                val coreAlpha = (0.35f + (cg.baseAlpha + 0.25f - 0.35f) * ease).coerceIn(0f, 0.92f)
                drawCircle(
                    color = dotColor.copy(alpha = coreAlpha),
                    radius = coreRadius,
                    center = center,
                )
            }

            // Сами летающие точки
            for (i in 0 until n) {
                val node = nodes[i]
                val alpha = (node.baseAlpha + node.energy * 0.36f).coerceIn(0f, 0.95f)
                val r = node.radius * (1f + node.energy * 0.42f)
                if (node.energy > 0.12f) {
                    val softR = r * (2.2f + node.energy * 0.8f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.00f to dotColor.copy(alpha = 0.20f * node.energy),
                            1.00f to Color.Transparent,
                            center = Offset(node.x, node.y),
                            radius = softR,
                        ),
                        radius = softR,
                        center = Offset(node.x, node.y),
                    )
                }
                drawCircle(
                    color = dotColor.copy(alpha = alpha),
                    radius = r,
                    center = Offset(node.x, node.y),
                )
            }
        }
    }
}

private fun pointToSegmentDistance(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
): Float {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq < 0.0001f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val projX = ax + t * abx
    val projY = ay + t * aby
    return hypot(px - projX, py - projY)
}

private fun isInsideLogoCollider(
    px: Float,
    py: Float,
    margin: Float,
    col: LogoColliderState,
): Boolean {
    val dx = px - col.centerX
    val dy = py - col.centerY
    val rad = -col.rotationDeg * (PI.toFloat() / 180f)
    val c = cos(rad)
    val s = sin(rad)
    val lx = dx * c - dy * s
    val ly = dx * s + dy * c
    val cornerR = (minOf(col.halfWidth, col.halfHeight) * 0.58f).coerceAtLeast(1f)
    val innerW = (col.halfWidth - cornerR).coerceAtLeast(0f)
    val innerH = (col.halfHeight - cornerR).coerceAtLeast(0f)
    val qx = abs(lx) - innerW
    val qy = abs(ly) - innerH
    val outX = maxOf(qx, 0f)
    val outY = maxOf(qy, 0f)
    val sdf = hypot(outX, outY) + minOf(maxOf(qx, qy), 0f) - cornerR
    return sdf < margin
}

private fun resolveLogoCollision(
    node: ConstellationNode,
    col: LogoColliderState,
    maxSpeed: Float,
): Boolean {
    val rad = -col.rotationDeg * (PI.toFloat() / 180f)
    val c = cos(rad)
    val s = sin(rad)

    val relX = node.x - col.centerX
    val relY = node.y - col.centerY
    // Переводим точку в локальную систему координат повёрнутого логотипа
    val lx = relX * c - relY * s
    val ly = relX * s + relY * c

    val cornerR = (minOf(col.halfWidth, col.halfHeight) * 0.58f).coerceAtLeast(1f)
    val innerW = (col.halfWidth - cornerR).coerceAtLeast(0f)
    val innerH = (col.halfHeight - cornerR).coerceAtLeast(0f)

    val clampedX = lx.coerceIn(-innerW, innerW)
    val clampedY = ly.coerceIn(-innerH, innerH)
    val dx = lx - clampedX
    val dy = ly - clampedY
    val dist = hypot(dx, dy)
    val hitRadius = cornerR + node.radius

    if (dist >= hitRadius) return false

    // Находим точную нормаль выхода в локальном пространстве
    val localNx: Float
    val localNy: Float
    val penetration: Float
    if (dist > 0.001f) {
        localNx = dx / dist
        localNy = dy / dist
        penetration = hitRadius - dist
    } else {
        // Если точка оказалась глубоко внутри (быстрый драг логотипа) — выталкиваем к ближайшему краю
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

    // Поворачиваем нормаль обратно в мировые координаты экрана
    val nx = localNx * c + localNy * s
    val ny = -localNx * s + localNy * c

    // Выталкиваем точку наружу за границу логотипа
    node.x += nx * (penetration + 0.8f)
    node.y += ny * (penetration + 0.8f)

    // Отражение скорости относительно движущегося логотипа + передача импульса
    val rvx = node.vx - col.vx
    val rvy = node.vy - col.vy
    val vAlongNormal = rvx * nx + rvy * ny
    var hardImpact = false
    if (vAlongNormal < 0f) {
        val restitution = 0.86f
        val j = -(1f + restitution) * vAlongNormal
        node.vx += nx * j
        node.vy += ny * j
        // Лёгкий сдвиг вдоль движения логотипа
        node.vx += col.vx * 0.14f
        node.vy += col.vy * 0.14f

        val impactStrength = abs(vAlongNormal)
        if (impactStrength > 65f) {
            hardImpact = true
            node.energy = maxOf(node.energy, (impactStrength / 260f).coerceIn(0.45f, 0.95f))
        } else {
            node.energy = maxOf(node.energy, 0.35f)
        }
    } else {
        // Если логотип просто "подтолкнул" точку
        node.vx += nx * 18f + col.vx * 0.25f
        node.vy += ny * 18f + col.vy * 0.25f
    }

    // Обновляем направление вылета, если точка отлетела от света прямо в логотип
    val speed = hypot(node.vx, node.vy)
    if (speed > maxSpeed) {
        val k = maxSpeed / speed
        node.vx *= k
        node.vy *= k
    }
    if (node.glowPhase == PHASE_LAUNCHING && speed > 0.01f) {
        val inv = 1f / speed
        node.launchDirX = node.vx * inv
        node.launchDirY = node.vy * inv
    }
    return hardImpact
}
