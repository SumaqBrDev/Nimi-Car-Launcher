package com.antigravity.nimilauncher.data.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** ELM327 answers end with this character when the adapter is ready for the next command. */
internal const val PROMPT = '>'

/** Thrown when the adapter does not answer within the allowed time. */
class ObdTimeoutException(message: String) : IOException(message)

/** Byte pipe to an ELM327 adapter: send a command line, read the reply up to the '>' prompt. */
interface ObdTransport {
    /** Opens the link; throws [IOException] when the adapter cannot be reached. */
    suspend fun connect()

    /** Sends [text] verbatim. */
    suspend fun write(text: String)

    /** Reads text until the '>' prompt (excluded) or throws [ObdTimeoutException] after [timeoutMs]. */
    suspend fun readUntilPrompt(timeoutMs: Long): String

    /** Discards any unread input, such as late replies to a previous request. */
    fun drain()

    /** Releases the link; safe to call repeatedly and from any thread. */
    fun close()
}

private const val POLL_DELAY_MS = 40L
private const val NANOS_PER_MS = 1_000_000L
private const val READ_CHUNK = 256
private const val MAX_REPLY_CHARS = 4 * 1024
private const val MAX_DRAIN_BYTES = 4 * 1024

/** Accumulates incoming text and cuts it at the prompt. Shared by both transports. */
internal class PromptBuffer {
    private val text = StringBuilder()

    /** Throws [IOException], discarding the input, when it grows too large without a complete reply. */
    fun append(chunk: String) {
        text.append(chunk)
        if (text.length > MAX_REPLY_CHARS && text.indexOf(PROMPT.toString()) < 0) {
            clear()
            throw IOException("Adapter sent too much data without a prompt")
        }
    }

    fun clear() {
        text.setLength(0)
    }

    /** Returns the reply (without the prompt) when a full one is buffered, otherwise null. */
    fun takeReply(): String? {
        val end = text.indexOf(PROMPT.toString())
        if (end < 0) return null
        val reply = text.substring(0, end)
        text.delete(0, end + 1)
        return reply
    }
}

/** Polls [stream] into [buffer] until a reply is complete; the deadline applies even while data keeps coming. */
internal suspend fun readReply(stream: InputStream, buffer: PromptBuffer, timeoutMs: Long): String {
    val chunk = ByteArray(READ_CHUNK)
    val deadlineNs = System.nanoTime() + timeoutMs * NANOS_PER_MS
    var reply: String? = buffer.takeReply()
    while (reply == null) {
        val available = stream.available()
        if (available > 0) {
            val count = stream.read(chunk, 0, minOf(available, chunk.size))
            if (count < 0) throw IOException("Adapter closed the connection")
            buffer.append(String(chunk, 0, count, Charsets.US_ASCII))
            reply = buffer.takeReply()
        }
        if (reply == null) {
            if (System.nanoTime() >= deadlineNs) throw ObdTimeoutException("No answer from adapter")
            if (available <= 0) delay(POLL_DELAY_MS)
        }
    }
    return reply
}

/** Discards pending input, giving up after a bounded amount so a streaming adapter cannot hold the caller. */
internal fun discardInput(stream: InputStream) {
    val sink = ByteArray(READ_CHUNK)
    var discarded = 0
    while (discarded < MAX_DRAIN_BYTES && stream.available() > 0) {
        val count = stream.read(sink, 0, minOf(stream.available(), sink.size))
        if (count <= 0) return
        discarded += count
    }
}

/** Bluetooth Classic serial (SPP) link to a bonded ELM327 adapter. */
@SuppressLint("MissingPermission")
class ClassicSppTransport(
    private val adapter: BluetoothAdapter,
    private val address: String,
) : ObdTransport {

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val buffer = PromptBuffer()

    override suspend fun connect() {
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            throw IOException("Invalid adapter address", e)
        }
        try {
            adapter.cancelDiscovery()
        } catch (_: SecurityException) {
            // Without the scan permission (API 31+) this app cannot be scanning; connect anyway.
        }
        val opened = try {
            open(device.createRfcommSocketToServiceRecord(SPP_UUID))
        } catch (_: IOException) {
            open(device.createInsecureRfcommSocketToServiceRecord(SPP_UUID))
        }
        socket = opened
        input = opened.inputStream
        output = opened.outputStream
    }

    /** Connects [candidate] on an IO thread; closing it on cancellation unblocks the pending connect. */
    private suspend fun open(candidate: BluetoothSocket): BluetoothSocket = coroutineScope {
        val connecting = async(Dispatchers.IO) { candidate.connect() }
        try {
            connecting.await()
            candidate
        } catch (e: CancellationException) {
            candidate.close()
            throw e
        } catch (e: IOException) {
            candidate.close()
            throw e
        }
    }

    override suspend fun write(text: String) {
        val stream = output ?: throw IOException("Not connected")
        withContext(Dispatchers.IO) {
            stream.write(text.toByteArray(Charsets.US_ASCII))
            stream.flush()
        }
    }

    override suspend fun readUntilPrompt(timeoutMs: Long): String {
        val stream = input ?: throw IOException("Not connected")
        return withContext(Dispatchers.IO) { readReply(stream, buffer, timeoutMs) }
    }

    override fun drain() {
        buffer.clear()
        val stream = input ?: return
        try {
            discardInput(stream)
        } catch (_: IOException) {
            // A broken stream surfaces on the next read or write.
        }
    }

    override fun close() {
        try {
            socket?.close()
        } catch (_: IOException) {
            // Already closed.
        }
        socket = null
        input = null
        output = null
    }

    private companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
