package com.antigravity.nimilauncher.data.spotify

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.antigravity.nimilauncher.BuildConfig
import com.antigravity.nimilauncher.data.HttpJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.spotifyStore by preferencesDataStore(
    name = "spotify_auth",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Spotify Authorization Code flow with PKCE (no client secret). The client id comes from
 * `SPOTIFY_CLIENT_ID` in `local.properties`; without it [isConfigured] is false and nothing here is used.
 * Tokens live in a dedicated DataStore and are refreshed with the refresh token shortly before expiry.
 */
class SpotifyAuth(private val context: Context) {

    private val accessKey = stringPreferencesKey("access_token")
    private val refreshKey = stringPreferencesKey("refresh_token")
    private val expiryKey = longPreferencesKey("expires_at_ms")
    private val verifierKey = stringPreferencesKey("pending_verifier")
    private val stateKey = stringPreferencesKey("pending_state")
    private val refreshLock = Mutex()

    /** True when a client id was provided at build time. */
    val isConfigured: Boolean = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank()

    /** Emits true while a refresh token is stored. */
    val signedIn: Flow<Boolean> = context.spotifyStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { !it[refreshKey].isNullOrBlank() }

    /** True while a refresh token is stored, even when no valid access token can be obtained right now. */
    suspend fun hasSession(): Boolean = !context.spotifyStore.data.first()[refreshKey].isNullOrBlank()

    /** Creates the PKCE verifier and state, stores them, and returns the Spotify consent URL to open. */
    suspend fun beginAuthorization(): Uri {
        val verifier = randomUrlSafe(VERIFIER_BYTES)
        val state = randomUrlSafe(STATE_BYTES)
        context.spotifyStore.edit {
            it[verifierKey] = verifier
            it[stateKey] = state
        }
        return Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", BuildConfig.SPOTIFY_CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challengeFor(verifier))
            .appendQueryParameter("state", state)
            .build()
    }

    /** True when [uri] is the redirect Spotify sends back to this app. */
    fun isCallback(uri: Uri?): Boolean =
        uri != null && uri.scheme == REDIRECT_SCHEME && uri.host == REDIRECT_HOST

    /** Exchanges the authorization code in [uri] for tokens. Returns true when sign-in succeeded. */
    suspend fun handleCallback(uri: Uri): Boolean {
        val prefs = context.spotifyStore.data.first()
        val expectedState = prefs[stateKey]
        val verifier = prefs[verifierKey]
        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank() || verifier.isNullOrBlank() || uri.getQueryParameter("state") != expectedState) {
            return false
        }
        val result = HttpJson.request(
            TOKEN_URL,
            method = "POST",
            headers = FORM_HEADERS,
            body = HttpJson.form(
                mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to REDIRECT_URI,
                    "client_id" to BuildConfig.SPOTIFY_CLIENT_ID,
                    "code_verifier" to verifier,
                ),
            ),
        )
        context.spotifyStore.edit {
            it.remove(verifierKey)
            it.remove(stateKey)
        }
        return result != null && result.ok && storeTokens(result.body)
    }

    /**
     * A valid access token, refreshing it first when it expires within a minute (or when
     * [forceRefresh] is set after a 401). Null when signed out, the refresh was rejected, or no token could be
     * obtained while offline (use [hasSession] to tell those apart). Only an `invalid_grant` answer from the
     * token endpoint signs the user out; network failures and other errors keep the stored session.
     */
    suspend fun accessToken(forceRefresh: Boolean = false): String? = refreshLock.withLock {
        val prefs = context.spotifyStore.data.first()
        val token = prefs[accessKey]
        val refresh = prefs[refreshKey] ?: return@withLock null
        val fresh = !token.isNullOrBlank() && (prefs[expiryKey] ?: 0L) - EXPIRY_MARGIN_MS > System.currentTimeMillis()
        if (fresh && !forceRefresh) return@withLock token
        val result = HttpJson.request(
            TOKEN_URL,
            method = "POST",
            headers = FORM_HEADERS,
            body = HttpJson.form(
                mapOf(
                    "grant_type" to "refresh_token",
                    "refresh_token" to refresh,
                    "client_id" to BuildConfig.SPOTIFY_CLIENT_ID,
                ),
            ),
        )
        when {
            result == null -> token
            result.ok && storeTokens(result.body) -> context.spotifyStore.data.first()[accessKey]
            result.code == HTTP_BAD_REQUEST && isInvalidGrant(result.body) -> {
                signOut()
                null
            }
            else -> token
        }
    }

    /** Forgets every stored token. */
    suspend fun signOut() {
        context.spotifyStore.edit {
            it.remove(accessKey)
            it.remove(refreshKey)
            it.remove(expiryKey)
        }
    }

    private fun isInvalidGrant(body: String): Boolean = try {
        JSONObject(body).optString("error") == INVALID_GRANT
    } catch (_: JSONException) {
        false
    }

    private suspend fun storeTokens(body: String): Boolean {
        val json = try {
            JSONObject(body)
        } catch (_: JSONException) {
            return false
        }
        val access = json.optString("access_token")
        if (access.isBlank()) return false
        val expiresIn = json.optLong("expires_in", DEFAULT_EXPIRES_S)
        context.spotifyStore.edit {
            it[accessKey] = access
            it[expiryKey] = System.currentTimeMillis() + expiresIn * MS_PER_SECOND
            json.optString("refresh_token").takeIf { token -> token.isNotBlank() }?.let { token -> it[refreshKey] = token }
        }
        return true
    }

    private fun randomUrlSafe(bytes: Int): String {
        val buffer = ByteArray(bytes)
        SecureRandom().nextBytes(buffer)
        return Base64.encodeToString(buffer, URL_SAFE_FLAGS)
    }

    private fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, URL_SAFE_FLAGS)
    }

    companion object {
        /** Redirect URI to register in the Spotify dashboard. */
        const val REDIRECT_URI = "nimilauncher://spotify-callback"
        const val REDIRECT_SCHEME = "nimilauncher"
        const val REDIRECT_HOST = "spotify-callback"

        private const val AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
        private const val TOKEN_URL = "https://accounts.spotify.com/api/token"
        private const val SCOPES = "user-library-read playlist-read-private playlist-read-collaborative " +
            "user-read-playback-state user-modify-playback-state user-read-currently-playing"
        private val FORM_HEADERS = mapOf("Content-Type" to "application/x-www-form-urlencoded")
        private const val URL_SAFE_FLAGS = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        private const val VERIFIER_BYTES = 64
        private const val STATE_BYTES = 16
        private const val EXPIRY_MARGIN_MS = 60_000L
        private const val DEFAULT_EXPIRES_S = 3600L
        private const val MS_PER_SECOND = 1000L
        private const val HTTP_BAD_REQUEST = 400
        private const val INVALID_GRANT = "invalid_grant"
    }
}
