package com.antigravity.nimilauncher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Result of a plain HTTP exchange; [body] is empty when the server sent none. */
data class HttpResult(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
}

/** Minimal blocking HTTP helpers (run on [Dispatchers.IO]) shared by the radio and Spotify clients. */
object HttpJson {

    private const val TIMEOUT_MS = 10_000

    /** Percent-encodes [value] for a query string or form body. */
    fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    /** Joins [params] into an `a=b&c=d` string. */
    fun form(params: Map<String, String>): String =
        params.entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }

    /** Sends a request and returns the status and body, or null on a network failure. */
    suspend fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): HttpResult? = withContext(Dispatchers.IO) {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return@withContext null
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
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            HttpResult(code, text)
        } catch (_: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
