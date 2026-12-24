package com.example.core.share

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class NearbyBluetoothPeer(
    val address: String,
    val name: String,
    val isBonded: Boolean,
)

/**
 * Reliable, crash-safe Bluetooth Classic RFCOMM link sharing manager.
 * Hardened for Android 12–16 / HyperOS (Poco F6) runtime permission changes,
 * mid-transition Bluetooth state (`STATE_TURNING_ON`), and Binder/SecurityExceptions.
 */
class BluetoothNearbyShareManager(context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager? = try {
        appContext.getSystemService(BluetoothManager::class.java)
    } catch (_: Throwable) {
        null
    }
    private val adapter: BluetoothAdapter?
        get() = try {
            bluetoothManager?.adapter
        } catch (_: Throwable) {
            null
        }

    private val _peers = MutableStateFlow<List<NearbyBluetoothPeer>>(emptyList())
    val peers: StateFlow<List<NearbyBluetoothPeer>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isEnabled = MutableStateFlow(readEnabledSafely())
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val socketLock = Any()
    @Volatile
    private var serverSocket: BluetoothServerSocket? = null
    private var discoveryReceiverRegistered = false
    private var stateReceiverRegistered = false

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            when (state) {
                BluetoothAdapter.STATE_ON -> {
                    _isEnabled.value = true
                    _lastError.value = null
                }
                BluetoothAdapter.STATE_OFF,
                BluetoothAdapter.STATE_TURNING_OFF,
                -> {
                    _isEnabled.value = false
                    _isScanning.value = false
                    stopListening()
                }
            }
        }
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            try {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(
                                    BluetoothDevice.EXTRA_DEVICE,
                                    BluetoothDevice::class.java,
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        if (device == null || !hasConnectPermission()) return

                        val addr = try {
                            device.address
                        } catch (_: Throwable) {
                            null
                        } ?: return

                        val rawName = try {
                            device.name
                        } catch (_: Throwable) {
                            null
                        }
                        val displayName = rawName?.takeIf { it.isNotBlank() } ?: addr
                        val isBonded = try {
                            device.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: Throwable) {
                            false
                        }
                        addOrUpdatePeer(NearbyBluetoothPeer(addr, displayName, isBonded))
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isScanning.value = false
                    }
                }
            } catch (_: Throwable) {
                _isScanning.value = false
            }
        }
    }

    init {
        registerStateReceiverIfNeeded()
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        )
    } else {
        arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
        )
    }

    fun hasConnectPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        checkPermissionSafely(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        true
    }

    fun hasScanPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        checkPermissionSafely(Manifest.permission.BLUETOOTH_SCAN)
    } else {
        true
    }

    fun hasAdvertisePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        checkPermissionSafely(Manifest.permission.BLUETOOTH_ADVERTISE)
    } else {
        true
    }

    fun hasAllPermissions(): Boolean = requiredPermissions().all(::checkPermissionSafely)

    fun hasCorePermissions(): Boolean = hasConnectPermission() && hasScanPermission()

    private fun checkPermissionSafely(permission: String): Boolean = try {
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun isBluetoothAvailable(): Boolean = adapter != null

    fun isBluetoothEnabled(): Boolean {
        val enabled = readEnabledSafely()
        if (_isEnabled.value != enabled) {
            _isEnabled.value = enabled
        }
        return enabled
    }

    fun refreshState() {
        _isEnabled.value = readEnabledSafely()
    }

    private fun readEnabledSafely(): Boolean = try {
        adapter?.isEnabled == true
    } catch (_: Throwable) {
        false
    }

    @SuppressLint("MissingPermission")
    fun loadBondedDevices() {
        if (!hasConnectPermission() || !isBluetoothEnabled()) return
        val bonded = try {
            adapter?.bondedDevices.orEmpty().mapNotNull { device ->
                try {
                    val addr = device.address ?: return@mapNotNull null
                    val name = try {
                        device.name
                    } catch (_: Throwable) {
                        null
                    }?.takeIf { it.isNotBlank() } ?: addr
                    NearbyBluetoothPeer(address = addr, name = name, isBonded = true)
                } catch (_: Throwable) {
                    null
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        val currentMap = _peers.value.associateBy { it.address }.toMutableMap()
        bonded.forEach { currentMap[it.address] = it }
        _peers.value = currentMap.values.sortedWith(
            compareByDescending<NearbyBluetoothPeer> { it.isBonded }.thenBy { it.name.lowercase() },
        )
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(): Boolean {
        _lastError.value = null
        val bt = adapter ?: run {
            _lastError.value = "Bluetooth недоступен на этом устройстве"
            return false
        }
        if (!hasScanPermission() || !hasConnectPermission()) {
            _lastError.value = "Нужны разрешения «Устройства поблизости»"
            return false
        }
        if (!isBluetoothEnabled()) {
            _lastError.value = "Bluetooth выключен"
            return false
        }
        loadBondedDevices()
        registerDiscoveryReceiverIfNeeded()
        return try {
            val alreadyDiscovering = try {
                bt.isDiscovering
            } catch (_: Throwable) {
                false
            }
            if (alreadyDiscovering) {
                try {
                    bt.cancelDiscovery()
                } catch (_: Throwable) {
                }
            }
            val started = bt.startDiscovery()
            _isScanning.value = started
            if (!started) {
                _lastError.value = "Не удалось запустить поиск устройств. Попробуйте ещё раз."
            }
            started
        } catch (t: Throwable) {
            _isScanning.value = false
            _lastError.value = "Ошибка поиска Bluetooth: ${t.localizedMessage ?: "нет доступа"}"
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        try {
            if (hasScanPermission()) {
                val bt = adapter
                if (bt != null && readEnabledSafely()) {
                    bt.cancelDiscovery()
                }
            }
        } catch (_: Throwable) {
        }
        _isScanning.value = false
        unregisterDiscoveryReceiverIfNeeded()
    }

    @SuppressLint("MissingPermission")
    suspend fun sendUrlToPeer(
        address: String,
        url: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bt = adapter ?: return@withContext Result.failure(IllegalStateException("Bluetooth недоступен"))
        if (!readEnabledSafely()) return@withContext Result.failure(IllegalStateException("Bluetooth выключен"))
        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("Нет разрешения Bluetooth"))
        }
        if (!BluetoothAdapter.checkBluetoothAddress(address)) {
            return@withContext Result.failure(IllegalArgumentException("Некорректный адрес устройства"))
        }

        try {
            if (hasScanPermission() && bt.isDiscovering) {
                bt.cancelDiscovery()
            }
        } catch (_: Throwable) {
        }

        val device = try {
            bt.getRemoteDevice(address)
        } catch (t: Throwable) {
            return@withContext Result.failure(t)
        }

        // Try insecure RFCOMM first (no PIN prompt), then fall back to secure RFCOMM.
        val attempts = listOf(
            { device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID) },
            { device.createRfcommSocketToServiceRecord(SERVICE_UUID) },
        )

        var lastError: Throwable? = null
        for (factory in attempts) {
            var socket: BluetoothSocket? = null
            val watchdog = launch {
                delay(CONNECT_TIMEOUT_MS)
                try {
                    socket?.close()
                } catch (_: Throwable) {
                }
            }
            try {
                socket = factory()
                socket.connect()
                watchdog.cancel()
                val acked = NearbyShareProtocol.writeFrameAndAwaitAck(
                    output = socket.outputStream,
                    input = socket.inputStream,
                    url = url,
                )
                if (acked) {
                    return@withContext Result.success(Unit)
                } else {
                    lastError = IOException("Получатель отклонил ссылку")
                }
            } catch (ce: CancellationException) {
                watchdog.cancel()
                throw ce
            } catch (t: Throwable) {
                watchdog.cancel()
                lastError = t
            } finally {
                watchdog.cancel()
                try {
                    socket?.close()
                } catch (_: Throwable) {
                }
            }
        }
        Result.failure(
            lastError ?: IOException("Не удалось подключиться. Откройте режим «Принять» на втором телефоне."),
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun listenForIncomingUrl(
        httpsOnly: Boolean = false,
        onUrlReceived: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val bt = adapter ?: return@withContext
        if (!readEnabledSafely() || !hasConnectPermission()) return@withContext

        closeServerSocket()
        var createdServer: BluetoothServerSocket? = null
        try {
            createdServer = try {
                bt.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            } catch (_: Throwable) {
                bt.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            }
            val stillActive = currentCoroutineContext().isActive
            synchronized(socketLock) {
                if (!stillActive) {
                    try {
                        createdServer.close()
                    } catch (_: Throwable) {
                    }
                    return@withContext
                }
                serverSocket = createdServer
            }
            _isListening.value = true

            while (currentCoroutineContext().isActive) {
                val client = try {
                    createdServer.accept()
                } catch (_: Throwable) {
                    break
                }
                try {
                    client.use { sock ->
                        val url = NearbyShareProtocol.readFrameAndSendAck(
                            input = sock.inputStream,
                            output = sock.outputStream,
                            httpsOnly = httpsOnly,
                        )
                        if (!url.isNullOrBlank()) {
                            onUrlReceived(url)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _lastError.value = "Не удалось открыть приём по Bluetooth: ${t.localizedMessage ?: "ошибка"}"
        } finally {
            synchronized(socketLock) {
                if (serverSocket === createdServer) {
                    serverSocket = null
                }
            }
            try {
                createdServer?.close()
            } catch (_: Throwable) {
            }
            _isListening.value = false
        }
    }

    fun stopListening() {
        closeServerSocket()
        _isListening.value = false
    }

    private fun closeServerSocket() {
        val toClose = synchronized(socketLock) {
            val s = serverSocket
            serverSocket = null
            s
        }
        try {
            toClose?.close()
        } catch (_: Throwable) {
        }
    }

    fun createEnableBluetoothIntent(): Intent =
        Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)

    fun createBluetoothSettingsIntent(): Intent =
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS)

    fun createDiscoverableIntent(durationSeconds: Int = 120): Intent =
        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, durationSeconds.coerceIn(60, 300))
        }

    fun clearError() {
        _lastError.value = null
    }

    fun release() {
        stopDiscovery()
        stopListening()
        unregisterStateReceiverIfNeeded()
    }

    private fun addOrUpdatePeer(peer: NearbyBluetoothPeer) {
        val current = _peers.value.toMutableList()
        val idx = current.indexOfFirst { it.address == peer.address }
        if (idx >= 0) {
            current[idx] = peer
        } else {
            current.add(peer)
        }
        _peers.value = current.sortedWith(
            compareByDescending<NearbyBluetoothPeer> { it.isBonded }.thenBy { it.name.lowercase() },
        )
    }

    private fun registerStateReceiverIfNeeded() {
        if (stateReceiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        try {
            ContextCompat.registerReceiver(
                appContext,
                stateReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            stateReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterStateReceiverIfNeeded() {
        if (!stateReceiverRegistered) return
        try {
            appContext.unregisterReceiver(stateReceiver)
        } catch (_: Throwable) {
        }
        stateReceiverRegistered = false
    }

    private fun registerDiscoveryReceiverIfNeeded() {
        if (discoveryReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        try {
            ContextCompat.registerReceiver(
                appContext,
                discoveryReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            discoveryReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterDiscoveryReceiverIfNeeded() {
        if (!discoveryReceiverRegistered) return
        try {
            appContext.unregisterReceiver(discoveryReceiver)
        } catch (_: Throwable) {
        }
        discoveryReceiverRegistered = false
    }

    companion object {
        const val SERVICE_NAME = "EugeneWLinkShare"
        val SERVICE_UUID: UUID = UUID.fromString("e7b93f80-6c4d-4f6a-9a4e-8f5b2c1d0a77")
        private const val CONNECT_TIMEOUT_MS = 12_000L
    }
}
