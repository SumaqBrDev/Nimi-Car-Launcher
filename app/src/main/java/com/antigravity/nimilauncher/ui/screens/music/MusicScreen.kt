package com.antigravity.nimilauncher.ui.screens.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.MusicSource
import com.antigravity.nimilauncher.data.NowPlaying
import com.antigravity.nimilauncher.data.livePositionMs
import com.antigravity.nimilauncher.data.seekTo
import com.antigravity.nimilauncher.data.skipNext
import com.antigravity.nimilauncher.data.skipPrevious
import com.antigravity.nimilauncher.data.togglePlayPause
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.MusicViewModel
import com.antigravity.nimilauncher.ui.RadioPage
import com.antigravity.nimilauncher.ui.RadioViewModel
import com.antigravity.nimilauncher.ui.SpotifyPage
import com.antigravity.nimilauncher.ui.SpotifyViewModel
import com.antigravity.nimilauncher.ui.audioPermission
import com.antigravity.nimilauncher.ui.components.CenteredBox
import com.antigravity.nimilauncher.ui.components.GrantPrompt
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.components.rememberArtBitmap
import com.antigravity.nimilauncher.ui.components.rememberArtTint
import com.antigravity.nimilauncher.data.artModel
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.openNotificationAccess
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlinx.coroutines.delay

private val SpotifyGreen = Color(0xFF22C55E)
private const val POSITION_POLL_MS = 500L

/**
 * Music hub: a left column (Home and Search, the now-playing card and the source switcher) next to a
 * tile grid for the selected source: internet radio, Spotify, local files or any app's media session.
 * The last source is remembered.
 */
