package com.antigravity.nimilauncher.service

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.antigravity.nimilauncher.data.radio.RadioBrowserApi
import com.antigravity.nimilauncher.data.radio.isWebStreamUrl
import java.io.IOException

/**
 * Foreground media service that owns the player (local files and radio streams, including HLS) and its
 * media session. Streams are fetched with the NimiLauncher user agent and may redirect from http to https.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(RadioBrowserApi.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory(http))
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        mediaSession = MediaSession.Builder(this, player).build()
    }

    /**
     * Items from the web may only load http(s), so a station's playlist cannot point the player at `file:` or
     * `content:` data; local items keep the default data source.
     */
    private fun mediaSourceFactory(http: DefaultHttpDataSource.Factory): MediaSource.Factory {
        val local = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
        val webOnly = ResolvingDataSource.Factory(http) { spec ->
            if (!isWebStreamUrl(spec.uri.toString())) throw IOException("Blocked non-web stream reference")
            spec
        }
        val web = DefaultMediaSourceFactory(webOnly)
        return object : MediaSource.Factory by local {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val fromWeb = isWebStreamUrl(mediaItem.localConfiguration?.uri?.toString().orEmpty())
                return (if (fromWeb) web else local).createMediaSource(mediaItem)
            }
        }
    }

    /** Only this app and system-trusted controllers (notification, system UI) may connect; others get no session. */
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        if (controllerInfo.packageName == packageName || controllerInfo.isTrusted) mediaSession else null

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
