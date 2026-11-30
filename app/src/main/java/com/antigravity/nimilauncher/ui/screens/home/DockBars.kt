package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.data.artModel
import com.antigravity.nimilauncher.ui.clockParts
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.ArtPlaceholder
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.theme.Auto

private val RailWidth = 92.dp
private val RailIconSize = 56.dp
private val DockIconPlate = 64.dp
private const val CLOCK_REFRESH_MS = 15_000L

/**
 * Slim vertical rail for the RAIL home layout: the time on top, then the pinned apps in a
 * scrollable column. Tapping an icon launches the app; the "+" tile opens the apps screen.
 */
@Composable
fun HomeRail(
    apps: List<AppInfo>,
    timeFormat: TimeFormat,
    onAddApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val now by rememberNow()
    val clock = remember(now / CLOCK_REFRESH_MS, timeFormat) { context.clockParts(timeFormat, now) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PanelRadius))
            .background(colors.surface)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = clock.time, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        clock.suffix?.let { Text(text = it, color = colors.textMuted, fontSize = 12.sp, maxLines = 1) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(apps, key = { it.packageName }) { app -> AppIconButton(app, RailIconSize) }
            item(key = "add") {
                Box(
                    modifier = Modifier
                        .size(RailIconSize)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceHigh)
                        .tappable(onClick = onAddApps),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.pinned_add),
                        tint = colors.textMuted,
                    )
                }
            }
        }
    }
}

/** The rail's fixed width, exposed so the layout can reserve it. */
val HomeRailWidth = RailWidth

/**
 * Bottom strip of the DOCK home layout: a mini media player (previous, play or pause, next with the
 * title and artist of the active session) followed by the pinned apps as a horizontal icon row.
 */
@Composable
fun DockBar(
    media: MediaState,
    apps: List<AppInfo>,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(PanelRadius))
            .background(colors.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MiniPlayer(media, onPlayPause, onNext, onPrevious, Modifier.weight(1f).fillMaxHeight())
        Box(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (apps.isEmpty()) {
                Text(text = stringResource(R.string.dock_empty), color = colors.textMuted, fontSize = 13.sp, maxLines = 3)
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(apps, key = { it.packageName }) { app -> AppIconButton(app, DockIconPlate) }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    media: MediaState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val now = media.nowPlaying
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceHigh)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (now == null) {
            Text(
                text = stringResource(R.string.media_nothing_playing),
                color = colors.textMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            return@Row
        }
        Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(colors.surface)) {
            ArtImage(
                model = now.artModel,
                contentDescription = stringResource(R.string.media_artwork),
                modifier = Modifier.fillMaxSize(),
            ) {
                ArtPlaceholder(Modifier.fillMaxSize())
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = now.title,
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (now.artist.isNotBlank()) {
                Text(text = now.artist, color = colors.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        MiniTransportButton(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), onPrevious)
        MiniTransportButton(
            icon = if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            description = stringResource(if (now.playing) R.string.action_pause else R.string.action_play),
            onClick = onPlayPause,
        )
        MiniTransportButton(Icons.Rounded.SkipNext, stringResource(R.string.action_next), onNext)
    }
}

@Composable
private fun MiniTransportButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .tappable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Auto.colors.text, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun AppIconButton(app: AppInfo, plate: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(plate)
            .clip(RoundedCornerShape(16.dp))
            .background(Auto.colors.surfaceHigh)
            .tappable { context.launchPackage(app.packageName) },
        contentAlignment = Alignment.Center,
    ) {
        Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(plate * 0.72f))
    }
}
