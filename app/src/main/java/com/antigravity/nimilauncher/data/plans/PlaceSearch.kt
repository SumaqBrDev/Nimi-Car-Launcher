package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.BuildConfig
import com.antigravity.nimilauncher.data.HttpJson
import com.antigravity.nimilauncher.data.HttpResult
import java.util.Locale

/** A place found in OpenStreetMap, so it may be stored. [detail] is the street, town and country. */
data class OsmPlace(val name: String, val detail: String, val lat: Double, val lon: Double)

/** A position that results should be near. */
data class SearchPoint(val lat: Double, val lon: Double)

/** Outcome of one search. */
sealed interface PlaceSearchResult {
    data class Found(val places: List<OsmPlace>) : PlaceSearchResult
    data object NoResults : PlaceSearchResult

    /** The server could not be reached. */
    data object Offline : PlaceSearchResult

    /** The server answered with [code] or with something unreadable; 429 means too many requests. */
    data class ServerError(val code: Int) : PlaceSearchResult
}

/**
 * OpenStreetMap place search through the public Photon server. The server is shared and fair-use:
 * search only when the user submits, never per keystroke.
 */
object PlaceSearch {
    private const val ENDPOINT = "https://photon.komoot.io/api/"
    private const val LIMIT = 10
    private const val MAX_BYTES = 1024 * 1024

    /**
     * Searches [query]. The [near] bias is sent rounded to one decimal (about 11 km), so the server
     * never receives an exact position. Cancellable.
     */
    suspend fun search(query: String, near: SearchPoint?): PlaceSearchResult = read(
        HttpJson.request(
            url = url(query, near),
            headers = mapOf(
                "User-Agent" to "NimiLauncher/${BuildConfig.VERSION_NAME}",
                "Accept-Language" to Locale.getDefault().toLanguageTag(),
            ),
            maxBytes = MAX_BYTES,
        ),
    )

    /** Request address for [query]; `lang` is omitted because the server rejects unsupported values. */
    fun url(query: String, near: SearchPoint?): String {
        val bias = near?.let { String.format(Locale.ROOT, "&lat=%.1f&lon=%.1f", it.lat, it.lon) }.orEmpty()
        return "$ENDPOINT?q=${HttpJson.encode(query.trim())}&limit=$LIMIT$bias"
    }

    /** Classifies a response; null means it never arrived. */
    fun read(response: HttpResult?): PlaceSearchResult {
        if (response == null) return PlaceSearchResult.Offline
        val places = if (response.ok) parse(response.body) else null
        return when {
            places == null -> PlaceSearchResult.ServerError(response.code)
            places.isEmpty() -> PlaceSearchResult.NoResults
            else -> PlaceSearchResult.Found(places)
        }
    }

    /** Places of a GeoJSON feature collection, skipping unusable features; null when [body] is not one. */
    fun parse(body: String): List<OsmPlace>? {
        val root = try {
            Json.parse(body)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val features = (root as? Map<*, *>)?.get("features") as? List<*> ?: return null
        return features.mapNotNull { place(it as? Map<*, *>) }
    }

    private fun place(feature: Map<*, *>?): OsmPlace? {
        val properties = feature?.get("properties") as? Map<*, *> ?: return null
        // GeoJSON order is longitude, then latitude.
        val position = (feature["geometry"] as? Map<*, *>)?.get("coordinates") as? List<*> ?: return null
        val lon = position.getOrNull(0) as? Double ?: return null
        val lat = position.getOrNull(1) as? Double ?: return null
        if (!validCoordinates(lat, lon)) return null
        fun text(key: String) = (properties[key] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val street = text("street")?.let { listOfNotNull(it, text("housenumber")).joinToString(" ") }
        val name = (text("name") ?: street ?: return null).take(MAX_NAME_LENGTH)
        val detail = listOfNotNull(street, text("city"), text("state"), text("country"))
            .distinctBy { it.lowercase() }
            .filterNot { it.equals(name, ignoreCase = true) }
            .joinToString(", ")
        return OsmPlace(name, detail, lat, lon)
    }
}