@Composable
fun MusicScreen(
    launcher: LauncherViewModel,
    music: MusicViewModel,
    radio: RadioViewModel,
    spotify: SpotifyViewModel,
    dashboard: DashboardViewModel,
    tick: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = Auto.colors
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val source = settings.musicSource
    val tracks by music.tracks.collectAsStateWithLifecycle()
    val player by music.player.collectAsStateWithLifecycle()
    val radioState by radio.state.collectAsStateWithLifecycle()
    val spotifyState by spotify.state.collectAsStateWithLifecycle()
    val spotifyMedia by music.spotify.collectAsStateWithLifecycle()
    val anyMedia by dashboard.media.collectAsStateWithLifecycle()
    val apps by launcher.apps.collectAsStateWithLifecycle()
    var localSearch by rememberSaveable { mutableStateOf(false) }

    var granted by remember(tick) { mutableStateOf(context.isGranted(audioPermission())) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) music.loadTracks()
    }
    LaunchedEffect(tick) {
        music.refreshMedia()
        spotify.refreshInstalled()
    }
    LaunchedEffect(granted, tick, source) {
        if (granted && source == MusicSource.LOCAL) music.loadTracks()
    }

    val homeSelected: Boolean? = when (source) {
        MusicSource.RADIO -> radioState.page in setOf(RadioPage.HOME, RadioPage.LIKED, RadioPage.RECENTS)
        MusicSource.SPOTIFY -> spotifyState.page == SpotifyPage.HOME
        MusicSource.LOCAL -> !localSearch
        MusicSource.NOW_PLAYING -> null
    }
    val onHome: () -> Unit = {
        when (source) {
            MusicSource.RADIO -> radio.openPage(RadioPage.HOME)
            MusicSource.SPOTIFY -> spotify.openPage(SpotifyPage.HOME)
            MusicSource.LOCAL -> localSearch = false
            MusicSource.NOW_PLAYING -> Unit
        }
    }
    val onSearch: () -> Unit = {
        when (source) {
            MusicSource.RADIO -> radio.openPage(RadioPage.SEARCH)
            MusicSource.SPOTIFY -> spotify.openPage(SpotifyPage.SEARCH)
            MusicSource.LOCAL -> localSearch = true
            MusicSource.NOW_PLAYING -> Unit
        }
    }

    val position by rememberLocalPosition(music)
    val spotifyNow = spotifyMedia.nowPlaying
    val activeNow = if (source == MusicSource.SPOTIFY) spotifyNow else anyMedia.nowPlaying
    val spotifyArt by rememberArtBitmap(if (source == MusicSource.SPOTIFY) spotifyNow?.artModel else null)
    val tint by rememberArtTint(
        art = spotifyArt,
        base = colors.surfaceHigh,
    )
    val liveTick by rememberNow()
    val model = cardModelFor(
        source = source,
        radio = radio,
        music = music,
        spotify = spotify,
        player = player,
        localTrack = tracks.firstOrNull { it.id.toString() == player.mediaId && !player.isRadio },
        position = position,
        now = activeNow,
        liveTick = liveTick,
    )

    val pane: @Composable (Modifier, Int) -> Unit = { m, columns ->
        when (source) {
            MusicSource.RADIO -> RadioPane(radio, music, columns, m)
            MusicSource.SPOTIFY -> SpotifyPane(
                spotify = spotify,
                columns = columns,
                needsNotificationAccess = !spotifyMedia.hasAccess,
                onGrantNotification = { context.openNotificationAccess() },
                modifier = m,
            )
            MusicSource.LOCAL -> if (!granted) {
                CenteredBox(m) {
                    GrantPrompt(
                        icon = Icons.Rounded.LibraryMusic,
                        message = stringResource(R.string.music_grant_message),
                        buttonText = stringResource(R.string.music_grant_button),
                        onGrant = { permissionLauncher.launch(audioPermission()) },
                    )
                }
            } else {
                LocalPane(tracks, player, music, localSearch, columns, m)
            }
            MusicSource.NOW_PLAYING -> NowPlayingPane(anyMedia, apps, m)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(PanelRadius))
                .background(colors.surface),
        ) {
            if (landscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(0.27f)
                            .widthIn(min = 250.dp, max = 340.dp)
                            .fillMaxHeight()
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SidebarRow(Icons.Rounded.Home, stringResource(R.string.music_home), homeSelected == true, onHome)
                        if (homeSelected != null) {
                            SidebarRow(Icons.Rounded.Search, stringResource(R.string.music_search_label), homeSelected == false, onSearch)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
                        SourceNowPlayingCard(model, tint, Modifier.weight(1f).fillMaxWidth())
                        SourceSwitcher(source, launcher::setMusicSource)
                    }
                    pane(Modifier.weight(0.73f).fillMaxHeight().padding(end = 14.dp, top = 8.dp, start = 4.dp), 4)
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SourceSwitcher(source, launcher::setMusicSource)
                    if (homeSelected != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SidebarRow(Icons.Rounded.Home, stringResource(R.string.music_home), homeSelected, onHome, Modifier.weight(1f))
                            SidebarRow(Icons.Rounded.Search, stringResource(R.string.music_search_label), !homeSelected, onSearch, Modifier.weight(1f))
                        }
                    }
                    pane(Modifier.weight(1f).fillMaxWidth(), 3)
                    SourceNowPlayingCard(model, tint, Modifier.fillMaxWidth().height(170.dp), compact = true)
                }
            }
        }
    }
}

/** Polls the in-app player position twice a second. */
@Composable
private fun rememberLocalPosition(music: MusicViewModel): State<Long> =
    produceState(initialValue = 0L) {
        while (true) {
            value = music.positionMs()
            delay(POSITION_POLL_MS)
        }
    }

