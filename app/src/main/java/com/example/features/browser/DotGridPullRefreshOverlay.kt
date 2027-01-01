package com.example.features.browser

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Иммерсивное монохромное обновление страницы единой непрерывной жидкой субстанцией:
 * - Ни одна капля не появляется из пустоты и не исчезает мгновенно.
 * - Одна и та же группа капель (верхняя мениск-база, 3 основные капли и 2 боковые)
 *   вытягивается из верхнего края, плавно морфирует в орбитальный цикл загрузки и
 *   точно так же втягивается обратно в верхний край при завершении или отпускании.
 */
@Composable
fun DotGridPullRefreshOverlay(
    pullFraction: Float,
    isRefreshing: Boolean,
    accentColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val animMode = LocalEffectiveAnimationMode.current
    val smoothPull = remember { Animatable(0f) }
    val refreshMorph = remember { Animatable(0f) }
    val readyRipple = remember { Animatable(0f) }
    val bridgePath = remember { Path() }

    LaunchedEffect(pullFraction, isRefreshing, animMode) {
        val targetPull = if (isRefreshing) 0f else pullFraction.coerceIn(0f, 1.35f)
        if (animMode == AnimationMode.OFF) {
            smoothPull.snapTo(targetPull)
        } else if (targetPull > smoothPull.value && !isRefreshing) {
            // При натяжении пальцем следуем мгновенно, без отставания
            smoothPull.snapTo(targetPull)
        } else {
            // При отпускании плавно втягиваем субстанцию обратно в верхний край
            smoothPull.animateTo(
                targetValue = targetPull,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
            )
        }
    }

    LaunchedEffect(isRefreshing, animMode) {
        val target = if (isRefreshing) 1f else 0f
        if (animMode == AnimationMode.OFF) {
            refreshMorph.snapTo(target)
        } else {
            refreshMorph.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 240f),
            )
        }
    }

    val reachedThreshold = pullFraction >= 1f && !isRefreshing
    LaunchedEffect(reachedThreshold, animMode) {
        if (reachedThreshold && animMode != AnimationMode.OFF) {
            readyRipple.snapTo(0f)
            readyRipple.animateTo(1f, tween(durationMillis = 480))
        } else if (!reachedThreshold) {
            readyRipple.snapTo(0f)
        }
    }

    val shouldAnimatePhase = (isRefreshing || refreshMorph.value > 0.02f) && animMode != AnimationMode.OFF
    val phase = if (shouldAnimatePhase) {
        val infinite = rememberInfiniteTransition(label = "liquid_refresh_phase")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (animMode == AnimationMode.CALM) 2400 else 1550,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "liquid_refresh_angle",
        )
        p
    } else {
        0f
    }

    val pVal = smoothPull.value.coerceIn(0f, 1.35f)
    val mVal = refreshMorph.value.coerceIn(0f, 1.12f)
    val visibility = maxOf(pVal.coerceIn(0f, 1f), mVal.coerceIn(0f, 1f))
    // Когда субстанция полностью втянулась в верхний край — не рисуем ни одного пикселя (0% нагрузки)
    if (visibility <= 0.004f) return

    val ink = accentColor
    val softInk = dotColor

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp),
    ) {
        val cx = size.width * 0.5f
        val maxPullY = size.height * 0.64f
        val densityScale = (density / 2.6f).coerceIn(0.85f, 1.35f)
        val morph = mVal.coerceIn(0f, 1f)
        val invMorph = 1f - morph

        val t = pVal.coerceIn(0f, 1f)
        val over = (pVal - 1f).coerceAtLeast(0f)
        val easedPull = t * t * (3f - 2f * t)

        // Общие координаты фазы вытягивания (все 6 капель начинаются ВНУТРИ верхнего края)
        val pullMainR = (11f + 12f * easedPull + over * 2.5f) * densityScale * easedPull
        val pullDropY = -pullMainR * 0.9f + (size.height * 0.16f + maxPullY * (easedPull * 0.80f + over * 0.22f)) * easedPull
        val wingSpread = pullMainR * (0.4f + 2.15f * easedPull + over * 1.1f)
        val pullWingY = -pullMainR * 0.5f + pullDropY * (0.40f + 0.20f * easedPull)
        val pullWingR = pullMainR * (0.44f + 0.14f * sin(t * PI).toFloat())

        val pullP1 = Offset(cx, pullDropY)
        val pullP2 = Offset(cx - wingSpread, pullWingY)
        val pullP3 = Offset(cx + wingSpread, pullWingY)
        val pullFlankSpread = wingSpread * 1.35f
        val pullFlankY = (pullWingY * 0.45f).coerceAtLeast(-pullMainR * 0.5f)
        val pullFlankR = pullMainR * 0.28f * easedPull
        val pullLeftFlank = Offset(cx - pullFlankSpread, pullFlankY)
        val pullRightFlank = Offset(cx + pullFlankSpread, pullFlankY)

        // Общие координаты фазы орбитального обновления (та же самая группа капель!)
        val refreshBaseY = -14f * densityScale * invMorph + size.height * 0.40f * morph
        val refreshMainR = (11.5f + 1.8f * sin(phase * 2f)) * densityScale * morph
        val orbitAmp = 42f * densityScale * morph
        val ang1 = phase
        val ang2 = phase + (2f * PI.toFloat() / 3f)
        val ang3 = phase + (4f * PI.toFloat() / 3f)
        val orbP1 = Offset(cx + sin(ang1) * orbitAmp, refreshBaseY + cos(ang1 * 2f) * (8f * densityScale))
        val orbP2 = Offset(cx + sin(ang2) * orbitAmp, refreshBaseY + cos(ang2 * 2f) * (8f * densityScale))
        val orbP3 = Offset(cx + sin(ang3) * orbitAmp, refreshBaseY + cos(ang3 * 2f) * (8f * densityScale))
        val orbR1 = refreshMainR * (0.95f + 0.20f * cos(ang1))
        val orbR2 = refreshMainR * (0.95f + 0.20f * cos(ang2))
        val orbR3 = refreshMainR * (0.95f + 0.20f * cos(ang3))
        val orbFlankDist = orbitAmp * 1.88f
        val orbFlankWave = sin(phase * 1.5f) * (6f * densityScale)
        val orbFlankR = refreshMainR * 0.40f
        val orbLeftFlank = Offset(cx - orbFlankDist, refreshBaseY + orbFlankWave)
        val orbRightFlank = Offset(cx + orbFlankDist, refreshBaseY - orbFlankWave)

        // Плавная интерполяция ОДНИХ И ТЕХ ЖЕ капель между вытягиванием и орбитальной загрузкой
        val p1 = lerpOffset(pullP1, orbP1, morph)
        val p2 = lerpOffset(pullP2, orbP2, morph)
        val p3 = lerpOffset(pullP3, orbP3, morph)
        val r1 = (pullMainR * invMorph + orbR1 * morph).coerceAtLeast(0f)
        val r2 = (pullWingR * invMorph + orbR2 * morph).coerceAtLeast(0f)
        val r3 = (pullWingR * invMorph + orbR3 * morph).coerceAtLeast(0f)
        val leftFlank = lerpOffset(pullLeftFlank, orbLeftFlank, morph)
        val rightFlank = lerpOffset(pullRightFlank, orbRightFlank, morph)
        val flankR = (pullFlankR * invMorph + orbFlankR * morph).coerceAtLeast(0f)

        // Верхняя капля-шейка в краю экрана, из которой всё вытекает и куда всё втягивается
        val anchorR = (maxOf(r1, 8f * densityScale * visibility) * (0.92f - 0.35f * visibility)).coerceAtLeast(0f)
        val anchorCenter = Offset(cx, -anchorR * 0.35f)

        val mainAlpha = (visibility * 0.94f).coerceIn(0f, 0.95f)
        val softAlpha = (visibility * (0.48f + 0.28f * invMorph)).coerceIn(0f, 0.85f)
        val blobColor = ink.copy(alpha = mainAlpha)
        val sideColor = if (morph > 0.5f) {
            softInk.copy(alpha = (0.42f * visibility).coerceIn(0f, 0.7f))
        } else {
            softInk.copy(alpha = softAlpha)
        }

        // Мягкое дыхание ауры только при активном цикле загрузки
        if (morph > 0.04f) {
            val auraCenter = Offset(cx, refreshBaseY)
            drawCircle(
                color = ink.copy(alpha = (0.08f + 0.05f * (0.5f + 0.5f * sin(phase))) * morph),
                radius = orbitAmp * 1.45f + refreshMainR * 0.8f,
                center = auraCenter,
            )
            val normPhase = phase / (PI.toFloat() * 2f)
            drawCircle(
                color = ink.copy(alpha = 0.16f * (1f - normPhase) * morph),
                radius = refreshMainR * (1.2f + normPhase * 2.5f),
                center = auraCenter,
                style = Stroke(width = 2.2f),
            )
        }

        // Непрерывные вязкие метабол-перемычки (alpha плавно растёт от 0f)
        if (anchorR > 0.4f && r1 > 0.4f) {
            drawMetaballBridge(
                path = bridgePath,
                a = anchorCenter,
                ra = anchorR,
                b = p1,
                rb = r1,
                color = ink.copy(alpha = mainAlpha * (1f - morph * 0.65f)),
            )
        }
        drawMetaballBridge(path = bridgePath, a = p1, ra = r1, b = p2, rb = r2, color = blobColor)
        drawMetaballBridge(path = bridgePath, a = p2, ra = r2, b = p3, rb = r3, color = blobColor)
        drawMetaballBridge(path = bridgePath, a = p3, ra = r3, b = p1, rb = r1, color = blobColor)
        if (flankR > 0.4f) {
            drawMetaballBridge(path = bridgePath, a = leftFlank, ra = flankR, b = p2, rb = r2 * 0.82f, color = sideColor)
            drawMetaballBridge(path = bridgePath, a = rightFlank, ra = flankR, b = p3, rb = r3 * 0.82f, color = sideColor)
            drawCircle(color = sideColor, radius = flankR, center = leftFlank)
            drawCircle(color = sideColor, radius = flankR, center = rightFlank)
        }

        if (r2 > 0.4f) drawCircle(color = blobColor, radius = r2, center = p2)
        if (r3 > 0.4f) drawCircle(color = blobColor, radius = r3, center = p3)
        if (r1 > 0.4f) {
            drawCircle(color = blobColor, radius = r1, center = p1)
            if (invMorph > 0.05f) {
                drawCircle(
                    color = softInk.copy(alpha = 0.22f * visibility * invMorph),
                    radius = r1 * 0.34f,
                    center = Offset(p1.x - r1 * 0.22f, p1.y - r1 * 0.22f),
                )
            }
        }

        // Кольцо готовности при пересечении порога натяжения
        val rippleP = readyRipple.value
        if (rippleP > 0.01f && rippleP < 0.99f && r1 > 0.5f) {
            drawCircle(
                color = ink.copy(alpha = (1f - rippleP) * 0.42f * invMorph),
                radius = r1 * (1.15f + rippleP * 2.8f),
                center = p1,
                style = Stroke(width = 2.6f * (1f - rippleP * 0.6f)),
            )
        }
        if (pVal >= 1f && invMorph > 0.1f) {
            drawCircle(
                color = ink.copy(alpha = 0.24f * invMorph),
                radius = r1 * (1.45f + over * 0.8f),
                center = p1,
                style = Stroke(width = 2f),
            )
        }
    }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/**
 * Рисует органическую метабол-перемычку между двумя каплями.
 * Прозрачность и толщина шейки плавно затухают к 0 при расхождении (без резкого обрыва).
 */
