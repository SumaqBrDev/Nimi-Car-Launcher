package com.antigravity.nimilauncher.data.spotify

import android.content.Context
import android.content.pm.PackageManager
import com.antigravity.nimilauncher.data.HttpJson
import com.antigravity.nimilauncher.data.HttpResult
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What a library tile represents. */
enum class SpotifyKind { LIKED, PLAYLIST, ALBUM, TRACK }

/** A playlist, album, track or the Liked Songs collection shown as a tile. */
data class SpotifyItem(
    val id: String,
    val name: String,
    val subtitle: String,
    val imageUrl: String?,
    val uri: String,
    val kind: SpotifyKind,
)

/** The signed-in user's saved music. */
data class SpotifyLibrary(val playlists: List<SpotifyItem>, val albums: List<SpotifyItem>)

/** Search hits grouped by type. */
data class SpotifySearchResults(
    val playlists: List<SpotifyItem>,
    val albums: List<SpotifyItem>,
    val tracks: List<SpotifyItem>,
) {
    val all: List<SpotifyItem> get() = playlists + albums + tracks
}

/** Outcome of asking Spotify to start playback. */
enum class PlayOutcome {
    /** The Web API accepted the request. */
    STARTED,

    /** No Premium, no active device or another API refusal: the caller should open the Spotify app instead. */
    USE_APP,

    /** The session expired and could not be renewed. */
    SIGNED_OUT,

    /** The device cannot reach Spotify; the session is still valid. */
    OFFLINE,
}

/** Thin Spotify Web API client built on [SpotifyAuth] bearer tokens. */
class SpotifyApi(private val auth: SpotifyAuth, private val context: Context) : SpotifyDataSource {

    override val isConfigured: Boolean get() = auth.isConfigured

    override val signedIn: Flow<Boolean> get() = auth.signedIn

    override val mediaPackage: String = SpotifyDataSource.SPOTIFY_PACKAGE

