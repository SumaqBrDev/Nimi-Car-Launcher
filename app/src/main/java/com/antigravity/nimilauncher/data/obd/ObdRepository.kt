package com.antigravity.nimilauncher.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import com.antigravity.nimilauncher.data.SettingsRepository
import com.antigravity.nimilauncher.data.bluetoothAccessGranted
import com.antigravity.nimilauncher.data.bleScanGranted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

private const val TAG = "ObdRepository"
private const val INITIAL_BACKOFF_MS = 5_000L
private const val MAX_BACKOFF_MS = 60_000L
private const val RECHECK_MS = 3_000L
private const val SCAN_DURATION_MS = 10_000L

/** The settings that decide whether and how the link runs. */
private data class ObdConfig(val enabled: Boolean, val adapter: ObdAdapter, val address: String)

/**
 * Single owner of the OBD-II link. While the feature is enabled and a UI is attached it keeps one
 * connection alive (reconnecting with backoff) and publishes [state]; otherwise it does nothing and never
 * touches Bluetooth. Also provides the device lists used to pick an adapter in settings.
 */
class ObdRepository(
    private val context: Context,
    settings: SettingsRepository,
    private val scope: CoroutineScope,
    /** Replaces the Bluetooth link with this feed when set (demo builds); null in normal builds. */
    private val demoFeed: Flow<ObdReadings>? = null,
) {
    private val _state = MutableStateFlow(ObdState())
    private val _scan = MutableStateFlow(ObdScanState())
    private val attached = MutableStateFlow(false)
    private val retryTick = MutableStateFlow(0)
    private var scanJob: Job? = null

    /** Connection status and the latest readings. */
    val state: StateFlow<ObdState> = _state.asStateFlow()

    /** Progress and results of the BLE device scan. */
    val scan: StateFlow<ObdScanState> = _scan.asStateFlow()

    init {
        val config = settings.settings
            .map { ObdConfig(it.obdEnabled, it.obdAdapter, it.obdDeviceAddress) }
            .distinctUntilChanged()
        scope.launch {
            combine(config, attached, retryTick) { cfg, active, _ -> cfg.takeIf { active && (demoFeed != null || it.enabled) } }
                .collectLatest { cfg ->
                    when {
                        cfg == null -> _state.value = ObdState()
                        // Demo builds feed readings regardless of the OBD settings.
                        demoFeed != null -> demoFeed.collect { _state.value = ObdState(ObdStatus.Connected, it, System.currentTimeMillis()) }
                        else -> maintain(cfg)
                    }
                }
        }
    }

    /** Marks whether a UI is using the link; the connection is dropped while no UI is attached. */
    fun setActive(active: Boolean) {
        attached.value = active
    }

    /** Drops the current connection attempt or backoff wait and tries again immediately. */
    fun reconnectNow() {
        retryTick.update { it + 1 }
    }

    /** Bonded Bluetooth devices, for picking a Classic adapter. Empty without the Bluetooth permission. */
    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<ObdDevice> {
        if (!context.bluetoothAccessGranted()) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty()
                .map { ObdDevice(it.name, it.address) }
                .sortedBy { it.name.orEmpty().lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    /** Starts a 10 second BLE scan; results accumulate in [scan]. Does nothing if one is already running. */
    fun startScan() {
        if (_scan.value.scanning) return
        scanJob = scope.launch {
            _scan.value = ObdScanState(scanning = true)
            try {
                withTimeoutOrNull(SCAN_DURATION_MS) {
                    scanDevices().collect { found -> _scan.update { it.withDevice(found) } }
                }
            } catch (_: IOException) {
                // The scan could not start or was aborted by the system; whatever was found stays listed.
            } catch (_: SecurityException) {
                // The scan permission was revoked mid-scan.
            } finally {
                _scan.update { it.copy(scanning = false) }
            }
        }
    }

    /** Stops a running scan early. */
    fun stopScan() {
        scanJob?.cancel()
    }

    private fun ObdScanState.withDevice(found: ObdDevice): ObdScanState {
        val known = devices.firstOrNull { it.address == found.address }
        val merged = when {
            known == null -> devices + found
            known.name == null && found.name != null -> devices.map { if (it.address == found.address) found else it }
            else -> devices
        }
        return copy(devices = merged.sortedWith(compareBy({ it.name == null }, { it.name.orEmpty().lowercase() })))
    }

    @SuppressLint("MissingPermission")
    private fun scanDevices(): Flow<ObdDevice> = callbackFlow {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val scanner = if (adapter?.isEnabled == true && context.bleScanGranted()) adapter.bluetoothLeScanner else null
        if (scanner == null) {
            close(IOException("BLE scanning is not available"))
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                val name = result.scanRecord?.deviceName ?: if (context.bluetoothAccessGranted()) {
                    try {
                        device.name
                    } catch (_: SecurityException) {
                        null
                    }
                } else {
                    null
                }
                trySend(ObdDevice(name, device.address))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IOException("BLE scan failed (error $errorCode)"))
            }
        }
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (_: SecurityException) {
                // Permission revoked while scanning; the scan dies with the process anyway.
            }
        }
    }

    /** Keeps trying to connect to [cfg] with exponential backoff until the coroutine is cancelled. */
    private suspend fun maintain(cfg: ObdConfig) {
        var backoffMs = INITIAL_BACKOFF_MS
        while (true) {
            val blocker = blockedBy(cfg)
            if (blocker != null) {
                _state.value = ObdState(blocker)
                delay(RECHECK_MS)
                continue
            }
            _state.value = ObdState(ObdStatus.Connecting)
            val message = try {
                runSession(cfg) { backoffMs = INITIAL_BACKOFF_MS }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                e.message ?: "I/O error"
            } catch (_: SecurityException) {
                "Bluetooth permission was revoked"
            } catch (e: Exception) {
                Log.e(TAG, "OBD session failed unexpectedly", e)
                e.message ?: "Unexpected error"
            }
            _state.value = ObdState(ObdStatus.Error(message))
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
        }
    }

    private fun blockedBy(cfg: ObdConfig): ObdStatus? {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        return when {
            !context.bluetoothAccessGranted() -> ObdStatus.NoPermission
            adapter == null -> ObdStatus.Error("Bluetooth is not available on this device")
            !adapter.isEnabled -> ObdStatus.BluetoothOff
            cfg.address.isBlank() -> ObdStatus.NoDevice
            else -> null
        }
    }

    /** One connection lifetime: connect, initialise, then publish readings until something fails. */
    private suspend fun runSession(cfg: ObdConfig, onConnected: () -> Unit): String {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: throw IOException("Bluetooth is not available on this device")
        val transport: ObdTransport = when (cfg.adapter.transport) {
            ObdTransportKind.CLASSIC -> ClassicSppTransport(adapter, cfg.address)
            ObdTransportKind.BLE -> BleUartTransport(context, adapter, cfg.address)
        }
        try {
            withContext(Dispatchers.IO) {
                transport.connect()
                val client = Elm327Client(transport, cfg.adapter)
                client.initialize()
                onConnected()
                _state.value = ObdState(ObdStatus.Connected, ObdReadings(), System.currentTimeMillis())
                client.poll { readings ->
                    _state.value = ObdState(ObdStatus.Connected, readings, System.currentTimeMillis())
                }
            }
        } finally {
            transport.close()
        }
        return "Connection closed"
    }
}