private fun DrawScope.drawMetaballBridge(
    path: Path,
    a: Offset,
    ra: Float,
    b: Offset,
    rb: Float,
    color: Color,
) {
    if (ra <= 0.4f || rb <= 0.4f || color.alpha <= 0.004f) return
    val dx = b.x - a.x
    val dy = b.y - a.y
    val dist = sqrt(dx * dx + dy * dy)
    val maxDist = (ra + rb) * 3.6f
    if (dist <= 0.5f || dist >= maxDist || dist <= abs(ra - rb) * 0.45f) return

    val proximity = (1f - dist / maxDist).coerceIn(0f, 1f)
    val smoothProx = proximity * proximity * (3f - 2f * proximity)
    val angle = atan2(dy, dx)
    val perpX = -sin(angle)
    val perpY = cos(angle)

    val a1 = Offset(a.x + perpX * ra * 0.86f, a.y + perpY * ra * 0.86f)
    val a2 = Offset(a.x - perpX * ra * 0.86f, a.y - perpY * ra * 0.86f)
    val b1 = Offset(b.x + perpX * rb * 0.86f, b.y + perpY * rb * 0.86f)
    val b2 = Offset(b.x - perpX * rb * 0.86f, b.y - perpY * rb * 0.86f)

    val midX = (a.x + b.x) * 0.5f
    val midY = (a.y + b.y) * 0.5f
    val pinch = 0.05f + 0.72f * smoothProx
    val neckWidth = minOf(ra, rb) * pinch

    val c1 = Offset(midX + perpX * neckWidth, midY + perpY * neckWidth)
    val c2 = Offset(midX - perpX * neckWidth, midY - perpY * neckWidth)

    path.reset()
    path.moveTo(a1.x, a1.y)
    path.quadraticTo(c1.x, c1.y, b1.x, b1.y)
    path.lineTo(b2.x, b2.y)
    path.quadraticTo(c2.x, c2.y, a2.x, a2.y)
    path.close()
    drawPath(path = path, color = color.copy(alpha = (color.alpha * smoothProx).coerceIn(0f, 1f)))
}
