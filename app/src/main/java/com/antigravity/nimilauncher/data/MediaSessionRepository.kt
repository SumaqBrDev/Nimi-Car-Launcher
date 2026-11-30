package com.antigravity.nimilauncher.data

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import com.antigravity.nimilauncher.service.MediaNotificationListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The track being played by whichever app owns the active media session. */
data class NowPlaying(
    val packageName: String,
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val artUri: String?,
    val playing: Boolean,
    val durationMs: Long,
    val positionMs: Long,
    val positionUpdatedAtMs: Long,
    val speed: Float,
    val controller: MediaController,
)

/** [hasAccess] false means notification access has not been granted yet. */
data class MediaState(
    val hasAccess: Boolean,
    val nowPlaying: NowPlaying? = null,
)

/** Observes active media sessions through the notification-listener grant. */
class MediaSessionRepository(private val context: Context) {

    private val listenerComponent = ComponentName(context, MediaNotificationListener::class.java)

    /** True when the user enabled notification access for this app. */
    fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * Streams the preferred active session (playing first, otherwise most recent). When [packageName]
     * is set only that app's session is considered, which is how the Spotify source follows Spotify alone.
     */
    fun state(packageName: String? = null): Flow<MediaState> = callbackFlow {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        if (manager == null || !hasAccess()) {
            trySend(MediaState(hasAccess = false))
            awaitClose { }
            return@callbackFlow
        }
        val handler = Handler(Looper.getMainLooper())
        var controllers: List<MediaController> = emptyList()

        fun publish() {
            val candidates = controllers.filter { packageName == null || it.packageName == packageName }
            val chosen = candidates.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: candidates.firstOrNull()
            trySend(MediaState(hasAccess = true, nowPlaying = chosen?.toNowPlaying()))
        }

        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onSessionDestroyed() = publish()
        }

        fun attach(list: List<MediaController>?) {
            controllers.forEach { it.unregisterCallback(callback) }
            controllers = list.orEmpty()
            controllers.forEach { it.registerCallback(callback, handler) }
            publish()
        }

        val listener = MediaSessionManager.OnActiveSessionsChangedListener { attach(it) }
        try {
            manager.addOnActiveSessionsChangedListener(listener, listenerComponent, handler)
            attach(manager.getActiveSessions(listenerComponent))
        } catch (_: SecurityException) {
            trySend(MediaState(hasAccess = false))
        }
        awaitClose {
            manager.removeOnActiveSessionsChangedListener(listener)
            controllers.forEach { it.unregisterCallback(callback) }
        }
    }

    private fun MediaController.toNowPlaying(): NowPlaying? {
        val meta = metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return null
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // Spotify and most streaming apps publish artwork only as a URI (https or content://).
        val artUri = (
            meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: meta.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            )?.takeIf { it.isNotBlank() }
        return NowPlaying(
            packageName = packageName,
            title = title,
            artist = artist,
            art = art?.asImageBitmap(),
            artUri = artUri,
            playing = playbackState?.state == PlaybackState.STATE_PLAYING,
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            positionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L,
            positionUpdatedAtMs = playbackState?.lastPositionUpdateTime ?: 0L,
            speed = playbackState?.playbackSpeed ?: 1f,
            controller = this,
        )
    }
}

/**
 * Artwork source for `ArtImage`: the embedded bitmap when the session has one, otherwise the artwork URI
 * (a `String` for http(s), a [Uri] for content and file URIs).
 */
val NowPlaying.artModel: Any?
    get() = art ?: artUri?.let { if (it.startsWith("http", ignoreCase = true)) it else Uri.parse(it) }

/** Plays or pauses the owning app's session. */
fun NowPlaying.togglePlayPause() {
    val controls = controller.transportControls
    if (playing) controls.pause() else controls.play()
}

/** Skips to the next item of the owning app's session. */
fun NowPlaying.skipNext() = controller.transportControls.skipToNext()

/** Skips to the previous item of the owning app's session. */
fun NowPlaying.skipPrevious() = controller.transportControls.skipToPrevious()

/** Seeks the owning app's session to [positionMs]. */
fun NowPlaying.seekTo(positionMs: Long) = controller.transportControls.seekTo(positionMs)

/** Playback position extrapolated from the last reported state, clamped to the duration when known. */
fun NowPlaying.livePositionMs(): Long {
    val advanced = if (playing) {
        positionMs + ((android.os.SystemClock.elapsedRealtime() - positionUpdatedAtMs) * speed).toLong()
    } else {
        positionMs
    }
    return if (durationMs > 0) advanced.coerceIn(0L, durationMs) else advanced.coerceAtLeast(0L)
}
