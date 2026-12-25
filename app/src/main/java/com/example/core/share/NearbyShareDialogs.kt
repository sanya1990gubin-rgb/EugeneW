package com.example.core.share

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.motion.EwMotion
import com.example.core.security.BrowserSecurity
import com.example.core.ui.FrostedOverlayDialog
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NearbyShareTab {
    BLUETOOTH,
    NFC,
    RECEIVE,
}

/**
 * Offline native QR code sharing dialog with tracking-param stripping toggle,
 * PNG share via FileProvider (zero storage permissions), and quick switch to BT/NFC.
 */
@Composable
fun QrCodeShareDialog(
    url: String?,
    onOpenNearbyShare: (NearbyShareTab) -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    var lastUrl by remember { mutableStateOf(url.orEmpty()) }
    if (!url.isNullOrBlank()) lastUrl = url
    val displayUrl = lastUrl
    val isVisible = !url.isNullOrBlank()

    FrostedOverlayDialog(
        visible = isVisible,
        onDismiss = onDismiss,
        maxWidth = 420.dp,
        cornerRadius = 28.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "qr_share_dialog",
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var stripTrackers by remember(displayUrl) { mutableStateOf(true) }
        val effectiveUrl = remember(displayUrl, stripTrackers) {
            if (stripTrackers) BrowserSecurity.stripTrackingParams(displayUrl) else displayUrl.trim()
        }
        var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(effectiveUrl) {
            if (effectiveUrl.isNotBlank()) {
                qrBitmap = withContext(Dispatchers.Default) {
                    QrCodeGenerator.generateQrBitmap(effectiveUrl, sizePx = 760)
                }
            }
        }

        val host = remember(effectiveUrl) {
            BrowserSecurity.formatSafeDisplayHost(effectiveUrl).ifBlank { effectiveUrl.take(40) }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.qr_dialog_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("qr_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.size(216.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.qr_dialog_title),
                            modifier = Modifier
                                .size(200.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
            Text(
                text = host,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EwShapes.Card)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.qr_strip_tracking),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = stripTrackers,
                    onCheckedChange = { stripTrackers = it },
                    modifier = Modifier.testTag("qr_strip_tracking_switch"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("url", effectiveUrl))
                        Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qr_copy_link_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Копия", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val bmp = qrBitmap ?: return@OutlinedButton
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) {
                                QrCodeGenerator.saveQrForSharing(context, bmp, host)
                            }
                            if (uri != null) {
                                try {
                                    context.startActivity(
                                        Intent.createChooser(
                                            QrCodeGenerator.buildShareQrIntent(uri, effectiveUrl),
                                            context.getString(R.string.qr_share_png),
                                        ),
                                    )
                                } catch (_: Exception) {
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qr_share_png_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PNG", maxLines = 1)
                }
            }
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenNearbyShare(NearbyShareTab.BLUETOOTH)
                },
                modifier = Modifier.testTag("qr_switch_to_nearby_button"),
            ) {
                Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.nearby_share_title))
            }
        }
    }
}

/**
 * Nearby link sharing dialog supporting:
 * - Bluetooth Classic RFCOMM (paired + active scan + ACK verification + system Quick Share fallback)
 * - NFC Host Card Emulation Type 4 Tag (modern Android 14/15/Poco F6 replacement for Android Beam)
 * - Receive mode (runs Bluetooth RFCOMM server + NFC ReaderMode simultaneously)
 */
