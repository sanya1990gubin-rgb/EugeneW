package com.example.features.tutorial

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.features.home.DROPLET_MODE_BRIDGE
import com.example.features.home.computeDropletLinkMetrics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.TutorialStep
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.delay

/**
 * Ссылка на Telegram-канал и чат сообщества для идей по развитию приложения.
 * Вставьте сюда реальную ссылку (например, "https://t.me/your_channel"), и кнопка станет активной.
 */
object TutorialLinks {
    const val TELEGRAM_CHANNEL_URL: String = "https://t.me/MrQlufexchanel"
}

/**
 * Интерактивный туториал при первом запуске EugeneW brauzer.
 *
 * На шагах нажатия кнопок (TAP_*) прожектор (spotlight) НЕ блокирует касания:
 * пользователь нажимает/тянет настоящую кнопку интерфейса, а туториал автоматически
 * ловит открытие и закрытие реальных панелей, показывая следующий шаг с плавной анимацией.
 */
@Composable
fun InteractiveTutorialOverlay(
    step: TutorialStep?,
    plusButtonBounds: Rect,
    settingsButtonBounds: Rect,
    tabsButtonBounds: Rect,
    hapticsEnabled: Boolean,
    onNextStep: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onOpenTelegramUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (step == null) return

    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val logoRes = if (isDark) R.drawable.ew_logo_light else R.drawable.ew_logo

    val tick = {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    // Небольшая пауза при переходе на шаг закрытия, чтобы пользователь успел увидеть открытую панель
    var delayedPromptVisible by remember(step) {
        mutableStateOf(
            step != TutorialStep.CLOSE_SEARCH &&
                step != TutorialStep.CLOSE_SETTINGS &&
                step != TutorialStep.CLOSE_TABS,
        )
    }
    LaunchedEffect(step) {
        if (!delayedPromptVisible) {
            delay(280L)
            delayedPromptVisible = true
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "tutorial_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = EwMotion.enterTween(durationMillis = 1650),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spotlight_pulse",
    )
    val arrowBounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = EwMotion.pulseTween(durationMillis = 860),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "arrow_bounce",
    )
    val morphOrbit by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "tutorial_droplet_orbit",
    )
    val dropletPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }
    }
    val dropletBridgePath = remember { android.graphics.Path() }

    val spotlightRect = when (step) {
        TutorialStep.TAP_SEARCH -> plusButtonBounds
        TutorialStep.TAP_SETTINGS -> settingsButtonBounds
        TutorialStep.TAP_RECENT_TABS -> tabsButtonBounds
        else -> Rect.Zero
    }
    val hasSpotlightHole = spotlightRect != Rect.Zero
    val isModalStep = step == TutorialStep.WELCOME ||
        step == TutorialStep.GESTURE_TIPS ||
        step == TutorialStep.FINISH_TELEGRAM

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        // 1. Фон: для приветствия/советов/финала — спокойное затемнение с блокировкой кликов;
        //    для интерактивных шагов — НЕ блокирующий прожектор с вырезом вокруг настоящей кнопки!
        if (isModalStep) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.56f else 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            )
            // Фоновое морфирование единой жидкой субстанции вокруг приветствия/подсказок
            val modalBlobColor = if (isDark) Color.White else Color(0xFF18181B)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height
                val native = drawContext.canvas.nativeCanvas
                dropletPaint.color = modalBlobColor.toArgb()
                dropletPaint.alpha = 255
                val saveId = native.saveLayerAlpha(0f, 0f, cw, ch, if (isDark) 42 else 28)
                val cx = cw * 0.5f
                val cy = ch * 0.5f
                val baseR = minOf(cw, ch) * 0.34f
                val count = 10
                val px = FloatArray(count)
                val py = FloatArray(count)
                val pr = FloatArray(count)
                for (i in 0 until count) {
                    val ang = morphOrbit + i * (2f * PI.toFloat() / count)
                    val wobble = sin(morphOrbit * 2f + i * 1.3f) * baseR * 0.16f
                    px[i] = cx + cos(ang) * (baseR + wobble)
                    py[i] = cy + sin(ang) * (baseR * 0.82f + wobble * 0.7f)
                    pr[i] = with(density) { (11f + 4.5f * sin(morphOrbit * 1.5f + i)).dp.toPx() }
                }
                val connectD = minOf(cw, ch) * 0.32f
                for (i in 0 until count) {
                    for (j in i + 1 until count) {
                        val dx = px[j] - px[i]
                        val dy = py[j] - py[i]
                        val dSq = dx * dx + dy * dy
                        if (dSq >= connectD * connectD || dSq < 0.01f) continue
                        val dist = sqrt(dSq)
                        val metrics = computeDropletLinkMetrics(dist, pr[i], pr[j], connectD, 1f)
                        if (metrics.mode == DROPLET_MODE_BRIDGE) {
                            val inv = 1f / dist
                            val ux = dx * inv
                            val uy = dy * inv
                            val nx = -uy
                            val ny = ux
                            val cA = cos(metrics.baseHalfAngleA)
                            val sA = sin(metrics.baseHalfAngleA)
                            val mid = (pr[i] + (dist - pr[i] - pr[j]) * 0.5f).coerceIn(0f, dist)
                            val mx = px[i] + ux * mid
                            val my = py[i] + uy * mid
                            val rim = 0.5f * (pr[i] + pr[j]) * sA
                            val ctrl = (metrics.waistHalfWidth * 1.48f - 0.48f * rim).coerceIn(-rim * 0.1f, rim)
                            dropletBridgePath.rewind()
                            dropletBridgePath.moveTo(px[i] + (ux * cA + nx * sA) * pr[i], py[i] + (uy * cA + ny * sA) * pr[i])
                            dropletBridgePath.quadTo(mx + nx * ctrl, my + ny * ctrl, px[j] + (-ux * cA + nx * sA) * pr[j], py[j] + (-uy * cA + ny * sA) * pr[j])
                            dropletBridgePath.lineTo(px[j] + (-ux * cA - nx * sA) * pr[j], py[j] + (-uy * cA - ny * sA) * pr[j])
                            dropletBridgePath.quadTo(mx - nx * ctrl, my - ny * ctrl, px[i] + (ux * cA - nx * sA) * pr[i], py[i] + (uy * cA - ny * sA) * pr[i])
                            dropletBridgePath.close()
                            native.drawPath(dropletBridgePath, dropletPaint)
                        }
                    }
                    native.drawCircle(px[i], py[i], pr[i], dropletPaint)
                }
                native.restoreToCount(saveId)
            }
        } else if (hasSpotlightHole) {
            val padPx = with(density) { 8.dp.toPx() }
            val scrimColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.38f)
            val ringColor = if (isDark) Color(0xFFECECF0) else Color(0xFFFFFFFF)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
            ) {
                drawRect(color = scrimColor)

                val holeLeft = spotlightRect.left - padPx
                val holeTop = spotlightRect.top - padPx
                val holeW = spotlightRect.width + padPx * 2f
                val holeH = spotlightRect.height + padPx * 2f
                val corner = (holeH / 2f).coerceAtLeast(24f)

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(holeLeft, holeTop),
                    size = Size(holeW, holeH),
                    cornerRadius = CornerRadius(corner, corner),
                    blendMode = BlendMode.Clear,
                )

                // Пульсирующее кольцо вокруг настоящей кнопки
                val expand = pulse * with(density) { 18.dp.toPx() }
                val ringAlpha = (1f - pulse) * 0.72f
                drawRoundRect(
                    color = ringColor.copy(alpha = ringAlpha),
                    topLeft = Offset(holeLeft - expand, holeTop - expand),
                    size = Size(holeW + expand * 2f, holeH + expand * 2f),
                    cornerRadius = CornerRadius(corner + expand, corner + expand),
                    style = Stroke(width = with(density) { 2.5.dp.toPx() }),
                )

                // Морфирующие капли, обтекающие подсвеченную кнопку по орбите
                val native = drawContext.canvas.nativeCanvas
                dropletPaint.color = ringColor.toArgb()
                dropletPaint.alpha = 255
                val cx = holeLeft + holeW * 0.5f
                val cy = holeTop + holeH * 0.5f
                val rx = holeW * 0.56f
                val ry = holeH * 0.64f
                val orbCount = 6
                val orbX = FloatArray(orbCount)
                val orbY = FloatArray(orbCount)
                val orbR = FloatArray(orbCount)
                val saveId = native.saveLayerAlpha(
                    (holeLeft - 48f).coerceAtLeast(0f),
                    (holeTop - 48f).coerceAtLeast(0f),
                    (holeLeft + holeW + 48f).coerceAtMost(size.width),
                    (holeTop + holeH + 48f).coerceAtMost(size.height),
                    190,
                )
                for (i in 0 until orbCount) {
                    val ang = morphOrbit * 1.4f + i * (2f * PI.toFloat() / orbCount)
                    val swell = 0.75f + 0.35f * sin(morphOrbit * 3f + i * 1.7f)
                    orbX[i] = cx + cos(ang) * rx
                    orbY[i] = cy + sin(ang) * ry
                    orbR[i] = with(density) { 5.2.dp.toPx() } * swell
                }
                val orbConnect = maxOf(holeW, holeH) * 0.62f
                for (i in 0 until orbCount) {
                    val next = (i + 1) % orbCount
                    val dx = orbX[next] - orbX[i]
                    val dy = orbY[next] - orbY[i]
                    val dSq = dx * dx + dy * dy
                    if (dSq < orbConnect * orbConnect && dSq > 0.01f) {
                        val dist = sqrt(dSq)
                        val metrics = computeDropletLinkMetrics(dist, orbR[i], orbR[next], orbConnect, 1f)
                        if (metrics.mode == DROPLET_MODE_BRIDGE) {
                            val inv = 1f / dist
                            val ux = dx * inv
                            val uy = dy * inv
                            val nx = -uy
                            val ny = ux
                            val cA = cos(metrics.baseHalfAngleA)
                            val sA = sin(metrics.baseHalfAngleA)
                            val mid = (orbR[i] + (dist - orbR[i] - orbR[next]) * 0.5f).coerceIn(0f, dist)
                            val mx = orbX[i] + ux * mid
                            val my = orbY[i] + uy * mid
                            val rim = 0.5f * (orbR[i] + orbR[next]) * sA
                            val ctrl = (metrics.waistHalfWidth * 1.48f - 0.48f * rim).coerceIn(-rim * 0.1f, rim)
                            dropletBridgePath.rewind()
                            dropletBridgePath.moveTo(orbX[i] + (ux * cA + nx * sA) * orbR[i], orbY[i] + (uy * cA + ny * sA) * orbR[i])
                            dropletBridgePath.quadTo(mx + nx * ctrl, my + ny * ctrl, orbX[next] + (-ux * cA + nx * sA) * orbR[next], orbY[next] + (-uy * cA + ny * sA) * orbR[next])
                            dropletBridgePath.lineTo(orbX[next] + (-ux * cA - nx * sA) * orbR[next], orbY[next] + (-uy * cA - ny * sA) * orbR[next])
                            dropletBridgePath.quadTo(mx - nx * ctrl, my - ny * ctrl, orbX[i] + (ux * cA - nx * sA) * orbR[i], orbY[i] + (uy * cA - ny * sA) * orbR[i])
                            dropletBridgePath.close()
                            native.drawPath(dropletBridgePath, dropletPaint)
                        }
                    }
                    native.drawCircle(orbX[i], orbY[i], orbR[i], dropletPaint)
                }
                native.restoreToCount(saveId)
            }
        }

        // 2. Карточка шага с плавным морфингом содержимого
        AnimatedContent(
            targetState = step to delayedPromptVisible,
            transitionSpec = {
                (fadeIn(tween(240)) +
                    slideInVertically(initialOffsetY = { it / 12 }, animationSpec = tween(260)) +
                    scaleIn(initialScale = 0.94f, animationSpec = EwMotion.SpatialSpringFloat))
                    .togetherWith(
                        fadeOut(tween(150)) +
                            slideOutVertically(targetOffsetY = { -it / 16 }, animationSpec = tween(150)) +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(150)),
                    )
            },
            label = "tutorial_step_content",
            modifier = Modifier.fillMaxSize(),
        ) { (currentStep, visible) ->
            if (!visible) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                when (currentStep) {
                    TutorialStep.WELCOME -> {
                        CenteredModalContainer {
                            WelcomeTutorialCard(
                                logoRes = logoRes,
                                onStart = {
                                    tick()
                                    onNextStep()
                                },
                                onSkip = {
                                    tick()
                                    onSkip()
                                },
                            )
                        }
                    }

                    TutorialStep.TAP_SEARCH -> {
                        BottomGuidedTooltip(
                            stepIndex = 1,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_search_title),
                            description = stringResource(R.string.tutorial_step_search_desc),
                            showUpArrow = false,
                            arrowBounce = arrowBounce,
                            tooltipAlignment = Alignment.BottomCenter,
                            bottomPaddingDp = 98.dp,
                            horizontalPaddingDp = 24.dp,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.CLOSE_SEARCH -> {
                        TopGuidedTooltip(
                            stepIndex = 2,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_close_search_title),
                            description = stringResource(R.string.tutorial_step_close_search_desc),
                            arrowBounce = arrowBounce,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.TAP_SETTINGS -> {
                        BottomGuidedTooltip(
                            stepIndex = 3,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_settings_title),
                            description = stringResource(R.string.tutorial_step_settings_desc),
                            showUpArrow = true,
                            arrowBounce = arrowBounce,
                            tooltipAlignment = Alignment.BottomStart,
                            bottomPaddingDp = 98.dp,
                            horizontalPaddingDp = 20.dp,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.CLOSE_SETTINGS -> {
                        TopGuidedTooltip(
                            stepIndex = 4,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_close_settings_title),
                            description = stringResource(R.string.tutorial_step_close_settings_desc),
                            arrowBounce = arrowBounce,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.TAP_RECENT_TABS -> {
                        BottomGuidedTooltip(
                            stepIndex = 5,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_tabs_title),
                            description = stringResource(R.string.tutorial_step_tabs_desc),
                            showUpArrow = true,
                            arrowBounce = arrowBounce,
                            tooltipAlignment = Alignment.BottomEnd,
                            bottomPaddingDp = 98.dp,
                            horizontalPaddingDp = 20.dp,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.CLOSE_TABS -> {
                        TopGuidedTooltip(
                            stepIndex = 6,
                            totalInteractiveSteps = 6,
                            title = stringResource(R.string.tutorial_step_close_tabs_title),
                            description = stringResource(R.string.tutorial_step_close_tabs_desc),
                            arrowBounce = arrowBounce,
                            onSkip = { tick(); onSkip() },
                            onNextFallback = { tick(); onNextStep() },
                        )
                    }

                    TutorialStep.GESTURE_TIPS -> {
                        CenteredModalContainer {
                            GestureTipsCard(
                                onNext = { tick(); onNextStep() },
                                onSkip = { tick(); onSkip() },
                            )
                        }
                    }

                    TutorialStep.FINISH_TELEGRAM -> {
                        CenteredModalContainer {
                            FinishTelegramCard(
                                telegramUrl = TutorialLinks.TELEGRAM_CHANNEL_URL,
                                onOpenTelegram = {
                                    tick()
                                    onOpenTelegramUrl(TutorialLinks.TELEGRAM_CHANNEL_URL)
                                },
                                onDone = {
                                    tick()
                                    onFinish()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredModalContainer(
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun WelcomeTutorialCard(
    logoRes: Int,
    onStart: () -> Unit,
    onSkip: () -> Unit,
) {
    val startInteraction = remember { MutableInteractionSource() }
    NaturalBlurSurface(
        shape = RoundedCornerShape(32.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .testTag("tutorial_welcome_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = stringResource(R.string.logo_content_description),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(48.dp),
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.tutorial_welcome_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 30.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.tutorial_welcome_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .ewPressScale(startInteraction, pressedScale = 0.96f)
                    .height(52.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = startInteraction,
                        indication = null,
                        onClick = onStart,
                    )
                    .testTag("tutorial_start_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.tutorial_start),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            val welcomeSkipInteraction = remember { MutableInteractionSource() }
            TextButton(
                onClick = onSkip,
                interactionSource = welcomeSkipInteraction,
                modifier = Modifier
                    .ewPressScale(welcomeSkipInteraction, pressedScale = 1.06f)
                    .testTag("tutorial_skip_button"),
            ) {
                Text(
                    text = stringResource(R.string.tutorial_skip),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BottomGuidedTooltip(
    stepIndex: Int,
    totalInteractiveSteps: Int,
    title: String,
    description: String,
    showUpArrow: Boolean,
    arrowBounce: Float,
    tooltipAlignment: Alignment,
    bottomPaddingDp: androidx.compose.ui.unit.Dp,
    horizontalPaddingDp: androidx.compose.ui.unit.Dp,
    onSkip: () -> Unit,
    onNextFallback: () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = horizontalPaddingDp, end = horizontalPaddingDp, bottom = bottomPaddingDp),
        contentAlignment = tooltipAlignment,
    ) {
        Column(
            horizontalAlignment = when (tooltipAlignment) {
                Alignment.BottomStart -> Alignment.Start
                Alignment.BottomEnd -> Alignment.End
                else -> Alignment.CenterHorizontally
            },
        ) {
            GuidedTooltipCard(
                stepIndex = stepIndex,
                totalSteps = totalInteractiveSteps,
                title = title,
                description = description,
                leadingIcon = if (showUpArrow) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.TouchApp,
                onSkip = onSkip,
                onNextFallback = onNextFallback,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .graphicsLayer {
                        translationY = (arrowBounce - 0.5f) * with(density) { 8.dp.toPx() }
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun TopGuidedTooltip(
    stepIndex: Int,
    totalInteractiveSteps: Int,
    title: String,
    description: String,
    arrowBounce: Float,
    onSkip: () -> Unit,
    onNextFallback: () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GuidedTooltipCard(
                stepIndex = stepIndex,
                totalSteps = totalInteractiveSteps,
                title = title,
                description = description,
                leadingIcon = Icons.Rounded.KeyboardArrowDown,
                onSkip = onSkip,
                onNextFallback = onNextFallback,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        translationY = arrowBounce * with(density) { 7.dp.toPx() }
                    },
            )
        }
    }
}

@Composable
private fun GuidedTooltipCard(
    stepIndex: Int,
    totalSteps: Int,
    title: String,
    description: String,
    leadingIcon: ImageVector,
    onSkip: () -> Unit,
    onNextFallback: () -> Unit,
) {
    NaturalBlurSurface(
        shape = RoundedCornerShape(20.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = Modifier
            .widthIn(max = 316.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .testTag("tutorial_tooltip_$stepIndex"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$stepIndex/$totalSteps",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val skipStepInteraction = remember { MutableInteractionSource() }
                TextButton(
                    onClick = onSkip,
                    interactionSource = skipStepInteraction,
                    modifier = Modifier
                        .ewPressScale(skipStepInteraction, pressedScale = 1.06f)
                        .testTag("tutorial_skip_step_button"),
                ) {
                    Text(
                        text = stringResource(R.string.tutorial_skip),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val nextStepInteraction = remember { MutableInteractionSource() }
                TextButton(
                    onClick = onNextFallback,
                    interactionSource = nextStepInteraction,
                    modifier = Modifier
                        .ewPressScale(nextStepInteraction, pressedScale = 1.06f)
                        .testTag("tutorial_next_step_button"),
                ) {
                    Text(
                        text = stringResource(R.string.tutorial_next),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun GestureTipsCard(
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val nextInteraction = remember { MutableInteractionSource() }
    NaturalBlurSurface(
        shape = RoundedCornerShape(32.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .testTag("tutorial_tips_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.tutorial_tips_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(16.dp))
            TipRow(
                icon = Icons.Rounded.TouchApp,
                title = stringResource(R.string.tutorial_tip_hold_title),
                desc = stringResource(R.string.tutorial_tip_hold_desc),
            )
            Spacer(modifier = Modifier.height(10.dp))
            TipRow(
                icon = Icons.Rounded.SwipeLeft,
                title = stringResource(R.string.tutorial_tip_swipe_title),
                desc = stringResource(R.string.tutorial_tip_swipe_desc),
            )
            Spacer(modifier = Modifier.height(10.dp))
            TipRow(
                icon = Icons.Rounded.BookmarkAdded,
                title = stringResource(R.string.tutorial_tip_save_title),
                desc = stringResource(R.string.tutorial_tip_save_desc),
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .ewPressScale(nextInteraction, pressedScale = 0.96f)
                    .height(50.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = nextInteraction,
                        indication = null,
                        onClick = onNext,
                    )
                    .testTag("tutorial_tips_next_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.tutorial_next),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
            val tipsSkipInteraction = remember { MutableInteractionSource() }
            TextButton(
                onClick = onSkip,
                interactionSource = tipsSkipInteraction,
                modifier = Modifier.ewPressScale(tipsSkipInteraction, pressedScale = 1.06f),
            ) {
                Text(
                    text = stringResource(R.string.tutorial_skip),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TipRow(
    icon: ImageVector,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EwShapes.Card)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FinishTelegramCard(
    telegramUrl: String,
    onOpenTelegram: () -> Unit,
    onDone: () -> Unit,
) {
    val tgInteraction = remember { MutableInteractionSource() }
    val doneInteraction = remember { MutableInteractionSource() }
    val hasTelegramLink = telegramUrl.isNotBlank()

    NaturalBlurSurface(
        shape = RoundedCornerShape(32.dp),
        elevation = NaturalBlurElevation.Primary,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .testTag("tutorial_finish_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.tutorial_finish_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.tutorial_finish_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Карточка приглашения в Telegram-канал / чат для идей
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EwShapes.Card)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tutorial_telegram_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (hasTelegramLink) {
                                stringResource(R.string.tutorial_telegram_desc)
                            } else {
                                stringResource(R.string.tutorial_telegram_pending)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (hasTelegramLink) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .ewPressScale(tgInteraction, pressedScale = 0.96f)
                            .height(44.dp)
                            .clip(EwShapes.Pill)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable(
                                interactionSource = tgInteraction,
                                indication = null,
                                onClick = onOpenTelegram,
                            )
                            .testTag("tutorial_telegram_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tutorial_telegram_button),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .ewPressScale(doneInteraction, pressedScale = 0.96f)
                    .height(52.dp)
                    .clip(EwShapes.Pill)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = doneInteraction,
                        indication = null,
                        onClick = onDone,
                    )
                    .testTag("tutorial_done_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(R.string.tutorial_done),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}
