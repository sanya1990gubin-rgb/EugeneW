package com.example.core.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.RecentlyClosedTab
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Дефолтная переиспользуемая схема анимации «сетки точек с исчезающими связями»,
 * визуально повторяющая живую сеть созвездий главного экрана.
 *
 * По умолчанию содержит 6 узлов и 5 соединений: каждую секунду (при 5-секундном таймере)
 * ровно одна связь плавно распадается с кривой скорости [EwMotion.DotDecay].
 */
object ConstellationCountdownSchema {
    const val DEFAULT_DURATION_SECONDS: Int = 5
    const val DEFAULT_CONNECTION_COUNT: Int = 5

    @Immutable
    data class NormalizedNode(val x: Float, val y: Float, val phaseOffset: Float)

    /** 6 гармонично расставленных точек созвездия (нормализованные координаты 0..1). */
    val defaultNodes: List<NormalizedNode> = listOf(
        NormalizedNode(0.14f, 0.70f, 0.0f),
        NormalizedNode(0.32f, 0.24f, 1.1f),
        NormalizedNode(0.52f, 0.76f, 2.3f),
        NormalizedNode(0.68f, 0.22f, 3.4f),
        NormalizedNode(0.86f, 0.62f, 4.5f),
        NormalizedNode(0.49f, 0.44f, 5.2f),
    )

    /** 5 рёбер (пар индексов узлов), которые по очереди исчезают за 5 секунд. */
    val defaultEdges: List<Pair<Int, Int>> = listOf(
        0 to 1,
        1 to 5,
        5 to 2,
        5 to 3,
        3 to 4,
    )
}

/**
 * Переиспользуемый Canvas-индикатор созвездия с обратным отсчётом связей.
 * Подходит для баннеров отмены, тостов, уведомлений и любых 5-секундных (или N-секундных) таймеров.
 *
 * @param elapsedSeconds Прошедшее время в секундах (0f..totalSeconds). Каждую 1 сек пропадает 1 связь.
 * @param totalConnections Количество связей (по умолчанию 5).
 * @param totalSeconds Общая длительность (по умолчанию 5 секунд).
 */
