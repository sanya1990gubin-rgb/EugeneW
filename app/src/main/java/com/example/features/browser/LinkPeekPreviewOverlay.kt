package com.example.features.browser

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.security.BrowserSecurity
import kotlinx.coroutines.launch

data class LinkPeekRequest(
    val url: String,
    val originInRoot: Offset = Offset.Zero,
)

/**
 * №1 «Заглянуть по ссылке»: при долгом нажатии на ссылку из-под пальца вырастает
 * живое окошко предпросмотра. Потяни вверх — откроется в новой вкладке,
 * потяни вниз — схлопнется обратно в ссылку.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LinkPeekPreviewOverlay(
    request: LinkPeekRequest,
    javaScriptEnabled: Boolean,
    hapticsEnabled: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onOpenInCurrentTab: (String) -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationMode = LocalEffectiveAnimationMode.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val openProgress = remember(request.url) {
        Animatable(if (animationMode == AnimationMode.OFF) 1f else 0f)
    }
    var dragOffsetPx by remember(request.url) { mutableFloatStateOf(0f) }
    var loadProgress by remember(request.url) { mutableFloatStateOf(0.08f) }
    var pageTitle by remember(request.url) { mutableStateOf("") }
    var thresholdHapticFired by remember(request.url) { mutableStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val domain = remember(request.url) {
        try {
            (Uri.parse(request.url).host ?: request.url).removePrefix("www.")
        } catch (_: Exception) {
            request.url
        }
    }

    LaunchedEffect(request.url, animationMode) {
        if (animationMode == AnimationMode.OFF) {
            openProgress.snapTo(1f)
        } else {
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = if (animationMode == AnimationMode.CALM) {
                        Spring.DampingRatioNoBouncy
                    } else {
                        0.72f
                    },
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    val animateClose: (() -> Unit) -> Unit = { after ->
        scope.launch {
            if (animationMode == AnimationMode.OFF) {
                openProgress.snapTo(0f)
            } else {
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            after()
        }
    }

    val expandThresholdPx = with(density) { -96.dp.toPx() }
    val collapseThresholdPx = with(density) { 112.dp.toPx() }

    val pullUpFraction = (dragOffsetPx / expandThresholdPx).coerceIn(0f, 1f)
    val pullDownFraction = (dragOffsetPx / collapseThresholdPx).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (0.42f * openProgress.value * (1f - pullDownFraction * 0.65f)).coerceIn(0f, 0.48f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { animateClose(onDismiss) },
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding(),
    ) {
        val totalW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val totalH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val originFractionX = if (request.originInRoot.x > 0f) {
            (request.originInRoot.x / totalW).coerceIn(0.12f, 0.88f)
        } else {
            0.5f
        }
        val originFractionY = if (request.originInRoot.y > 0f) {
            (request.originInRoot.y / totalH).coerceIn(0.16f, 0.84f)
        } else {
            0.52f
        }

        val scale = (0.16f + 0.84f * openProgress.value) * (1f - pullDownFraction * 0.28f) +
            pullUpFraction * 0.05f

        val cardHeightFraction = if (maxWidth > maxHeight) 0.82f else 0.68f
        val peekCardHeight = maxHeight * cardHeightFraction
        val hintText = when {
            pullUpFraction >= 0.96f -> "Отпустите, чтобы открыть в новой вкладке"
            pullDownFraction >= 0.96f -> "Отпустите, чтобы закрыть"
            pullUpFraction > 0.15f -> "Тяните вверх → новая вкладка"
            pullDownFraction > 0.15f -> "Тяните вниз → закрыть"
            else -> "↑ новая вкладка · ↓ закрыть"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            NaturalBlurSurface(
                shape = RoundedCornerShape(28.dp),
                elevation = NaturalBlurElevation.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(peekCardHeight)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(originFractionX, originFractionY)
                        scaleX = scale.coerceAtLeast(0.08f)
                        scaleY = scale.coerceAtLeast(0.08f)
                        translationY = dragOffsetPx * 0.62f
                        alpha = (openProgress.value * 1.15f).coerceIn(0f, 1f) *
                            (1f - pullDownFraction * 0.4f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("link_peek_card"),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Ручка и статус жеста вверх/вниз
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(request.url) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragOffsetPx <= expandThresholdPx -> {
                                                if (hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                onOpenInNewTab(request.url)
                                            }
                                            dragOffsetPx >= collapseThresholdPx -> {
                                                animateClose(onDismiss)
                                            }
                                            else -> {
                                                scope.launch {
                                                    val anim = Animatable(dragOffsetPx)
                                                    anim.animateTo(
                                                        0f,
                                                        spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium,
                                                        ),
                                                    ) {
                                                        dragOffsetPx = value
                                                    }
                                                }
                                            }
                                        }
                                        thresholdHapticFired = 0
                                    },
                                    onDragCancel = {
                                        dragOffsetPx = 0f
                                        thresholdHapticFired = 0
                                    },
                                    onVerticalDrag = { change, amount ->
                                        change.consume()
                                        val next = (dragOffsetPx + amount).coerceIn(
                                            expandThresholdPx * 1.55f,
                                            collapseThresholdPx * 1.55f,
                                        )
                                        dragOffsetPx = next
                                        val hit = when {
                                            next <= expandThresholdPx -> 1
                                            next >= collapseThresholdPx -> -1
                                            else -> 0
                                        }
                                        if (hit != 0 && hit != thresholdHapticFired && hapticsEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        thresholdHapticFired = hit
                                    },
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        pullUpFraction >= 0.96f -> accentColor
                                        pullDownFraction >= 0.96f -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                                    },
                                ),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp),
                            ) {
                                Text(
                                    text = pageTitle.ifBlank { domain },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = hintText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        pullUpFraction >= 0.96f -> accentColor
                                        pullDownFraction >= 0.96f -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { animateClose(onDismiss) },
                                modifier = Modifier.testTag("link_peek_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Закрыть предпросмотр",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    if (loadProgress < 0.99f) {
                        LinearProgressIndicator(
                            progress = { loadProgress.coerceIn(0f, 1f) },
                            color = accentColor,
                            trackColor = accentColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp),
                        )
                    }

                    // Встроенный лёгкий предпросмотр сайта
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    settings.apply {
                                        this.javaScriptEnabled = javaScriptEnabled
                                        domStorageEnabled = true
                                        loadWithOverviewMode = true
                                        useWideViewPort = true
                                        builtInZoomControls = false
                                        displayZoomControls = false
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        setSupportMultipleWindows(false)
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = (newProgress / 100f).coerceIn(0f, 1f)
                                        }

                                        override fun onReceivedTitle(view: WebView?, title: String?) {
                                            if (!title.isNullOrBlank()) pageTitle = title
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            req: WebResourceRequest?,
                                        ): Boolean {
                                            val target = req?.url?.toString().orEmpty()
                                            return !BrowserSecurity.isSafeWebUrl(target)
                                        }
                                    }
                                    loadUrl(request.url)
                                    webViewRef = this
                                }
                            },
                        )
                    }

                    // Нижняя полоса действий
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PeekActionPill(
                            label = "В новой",
                            icon = Icons.Rounded.Tab,
                            highlighted = true,
                            accentColor = accentColor,
                            onClick = { onOpenInNewTab(request.url) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("link_peek_open_new_tab"),
                        )
                        PeekActionPill(
                            label = "Здесь",
                            icon = Icons.Rounded.OpenInBrowser,
                            highlighted = false,
                            accentColor = accentColor,
                            onClick = { onOpenInCurrentTab(request.url) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("link_peek_open_here"),
                        )
                        IconButton(
                            onClick = {
                                onCopyLink(request.url)
                                animateClose(onDismiss)
                            },
                            modifier = Modifier.testTag("link_peek_copy"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Скопировать ссылку",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeekActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) {
            accentColor.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
        },
        modifier = modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