@Composable
private fun cardModelFor(
    source: MusicSource,
    radio: RadioViewModel,
    music: MusicViewModel,
    spotify: SpotifyViewModel,
    player: com.antigravity.nimilauncher.ui.PlayerUi,
    localTrack: com.antigravity.nimilauncher.data.Track?,
    position: Long,
    now: NowPlaying?,
    liveTick: Long,
): CardModel {
    val favorites by radio.favorites.collectAsStateWithLifecycle()
    return when (source) {
        MusicSource.RADIO -> {
            if (!player.isRadio) {
                idleCardModel(Icons.Rounded.Radio, stringResource(R.string.radio_pick), circle = true)
            } else {
                val station = radio.stationFor(player.radioUuid)
                val liked = station != null && favorites.any { it.uuid == station.uuid }
                CardModel(
                    art = player.artworkUrl,
                    artCircle = true,
                    fallbackIcon = Icons.Rounded.Radio,
                    title = player.itemTitle,
                    subtitle = player.streamTitle ?: player.itemSubtitle,
                    playing = player.playing,
                    buffering = player.buffering,
                    errorText = if (player.error) stringResource(R.string.radio_play_error) else null,
                    positionMs = 0L,
                    durationMs = 0L,
                    onSeek = null,
                    onPrevious = music::previous,
                    onPlayPause = music::togglePlayPause,
                    onNext = music::next,
                    action = station?.let {
                        CardAction(
                            icon = if (liked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            description = stringResource(if (liked) R.string.radio_unlike else R.string.radio_like),
                            onClick = { radio.toggleFavorite(it) },
                        )
                    },
                )
            }
        }
        MusicSource.LOCAL -> {
            if (localTrack == null) {
                idleCardModel(Icons.Rounded.MusicNote, stringResource(R.string.music_nothing_selected))
            } else {
                CardModel(
                    art = music.albumArt(localTrack),
                    artCircle = false,
                    fallbackIcon = Icons.Rounded.MusicNote,
                    title = localTrack.title,
                    subtitle = localTrack.artist.ifBlank { stringResource(R.string.music_unknown_artist) },
                    playing = player.playing,
                    buffering = false,
                    errorText = null,
                    positionMs = position,
                    durationMs = player.durationMs,
                    onSeek = music::seekTo,
                    onPrevious = music::previous,
                    onPlayPause = music::togglePlayPause,
                    onNext = music::next,
                    action = null,
                )
            }
        }
        MusicSource.SPOTIFY, MusicSource.NOW_PLAYING -> {
            if (now == null) {
                idleCardModel(
                    Icons.Rounded.MusicNote,
                    stringResource(if (source == MusicSource.SPOTIFY) R.string.spotify_nothing_playing else R.string.media_nothing_playing),
                )
            } else {
                val live = remember(now, liveTick) { now.livePositionMs() }
                CardModel(
                    art = now.artModel,
                    artCircle = false,
                    fallbackIcon = Icons.Rounded.MusicNote,
                    title = now.title,
                    subtitle = now.artist,
                    playing = now.playing,
                    buffering = false,
                    errorText = null,
                    positionMs = live,
                    durationMs = now.durationMs,
                    onSeek = { now.seekTo(it) },
                    onPrevious = { now.skipPrevious() },
                    onPlayPause = { now.togglePlayPause() },
                    onNext = { now.skipNext() },
                    action = if (source == MusicSource.SPOTIFY) {
                        CardAction(Icons.Rounded.OpenInFull, stringResource(R.string.spotify_open), spotify::openSpotify)
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun SidebarRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent)
            .tappable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) colors.accent else colors.text, modifier = Modifier.size(26.dp))
        Text(
            text = label,
            color = if (selected) colors.accent else colors.text,
            fontSize = 18.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** Row of the four sources; the active one is highlighted. */
@Composable
private fun SourceSwitcher(selected: MusicSource, onSelect: (MusicSource) -> Unit) {
    val colors = Auto.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MusicSource.entries.forEach { option ->
            val active = option == selected
            val label = stringResource(sourceLabel(option))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) colors.accent.copy(alpha = 0.14f) else Color.Transparent)
                    .tappable { onSelect(option) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                if (option == MusicSource.SPOTIFY) {
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(if (active) SpotifyGreen else SpotifyGreen.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0xFF04210F), modifier = Modifier.size(18.dp))
                    }
                } else {
                    Icon(
                        imageVector = sourceIcon(option),
                        contentDescription = null,
                        tint = if (active) colors.accent else colors.text,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = label,
                    color = if (active) colors.accent else colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun sourceLabel(source: MusicSource): Int = when (source) {
    MusicSource.RADIO -> R.string.music_source_radio
    MusicSource.SPOTIFY -> R.string.music_source_spotify
    MusicSource.LOCAL -> R.string.music_source_local
    MusicSource.NOW_PLAYING -> R.string.music_source_now
}

private fun sourceIcon(source: MusicSource): ImageVector = when (source) {
    MusicSource.RADIO -> Icons.Rounded.Radio
    MusicSource.SPOTIFY -> Icons.Rounded.MusicNote
    MusicSource.LOCAL -> Icons.Rounded.LibraryMusic
    MusicSource.NOW_PLAYING -> Icons.Rounded.Equalizer
}