@Composable
fun ConstellationCountdownIcon(
    elapsedSeconds: Float,
    modifier: Modifier = Modifier,
    totalConnections: Int = ConstellationCountdownSchema.DEFAULT_CONNECTION_COUNT,
    totalSeconds: Float = ConstellationCountdownSchema.DEFAULT_DURATION_SECONDS.toFloat(),
    nodeColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val safeEdges = ConstellationCountdownSchema.defaultEdges.take(totalConnections.coerceIn(1, 5))
    val nodes = ConstellationCountdownSchema.defaultNodes
    val secPerEdge = (totalSeconds / safeEdges.size.coerceAtLeast(1)).coerceAtLeast(0.1f)

    // Живое дыхание узлов по нелинейной волновой кривой
    val driftTransition = rememberInfiniteTransition(label = "constellation_countdown_drift")
    val driftPhase by driftTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = EwMotion.SmoothWave),
            repeatMode = RepeatMode.Restart,
        ),
        label = "drift_phase",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val driftAmpX = w * 0.025f
        val driftAmpY = h * 0.055f

        val positions = nodes.map { node ->
            val dx = cos(driftPhase + node.phaseOffset) * driftAmpX
            val dy = sin(driftPhase + node.phaseOffset * 1.15f) * driftAmpY
            Offset(
                x = (node.x * w + dx).coerceIn(3f, (w - 3f).coerceAtLeast(3f)),
                y = (node.y * h + dy).coerceIn(3f, (h - 3f).coerceAtLeast(3f)),
            )
        }

        // Интенсивность каждого узла зависит от того, остались ли у него живые связи
        val nodeActivity = FloatArray(nodes.size) { 0f }

        // Рёбра исчезают строго по одному за каждую секунду (с конца к началу для наглядного «угасания»)
        safeEdges.forEachIndexed { idx, (aIdx, bIdx) ->
            val reverseIdx = safeEdges.lastIndex - idx
            val fadeStartSec = reverseIdx * secPerEdge
            val rawGone = ((elapsedSeconds - fadeStartSec) / secPerEdge).coerceIn(0f, 1f)
            // Быстрый распад в конце секунды по кривой DotDecay, чтобы каждая секунда читалась чётко
            val easedGone = EwMotion.DotDecay.transform(((rawGone - 0.52f) / 0.48f).coerceIn(0f, 1f))
            val linkAlpha = (1f - easedGone).coerceIn(0f, 1f)

            if (linkAlpha > nodeActivity[aIdx]) nodeActivity[aIdx] = linkAlpha
            if (linkAlpha > nodeActivity[bIdx]) nodeActivity[bIdx] = linkAlpha

            if (linkAlpha > 0.02f) {
                val pA = positions[aIdx]
                val pB = positions[bIdx]
                // При исчезновении линия слегка разрывается от центра к точкам, как в созвездии главного экрана
                val gap = easedGone * 0.48f
                val mid = Offset((pA.x + pB.x) * 0.5f, (pA.y + pB.y) * 0.5f)
                val segColor = if (rawGone in 0.1f..0.95f) accentColor else nodeColor
                val strokeW = (1.35.dp.toPx() * (0.65f + 0.35f * linkAlpha))

                if (gap <= 0.02f) {
                    drawLine(
                        color = segColor.copy(alpha = 0.62f * linkAlpha),
                        start = pA,
                        end = pB,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                } else {
                    val endA = Offset(pA.x + (mid.x - pA.x) * (1f - gap * 2f), pA.y + (mid.y - pA.y) * (1f - gap * 2f))
                    val endB = Offset(pB.x + (mid.x - pB.x) * (1f - gap * 2f), pB.y + (mid.y - pB.y) * (1f - gap * 2f))
                    drawLine(
                        color = segColor.copy(alpha = 0.68f * linkAlpha),
                        start = pA,
                        end = endA,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = segColor.copy(alpha = 0.68f * linkAlpha),
                        start = pB,
                        end = endB,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Узлы (точки созвездия) с мягким ореолом у активных вершин
        positions.forEachIndexed { idx, pos ->
            val act = nodeActivity[idx]
            val r = (1.85.dp.toPx() + act * 0.95.dp.toPx())
            if (act > 0.25f) {
                val glowR = r * 2.5f
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to accentColor.copy(alpha = 0.28f * act),
                        1.0f to Color.Transparent,
                        center = pos,
                        radius = glowR,
                    ),
                    radius = glowR,
                    center = pos,
                )
            }
            drawCircle(
                color = nodeColor.copy(alpha = 0.26f + 0.68f * act),
                radius = r,
                center = pos,
            )
        }
    }
}

/**
 * Баннер отмены закрытия вкладки с живой 5-секундной сеткой точек (5 соединений).
 * Каждую секунду одна связь плавно растворяется.
 */
@Composable
fun UndoClosedTabBanner(
    closedTab: RecentlyClosedTab?,
    hapticsEnabled: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    var nowNanos by remember(closedTab?.token) { mutableLongStateOf(0L) }
    var startNanos by remember(closedTab?.token) { mutableLongStateOf(0L) }
    val totalSec = (closedTab?.durationSeconds ?: ConstellationCountdownSchema.DEFAULT_DURATION_SECONDS).toFloat()

    LaunchedEffect(closedTab?.token, lifecycleOwner) {
        if (closedTab == null) return@LaunchedEffect
        val totalNanos = (totalSec * 1_000_000_000f).toLong()
        startNanos = 0L
        nowNanos = 0L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                var finished = false
                withFrameNanos { frame ->
                    if (startNanos == 0L) startNanos = frame
                    nowNanos = frame
                    if (nowNanos - startNanos >= totalNanos) {
                        finished = true
                    }
                }
                if (finished) break
            }
        }
    }
    val elapsedSec = if (startNanos == 0L || nowNanos == 0L) {
        0f
    } else {
        ((nowNanos - startNanos) / 1_000_000_000f).coerceIn(0f, totalSec)
    }
    val remainingSecInt = ceil((totalSec - elapsedSec).coerceAtLeast(0f)).toInt()
    val shape = RoundedCornerShape(24.dp)
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.10f)

    AnimatedVisibility(
        visible = closedTab != null,
        enter = fadeIn(EwMotion.enterTween(220)) +
            slideInVertically(initialOffsetY = { it / 2 }, animationSpec = EwMotion.enterTween(280)) +
            scaleIn(initialScale = 0.92f, animationSpec = EwMotion.overshootTween(320)),
        exit = fadeOut(EwMotion.exitTween(170)) +
            slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = EwMotion.exitTween(190)) +
            scaleOut(targetScale = 0.94f, animationSpec = EwMotion.exitTween(170)),
        modifier = modifier,
    ) {
        if (closedTab != null) {
            val subtitle = if (closedTab.tab.isHome) {
                stringResource(R.string.home_tab_title)
            } else {
                closedTab.tab.displayDomain.ifBlank { closedTab.tab.title }
            }
            val undoInteraction = remember { MutableInteractionSource() }
            NaturalBlurSurface(
                shape = shape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = if (isDark) 0.90f else 0.94f,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.18f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.22f),
                    )
                    .border(1.dp, borderColor, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("undo_closed_tab_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConstellationCountdownIcon(
                        elapsedSeconds = elapsedSec,
                        totalConnections = ConstellationCountdownSchema.DEFAULT_CONNECTION_COUNT,
                        totalSeconds = totalSec,
                        modifier = Modifier
                            .width(46.dp)
                            .height(32.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.tab_closed_label),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AnimatedContent(
                                targetState = remainingSecInt,
                                transitionSpec = {
                                    (fadeIn(EwMotion.enterTween(160)) + slideInVertically(EwMotion.enterTween(180)) { it / 2 })
                                        .togetherWith(fadeOut(EwMotion.exitTween(120)) + slideOutVertically(EwMotion.exitTween(140)) { -it / 2 })
                                },
                                label = "undo_seconds_tick",
                            ) { sec ->
                                Text(
                                    text = "${sec}с",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(
                                interactionSource = undoInteraction,
                                indication = null,
                                onClick = {
                                    if (hapticsEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    onUndo()
                                },
                            )
                            .testTag("undo_closed_tab_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .ewPressScale(undoInteraction, pressedScale = 1.06f)
                                .height(36.dp)
                                .clip(EwShapes.Pill)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.undo_action),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
