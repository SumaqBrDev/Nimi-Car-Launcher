package com.antigravity.nimilauncher.ui

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.data.MediaSessionRepository
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.MusicRepository
import com.antigravity.nimilauncher.data.Track
import com.antigravity.nimilauncher.data.spotify.SpotifyDataSource
import com.antigravity.nimilauncher.data.radio.RadioStation
import com.antigravity.nimilauncher.service.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Package name of the Spotify app, whose media session feeds the Spotify source. */
const val SPOTIFY_PACKAGE = SpotifyDataSource.SPOTIFY_PACKAGE

/** Prefix that tells radio queue items apart from local tracks (whose ids are numeric). */
private const val RADIO_ID_PREFIX = "radio:"

/** Snapshot of the in-app player (local library or radio) for the UI. */
data class PlayerUi(
    val mediaId: String? = null,
    val playing: Boolean = false,
    val wantsPlay: Boolean = false,
    val buffering: Boolean = false,
    val error: Boolean = false,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val streamTitle: String? = null,
    val itemTitle: String = "",
    val itemSubtitle: String = "",
    val artworkUrl: String? = null,
) {
    /** True while the queue item is an internet radio station. */
    val isRadio: Boolean get() = mediaId?.startsWith(RADIO_ID_PREFIX) == true

    /** UUID of the current station, or null for local tracks. */
    val radioUuid: String? get() = mediaId?.removePrefix(RADIO_ID_PREFIX)?.takeIf { isRadio }
}

/** Loads local audio and drives local and radio playback through the [PlaybackService] media session. */
@OptIn(ExperimentalCoroutinesApi::class)
class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MusicRepository(application)
    private val mediaRepo = MediaSessionRepository(application)

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _player = MutableStateFlow(PlayerUi())
    val player: StateFlow<PlayerUi> = _player.asStateFlow()

    private val mediaTick = MutableStateFlow(0)

    /** Spotify's own media session (title, art, transport); empty until notification access is granted. */
    val spotify: StateFlow<MediaState> = mediaTick
        .flatMapLatest { mediaRepo.state((application as App).spotify.mediaPackage) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MediaState(mediaRepo.hasAccess()))

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    init {
        connect()
    }

    /** Re-subscribes to media sessions, call after notification access may have changed. */
    fun refreshMedia() {
        mediaTick.update { it + 1 }
    }

    /** Reloads the device library. Call only when the audio permission is granted. */
    fun loadTracks() {
        viewModelScope.launch { _tracks.value = repo.loadTracks() }
    }

    /** Album artwork URI for a local track, for tiles in the library grid. */
    fun albumArt(track: Track) = repo.albumArtUri(track.albumId)

    private fun connect() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val connected = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = connected
            connected.addListener(playerListener)
            publish(connected)
        }, MoreExecutors.directExecutor())
    }

    /** Starts playing [track] inside [queue] (the whole library by default), reusing the player queue when it already matches. */
    fun play(track: Track, queue: List<Track> = _tracks.value) {
        val player = controller ?: return
        val library = queue
        val index = library.indexOfFirst { it.id == track.id }
        if (index < 0) return
        if (isLocalQueue(player, library)) {
            player.seekTo(index, 0L)
        } else {
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.setMediaItems(library.map(::toMediaItem), index, 0L)
        }
        player.prepare()
        player.play()
    }

    /** Plays [stations] as the queue starting at [index]; next/previous then skip within this list and wrap around. */
    fun playStations(stations: List<RadioStation>, index: Int) {
        val player = controller ?: return
        if (index !in stations.indices) return
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.setMediaItems(stations.map(::toMediaItem), index, 0L)
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        val player = controller ?: return
        val running = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
        if (running) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun next() {
        val player = controller ?: return
        player.seekToNextMediaItem()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun previous() {
        val player = controller ?: return
        player.seekToPreviousMediaItem()
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    /** Current playback position in milliseconds. */
    fun positionMs(): Long = controller?.currentPosition ?: 0L

    private fun isLocalQueue(player: Player, library: List<Track>): Boolean =
        player.mediaItemCount == library.size &&
            library.isNotEmpty() &&
            player.getMediaItemAt(0).mediaId == library.first().id.toString() &&
            player.getMediaItemAt(library.lastIndex).mediaId == library.last().id.toString()

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        val itemTitle = item?.mediaMetadata?.title?.toString()
        _player.value = PlayerUi(
            mediaId = item?.mediaId,
            playing = player.isPlaying,
            wantsPlay = player.playWhenReady && player.playbackState != Player.STATE_IDLE,
            buffering = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            error = player.playerError != null,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            shuffle = player.shuffleModeEnabled,
            streamTitle = player.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() && it != itemTitle },
            itemTitle = itemTitle.orEmpty(),
            itemSubtitle = item?.mediaMetadata?.artist?.toString().orEmpty(),
            artworkUrl = item?.mediaMetadata?.artworkUri?.toString(),
        )
    }

    private fun toMediaItem(track: Track): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(repo.albumArtUri(track.albumId))
                    .build(),
            )
            .build()

    private fun toMediaItem(station: RadioStation): MediaItem =
        MediaItem.Builder()
            .setMediaId(RADIO_ID_PREFIX + station.uuid)
            .setUri(station.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(station.subtitle)
                    .setArtworkUri(station.favicon.takeIf { it.startsWith("http") }?.let(android.net.Uri::parse))
                    .setIsPlayable(true)
                    .build(),
            )
            .build()

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
