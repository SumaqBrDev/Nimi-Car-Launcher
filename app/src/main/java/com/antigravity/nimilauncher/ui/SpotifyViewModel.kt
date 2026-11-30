package com.antigravity.nimilauncher.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.spotify.PlayOutcome
import com.antigravity.nimilauncher.data.spotify.SpotifyItem
import com.antigravity.nimilauncher.data.spotify.SpotifyKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which view the Spotify pane shows. */
enum class SpotifyPage { HOME, SEARCH }

/** Everything the Spotify pane renders. */
data class SpotifyState(
    val configured: Boolean = false,
    val signedIn: Boolean = false,
    val installed: Boolean = true,
    val loading: Boolean = false,
    val error: Boolean = false,
    val page: SpotifyPage = SpotifyPage.HOME,
    val library: List<SpotifyItem> = emptyList(),
    val query: String = "",
    val searching: Boolean = false,
    val results: List<SpotifyItem> = emptyList(),
)

/** Drives Spotify sign-in, library browsing, search and playback requests. Now-playing comes from the media session. */
class SpotifyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as App
    private val auth = app.spotifyAuth
    private val api = app.spotifyApi

    private val _state = MutableStateFlow(SpotifyState(configured = auth.isConfigured, installed = isInstalled()))
    val state: StateFlow<SpotifyState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            auth.signedIn.collect { signedIn ->
                _state.update { it.copy(signedIn = signedIn) }
                if (signedIn) loadLibrary() else _state.update { it.copy(library = emptyList(), results = emptyList()) }
            }
        }
    }

    /** Re-checks whether the Spotify app is installed; call when the screen resumes. */
    fun refreshInstalled() {
        _state.update { it.copy(installed = isInstalled()) }
    }

    fun openPage(page: SpotifyPage) {
        _state.update { it.copy(page = page) }
        if (page == SpotifyPage.HOME && _state.value.signedIn && _state.value.library.isEmpty()) loadLibrary()
    }

    /** Opens the Spotify consent page in a Custom Tab; the redirect returns to the launcher activity. */
    fun signIn() {
        if (!auth.isConfigured) return
        viewModelScope.launch {
            val uri = auth.beginAuthorization()
            val tab = CustomTabsIntent.Builder().build()
            tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                tab.launchUrl(app, uri)
            } catch (_: ActivityNotFoundException) {
                toast(R.string.spotify_no_browser)
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    /** Loads Liked Songs, playlists and saved albums into the home grid. */
    fun loadLibrary() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = false) }
            val library = api.library()
            _state.update {
                if (library == null) {
                    it.copy(loading = false, error = it.library.isEmpty())
                } else {
                    val liked = SpotifyItem(LIKED_ID, "", "", null, LIKED_URI, SpotifyKind.LIKED)
                    it.copy(loading = false, error = false, library = listOf(liked) + library.playlists + library.albums)
                }
            }
        }
    }

    /** Updates the search text and runs the search after a short pause in typing. */
    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _state.update { it.copy(searching = true, error = false) }
            val found = api.search(query.trim())
            _state.update {
                it.copy(searching = false, error = found == null, results = found?.all.orEmpty())
            }
        }
    }

    /** Starts [item] through the Web API, falling back to the Spotify app when the API cannot play it. */
    fun play(item: SpotifyItem) {
        viewModelScope.launch {
            when (api.play(item)) {
                PlayOutcome.STARTED -> Unit
                PlayOutcome.USE_APP -> openInSpotify(item)
                PlayOutcome.SIGNED_OUT -> toast(R.string.spotify_session_expired)
                PlayOutcome.OFFLINE -> toast(R.string.spotify_error)
            }
        }
    }

    /** Opens the Spotify app on its own now-playing screen. */
    fun openSpotify() {
        val launch = app.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
        if (launch == null) {
            toast(R.string.spotify_not_installed)
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(launch)
    }

    private fun openInSpotify(item: SpotifyItem) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.uri))
            .setPackage(SPOTIFY_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast(R.string.spotify_not_installed)
        }
    }

    private fun isInstalled(): Boolean = try {
        app.packageManager.getPackageInfo(SPOTIFY_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun toast(resId: Int) = Toast.makeText(app, resId, Toast.LENGTH_LONG).show()

    private companion object {
        const val LIKED_ID = "liked"
        const val LIKED_URI = "spotify:collection:tracks"
        const val SEARCH_DEBOUNCE_MS = 450L
    }
}
