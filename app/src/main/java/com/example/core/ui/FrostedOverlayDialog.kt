package com.example.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
 * Combines a real full-screen Gaussian-blurred snapshot backdrop (fixing WebView surface blur issues
 * on devices where parent RenderEffect alone does not blur hardware buffers) with a crisp, properly
 * opaque matte card surface so foreground text stays sharp and legible.
 */
@Composable
fun FrostedOverlayDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 540.dp,
    cornerRadius: Dp = 28.dp,
    backdropSnapshot: ImageBitmap? = null,
    dismissOnBackdropClick: Boolean = true,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = NaturalBlurDefaults.isSurfaceDark()
    val blurEnabled = LocalBlurEnabled.current
    val supportsBlur = blurEnabled && NaturalBlurDefaults.supportsHardwareBlur
    val hasSnapshotBlur = supportsBlur && backdropSnapshot != null
    val shape = RoundedCornerShape(cornerRadius)

    val fullBackdropBlur = NaturalBlurDefaults.rememberCardBlurEffect(26.dp)
    val scrimAlpha = when {
        hasSnapshotBlur && isDark -> 0.44f
        hasSnapshotBlur -> 0.24f
        supportsBlur && isDark -> 0.48f
        supportsBlur -> 0.26f
        isDark -> 0.62f
        else -> 0.38f
    }

    // Crisp matte-frosted tint so background pixels never muddy dialog typography
    val cardTint = when {
        hasSnapshotBlur && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f)
        hasSnapshotBlur -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
        supportsBlur && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
        supportsBlur -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.93f)
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.99f)
    }

    val borderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (isDark) 0.16f else 0.12f,
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = EwMotion.enterTween(200)),
        exit = fadeOut(animationSpec = EwMotion.exitTween(160)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Live blurred snapshot layer behind WebView-hosted dialogs
            if (hasSnapshotBlur && backdropSnapshot != null && fullBackdropBlur != null) {
                Image(
                    bitmap = backdropSnapshot,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            clip = true
                            renderEffect = fullBackdropBlur
                            scaleX = 1.06f
                            scaleY = 1.06f
                        },
                )
            }

            // 2. Scrim + tap-to-dismiss
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = dismissOnBackdropClick,
                        onClick = onDismiss,
                    ),
            )

            // 3. Centered frosted card with expressive scale/fade curve
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                NaturalBlurSurface(
                    shape = shape,
                    elevation = NaturalBlurElevation.Primary,
                    tintColor = cardTint,
                    snapshotBackdrop = backdropSnapshot,
                    modifier = Modifier
                        .animateEnterExit(
                            enter = EwMotion.dialogEnter(),
                            exit = EwMotion.dialogExit(),
                        )
                        .fillMaxWidth()
                        .widthIn(max = maxWidth)
                        .shadow(
                            elevation = 24.dp,
                            shape = shape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.22f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.65f else 0.28f),
                        )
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
}
