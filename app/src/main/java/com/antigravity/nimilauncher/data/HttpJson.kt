package com.antigravity.nimilauncher.data

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Result of a plain HTTP exchange; [body] is empty when the server sent none. */
data class HttpResult(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
}

/** Largest response body accepted, far above what the radio, Spotify and weather endpoints return. */
internal const val MAX_RESPONSE_BYTES = 5 * 1024 * 1024

/** Reads the whole stream, or returns null as soon as it exceeds [maxBytes]. */
internal fun InputStream.readBytesCapped(maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toByteArray()
        out.write(buffer, 0, read)
        if (out.size() > maxBytes) return null
    }
}

/** Minimal blocking HTTP helpers (run on [Dispatchers.IO]) shared by the radio and Spotify clients. */
object HttpJson {

    private const val TIMEOUT_MS = 10_000

    /** Percent-encodes [value] for a query string or form body. */
    fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    /** Joins [params] into an `a=b&c=d` string. */
    fun form(params: Map<String, String>): String =
        params.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }

    /**
     * Sends a request and returns the status and body, or null on a network failure or a body over
     * [maxBytes]. Cancelling the caller closes the connection.
     */
    suspend fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        maxBytes: Int = MAX_RESPONSE_BYTES,
    ): HttpResult? = withContext(Dispatchers.IO) {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return@withContext null
        }
        // Blocking reads ignore coroutine cancellation; disconnecting from here aborts them.
        val closer = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val bytes = if (stream == null) ByteArray(0) else stream.use { it.readBytesCapped(maxBytes) }
            bytes?.let { HttpResult(code, it.decodeToString()) }
        } catch (_: IOException) {
            null
        } finally {
            closer.cancel()
        }
    }
}
