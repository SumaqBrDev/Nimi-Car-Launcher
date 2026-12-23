package com.antigravity.nimilauncher.ui.screens.home

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.NowPlaying
import com.antigravity.nimilauncher.data.artModel
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.ArtPlaceholder
import com.antigravity.nimilauncher.ui.components.AudioVisualizer
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.GrantPrompt
import com.antigravity.nimilauncher.ui.SPOTIFY_PACKAGE
import com.antigravity.nimilauncher.ui.screens.music.installedLabel
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.rememberArtBitmap
import com.antigravity.nimilauncher.ui.components.rememberArtTint
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatMediaTime
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.openNotificationAccess
import com.antigravity.nimilauncher.ui.theme.Auto

private val VisualizerHeight = 48.dp
private val RowSpacing = 4.dp
private val SeekRowHeight = 32.dp
private val PlayButtonSize = 60.dp

/** Height of the stacked layout without artwork and equalizer: header, texts, seek row, controls and gaps. */
private val StackedRowsHeight = 196.dp
private val MinStackedArt = 72.dp
private val CompactArtSize = 64.dp

/**
 * Now-playing card: source app, artwork, title, artist, seek bar with times, transport controls and a
 * simulated equalizer, driven by the active media session. For Spotify the card takes the artwork's dominant colour.
 */
@Composable
fun HomeMediaCard(
    media: MediaState,
    apps: List<AppInfo>,
    lastMusicApp: AppInfo?,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val spotifyArt by rememberArtBitmap(media.nowPlaying?.takeIf { it.packageName == SPOTIFY_PACKAGE }?.artModel)
    val tint by rememberArtTint(spotifyArt)
    AutoCard(modifier = modifier, contentPadding = PaddingValues(14.dp), containerColor = tint) {
        val now = media.nowPlaying
        when {
            !media.hasAccess -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                GrantPrompt(
                    icon = Icons.Rounded.Notifications,
                    message = stringResource(R.string.media_grant_message),
                    buttonText = stringResource(R.string.media_grant_button),
                    onGrant = { context.openNotificationAccess() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            now == null -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(36.dp))
                Text(
                    text = stringResource(R.string.media_nothing_playing),
                    color = colors.textMuted,
                    fontSize = 16.sp,
                )
                if (lastMusicApp != null) {
                    SecondaryButton(
                        text = stringResource(R.string.media_open_app, lastMusicApp.label),
                        onClick = { context.launchPackage(lastMusicApp.packageName) },
                    )
                }
            }
            else -> PlayingContent(now, apps, onPlayPause, onNext, onPrevious, onSeek)
        }
    }
}

@Composable
private fun PlayingContent(
    now: NowPlaying,
    apps: List<AppInfo>,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val source = remember(apps, now.packageName) { apps.firstOrNull { it.packageName == now.packageName } }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The equalizer goes first; without it, a card too short for a usable artwork turns compact.
        val compact = maxHeight < StackedRowsHeight + MinStackedArt
        val showVisualizer = maxHeight >= StackedRowsHeight + MinStackedArt + VisualizerHeight + RowSpacing
        val compactArtSize = (maxHeight - SeekRowHeight - PlayButtonSize - RowSpacing * 2).coerceIn(0.dp, CompactArtSize)
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(RowSpacing, Alignment.CenterVertically)) {
            if (compact) {
                CompactHeader(now, source, compactArtSize)
            } else {
                SourceHeader(now, source)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(now, minOf(maxWidth, maxHeight))
                }
                TitleText(now, TextAlign.Center)
                ArtistText(now, TextAlign.Center)
            }
            SeekRow(now, onSeek)
            TransportRow(now.playing, onPlayPause, onNext, onPrevious)
            if (showVisualizer) {
                AudioVisualizer(
                    active = now.playing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(VisualizerHeight)
                        .padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SourceHeader(now: NowPlaying, source: AppInfo?) {
    val colors = Auto.colors
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SourceIcon(source)
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.media_playing_from).uppercase(),
                color = colors.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
            )
            Text(
                text = source?.label ?: installedLabel(context, now.packageName),
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OpenPlayerButton(now.packageName)
    }
}

/** Header of the short card: artwork, title and artist, source icon and open-player button in one row. */
@Composable
private fun CompactHeader(now: NowPlaying, source: AppInfo?, artSize: Dp) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(now, artSize)
        Column(modifier = Modifier.weight(1f)) {
            TitleText(now, TextAlign.Start)
            ArtistText(now, TextAlign.Start)
        }
        SourceIcon(source)
        OpenPlayerButton(now.packageName)
    }
}

@Composable
private fun SourceIcon(source: AppInfo?) {
    Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        if (source != null) {
            Image(bitmap = source.icon, contentDescription = null, modifier = Modifier.size(28.dp))
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Auto.colors.accent)
        }
    }
}

@Composable
private fun OpenPlayerButton(packageName: String) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .tappable { context.launchPackage(packageName) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.OpenInFull,
            contentDescription = stringResource(R.string.media_open_player),
            tint = Auto.colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun Artwork(now: NowPlaying, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(Auto.colors.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        ArtImage(
            model = now.artModel,
            contentDescription = stringResource(R.string.media_artwork),
            modifier = Modifier.fillMaxSize(),
        ) {
            ArtPlaceholder(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TitleText(now: NowPlaying, align: TextAlign) {
    Text(
        text = now.title,
        color = Auto.colors.text,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ArtistText(now: NowPlaying, align: TextAlign) {
    if (now.artist.isBlank()) return
    Text(
        text = now.artist,
        color = Auto.colors.textMuted,
        fontSize = 15.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SeekRow(now: NowPlaying, onSeek: (Long) -> Unit) {
    val colors = Auto.colors
    val tick by rememberNow()
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val position = remember(now, tick) {
        val advanced = if (now.playing) {
            now.positionMs + ((SystemClock.elapsedRealtime() - now.positionUpdatedAtMs) * now.speed).toLong()
        } else {
            now.positionMs
        }
        if (now.durationMs > 0) advanced.coerceIn(0L, now.durationMs) else advanced.coerceAtLeast(0L)
    }
    val seekable = now.durationMs > 0
    val fraction = dragFraction ?: if (seekable) position.toFloat() / now.durationMs else 0f
    val shownPosition = dragFraction?.let { (it * now.durationMs).toLong() } ?: position

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = formatMediaTime(shownPosition), color = colors.text, fontSize = 12.sp, modifier = Modifier.width(40.dp))
        Slider(
            value = fraction.coerceIn(0f, 1f),
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                dragFraction?.let { onSeek((it * now.durationMs).toLong()) }
                dragFraction = null
            },
            enabled = seekable,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.outline,
                disabledThumbColor = colors.textMuted,
                disabledActiveTrackColor = colors.textMuted,
                disabledInactiveTrackColor = colors.outline,
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(max = SeekRowHeight),
        )
        Text(
            text = if (seekable) formatMediaTime(now.durationMs) else "--:--",
            color = colors.text,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp),
        )
    }
}

@Composable
private fun TransportRow(playing: Boolean, onPlayPause: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), onPrevious)
        RoundIconButton(
            icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(if (playing) R.string.action_pause else R.string.action_play),
            onClick = onPlayPause,
            size = PlayButtonSize,
        )
        TransportButton(Icons.Rounded.SkipNext, stringResource(R.string.action_next), onNext)
    }
}

@Composable
private fun TransportButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .tappable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Auto.colors.text, modifier = Modifier.size(34.dp))
    }
}
