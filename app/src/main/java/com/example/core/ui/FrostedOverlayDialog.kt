package com.example.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.blur.LocalBlurEnabled
import com.example.core.blur.NaturalBlurDefaults
import com.example.core.blur.NaturalBlurElevation
import com.example.core.blur.NaturalBlurSurface
import com.example.core.motion.EwMotion

/**
 * In-window frosted overlay container rendered directly inside [com.example.core.blur.NaturalBlurHost].
 * Unlike Compose Dialog/AlertDialog (which open a separate Android Window detached from the blur host),
 * this container sits above the live blurred backdrop so both the screen background and the card itself
 * share a single authentic frosted Gaussian blur pass.
 */
@Composable
fun FrostedOverlayDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 540.dp,
    cornerRadius: Dp = 28.dp,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val blurEnabled = LocalBlurEnabled.current
    val shape = RoundedCornerShape(cornerRadius)
    val cardTint = if (blurEnabled && NaturalBlurDefaults.supportsHardwareBlur) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (isDark) 0.68f else 0.76f,
        )
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = if (isDark) 0.94f else 0.96f,
        )
    }
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (isDark) 0.14f else 0.10f,
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            initialScale = 0.93f,
            animationSpec = EwMotion.SpatialSpringFloat,
        ),
        exit = fadeOut() + scaleOut(
            targetScale = 0.94f,
            animationSpec = EwMotion.SpatialSpringFloat,
        ),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            NaturalBlurSurface(
                shape = shape,
                elevation = NaturalBlurElevation.Primary,
                tintColor = cardTint,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth)
                    .border(width = 1.dp, color = borderColor, shape = shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
                content = content,
            )
        }
    }
}
