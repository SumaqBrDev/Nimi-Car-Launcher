package com.antigravity.nimilauncher.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

private fun uuid16(short: Int): UUID = UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(short))

private val ServiceFff0 = uuid16(0xFFF0)
private val NotifyFff1 = uuid16(0xFFF1)
private val WriteFff2 = uuid16(0xFFF2)
private val ServiceFfe0 = uuid16(0xFFE0)
private val SerialFfe1 = uuid16(0xFFE1)
private val ClientConfig = uuid16(0x2902)

private const val CONNECT_TIMEOUT_MS = 10_000L
private const val STEP_TIMEOUT_MS = 5_000L
private const val WRITE_CHUNK_BYTES = 20
private const val UNACKED_WRITE_GAP_MS = 20L
private const val MAX_PENDING_CHUNKS = 256

private fun BluetoothGattCharacteristic.canNotify(): Boolean =
    properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

private fun BluetoothGattCharacteristic.canWrite(): Boolean =
    properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0

/**
 * BLE UART link to an ELM327 adapter. Endpoints are discovered at runtime: the FFF0 service with notify
 * on FFF1 and write on FFF2 is preferred, otherwise the FFE0 service with FFE1 doing both.
 */
@SuppressLint("MissingPermission")
class BleUartTransport(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val address: String,
) : ObdTransport {

    private var gatt: BluetoothGatt? = null
    private var writeEndpoint: BluetoothGattCharacteristic? = null
    private val buffer = PromptBuffer()
    // Bounded so a streaming adapter cannot exhaust memory between reads; stale chunks are dropped first.
    private val incoming = Channel<String>(MAX_PENDING_CHUNKS, BufferOverflow.DROP_OLDEST)
    private val connected = CompletableDeferred<Unit>()
    private val servicesFound = CompletableDeferred<Unit>()
    private var descriptorWritten = CompletableDeferred<Int>()
    private var characteristicWritten = CompletableDeferred<Int>()

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                fail(IOException("BLE link lost (status $status)"))
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                servicesFound.complete(Unit)
            } else {
                servicesFound.completeExceptionally(IOException("Service discovery failed (status $status)"))
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            descriptorWritten.complete(status)
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            characteristicWritten.complete(status)
        }

        // Android 13+ delivers the payload here; older versions call the deprecated overload below.
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            incoming.trySend(String(value, Charsets.US_ASCII))
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            characteristic.value?.let { incoming.trySend(String(it, Charsets.US_ASCII)) }
        }
    }

    /** Fails every pending step so callers blocked on the link see the loss immediately. */
    private fun fail(cause: IOException) {
        connected.completeExceptionally(cause)
        servicesFound.completeExceptionally(cause)
        descriptorWritten.completeExceptionally(cause)
        characteristicWritten.completeExceptionally(cause)
        incoming.close(cause)
    }

    override suspend fun connect() {
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            throw IOException("Invalid adapter address", e)
        }
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        awaitStep(connected, CONNECT_TIMEOUT_MS, "BLE connection timed out")
        val link = gatt ?: throw IOException("Not connected")
        if (!link.discoverServices()) throw IOException("Could not start service discovery")
        awaitStep(servicesFound, CONNECT_TIMEOUT_MS, "BLE service discovery timed out")
        val (notify, write) = selectEndpoints(link) ?: throw IOException("No UART service found on the adapter")
        writeEndpoint = write
        enableNotifications(link, notify)
    }

    private suspend fun <T> awaitStep(step: CompletableDeferred<T>, timeoutMs: Long, timeoutMessage: String): T =
        withTimeoutOrNull(timeoutMs) { step.await() } ?: throw IOException(timeoutMessage)

    private fun selectEndpoints(link: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        link.getService(ServiceFff0)?.let { service ->
            val notify = service.getCharacteristic(NotifyFff1)
            val write = service.getCharacteristic(WriteFff2)
            if (notify != null && write != null && notify.canNotify() && write.canWrite()) return notify to write
        }
        link.getService(ServiceFfe0)?.getCharacteristic(SerialFfe1)?.let { serial ->
            if (serial.canNotify() && serial.canWrite()) return serial to serial
        }
        return null
    }

    private suspend fun enableNotifications(link: BluetoothGatt, notify: BluetoothGattCharacteristic) {
        if (!link.setCharacteristicNotification(notify, true)) throw IOException("Could not enable notifications")
        val config = notify.getDescriptor(ClientConfig) ?: return
        val value = if (notify.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        descriptorWritten = CompletableDeferred()
        if (!startDescriptorWrite(link, config, value)) throw IOException("Could not write the notification descriptor")
        val status = awaitStep(descriptorWritten, STEP_TIMEOUT_MS, "Notification setup timed out")
        if (status != BluetoothGatt.GATT_SUCCESS) throw IOException("Notification setup failed (status $status)")
    }

    @Suppress("DEPRECATION")
    private fun startDescriptorWrite(link: BluetoothGatt, descriptor: BluetoothGattDescriptor, value: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            link.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = value
            link.writeDescriptor(descriptor)
        }

    @Suppress("DEPRECATION")
    private fun startWrite(link: BluetoothGatt, endpoint: BluetoothGattCharacteristic, data: ByteArray, type: Int): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            link.writeCharacteristic(endpoint, data, type) == BluetoothStatusCodes.SUCCESS
        } else {
            endpoint.writeType = type
            endpoint.value = data
            link.writeCharacteristic(endpoint)
        }

    override suspend fun write(text: String) {
        val link = gatt ?: throw IOException("Not connected")
        val endpoint = writeEndpoint ?: throw IOException("Not connected")
        val acknowledged = endpoint.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
        val type = if (acknowledged) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        text.toByteArray(Charsets.US_ASCII).asList().chunked(WRITE_CHUNK_BYTES).forEach { piece ->
            characteristicWritten = CompletableDeferred()
            if (!startWrite(link, endpoint, piece.toByteArray(), type)) throw IOException("BLE write rejected")
            if (acknowledged) {
                val status = awaitStep(characteristicWritten, STEP_TIMEOUT_MS, "BLE write timed out")
                if (status != BluetoothGatt.GATT_SUCCESS) throw IOException("BLE write failed (status $status)")
            } else {
                delay(UNACKED_WRITE_GAP_MS)
            }
        }
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String {
        buffer.takeReply()?.let { return it }
        var reply: String? = null
        withTimeoutOrNull(timeoutMs) {
            while (reply == null) {
                buffer.append(incoming.receive())
                reply = buffer.takeReply()
            }
        }
        return reply ?: throw ObdTimeoutException("No answer from adapter")
    }

    override fun drain() {
        buffer.clear()
        // Drop late notifications; bounded so a streaming adapter cannot hold the caller.
        var dropped = 0
        while (dropped < MAX_PENDING_CHUNKS && incoming.tryReceive().isSuccess) dropped++
    }

    override fun close() {
        gatt?.let {
            it.disconnect()
            it.close()
        }
        gatt = null
        writeEndpoint = null
        incoming.close()
    }
}
