package com.antigravity.nimilauncher.data.radio

import com.antigravity.nimilauncher.data.HttpJson
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** An internet radio station as returned by the Radio Browser directory. */
data class RadioStation(
    val uuid: String,
    val name: String,
    val streamUrl: String,
    val favicon: String,
    val country: String,
    val countryCode: String,
    val tags: String,
    val codec: String,
    val bitrate: Int,
    val votes: Int,
    val clickCount: Int,
) {
    /** Short description line: country plus the first couple of genres. */
    val subtitle: String
        get() = listOf(country, tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(", "))
            .filter { it.isNotBlank() }
            .joinToString(" · ")
}

/** Station URLs come from a public directory, so only web streams may reach the player. */
internal fun isWebStreamUrl(url: String): Boolean =
    url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

/** A country or genre entry used to browse the directory. */
data class RadioFacet(val key: String, val label: String, val count: Int)

/** Sort order for station lists. */
enum class RadioSort(val order: String, val reverse: Boolean) {
    POPULARITY("clickcount", true),
    VOTES("votes", true),
    NAME("name", false),
    RECENT("changetimestamp", true),
}

/**
 * Client for the free Radio Browser API (no key). The mirror is discovered through
 * `all.api.radio-browser.info`, with `de1.api.radio-browser.info` as the fallback, and every request
 * identifies itself with the `NimiLauncher/1.0` user agent.
 */
class RadioBrowserApi {

    @Volatile
    private var servers: List<String> = emptyList()

    private val headers = mapOf("User-Agent" to USER_AGENT, "Accept" to "application/json")

    /** Stations of [countryCode] ordered by [sort], optionally limited to a radius around [near] (lat, lon). */
    suspend fun byCountry(countryCode: String, sort: RadioSort, near: Pair<Double, Double>? = null): List<RadioStation> {
        val params = linkedMapOf("countrycode" to countryCode)
        if (near != null) {
            params["geo_lat"] = near.first.toString()
            params["geo_long"] = near.second.toString()
            params["geo_distance"] = NEARBY_RADIUS_M.toString()
        }
        return search(params, sort)
    }

    /** Stations whose name contains [query]. */
    suspend fun byName(query: String, sort: RadioSort = RadioSort.POPULARITY): List<RadioStation> =
        search(mapOf("name" to query), sort)

    /** Stations tagged exactly with the genre [tag]. */
    suspend fun byTag(tag: String, sort: RadioSort = RadioSort.POPULARITY): List<RadioStation> =
        search(mapOf("tag" to tag, "tagExact" to "true"), sort)

    /** Countries that have working stations, largest first. */
    suspend fun countries(): List<RadioFacet> =
        getArray("/json/countries?order=stationcount&reverse=true&hidebroken=true")
            ?.objects()
            ?.mapNotNull { obj ->
                val code = obj.optString("iso_3166_1")
                val name = obj.optString("name")
                if (code.isBlank() || name.isBlank()) null else RadioFacet(code, name, obj.optInt("stationcount"))
            }
            .orEmpty()

    /** The most used genres (tags). */
    suspend fun tags(): List<RadioFacet> =
        getArray("/json/tags?order=stationcount&reverse=true&hidebroken=true&limit=$TAG_LIMIT")
            ?.objects()
            ?.mapNotNull { obj ->
                val name = obj.optString("name")
                if (name.isBlank()) null else RadioFacet(name, name, obj.optInt("stationcount"))
            }
            .orEmpty()

    /** Tells the directory that a station was played; the API asks clients to do this on every click. */
    suspend fun reportClick(uuid: String) {
        request("/json/url/${HttpJson.encode(uuid)}")
    }

    private suspend fun search(filters: Map<String, String>, sort: RadioSort): List<RadioStation> {
        val params = linkedMapOf<String, String>()
        params.putAll(filters)
        params["order"] = sort.order
        params["reverse"] = sort.reverse.toString()
        params["hidebroken"] = "true"
        params["limit"] = STATION_LIMIT.toString()
        return getArray("/json/stations/search?${HttpJson.form(params)}")
            ?.objects()
            ?.mapNotNull(::parseStation)
            .orEmpty()
    }

    /**
     * Picks the stream to play: the directory-resolved URL, unless it is plain http while the original URL is a
     * direct https stream (not a playlist file), in which case the encrypted one wins.
     */
    private fun streamUrlOf(obj: JSONObject): String {
        val resolved = obj.optString("url_resolved")
        val original = obj.optString("url")
        if (resolved.isBlank()) return original
        val upgrade = !resolved.startsWith("https:", ignoreCase = true) &&
            original.startsWith("https:", ignoreCase = true) &&
            PLAYLIST_EXTENSIONS.none { original.substringBefore('?').endsWith(it, ignoreCase = true) }
        return if (upgrade) original else resolved
    }

    private fun parseStation(obj: JSONObject): RadioStation? {
        val url = streamUrlOf(obj)
        val uuid = obj.optString("stationuuid")
        val name = obj.optString("name").trim()
        if (!isWebStreamUrl(url) || uuid.isBlank() || name.isEmpty()) return null
        return RadioStation(
            uuid = uuid,
            name = name,
            streamUrl = url,
            favicon = obj.optString("favicon"),
            country = obj.optString("country"),
            countryCode = obj.optString("countrycode"),
            tags = obj.optString("tags"),
            codec = obj.optString("codec"),
            bitrate = obj.optInt("bitrate"),
            votes = obj.optInt("votes"),
            clickCount = obj.optInt("clickcount"),
        )
    }

    private suspend fun getArray(path: String): JSONArray? {
        val body = request(path) ?: return null
        return try {
            JSONArray(body)
        } catch (_: JSONException) {
            null
        }
    }

    /** GET [path] on a discovered mirror, trying the other mirrors when one fails. Returns the body or null. */
    private suspend fun request(path: String): String? {
        for (host in mirrors()) {
            val result = HttpJson.request("https://$host$path", headers = headers)
            if (result != null && result.ok) return result.body
        }
        servers = emptyList()
        return null
    }

    private suspend fun mirrors(): List<String> {
        val known = servers
        if (known.isNotEmpty()) return known
        val list = (discover().shuffled() + FALLBACK_HOST).distinct()
        servers = list
        return list
    }

    private suspend fun discover(): List<String> {
        val result = HttpJson.request("https://$DISCOVERY_HOST/json/servers", headers = headers)
        if (result == null || !result.ok) return emptyList()
        return try {
            JSONArray(result.body).objects().map { it.optString("name") }.filter { it.isNotBlank() }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    companion object {
        /** User agent required by the Radio Browser usage rules. */
        const val USER_AGENT = "NimiLauncher/1.0"
        private const val DISCOVERY_HOST = "all.api.radio-browser.info"
        private const val FALLBACK_HOST = "de1.api.radio-browser.info"
        private const val STATION_LIMIT = 80
        private const val TAG_LIMIT = 80
        private const val NEARBY_RADIUS_M = 150_000
        private val PLAYLIST_EXTENSIONS = listOf(".pls", ".m3u", ".asx", ".xspf")
    }
}