    override fun isAppInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(SpotifyDataSource.SPOTIFY_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Loads playlists and saved albums, or null when signed out or the network failed. */
    override suspend fun library(): SpotifyLibrary? {
        val playlists = get("/me/playlists?limit=$PAGE") ?: return null
        val albums = get("/me/albums?limit=$PAGE")
        return SpotifyLibrary(
            playlists = playlists.items().mapNotNull { parsePlaylist(it) },
            albums = albums?.items()?.mapNotNull { parseAlbum(it.optJSONObject("album")) }.orEmpty(),
        )
    }

    /** Searches playlists, albums and tracks for [query]. */
    override suspend fun search(query: String): SpotifySearchResults? {
        val json = get("/search?type=playlist,album,track&limit=$SEARCH_PAGE&q=${HttpJson.encode(query)}") ?: return null
        return SpotifySearchResults(
            playlists = json.optJSONObject("playlists")?.items().orEmpty().mapNotNull { parsePlaylist(it) },
            albums = json.optJSONObject("albums")?.items().orEmpty().mapNotNull { parseAlbum(it) },
            tracks = json.optJSONObject("tracks")?.items().orEmpty().mapNotNull { parseTrack(it) },
        )
    }

    /**
     * Starts [item] on the active device, or on the first phone/other device when none is active.
     * Liked Songs plays the most recent saved tracks as a queue of URIs.
     */
    override suspend fun play(item: SpotifyItem): PlayOutcome {
        val body = when (item.kind) {
            SpotifyKind.LIKED -> {
                val uris = get("/me/tracks?limit=$LIKED_QUEUE")?.items().orEmpty()
                    .mapNotNull { it.optJSONObject("track")?.optString("uri")?.takeIf { uri -> uri.isNotBlank() } }
                if (uris.isEmpty()) return PlayOutcome.USE_APP
                JSONObject().put("uris", JSONArray(uris))
            }
            SpotifyKind.TRACK -> JSONObject().put("uris", JSONArray().put(item.uri))
            else -> JSONObject().put("context_uri", item.uri)
        }.toString()

        val first = send("PUT", "/me/player/play", body)
        if (first == null) return PlayOutcome.OFFLINE
        if (first.code == HTTP_UNAUTHORIZED) return PlayOutcome.SIGNED_OUT
        if (first.ok) return PlayOutcome.STARTED
        if (first.code != HTTP_NOT_FOUND) return PlayOutcome.USE_APP

        val device = pickDevice() ?: return PlayOutcome.USE_APP
        val retry = send("PUT", "/me/player/play?device_id=${HttpJson.encode(device)}", body)
        return if (retry != null && retry.ok) PlayOutcome.STARTED else PlayOutcome.USE_APP
    }

    private suspend fun pickDevice(): String? {
        val devices = get("/me/player/devices")?.optJSONArray("devices") ?: return null
        val list = (0 until devices.length()).mapNotNull { devices.optJSONObject(it) }
        val chosen = list.firstOrNull { it.optBoolean("is_active") }
            ?: list.firstOrNull { it.optString("type").equals("Smartphone", ignoreCase = true) }
            ?: list.firstOrNull()
        return chosen?.optString("id")?.takeIf { it.isNotBlank() }
    }

    private suspend fun get(path: String): JSONObject? {
        val result = send("GET", path, null) ?: return null
        if (!result.ok) return null
        return try {
            JSONObject(result.body)
        } catch (_: JSONException) {
            null
        }
    }

    /** Sends an authorised request, renewing the token and retrying once on a 401. */
    private suspend fun send(method: String, path: String, body: String?): HttpResult? {
        var token = auth.accessToken() ?: return missingToken()
        var result = exchange(method, path, body, token)
        if (result?.code == HTTP_UNAUTHORIZED) {
            token = auth.accessToken(forceRefresh = true) ?: return missingToken()
            result = exchange(method, path, body, token)
        }
        return result
    }

    /** A 401 when the session is gone, or null (offline) when it is stored but no token could be fetched. */
    private suspend fun missingToken(): HttpResult? =
        if (auth.hasSession()) null else HttpResult(HTTP_UNAUTHORIZED, "")

    private suspend fun exchange(method: String, path: String, body: String?, token: String): HttpResult? {
        val headers = buildMap {
            put("Authorization", "Bearer $token")
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
        }
        return HttpJson.request("$BASE$path", method = method, headers = headers, body = body)
    }

    private fun JSONObject.items(): List<JSONObject> {
        val array = optJSONArray("items") ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun parsePlaylist(obj: JSONObject?): SpotifyItem? {
        obj ?: return null
        val id = obj.optString("id")
        if (id.isBlank()) return null
        val owner = obj.optJSONObject("owner")?.optString("display_name").orEmpty()
        return SpotifyItem(id, obj.optString("name"), owner, imageOf(obj), obj.optString("uri"), SpotifyKind.PLAYLIST)
    }

    private fun parseAlbum(obj: JSONObject?): SpotifyItem? {
        obj ?: return null
        val id = obj.optString("id")
        if (id.isBlank()) return null
        return SpotifyItem(id, obj.optString("name"), artistsOf(obj), imageOf(obj), obj.optString("uri"), SpotifyKind.ALBUM)
    }

    private fun parseTrack(obj: JSONObject?): SpotifyItem? {
        obj ?: return null
        val id = obj.optString("id")
        if (id.isBlank()) return null
        val image = obj.optJSONObject("album")?.let { imageOf(it) }
        return SpotifyItem(id, obj.optString("name"), artistsOf(obj), image, obj.optString("uri"), SpotifyKind.TRACK)
    }

    private fun artistsOf(obj: JSONObject): String {
        val artists = obj.optJSONArray("artists") ?: return ""
        return (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }.joinToString(", ")
    }

    /** Picks the smallest image that is still at least [MIN_IMAGE_PX] wide, otherwise the largest. */
    private fun imageOf(obj: JSONObject): String? {
        val images = obj.optJSONArray("images") ?: return null
        val list = (0 until images.length()).mapNotNull { images.optJSONObject(it) }
        val sized = list.filter { it.optInt("width", 0) >= MIN_IMAGE_PX }.minByOrNull { it.optInt("width") }
        return (sized ?: list.firstOrNull())?.optString("url")?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val BASE = "https://api.spotify.com/v1"
        const val PAGE = 50
        const val SEARCH_PAGE = 10
        const val LIKED_QUEUE = 50
        const val MIN_IMAGE_PX = 300
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_NOT_FOUND = 404
    }
}
