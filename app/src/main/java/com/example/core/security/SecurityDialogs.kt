package com.example.core.security

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.PendingDownloadRequest
import com.example.core.model.PendingExternalIntentRequest
import com.example.core.model.RedirectChainAlert
import com.example.core.model.SitePermissionRequest
import com.example.core.model.SitePermissionType
import com.example.core.motion.EwMotion
import com.example.core.motion.ewPressScale
import com.example.core.ui.FrostedOverlayDialog
import com.example.ui.theme.EwShapes

/**
 * Предупреждающий баннер в нижней панели над доком при цепочке переходов A -> B -> C.
 */
@Composable
fun RedirectChainBanner(
    alert: RedirectChainAlert?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = alert != null,
        enter = fadeIn(EwMotion.enterTween(190)) +
            scaleIn(initialScale = 0.94f, animationSpec = EwMotion.SpatialSpringFloat) +
            slideInVertically(animationSpec = EwMotion.enterTween(220)) { it / 2 },
        exit = fadeOut(EwMotion.exitTween(140)) +
            scaleOut(targetScale = 0.95f, animationSpec = EwMotion.exitTween(140)) +
            slideOutVertically(animationSpec = EwMotion.exitTween(160)) { it / 2 },
        modifier = modifier,
    ) {
        if (alert != null) {
            Surface(
                shape = EwShapes.Card,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("redirect_chain_warning_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = stringResource(R.string.redirect_chain_title),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.redirect_chain_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = alert.formattedChain,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.redirect_chain_revoked_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                        )
                    }
                    val dismissInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onDismiss,
                        interactionSource = dismissInteraction,
                        modifier = Modifier
                            .ewPressScale(dismissInteraction, pressedScale = 0.88f)
                            .testTag("redirect_chain_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_cd),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadConfirmDialog(
    request: PendingDownloadRequest?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    if (request != null) {
        BackHandler(enabled = true) { onDismiss() }
    }
    FrostedOverlayDialog(
        visible = request != null,
        onDismiss = onDismiss,
        maxWidth = 420.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "download_confirm_dialog",
    ) {
        if (request != null) {
            val host = BrowserSecurity.formatSafeDisplayHost(request.url).ifBlank { request.url }
            val sizeText = when {
                request.contentLength >= 1024L * 1024L -> String.format("%.1f МБ", request.contentLength / (1024.0 * 1024.0))
                request.contentLength >= 1024L -> String.format("%.0f КБ", request.contentLength / 1024.0)
                request.contentLength > 0L -> "${request.contentLength} Б"
                else -> "размер неизвестен"
            }
            val confirmInteraction = remember { MutableInteractionSource() }
            val cancelInteraction = remember { MutableInteractionSource() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (request.isExecutableOrApk) Icons.Rounded.WarningAmber else Icons.Rounded.Download,
                    contentDescription = null,
                    tint = if (request.isExecutableOrApk) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = if (request.isExecutableOrApk) {
                        stringResource(R.string.download_apk_warning_title)
                    } else {
                        stringResource(R.string.download_confirm_title)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = request.suggestedFileName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$host · $sizeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (request.isExecutableOrApk) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = EwShapes.Card,
                        ) {
                            Text(
                                text = stringResource(R.string.download_apk_warning_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    if (request.bypassesProxy) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = EwShapes.Card,
                        ) {
                            Text(
                                text = stringResource(R.string.download_proxy_bypass_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        interactionSource = cancelInteraction,
                        modifier = Modifier
                            .ewPressScale(cancelInteraction, pressedScale = 0.94f)
                            .testTag("download_cancel_button"),
                    ) {
                        Text(stringResource(R.string.file_picker_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        interactionSource = confirmInteraction,
                        colors = if (request.isExecutableOrApk) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .ewPressScale(confirmInteraction, pressedScale = 0.94f)
                            .testTag("download_confirm_button"),
                    ) {
                        Text(stringResource(R.string.download_confirm_action))
                    }
                }
            }
        }
    }
}

@Composable
fun SitePermissionConfirmDialog(
    request: SitePermissionRequest?,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    if (request != null) {
        BackHandler(enabled = true) { onDeny() }
    }
    FrostedOverlayDialog(
        visible = request != null,
        onDismiss = onDeny,
        maxWidth = 420.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "site_perm_confirm_dialog",
    ) {
        if (request != null) {
            val labels = request.types.joinToString(", ") { type ->
                when (type) {
                    SitePermissionType.CAMERA -> "Камера"
                    SitePermissionType.MICROPHONE -> "Микрофон"
                    SitePermissionType.LOCATION -> "Геопозиция"
                }
            }
            val allowInteraction = remember { MutableInteractionSource() }
            val denyInteraction = remember { MutableInteractionSource() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = stringResource(R.string.site_perm_dialog_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.site_perm_dialog_desc, request.domain, labels),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDeny,
                        interactionSource = denyInteraction,
                        modifier = Modifier
                            .ewPressScale(denyInteraction, pressedScale = 0.94f)
                            .testTag("site_perm_deny_button"),
                    ) {
                        Text(stringResource(R.string.site_perm_deny_action))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onAllow,
                        interactionSource = allowInteraction,
                        modifier = Modifier
                            .ewPressScale(allowInteraction, pressedScale = 0.94f)
                            .testTag("site_perm_allow_button"),
                    ) {
                        Text(stringResource(R.string.permission_action_allow))
                    }
                }
            }
        }
    }
}

@Composable
fun ExternalIntentConfirmDialog(
    request: PendingExternalIntentRequest?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    if (request != null) {
        BackHandler(enabled = true) { onDismiss() }
    }
    FrostedOverlayDialog(
        visible = request != null,
        onDismiss = onDismiss,
        maxWidth = 420.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "external_intent_confirm_dialog",
    ) {
        if (request != null) {
            val openInteraction = remember { MutableInteractionSource() }
            val cancelInteraction = remember { MutableInteractionSource() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = stringResource(R.string.external_intent_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.external_intent_desc, request.scheme),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (request.summary.isNotBlank()) {
                        Text(
                            text = request.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        interactionSource = cancelInteraction,
                        modifier = Modifier
                            .ewPressScale(cancelInteraction, pressedScale = 0.94f)
                            .testTag("external_intent_cancel_button"),
                    ) {
                        Text(stringResource(R.string.file_picker_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        interactionSource = openInteraction,
                        modifier = Modifier
                            .ewPressScale(openInteraction, pressedScale = 0.94f)
                            .testTag("external_intent_open_button"),
                    ) {
                        Text(stringResource(R.string.external_intent_open))
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyPolicyDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    if (visible) {
        BackHandler(enabled = true) { onDismiss() }
    }
    FrostedOverlayDialog(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 480.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "privacy_policy_dialog",
    ) {
        val closeInteraction = remember { MutableInteractionSource() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Policy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = stringResource(R.string.privacy_policy_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "EugeneW brauzer не отправляет историю, закладки, вкладки или поисковые запросы на собственные серверы разработчика.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "1. Локальное хранение и шифрование\nИстория, закладки, список загрузок, открытые вкладки и правила безопасности сайтов шифруются на устройстве ключом AES-256-GCM из Android Keystore и исключены из облачных резервных копий и переноса между устройствами.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "2. Сетевые обращения\nБраузер соединяется напрямую с сайтами, которые вы открываете, и выбранной поисковой системой. Проверка обновлений через GitHub API выполняется только по вашему нажатию либо если вы сами включили автопроверку.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "3. Безопасность и разрешения\nВключены Safe Browsing, запрет смешанного контента и отклонение невалидных SSL-сертификатов. Доступ к камере, микрофону и геопозиции по умолчанию запрещён и запрашивается отдельно для каждого сайта. При цепочке перенаправлений (3 и более доменов подряд) права сайтов цепочки автоматически отзываются.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "4. Честные ограничения Android System WebView\n• Блокировка трекеров работает как фильтрация подресурсов по списку доменов (не заменяет полноценный движок уровня uBlock).\n• Режим прокси/Orbot не гарантирует анонимность уровня Tor Browser.\n• Стандартный WebView не позволяет полностью заблокировать утечки IP через WebRTC.\n• Системный DownloadManager скачивает файлы в обход прокси WebView — перед загрузкой браузер предупреждает об этом.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "5. Очистка данных\nВы можете в любой момент очистить cookie, кэш, историю, загрузки и сохранённые правила сайтов, а также включить автоочистку при выходе.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onDismiss,
                    interactionSource = closeInteraction,
                    modifier = Modifier
                        .ewPressScale(closeInteraction, pressedScale = 0.94f)
                        .testTag("privacy_policy_close_button"),
                ) {
                    Text(stringResource(R.string.close_cd))
                }
            }
        }
    }
}
