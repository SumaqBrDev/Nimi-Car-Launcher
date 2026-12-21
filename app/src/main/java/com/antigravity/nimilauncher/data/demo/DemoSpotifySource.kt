package com.antigravity.nimilauncher.data.demo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import com.antigravity.nimilauncher.data.spotify.PlayOutcome
import com.antigravity.nimilauncher.data.spotify.SpotifyDataSource
import com.antigravity.nimilauncher.data.spotify.SpotifyItem
import com.antigravity.nimilauncher.data.spotify.SpotifyKind
import com.antigravity.nimilauncher.data.spotify.SpotifyLibrary
import com.antigravity.nimilauncher.data.spotify.SpotifySearchResults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.File

/** A fictional track used by the demo catalogue. */
private data class DemoTrack(val title: String, val artist: String, val hueA: Int, val hueB: Int, val durationMs: Long)

/**
 * Offline stand-in for the Spotify Web API, compiled in but only wired up by demo builds. It serves a fictional
 * catalogue with generated gradient artwork and publishes a media session so the now-playing card has content.
 */
class DemoSpotifySource(private val context: Context) : SpotifyDataSource {

    override val isConfigured: Boolean = true
    override val signedIn: Flow<Boolean> = flowOf(true)
    override val mediaPackage: String = context.packageName

    private val tracks = listOf(
        DemoTrack("Neon Highway", "The Static Pines", 265, 200, 214_000L),
        DemoTrack("Coastal Drive", "Marlowe Park", 190, 140, 241_000L),
        DemoTrack("Midnight Overpass", "Violet Harbor", 285, 330, 198_000L),
        DemoTrack("Golden Hour Loop", "Juniper Lane", 35, 15, 227_000L),
        DemoTrack("Long Way Home", "Aster & The Lights", 215, 260, 256_000L),
        DemoTrack("Tailwind", "Quiet Rivers", 150, 110, 203_000L),
        DemoTrack("Open Road Radio", "Copper Skies", 20, 345, 232_000L),
        DemoTrack("Afterglow Avenue", "Nova Kite", 300, 240, 219_000L),
    )
    private val artFiles = HashMap<Int, String>()
    private var session: MediaSession? = null
    private var current = 0

    override fun isAppInstalled(): Boolean = true

    override suspend fun library(): SpotifyLibrary {
        val playlists = listOf(
            "Road Trip Essentials" to "Nimi Demo",
            "Morning Commute" to "Nimi Demo",
            "Late Night Drive" to "Nimi Demo",
            "Focus Flow" to "Nimi Demo",
            "Weekend Getaway" to "Nimi Demo",
            "Acoustic Sunrise" to "Nimi Demo",
        ).mapIndexed { i, (name, owner) -> item("pl$i", name, owner, i, SpotifyKind.PLAYLIST) }
        val albums = tracks.take(6).mapIndexed { i, t ->
            item("al$i", t.title.split(' ').take(2).joinToString(" ") + " (Deluxe)", t.artist, i + 2, SpotifyKind.ALBUM)
        }
        return SpotifyLibrary(playlists, albums)
    }

    override suspend fun search(query: String): SpotifySearchResults {
        val q = query.trim().lowercase()
        val matching = tracks.withIndex().filter { (_, t) -> q in t.title.lowercase() || q in t.artist.lowercase() }
        val pool = matching.ifEmpty { tracks.withIndex().toList() }
        return SpotifySearchResults(
            playlists = listOf(item("spl", "${query.trim().ifBlank { "Drive" }} Mix", "Nimi Demo", 0, SpotifyKind.PLAYLIST)),
            albums = pool.take(3).map { (i, t) -> item("sal$i", "${t.title} (Deluxe)", t.artist, i, SpotifyKind.ALBUM) },
            tracks = pool.take(6).map { (i, t) -> item("str$i", t.title, t.artist, i, SpotifyKind.TRACK) },
        )
    }

    override suspend fun play(item: SpotifyItem): PlayOutcome {
        val index = item.id.filter { it.isDigit() }.toIntOrNull()?.rem(tracks.size) ?: 0
        publish(index)
        return PlayOutcome.STARTED
    }

    private fun item(id: String, name: String, subtitle: String, artIndex: Int, kind: SpotifyKind) =
        SpotifyItem(id, name, subtitle, artUri(artIndex % tracks.size), "spotify:demo:$id", kind)

    /** Writes the gradient cover for track [index] once and returns its file URI. */
    private fun artUri(index: Int): String = artFiles.getOrPut(index) {
        val file = File(File(context.cacheDir, "demo-art").apply { mkdirs() }, "cover$index.png")
        if (!file.exists()) file.outputStream().use { cover(tracks[index], COVER_PX).compress(Bitmap.CompressFormat.PNG, 100, it) }
        Uri.fromFile(file).toString()
    }

    private fun cover(track: DemoTrack, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val a = android.graphics.Color.HSVToColor(floatArrayOf(track.hueA.toFloat(), 0.75f, 0.95f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf(track.hueB.toFloat(), 0.85f, 0.45f))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), a, b, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.04f
            color = android.graphics.Color.argb(90, 255, 255, 255)
        }
        for (i in 1..3) canvas.drawCircle(size * 0.5f, size * 0.55f, size * 0.12f * i, ring)
        return bitmap
    }

    private fun publish(index: Int) {
        current = index
        val track = tracks[index]
        val mediaSession = session ?: MediaSession(context, "DemoSpotify").also { created ->
            created.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = setState(PlaybackState.STATE_PLAYING, currentPosition())
                override fun onPause() = setState(PlaybackState.STATE_PAUSED, currentPosition())
                override fun onSkipToNext() = publish((current + 1) % tracks.size)
                override fun onSkipToPrevious() = publish((current + tracks.size - 1) % tracks.size)
                override fun onSeekTo(pos: Long) = setState(stateNow(), pos)
            })
            created.isActive = true
            session = created
        }
        mediaSession.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, track.durationMs)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover(track, COVER_PX))
                .build(),
        )
        setState(PlaybackState.STATE_PLAYING, 41_000L)
    }

    private fun stateNow(): Int = session?.controller?.playbackState?.state ?: PlaybackState.STATE_PAUSED

    private fun currentPosition(): Long = session?.controller?.playbackState?.position ?: 0L

    private fun setState(state: Int, position: Long) {
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO
        session?.setPlaybackState(
            PlaybackState.Builder().setActions(actions).setState(state, position, 1f).build(),
        )
    }

    private companion object {
        const val COVER_PX = 400
    }
}
