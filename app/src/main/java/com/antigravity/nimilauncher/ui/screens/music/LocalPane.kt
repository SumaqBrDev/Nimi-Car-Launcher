package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.Track
import com.antigravity.nimilauncher.ui.MusicViewModel
import com.antigravity.nimilauncher.ui.PlayerUi
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatMediaTime
import com.antigravity.nimilauncher.ui.theme.Auto

/** An album derived from the device library. */
private data class LocalAlbum(val id: Long, val name: String, val artist: String, val tracks: List<Track>)

/** Local music pane: albums grid on Home, searchable track list on Search. */
@Composable
internal fun LocalPane(
    tracks: List<Track>,
    player: PlayerUi,
    music: MusicViewModel,
    searchPage: Boolean,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            tracks.isEmpty() -> MessageBox(stringResource(R.string.music_empty))
            searchPage -> TrackList(tracks, player, music)
            else -> AlbumGrid(tracks, music, columns)
        }
    }
}

@Composable
private fun AlbumGrid(tracks: List<Track>, music: MusicViewModel, columns: Int) {
    val albums = remember(tracks) {
        tracks.groupBy { it.albumId }.map { (id, list) ->
            val first = list.first()
            LocalAlbum(id, first.album.ifBlank { first.title }, first.artist, list)
        }.sortedBy { it.name.lowercase() }
    }
    TileGrid(columns) {
        items(albums.size, key = { albums[it].id }) { index ->
            val album = albums[index]
            CoverTile(
                label = album.name,
                subtitle = album.artist.ifBlank { stringResource(R.string.music_unknown_artist) },
                model = music.albumArt(album.tracks.first()),
                fallbackIcon = Icons.Rounded.Album,
                onClick = { music.play(album.tracks.first(), album.tracks) },
            )
        }
    }
}

@Composable
private fun TrackList(tracks: List<Track>, player: PlayerUi, music: MusicViewModel) {
    val colors = Auto.colors
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        val q = query.trim()
        tracks.filter { it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) }
    }
    AutoTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = stringResource(R.string.music_search),
        leadingIcon = Icons.Rounded.Search,
        modifier = Modifier.fillMaxWidth(),
    )
    if (filtered.isEmpty()) {
        MessageBox(stringResource(R.string.music_empty))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
        items(filtered, key = { it.id }) { track ->
            val active = track.id.toString() == player.mediaId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) colors.surfaceHigh else colors.surface)
                    .tappable { music.play(track) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = if (active && player.playing) Icons.Rounded.Pause else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = if (active) colors.accent else colors.textMuted,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (active) colors.accent else colors.text,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist.ifBlank { stringResource(R.string.music_unknown_artist) },
                        color = colors.textMuted,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = formatMediaTime(track.durationMs),
                    color = colors.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}
