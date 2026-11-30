package com.antigravity.nimilauncher.ui.screens.music

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.components.ArtImage
import com.antigravity.nimilauncher.ui.components.ArtPlaceholder
import com.antigravity.nimilauncher.ui.components.AudioVisualizer
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatMediaTime
import com.antigravity.nimilauncher.ui.theme.Auto

/** Small action pinned to the card's top-right corner (favorite star, expand). */
internal data class CardAction(
    val icon: ImageVector,
    val description: String,
    val onClick: () -> Unit,
    val tint: Color? = null,
)

/** Everything the now-playing card needs, independent of which source feeds it. */
internal data class CardModel(
    val art: Any?,
    val artCircle: Boolean,
    val fallbackIcon: ImageVector,
    val title: String,
    val subtitle: String,
    val playing: Boolean,
    val buffering: Boolean,
    val errorText: String?,
    val positionMs: Long,
    val durationMs: Long,
    val onSeek: ((Long) -> Unit)?,
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val action: CardAction?,
)

private val ActionRowHeight = 36.dp
private val TextBlockHeight = 48.dp
private val ProgressHeight = 48.dp
private val ControlsHeight = 60.dp
private val VisualizerHeight = 44.dp
private val MinArtWithVisualizer = 72.dp

/**
 * Now-playing card of the music hub: artwork, title and subtitle, a progress line (seek bar,
 * buffering dots or an error) and previous / play-pause / next. [compact] lays it out as a row for portrait.
 */
@Composable
internal fun SourceNowPlayingCard(
    model: CardModel,
    containerColor: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    AutoCard(modifier = modifier, contentPadding = PaddingValues(12.dp), containerColor = containerColor) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (compact) {
                CompactBody(model, maxHeight)
            } else {
                StackedBody(model, maxWidth, maxHeight)
            }
        }
    }
}

@Composable
private fun StackedBody(model: CardModel, width: Dp, height: Dp) {
    val colors = Auto.colors
    val base = ActionRowHeight + TextBlockHeight + ProgressHeight + ControlsHeight
    // The equalizer only appears when the card is tall enough to keep a usable artwork size beside it.
    val showVisualizer = height - base - VisualizerHeight - 8.dp >= MinArtWithVisualizer
    val fixed = if (showVisualizer) base + VisualizerHeight else base
    val artSize = (height - fixed - 8.dp).coerceIn(48.dp, minOf(width * 0.62f, 170.dp))
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(ActionRowHeight), contentAlignment = Alignment.CenterEnd) {
            model.action?.let { action ->
                Box(
                    modifier = Modifier.size(ActionRowHeight).clip(CircleShape).tappable(onClick = action.onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(action.icon, contentDescription = action.description, tint = action.tint ?: colors.text, modifier = Modifier.size(22.dp))
                }
            }
        }
        CardArt(model, artSize)
        TitleBlock(model, Modifier.height(TextBlockHeight))
        ProgressArea(model, Modifier.height(ProgressHeight))
        Controls(model, Modifier.height(ControlsHeight))
        if (showVisualizer) {
            AudioVisualizer(active = model.playing, modifier = Modifier.fillMaxWidth().height(VisualizerHeight).padding(top = 6.dp))
        }
    }
}

@Composable
private fun CompactBody(model: CardModel, height: Dp) {
    val colors = Auto.colors
    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CardArt(model, (height - 8.dp).coerceIn(56.dp, 140.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(model.title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(model.subtitle, color = colors.textMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                model.action?.let { action ->
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).tappable(onClick = action.onClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(action.icon, contentDescription = action.description, tint = action.tint ?: colors.text)
                    }
                }
            }
            ProgressArea(model, Modifier.height(ProgressHeight))
            Controls(model, Modifier.height(ControlsHeight))
        }
    }
}

@Composable
private fun CardArt(model: CardModel, size: Dp) {
    val colors = Auto.colors
    val shape = if (model.artCircle) CircleShape else RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier.size(size).clip(shape).background(if (model.artCircle) colors.surface else colors.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        ArtImage(
            model = model.art,
            contentDescription = stringResource(R.string.media_artwork),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (model.artCircle) {
                Icon(model.fallbackIcon, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(size * 0.45f))
            } else {
                ArtPlaceholder(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun TitleBlock(model: CardModel, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(
            text = model.title,
            color = colors.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = model.subtitle,
            color = colors.textMuted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProgressArea(model: CardModel, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val seek = model.onSeek
        when {
            model.errorText != null -> Text(
                text = model.errorText,
                color = colors.danger,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            seek != null && model.durationMs > 0 -> SeekRow(model.positionMs, model.durationMs, seek)
            else -> DottedLine(animated = model.buffering, visible = model.playing || model.buffering)
        }
    }
}

@Composable
private fun SeekRow(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val colors = Auto.colors
    var drag by remember { mutableStateOf<Float?>(null) }
    val duration = durationMs.coerceAtLeast(1L).toFloat()
    val shown = drag ?: positionMs.toFloat().coerceIn(0f, duration)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(formatMediaTime(shown.toLong()), color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
        Slider(
            value = shown,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { onSeek(it.toLong()) }
                drag = null
            },
            valueRange = 0f..duration,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.text.copy(alpha = 0.2f),
            ),
            modifier = Modifier.weight(1f),
        )
        Text(formatMediaTime(durationMs), color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
    }
}

/** Dotted accent line shown for live streams; it pulses while buffering. */
@Composable
private fun DottedLine(animated: Boolean, visible: Boolean) {
    val colors = Auto.colors
    val transition = rememberInfiniteTransition(label = "dots")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )
    if (!visible) return
    Canvas(modifier = Modifier.fillMaxWidth().height(4.dp).alpha(if (animated) pulse else 1f)) {
        drawLine(
            color = colors.accent,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
        )
    }
}

@Composable
private fun Controls(model: CardModel, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), model.onPrevious)
        TransportButton(
            icon = if (model.playing || model.buffering) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            description = stringResource(if (model.playing || model.buffering) R.string.action_pause else R.string.action_play),
            onClick = model.onPlayPause,
            round = true,
        )
        TransportButton(Icons.Rounded.SkipNext, stringResource(R.string.action_next), model.onNext)
    }
}

@Composable
private fun TransportButton(icon: ImageVector, description: String, onClick: () -> Unit, round: Boolean = false) {
    val colors = Auto.colors
    Box(
        modifier = Modifier
            .size(if (round) 56.dp else 52.dp)
            .clip(CircleShape)
            .background(if (round) colors.text.copy(alpha = 0.14f) else Color.Transparent)
            .tappable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = colors.text, modifier = Modifier.size(if (round) 30.dp else 32.dp))
    }
}

/** Placeholder model for sources with nothing playing yet. */
@Composable
internal fun idleCardModel(fallbackIcon: ImageVector, title: String, circle: Boolean = false): CardModel =
    CardModel(
        art = null,
        artCircle = circle,
        fallbackIcon = fallbackIcon,
        title = title,
        subtitle = "",
        playing = false,
        buffering = false,
        errorText = null,
        positionMs = 0L,
        durationMs = 0L,
        onSeek = null,
        onPrevious = {},
        onPlayPause = {},
        onNext = {},
        action = null,
    )
