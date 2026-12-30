package com.example.features.browser

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private class OfflineDot(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val baseRadius: Float,
)

/**
 * #9 Офлайн-экран «Живой браузер»:
 * - Сеть точек разорвана (пунктирные обрывки и рассыпанные узлы), реагирует на касание пальца.
 * - Как только интернет возвращается, связи плавно срастаются обратно, вспыхивает импульс,
 *   и страница автоматически перезагружается.
 */
@Composable
fun OfflineConstellationScreen(
    domain: String,
    isOnline: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val animMode = LocalEffectiveAnimationMode.current
    val dotColor = MaterialTheme.colorScheme.onBackground
    val accentColor = MaterialTheme.colorScheme.primary

    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    val dots = remember { ArrayList<OfflineDot>(28) }
    var touchPos by remember { mutableStateOf<Offset?>(null) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val healProgress = remember { Animatable(if (isOnline) 1f else 0f) }
    var autoRetrying by remember { mutableStateOf(false) }

    val connectDistPx = with(density) { 128.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f) }

    // При возврате интернета — сращиваем разорванные связи и сами перезагружаем страницу
    LaunchedEffect(isOnline) {
        if (isOnline) {
            autoRetrying = true
            if (animMode == AnimationMode.OFF) {
                healProgress.snapTo(1f)
                onRetry()
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                healProgress.animateTo(1f, tween(if (animMode == AnimationMode.CALM) 480 else 720))
                delay(180L)
                onRetry()
            }
        } else {
            autoRetrying = false
            healProgress.snapTo(0f)
        }
    }

    LaunchedEffect(lifecycleOwner, fieldSize, animMode) {
        if (fieldSize.width <= 0 || fieldSize.height <= 0) return@LaunchedEffect
        if (dots.isEmpty()) {
            val rng = Random(42L)
            repeat(24) {
                val ang = rng.nextFloat() * 6.28318f
                val spd = with(density) { (8f + rng.nextFloat() * 14f).dp.toPx() }
                dots.add(
                    OfflineDot(
                        x = rng.nextFloat() * fieldSize.width,
                        y = rng.nextFloat() * fieldSize.height,
                        vx = cos(ang) * spd,
                        vy = sin(ang) * spd,
                        baseRadius = with(density) { (2.4f + rng.nextFloat() * 2.2f).dp.toPx() },
                    ),
                )
            }
        }
        if (animMode == AnimationMode.OFF) return@LaunchedEffect

        val pullR = with(density) { 120.dp.toPx() }
        val pullRSq = pullR * pullR
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) * 1e-9f).coerceIn(0.002f, 0.05f)
                    lastNanos = nanos
                    val w = fieldSize.width.toFloat()
                    val h = fieldSize.height.toFloat()
                    val tp = touchPos

                    for (i in 0 until dots.size) {
                        val d = dots[i]
                        if (tp != null) {
                            val dx = d.x - tp.x
                            val dy = d.y - tp.y
                            val distSq = dx * dx + dy * dy
                            if (distSq < pullRSq && distSq > 4f) {
                                val dist = sqrt(distSq)
                                val f = (1f - dist / pullR) * 160f * dt
                                d.vx += (dx / dist) * f
                                d.vy += (dy / dist) * f
                            }
                        }
                        d.x += d.vx * dt
                        d.y += d.vy * dt
                        d.vx *= (1f - 0.55f * dt).coerceAtLeast(0.85f)
                        d.vy *= (1f - 0.55f * dt).coerceAtLeast(0.85f)
                        if (d.x < 12f) { d.x = 12f; d.vx = kotlin.math.abs(d.vx) + 12f }
                        if (d.x > w - 12f) { d.x = w - 12f; d.vx = -kotlin.math.abs(d.vx) - 12f }
                        if (d.y < 12f) { d.y = 12f; d.vy = kotlin.math.abs(d.vy) + 12f }
                        if (d.y > h - 12f) { d.y = h - 12f; d.vy = -kotlin.math.abs(d.vy) - 12f }
                    }
                    frameTick = nanos
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { fieldSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val active = ev.changes.firstOrNull { it.pressed }
                        touchPos = active?.position
                    }
                }
            }
            .testTag("offline_constellation_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            val heal = healProgress.value.coerceIn(0f, 1f)
            val maxDistSq = connectDistPx * connectDistPx
            val n = dots.size

            for (i in 0 until n) {
                val a = dots[i]
                for (j in i + 1 until n) {
                    val b = dots[j]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val dSq = dx * dx + dy * dy
                    if (dSq >= maxDistSq) continue
                    val dist = sqrt(dSq)
                    val closeness = 1f - dist / connectDistPx

                    if (heal > 0.05f) {
                        // Срастающиеся линии тянутся друг к другу с обоих концов
                        val reach = 0.5f * heal
                        val midAx = a.x + dx * reach
                        val midAy = a.y + dy * reach
                        val midBx = b.x - dx * reach
                        val midBy = b.y - dy * reach
                        val lineColor = if (heal > 0.72f) accentColor else dotColor
                        drawLine(
                            color = lineColor.copy(alpha = (0.16f + 0.42f * heal) * closeness),
                            start = Offset(a.x, a.y),
                            end = Offset(midAx, midAy),
                            strokeWidth = 2.2f + 1.4f * heal,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = lineColor.copy(alpha = (0.16f + 0.42f * heal) * closeness),
                            start = Offset(b.x, b.y),
                            end = Offset(midBx, midBy),
                            strokeWidth = 2.2f + 1.4f * heal,
                            cap = StrokeCap.Round,
                        )
                    } else {
                        // Оборванные пунктирные связи (оставляют зазор посередине)
                        val gapA = 0.30f
                        val gapB = 0.70f
                        drawLine(
                            color = dotColor.copy(alpha = 0.22f * closeness),
                            start = Offset(a.x, a.y),
                            end = Offset(a.x + dx * gapA, a.y + dy * gapA),
                            strokeWidth = 1.6f,
                            cap = StrokeCap.Round,
                            pathEffect = dashEffect,
                        )
                        drawLine(
                            color = dotColor.copy(alpha = 0.22f * closeness),
                            start = Offset(b.x, b.y),
                            end = Offset(a.x + dx * gapB, a.y + dy * gapB),
                            strokeWidth = 1.6f,
                            cap = StrokeCap.Round,
                            pathEffect = dashEffect,
                        )
                    }
                }
            }

            for (i in 0 until n) {
                val d = dots[i]
                drawCircle(
                    color = (if (heal > 0.7f) accentColor else dotColor).copy(alpha = 0.45f + 0.35f * heal),
                    radius = d.baseRadius * (1f + 0.25f * heal),
                    center = Offset(d.x, d.y),
                )
            }
        }

        NaturalBlurSurface(
            shape = EwShapes.Sheet,
            elevation = NaturalBlurElevation.Primary,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (autoRetrying || isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = if (autoRetrying || isOnline) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = if (autoRetrying || isOnline) "Связь восстановлена" else "Нет подключения",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (autoRetrying || isOnline) {
                        "Восстанавливаем связи и открываем страницу…"
                    } else {
                        "Коснитесь сети точек — когда интернет вернётся, связи срастутся сами."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (domain.isNotBlank()) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onRetry,
                    modifier = Modifier.testTag("offline_retry_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Повторить")
                }
            }
        }
    }
}
