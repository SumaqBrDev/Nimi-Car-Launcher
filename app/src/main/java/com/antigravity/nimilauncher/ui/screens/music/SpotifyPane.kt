package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.spotify.SpotifyAuth
import com.antigravity.nimilauncher.data.spotify.SpotifyItem
import com.antigravity.nimilauncher.data.spotify.SpotifyKind
import com.antigravity.nimilauncher.ui.SpotifyPage
import com.antigravity.nimilauncher.ui.SpotifyState
import com.antigravity.nimilauncher.ui.SpotifyViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.theme.Auto

private val LikedSongsGradient = listOf(Color(0xFF7B4DFF), Color(0xFF2A2AE8))

/** Spotify pane: setup help, sign-in, then the library grid (Liked Songs, playlists, albums) or search. */
@Composable
internal fun SpotifyPane(
    spotify: SpotifyViewModel,
    columns: Int,
    needsNotificationAccess: Boolean,
    onGrantNotification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by spotify.state.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.installed) {
            Text(
                text = stringResource(R.string.spotify_install_banner),
                color = Auto.colors.textMuted,
                fontSize = 14.sp,
            )
        }
        if (needsNotificationAccess) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.media_grant_message),
                    color = Auto.colors.textMuted,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(text = stringResource(R.string.media_grant_button), onClick = onGrantNotification)
            }
        }
        when {
            !state.configured -> SetupCard()
            !state.signedIn -> ConnectCard(spotify::signIn)
            state.page == SpotifyPage.HOME -> LibraryView(state, spotify, columns)
            else -> SearchView(state, spotify, columns)
        }
    }
}

@Composable
private fun SetupCard() {
    val colors = Auto.colors
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AutoCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.spotify_setup_title), color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.spotify_setup_body), color = colors.textMuted, fontSize = 15.sp)
                Text(
                    text = stringResource(R.string.spotify_setup_redirect, SpotifyAuth.REDIRECT_URI),
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(stringResource(R.string.spotify_setup_controls_note), color = colors.textMuted, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ConnectCard(onConnect: () -> Unit) {
    val colors = Auto.colors
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AutoCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.spotify_connect_title), color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.spotify_connect_body), color = colors.textMuted, fontSize = 15.sp)
                PrimaryButton(text = stringResource(R.string.spotify_connect), onClick = onConnect)
            }
        }
    }
}

@Composable
private fun LibraryView(state: SpotifyState, spotify: SpotifyViewModel, columns: Int) {
    PaneHeader(
        title = null,
        onBack = null,
        trailing = { SecondaryButton(text = stringResource(R.string.spotify_signout), onClick = spotify::signOut) },
    )
    when {
        state.loading && state.library.isEmpty() -> LoadingBox()
        state.error && state.library.isEmpty() -> MessageBox(
            message = stringResource(R.string.spotify_error),
            actionLabel = stringResource(R.string.radio_retry),
            onAction = spotify::loadLibrary,
        )
        else -> ItemGrid(state.library, columns, spotify)
    }
}

@Composable
private fun SearchView(state: SpotifyState, spotify: SpotifyViewModel, columns: Int) {
    AutoTextField(
        value = state.query,
        onValueChange = spotify::setQuery,
        placeholder = stringResource(R.string.spotify_search_hint),
        leadingIcon = Icons.Rounded.Search,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { spotify.setQuery(state.query) }),
    )
    when {
        state.searching -> LoadingBox()
        state.error -> MessageBox(stringResource(R.string.spotify_error))
        state.query.isBlank() -> MessageBox(stringResource(R.string.spotify_search_prompt))
        state.results.isEmpty() -> MessageBox(stringResource(R.string.radio_no_results))
        else -> ItemGrid(state.results, columns, spotify)
    }
}

@Composable
private fun ItemGrid(items: List<SpotifyItem>, columns: Int, spotify: SpotifyViewModel) {
    TileGrid(columns) {
        items(items.size, key = { "${items[it].kind}:${items[it].id}" }) { index ->
            val item = items[index]
            if (item.kind == SpotifyKind.LIKED) {
                GradientTile(
                    label = stringResource(R.string.spotify_liked_songs),
                    gradient = LikedSongsGradient,
                    icon = Icons.Rounded.Favorite,
                    onClick = { spotify.play(item) },
                )
            } else {
                CoverTile(
                    label = item.name,
                    subtitle = item.subtitle,
                    model = item.imageUrl,
                    fallbackIcon = when (item.kind) {
                        SpotifyKind.ALBUM -> Icons.Rounded.Album
                        SpotifyKind.TRACK -> Icons.Rounded.MusicNote
                        else -> Icons.Rounded.LibraryMusic
                    },
                    onClick = { spotify.play(item) },
                )
            }
        }
    }
}
