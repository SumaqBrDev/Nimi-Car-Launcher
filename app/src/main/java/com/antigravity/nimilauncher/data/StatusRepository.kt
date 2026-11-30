package com.antigravity.nimilauncher.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/** Connectivity summary shown in the status bar. */
data class NetworkState(
    val connected: Boolean = false,
    val wifi: Boolean = false,
    val cellular: Boolean = false,
    val wifiEnabled: Boolean = false,
)

/** Bluetooth summary. [deviceName] is the first connected audio/hands-free device. */
data class BluetoothState(
    val permission: Boolean = true,
    val available: Boolean = true,
    val enabled: Boolean = false,
    val deviceName: String? = null,
)

/** Network, Wi-Fi and Bluetooth status streams. */
class StatusRepository(private val context: Context) {

    /** Streams connectivity changes of the default network plus the Wi-Fi radio state. */
    fun network(): Flow<NetworkState> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)
        if (manager == null) {
            trySend(NetworkState())
            awaitClose { }
            return@callbackFlow
        }

        fun snapshot(): NetworkState {
            val caps = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            return NetworkState(
                connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
                cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
                wifiEnabled = wifiManager?.isWifiEnabled == true,
            )
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(snapshot()) }
            override fun onLost(network: Network) { trySend(snapshot()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(snapshot())
            }
        }
        trySend(snapshot())
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }

    /** Streams Bluetooth radio state and the connected device name. */
    fun bluetooth(): Flow<BluetoothState> = callbackFlow {
        val hasPermission = context.bluetoothAccessGranted()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !hasPermission) {
            trySend(BluetoothState(permission = hasPermission, available = adapter != null))
            awaitClose { }
            return@callbackFlow
        }

        val changes = Channel<Unit>(Channel.CONFLATED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                changes.trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        launch {
            trySend(readBluetooth(adapter))
            for (change in changes) {
                delay(PROFILE_SETTLE_MS)
                trySend(readBluetooth(adapter))
            }
        }
        awaitClose {
            context.unregisterReceiver(receiver)
            changes.close()
        }
    }

    private suspend fun readBluetooth(adapter: BluetoothAdapter): BluetoothState {
        val enabled = adapter.isEnabled
        val name = if (enabled) {
            listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)
                .firstNotNullOfOrNull { connectedDeviceName(adapter, it) }
        } else {
            null
        }
        return BluetoothState(enabled = enabled, deviceName = name)
    }

    /** Asks a Bluetooth profile proxy for its first connected device name. */
    @SuppressLint("MissingPermission")
    private suspend fun connectedDeviceName(adapter: BluetoothAdapter, profile: Int): String? =
        withTimeoutOrNull(PROXY_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val proxyRef = AtomicReference<BluetoothProfile?>()

                // Closes the proxy exactly once, whether the request finished, timed out or was cancelled.
                fun release() {
                    proxyRef.getAndSet(null)?.let { adapter.closeProfileProxy(profile, it) }
                }

                val listener = object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profileId: Int, proxy: BluetoothProfile) {
                        proxyRef.set(proxy)
                        if (!continuation.isActive) {
                            release()
                            return
                        }
                        val name = try {
                            proxy.connectedDevices.firstOrNull()?.name
                        } catch (_: SecurityException) {
                            null
                        } finally {
                            release()
                        }
                        if (continuation.isActive) continuation.resume(name)
                    }

                    override fun onServiceDisconnected(profileId: Int) = Unit
                }
                continuation.invokeOnCancellation { release() }
                val requested = adapter.getProfileProxy(context, listener, profile)
                if (!requested && continuation.isActive) continuation.resume(null)
            }
        }

    private companion object {
        const val PROFILE_SETTLE_MS = 800L
        const val PROXY_TIMEOUT_MS = 2000L
    }
}
