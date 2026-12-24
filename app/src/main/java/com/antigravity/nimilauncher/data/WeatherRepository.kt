package com.antigravity.nimilauncher.data

import androidx.annotation.StringRes
import com.antigravity.nimilauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Current conditions from Open-Meteo. */
data class Weather(
    val temperatureC: Double,
    val code: Int,
    val isDay: Boolean,
)

/** Fetches current weather from the keyless Open-Meteo API. */
class WeatherRepository {

    /** Returns current weather for the coordinates, or null when offline or the response is invalid. */
    suspend fun fetch(lat: Double, lon: Double): Weather? = withContext(Dispatchers.IO) {
        val url = URL(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,weather_code,is_day",
                lat, lon,
            ),
        )
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val body = connection.inputStream.use { it.readBytesCapped(MAX_RESPONSE_BYTES) }?.decodeToString()
                ?: return@withContext null
            val current = JSONObject(body).getJSONObject("current")
            Weather(
                temperatureC = current.getDouble("temperature_2m"),
                code = current.getInt("weather_code"),
                isDay = current.optInt("is_day", 1) == 1,
            )
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 8000
    }
}

/** Maps a WMO weather code to a human readable label. */
@StringRes
fun weatherLabel(code: Int): Int = when (code) {
    0 -> R.string.weather_clear
    1, 2 -> R.string.weather_partly_cloudy
    3 -> R.string.weather_overcast
    45, 48 -> R.string.weather_fog
    in 51..57 -> R.string.weather_drizzle
    in 61..67 -> R.string.weather_rain
    in 71..77, 85, 86 -> R.string.weather_snow
    in 80..82 -> R.string.weather_showers
    in 95..99 -> R.string.weather_thunder
    else -> R.string.weather_unknown
}
