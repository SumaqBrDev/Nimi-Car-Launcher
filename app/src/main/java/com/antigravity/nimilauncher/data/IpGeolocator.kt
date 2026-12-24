package com.antigravity.nimilauncher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Approximate position derived from the public IP address. */
data class IpPosition(val lat: Double, val lon: Double, val countryCode: String? = null)

/**
 * Keyless HTTPS IP geolocation. Tries [PRIMARY_URL] first and falls back to [FALLBACK_URL].
 * City-level precision only; callers must never derive speed from it.
 */
class IpGeolocator {

    /** Returns the approximate position, or null when offline or both services fail. */
    suspend fun locate(): IpPosition? = withContext(Dispatchers.IO) {
        fetch(PRIMARY_URL)?.let { return@withContext it }
        fetch(FALLBACK_URL)
    }

    private fun fetch(address: String): IpPosition? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.use { it.readBytesCapped(MAX_RESPONSE_BYTES) } ?: return null
            val json = JSONObject(body.decodeToString())
            if (json.optBoolean("error", false) || !json.optBoolean("success", true)) return null
            if (!json.has("latitude") || !json.has("longitude")) return null
            val lat = json.getDouble("latitude")
            val lon = json.getDouble("longitude")
            val country = json.optString("country_code").takeIf { it.length == 2 }?.uppercase()
            if (lat == 0.0 && lon == 0.0) null else IpPosition(lat, lon, country)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val PRIMARY_URL = "https://ipapi.co/json/"
        const val FALLBACK_URL = "https://ipwho.is/"
        const val TIMEOUT_MS = 8000
    }
}
