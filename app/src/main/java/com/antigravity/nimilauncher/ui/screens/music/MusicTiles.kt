package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto

private val TileRadius = 14.dp

/** Square-tile grid shared by every music pane. */
@Composable
internal fun TileGrid(columns: Int, modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Adds a full-width row to a [TileGrid]. */
internal fun LazyGridScope.fullSpan(key: Any? = null, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

/** Header row of a pane: optional back arrow, title and trailing content. */
@Composable
internal fun PaneHeader(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Auto.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .tappable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = colors.text)
            }
        }
        Text(
            text = title.orEmpty(),
            color = colors.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
private fun TileCaption(text: String, subtitle: String? = null) {
    val colors = Auto.colors
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = text,
            color = colors.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            minLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = colors.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Radio station tile: the logo sits on a dark plate; a radio glyph stands in when there is no logo. */
@Composable
internal fun LogoTile(label: String, model: Any?, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val colors = Auto.colors
    Column(modifier = modifier.clip(RoundedCornerShape(TileRadius)).tappable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(TileRadius))
                .background(if (selected) colors.outline else colors.surfaceHigh)
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            ArtImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
            ) {
                Icon(Icons.Rounded.Radio, contentDescription = null, tint = colors.text, modifier = Modifier.fillMaxSize(0.6f))
            }
        }
        TileCaption(label)
    }
}

/** Cover tile for playlists, albums and tracks: the artwork fills the square. */
@Composable
internal fun CoverTile(
    label: String,
    subtitle: String?,
    model: Any?,
    fallbackIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    Column(modifier = modifier.clip(RoundedCornerShape(TileRadius)).tappable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(TileRadius))
                .background(colors.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            ArtImage(
                model = model,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            ) {
                Icon(fallbackIcon, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(44.dp))
            }
        }
        TileCaption(label, subtitle)
    }
}

/** Tile with a gradient fill and a centered glyph, used for "Liked Radios" and "Liked Songs". */
@Composable
internal fun GradientTile(
    label: String,
    gradient: List<Color>,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clip(RoundedCornerShape(TileRadius)).tappable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(TileRadius))
                .background(Brush.linearGradient(gradient)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize(0.46f))
        }
        TileCaption(label)
    }
}

/** Text-only tile for browsing countries and genres. */
@Composable
internal fun FacetTile(label: String, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(TileRadius))
            .background(colors.surfaceHigh)
            .tappable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            color = colors.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(text = stringResource(R.string.radio_station_count, count), color = colors.textMuted, fontSize = 12.sp)
    }
}

/** Centered progress ring shown while a pane loads. */
@Composable
internal fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Auto.colors.accent)
    }
}

/** Centered message with an optional retry button, for empty and error states. */
@Composable
internal fun MessageBox(message: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text(text = message, color = Auto.colors.textMuted, fontSize = 16.sp, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) PrimaryButton(text = actionLabel, onClick = onAction)
    }
}
