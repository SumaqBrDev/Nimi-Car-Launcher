package com.antigravity.nimilauncher.data.spotify

import kotlinx.coroutines.flow.Flow

/** Everything the Spotify pane needs from a music backend: the real Web API or the demo fake. */
interface SpotifyDataSource {

    /** True when the backend can be used at all (a client id exists for the real API). */
    val isConfigured: Boolean

    /** Emits whether a session exists. */
    val signedIn: Flow<Boolean>

    /** Package whose media session feeds the now-playing card. */
    val mediaPackage: String

    /** Whether the Spotify app is available for the "open in Spotify" fallback. */
    fun isAppInstalled(): Boolean

    /** Loads playlists and saved albums, or null when signed out or the network failed. */
    suspend fun library(): SpotifyLibrary?

    /** Searches playlists, albums and tracks for [query]. */
    suspend fun search(query: String): SpotifySearchResults?

    /** Starts [item] and reports how the request ended. */
    suspend fun play(item: SpotifyItem): PlayOutcome

    companion object {
        /** Package name of the Spotify app. */
        const val SPOTIFY_PACKAGE = "com.spotify.music"
    }
}