@Composable
fun NearbyShareSheetDialog(
    visible: Boolean,
    urlToSend: String,
    initialTab: NearbyShareTab,
    httpsOnly: Boolean,
    onUrlReceived: (url: String, via: String) -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    FrostedOverlayDialog(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 460.dp,
        cornerRadius = 28.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "nearby_share_dialog",
    ) {
        val context = LocalContext.current
        val activity = remember(context) { context.findActivity() }
        val lifecycleOwner = LocalLifecycleOwner.current
        val scope = rememberCoroutineScope()
        val btManager = remember(context) { BluetoothNearbyShareManager(context) }
        val peers by btManager.peers.collectAsStateWithLifecycle()
        val isScanning by btManager.isScanning.collectAsStateWithLifecycle()
        val isListening by btManager.isListening.collectAsStateWithLifecycle()
        val isBtEnabled by btManager.isEnabled.collectAsStateWithLifecycle()
        val btLastError by btManager.lastError.collectAsStateWithLifecycle()

        var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
        var hasBtPerm by remember { mutableStateOf(btManager.hasCorePermissions()) }
        var statusText by remember { mutableStateOf<String?>(null) }
        var sendingAddress by remember { mutableStateOf<String?>(null) }
        var nfcServedCount by remember { mutableIntStateOf(0) }
        val nfcCap = remember(context, selectedTab) { NfcNearbyHelper.getCapability(context) }

        val cleanUrl = remember(urlToSend) { BrowserSecurity.stripTrackingParams(urlToSend) }

        val btPermLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            hasBtPerm = btManager.hasCorePermissions()
            btManager.refreshState()
            if (!hasBtPerm) {
                statusText = "Без разрешений «Устройства поблизости» Bluetooth-передача недоступна."
            } else {
                statusText = null
            }
        }

        val enableBtLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) {
            btManager.refreshState()
            if (!btManager.isBluetoothEnabled()) {
                statusText = "Bluetooth остался выключен. Включите его в шторке или настройках."
            }
        }

        // Refresh Bluetooth state & permissions whenever returning from system dialogs/settings
        DisposableEffect(lifecycleOwner, btManager) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    hasBtPerm = btManager.hasCorePermissions()
                    btManager.refreshState()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        // Lifecycle cleanup
        DisposableEffect(Unit) {
            onDispose {
                NfcShareState.stopBroadcasting()
                activity?.let { NfcNearbyHelper.disableReaderMode(it) }
                btManager.release()
            }
        }

        // Manage active mode cleanly per tab; cancelling this LaunchedEffect stops RFCOMM server automatically
        LaunchedEffect(selectedTab, cleanUrl, hasBtPerm, isBtEnabled) {
            statusText = null
            btManager.clearError()
            NfcShareState.stopBroadcasting()
            activity?.let { NfcNearbyHelper.disableReaderMode(it) }
            btManager.stopDiscovery()
            btManager.stopListening()

            when (selectedTab) {
                NearbyShareTab.BLUETOOTH -> {
                    if (hasBtPerm && isBtEnabled) {
                        delay(220L) // Let adapter finish STATE_TURNING_ON on HyperOS/MIUI
                        btManager.loadBondedDevices()
                    }
                }
                NearbyShareTab.NFC -> {
                    if (nfcCap.hasNfcHardware && nfcCap.hasHceSupport && nfcCap.isEnabled && cleanUrl.isNotBlank()) {
                        nfcServedCount = 0
                        NfcShareState.onTagServedListener = {
                            nfcServedCount = NfcShareState.readCount.get()
                        }
                        NfcShareState.startBroadcasting(cleanUrl)
                    }
                }
                NearbyShareTab.RECEIVE -> {
                    if (activity != null && nfcCap.hasNfcHardware && nfcCap.isEnabled) {
                        NfcNearbyHelper.enableReaderMode(activity) { received ->
                            onUrlReceived(received, "NFC")
                        }
                    }
                    if (hasBtPerm && isBtEnabled) {
                        delay(220L)
                        btManager.listenForIncomingUrl(httpsOnly = httpsOnly) { received ->
                            val uiActivity = activity
                            if (uiActivity != null && !uiActivity.isFinishing && !uiActivity.isDestroyed) {
                                uiActivity.runOnUiThread {
                                    onUrlReceived(received, "Bluetooth")
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when (selectedTab) {
                            NearbyShareTab.BLUETOOTH -> Icons.Rounded.Bluetooth
                            NearbyShareTab.NFC -> Icons.Rounded.Nfc
                            NearbyShareTab.RECEIVE -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.nearby_share_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("nearby_share_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Symmetrical sliding-pill segmented mode selector
            val tabs = remember {
                listOf(
                    NearbyShareTab.BLUETOOTH to "Bluetooth",
                    NearbyShareTab.NFC to "NFC",
                    NearbyShareTab.RECEIVE to "Принять",
                )
            }
            val selectedIdx = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .padding(4.dp),
            ) {
                val segmentWidth = maxWidth / tabs.size
                val indicatorOffset by animateDpAsState(
                    targetValue = segmentWidth * selectedIdx,
                    animationSpec = EwMotion.SpatialSpringDp,
                    label = "nearby_tab_pill_offset",
                )
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { (tab, label) ->
                        val active = tab == selectedTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { selectedTab = tab }
                                .testTag("nearby_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                                },
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        (fadeIn(EwMotion.enterTween(220)) + scaleIn(initialScale = 0.96f, animationSpec = EwMotion.enterTween(240)))
                            .togetherWith(fadeOut(EwMotion.exitTween(130)) + scaleOut(targetScale = 0.97f, animationSpec = EwMotion.exitTween(130)))
                    },
                    label = "nearby_tab_content",
                ) { activeTab ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (activeTab) {
                    NearbyShareTab.BLUETOOTH -> {
                        when {
                            !btManager.isBluetoothAvailable() -> {
                                Text(
                                    text = stringResource(R.string.bt_not_supported),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            !hasBtPerm -> {
                                Text(
                                    text = stringResource(R.string.bt_permission_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = { btPermLauncher.launch(btManager.requiredPermissions()) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bt_grant_permission_button"),
                                ) {
                                    Text(stringResource(R.string.permission_action_allow))
                                }
                            }
                            !isBtEnabled -> {
                                Text(
                                    text = stringResource(R.string.bt_disabled_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        if (!btManager.hasConnectPermission()) {
                                            btPermLauncher.launch(btManager.requiredPermissions())
                                            return@Button
                                        }
                                        try {
                                            enableBtLauncher.launch(btManager.createEnableBluetoothIntent())
                                        } catch (_: Throwable) {
                                            try {
                                                context.startActivity(btManager.createBluetoothSettingsIntent())
                                            } catch (_: Throwable) {
                                                statusText = "Включите Bluetooth в настройках телефона"
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bt_enable_button"),
                                ) {
                                    Text(stringResource(R.string.bt_enable_action))
                                }
                                if (!statusText.isNullOrBlank()) {
                                    Text(
                                        text = statusText.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { btManager.startDiscovery() },
                                        enabled = !isScanning,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("bt_scan_button"),
                                    ) {
                                        if (isScanning) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isScanning) "Поиск…" else "Найти рядом", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, cleanUrl)
                                            }
                                            try {
                                                context.startActivity(Intent.createChooser(intent, "Отправить ссылку"))
                                            } catch (_: Throwable) {
                                            }
                                        },
                                        modifier = Modifier.testTag("bt_system_share_button"),
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Quick Share", modifier = Modifier.size(16.dp))
                                    }
                                }

                                val shownStatus = statusText ?: btLastError
                                if (!shownStatus.isNullOrBlank()) {
                                    Surface(
                                        shape = EwShapes.Card,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = shownStatus,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }

                                if (peers.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.bt_empty_peers),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 220.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        peers.forEach { peer ->
                                            val isSending = sendingAddress == peer.address
                                            Surface(
                                                shape = EwShapes.Card,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = sendingAddress == null) {
                                                        if (cleanUrl.isBlank()) {
                                                            statusText = "Нет ссылки для отправки"
                                                            return@clickable
                                                        }
                                                        sendingAddress = peer.address
                                                        statusText = "Подключение к ${peer.name}…"
                                                        scope.launch {
                                                            val res = btManager.sendUrlToPeer(peer.address, cleanUrl)
                                                            sendingAddress = null
                                                            statusText = res.fold(
                                                                onSuccess = { "Ссылка успешно отправлена на ${peer.name} ✓" },
                                                                onFailure = { "Не удалось отправить: ${it.localizedMessage ?: "откройте «Принять» на втором телефоне"}" },
                                                            )
                                                        }
                                                    },
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = if (peer.isBonded) Icons.Rounded.PhoneAndroid else Icons.Rounded.Devices,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = peer.name,
                                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = if (peer.isBonded) "Сопряжено" else "Найдено рядом",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    if (isSending) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(18.dp),
                                                            strokeWidth = 2.dp,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    NearbyShareTab.NFC -> {
                        when {
                            !nfcCap.hasNfcHardware || !nfcCap.hasHceSupport -> {
                                Text(
                                    text = stringResource(R.string.nfc_not_supported),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            !nfcCap.isEnabled -> {
                                Text(
                                    text = stringResource(R.string.nfc_disabled_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                                        } catch (_: Exception) {
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("nfc_open_settings_button"),
                                ) {
                                    Text(stringResource(R.string.nfc_open_settings))
                                }
                            }
                            else -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    PulseWaveBeacon(
                                        icon = Icons.Rounded.Nfc,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = stringResource(R.string.nfc_ready_to_tap),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = stringResource(R.string.nfc_hce_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (nfcServedCount > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Передано по NFC: $nfcServedCount",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    NearbyShareTab.RECEIVE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PulseWaveBeacon(
                                icon = Icons.Rounded.Download,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.nearby_receive_waiting),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                            )
                            val activeChannels = buildList {
                                if (nfcCap.hasNfcHardware && nfcCap.isEnabled) add("NFC")
                                if (isListening) add("Bluetooth")
                            }.joinToString(" + ").ifEmpty { "включите Bluetooth или NFC" }
                            Text(
                                text = "Активно: $activeChannels",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (hasBtPerm && isBtEnabled) {
                                OutlinedButton(
                                    onClick = {
                                        if (!btManager.hasAdvertisePermission()) {
                                            btPermLauncher.launch(btManager.requiredPermissions())
                                            return@OutlinedButton
                                        }
                                        try {
                                            context.startActivity(btManager.createDiscoverableIntent(120))
                                        } catch (_: Throwable) {
                                            try {
                                                context.startActivity(btManager.createBluetoothSettingsIntent())
                                            } catch (_: Throwable) {
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("bt_make_discoverable_button"),
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Сделать видимым (2 мин)")
                                }
                            } else if (!hasBtPerm && btManager.isBluetoothAvailable()) {
                                OutlinedButton(
                                    onClick = { btPermLauncher.launch(btManager.requiredPermissions()) },
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Включить приём по Bluetooth")
                                }
                            } else if (!isBtEnabled && btManager.isBluetoothAvailable()) {
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            enableBtLauncher.launch(btManager.createEnableBluetoothIntent())
                                        } catch (_: Throwable) {
                                            try {
                                                context.startActivity(btManager.createBluetoothSettingsIntent())
                                            } catch (_: Throwable) {
                                            }
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.bt_enable_action))
                                }
                            }
                        }
                    }
                    }
                    }
                }
        }
    }
}

@Composable
private fun PulseWaveBeacon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
) {
    val transition = rememberInfiniteTransition(label = "nearby_pulse")
    val p1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(EwMotion.enterTween(1650), RepeatMode.Restart),
        label = "pulse_1",
    )
    val p2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            EwMotion.enterTween(1650, delayMillis = 820),
            RepeatMode.Restart,
        ),
        label = "pulse_2",
    )

    Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val maxR = size.minDimension / 2f
            drawCircle(
                color = color.copy(alpha = (1f - p1) * 0.45f),
                radius = maxR * (0.35f + p1 * 0.65f),
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = color.copy(alpha = (1f - p2) * 0.45f),
                radius = maxR * (0.35f + p2 * 0.65f),
                style = Stroke(width = 3.dp.toPx()),
            )
        }
        Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.16f),
            modifier = Modifier.size(54.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

/**
 * Confirmation dialog shown whenever a link arrives via NFC or Bluetooth.
 * Never opens received URLs automatically.
 */
@Composable
fun ReceivedNearbyUrlDialog(
    url: String?,
    viaChannel: String,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    var lastUrl by remember { mutableStateOf(url.orEmpty()) }
    var lastChannel by remember { mutableStateOf(viaChannel) }
    if (!url.isNullOrBlank()) {
        lastUrl = url
        lastChannel = viaChannel
    }
    val isVisible = !url.isNullOrBlank()
    val shownUrl = lastUrl
    val shownChannel = lastChannel

    FrostedOverlayDialog(
        visible = isVisible,
        onDismiss = onDismiss,
        maxWidth = 420.dp,
        cornerRadius = 28.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "received_url_dialog",
    ) {
        val context = LocalContext.current
        val spoofWarning = remember(shownUrl) { BrowserSecurity.detectSpoofWarning(shownUrl) }
        val displayHost = remember(shownUrl) {
            BrowserSecurity.formatSafeDisplayHost(shownUrl).ifBlank { shownUrl }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            (if (spoofWarning != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                .copy(alpha = 0.16f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (spoofWarning != null) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (spoofWarning != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Получена ссылка ($shownChannel)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = displayHost,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = shownUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (spoofWarning != null) {
                Surface(
                    shape = EwShapes.Card,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = spoofWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("url", shownUrl))
                        Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                ) {
                    Text("Копия")
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.file_picker_cancel))
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { onOpen(shownUrl) },
                    modifier = Modifier.testTag("received_url_open_button"),
                ) {
                    Text(stringResource(R.string.external_intent_open))
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
