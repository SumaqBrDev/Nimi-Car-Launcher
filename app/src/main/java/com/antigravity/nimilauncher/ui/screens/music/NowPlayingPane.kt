package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.artModel
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.ArtPlaceholder
import com.antigravity.nimilauncher.ui.components.AudioVisualizer
import com.antigravity.nimilauncher.ui.components.GrantPrompt
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.openNotificationAccess
import com.antigravity.nimilauncher.ui.theme.Auto

/** "Now playing" source: a large view of whatever app owns the active media session. Controls live in the card. */
@Composable
internal fun NowPlayingPane(media: MediaState, apps: List<AppInfo>, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val context = LocalContext.current
    val now = media.nowPlaying
    when {
        !media.hasAccess -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GrantPrompt(
                icon = Icons.Rounded.Notifications,
                message = stringResource(R.string.media_grant_message),
                buttonText = stringResource(R.string.media_grant_button),
                onGrant = { context.openNotificationAccess() },
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
        now == null -> MessageBox(stringResource(R.string.media_nothing_playing), modifier)
        else -> {
            val source = remember(apps, now.packageName) { apps.firstOrNull { it.packageName == now.packageName } }
            val sourceLabel = remember(source, now.packageName) { source?.label ?: installedLabel(context, now.packageName) }
            Row(
                modifier = modifier.fillMaxSize().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 340.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceHigh),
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.now_playing_from, sourceLabel),
                        color = colors.textMuted,
                        fontSize = 14.sp,
                    )
                    Text(
                        text = now.title,
                        color = colors.text,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (now.artist.isNotBlank()) {
                        Text(text = now.artist, color = colors.textMuted, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    AudioVisualizer(
                        active = now.playing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(vertical = 4.dp),
                    )
                    PrimaryButton(
                        text = stringResource(R.string.now_playing_open),
                        onClick = { context.launchPackage(now.packageName) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** Display name of an installed package that is missing from the launcher's app list (e.g. the launcher itself). */
internal fun installedLabel(context: android.content.Context, packageName: String): String = try {
    val info = context.packageManager.getApplicationInfo(packageName, 0)
    context.packageManager.getApplicationLabel(info).toString()
} catch (_: android.content.pm.PackageManager.NameNotFoundException) {
    packageName
}
