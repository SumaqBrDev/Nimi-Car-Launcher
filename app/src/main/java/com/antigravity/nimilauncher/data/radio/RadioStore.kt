package com.antigravity.nimilauncher.data.radio

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

private val Context.radioStore by preferencesDataStore(
    name = "radio_library",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Persists liked and recently played stations as JSON in a small dedicated DataStore. */
class RadioStore(private val context: Context) {

    private val favoritesKey = stringPreferencesKey("favorites")
    private val recentsKey = stringPreferencesKey("recents")

    private val safeData = context.radioStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val favorites: Flow<List<RadioStation>> = safeData.map { decode(it[favoritesKey]) }
    val recents: Flow<List<RadioStation>> = safeData.map { decode(it[recentsKey]) }

    /** Adds [station] to the favorites, or removes it when already there. */
    suspend fun toggleFavorite(station: RadioStation) {
        context.radioStore.edit { prefs ->
            val current = decode(prefs[favoritesKey])
            val next = if (current.any { it.uuid == station.uuid }) {
                current.filterNot { it.uuid == station.uuid }
            } else {
                listOf(station) + current
            }
            prefs[favoritesKey] = encode(next)
        }
    }

    /** Moves [station] to the top of the recents list, keeping the last [MAX_RECENTS]. */
    suspend fun addRecent(station: RadioStation) {
        context.radioStore.edit { prefs ->
            val current = decode(prefs[recentsKey]).filterNot { it.uuid == station.uuid }
            prefs[recentsKey] = encode((listOf(station) + current).take(MAX_RECENTS))
        }
    }

    private fun encode(stations: List<RadioStation>): String {
        val array = JSONArray()
        stations.forEach { s ->
            array.put(
                JSONObject()
                    .put("uuid", s.uuid).put("name", s.name).put("url", s.streamUrl)
                    .put("icon", s.favicon).put("country", s.country).put("cc", s.countryCode)
                    .put("tags", s.tags).put("codec", s.codec).put("bitrate", s.bitrate)
                    .put("votes", s.votes).put("clicks", s.clickCount),
            )
        }
        return array.toString()
    }

    private fun decode(raw: String?): List<RadioStation> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                RadioStation(
                    uuid = o.optString("uuid"),
                    name = o.optString("name"),
                    streamUrl = o.optString("url"),
                    favicon = o.optString("icon"),
                    country = o.optString("country"),
                    countryCode = o.optString("cc"),
                    tags = o.optString("tags"),
                    codec = o.optString("codec"),
                    bitrate = o.optInt("bitrate"),
                    votes = o.optInt("votes"),
                    clickCount = o.optInt("clicks"),
                ).takeIf { it.uuid.isNotBlank() && isWebStreamUrl(it.streamUrl) }
            }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    private companion object {
        const val MAX_RECENTS = 30
    }
}
