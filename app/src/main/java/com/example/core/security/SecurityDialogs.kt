package com.example.core.security

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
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
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("redirect_chain_dismiss_button"),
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
) {
    if (request == null) return
    val host = BrowserSecurity.formatSafeDisplayHost(request.url).ifBlank { request.url }
    val sizeText = when {
        request.contentLength >= 1024L * 1024L -> String.format("%.1f МБ", request.contentLength / (1024.0 * 1024.0))
        request.contentLength >= 1024L -> String.format("%.0f КБ", request.contentLength / 1024.0)
        request.contentLength > 0L -> "${request.contentLength} Б"
        else -> "размер неизвестен"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (request.isExecutableOrApk) Icons.Rounded.WarningAmber else Icons.Rounded.Download,
                contentDescription = null,
                tint = if (request.isExecutableOrApk) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = if (request.isExecutableOrApk) {
                    stringResource(R.string.download_apk_warning_title)
                } else {
                    stringResource(R.string.download_confirm_title)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.suggestedFileName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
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
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (request.isExecutableOrApk) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("download_confirm_button"),
            ) {
                Text(stringResource(R.string.download_confirm_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("download_cancel_button"),
            ) {
                Text(stringResource(R.string.file_picker_cancel))
            }
        },
    )
}

@Composable
fun SitePermissionConfirmDialog(
    request: SitePermissionRequest?,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) {
    if (request == null) return
    val labels = request.types.joinToString(", ") { type ->
        when (type) {
            SitePermissionType.CAMERA -> "Камера"
            SitePermissionType.MICROPHONE -> "Микрофон"
            SitePermissionType.LOCATION -> "Геопозиция"
        }
    }

    AlertDialog(
        onDismissRequest = onDeny,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.site_perm_dialog_title)) },
        text = {
            Text(
                text = stringResource(R.string.site_perm_dialog_desc, request.domain, labels),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onAllow,
                modifier = Modifier.testTag("site_perm_allow_button"),
            ) {
                Text(stringResource(R.string.permission_action_allow))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeny,
                modifier = Modifier.testTag("site_perm_deny_button"),
            ) {
                Text(stringResource(R.string.site_perm_deny_action))
            }
        },
    )
}

@Composable
fun ExternalIntentConfirmDialog(
    request: PendingExternalIntentRequest?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (request == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.external_intent_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.external_intent_desc, request.scheme),
                    style = MaterialTheme.typography.bodyMedium,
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
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("external_intent_open_button"),
            ) {
                Text(stringResource(R.string.external_intent_open))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("external_intent_cancel_button"),
            ) {
                Text(stringResource(R.string.file_picker_cancel))
            }
        },
    )
}

@Composable
fun PrivacyPolicyDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Policy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.privacy_policy_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "EugeneW brauzer не отправляет историю, закладки, вкладки или поисковые запросы на собственные серверы разработчика.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "1. Локальное хранение и шифрование\nИстория, закладки, список загрузок, открытые вкладки и правила безопасности сайтов шифруются на устройстве ключом AES-256-GCM из Android Keystore и исключены из облачных резервных копий и переноса между устройствами.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "2. Сетевые обращения\nБраузер соединяется напрямую с сайтами, которые вы открываете, и выбранной поисковой системой. Проверка обновлений через GitHub API выполняется только по вашему нажатию либо если вы сами включили автопроверку.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "3. Безопасность и разрешения\nВключены Safe Browsing, запрет смешанного контента и отклонение невалидных SSL-сертификатов. Доступ к камере, микрофону и геопозиции по умолчанию запрещён и запрашивается отдельно для каждого сайта. При цепочке перенаправлений (3 и более доменов подряд) права сайтов цепочки автоматически отзываются.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "4. Честные ограничения Android System WebView\n• Блокировка трекеров работает как фильтрация подресурсов по списку доменов (не заменяет полноценный движок уровня uBlock).\n• Режим прокси/Orbot не гарантирует анонимность уровня Tor Browser.\n• Стандартный WebView не позволяет полностью заблокировать утечки IP через WebRTC.\n• Системный DownloadManager скачивает файлы в обход прокси WebView — перед загрузкой браузер предупреждает об этом.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "5. Очистка данных\nВы можете в любой момент очистить cookie, кэш, историю, загрузки и сохранённые правила сайтов, а также включить автоочистку при выходе.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("privacy_policy_close_button"),
            ) {
                Text(stringResource(R.string.close_cd))
            }
        },
    )
}
