package com.antigravity.nimilauncher.ui.screens.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.data.speedIn
import com.antigravity.nimilauncher.navigation.GuidanceStatus
import com.antigravity.nimilauncher.navigation.NavUiState
import com.antigravity.nimilauncher.ui.clockParts
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatDistance
import com.antigravity.nimilauncher.ui.formatRemaining
import com.antigravity.nimilauncher.ui.theme.Auto

/** Banner blue from the reference design; text on it is always white. */
private val NavBlue = Color(0xFF2188EE)

/** Translucent scrim behind overlays that sit on the map. */
private const val OVERLAY_ALPHA = 0.92f

/**
 * Blue manoeuvre banner (top-left of the map): turn icon, distance to the next step and the road.
 * Also renders the routing, rerouting and arrived states.
 */
@Composable
fun ManeuverBanner(
    state: NavUiState,
    distanceUnit: DistanceUnit,
    onDismissArrival: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val icon: ImageVector
    val primary: String
    val secondary: String
    when (state.status) {
        GuidanceStatus.ARRIVED -> {
            icon = Icons.Rounded.Flag
            primary = stringResource(R.string.nav_arrived)
            secondary = state.destinationName
        }
        GuidanceStatus.ROUTING -> {
            icon = Icons.Rounded.Navigation
            primary = stringResource(R.string.nav_calculating)
            secondary = state.destinationName
        }
        else -> {
            val step = state.maneuver
            icon = step?.let { maneuverIcon(it.maneuver) } ?: Icons.Rounded.Navigation
            primary = when {
                state.status == GuidanceStatus.REROUTING -> stringResource(R.string.nav_rerouting)
                step?.distanceToStepM != null -> context.formatDistance(distanceUnit, step.distanceToStepM.toDouble())
                else -> ""
            }
            secondary = step?.road?.ifBlank { step.instruction } ?: state.destinationName
        }
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(NavBlue)
            .then(if (state.status == GuidanceStatus.ARRIVED) Modifier.tappable(onClick = onDismissArrival) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (primary.isNotEmpty()) {
                Text(primary, color = Color.White, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = secondary,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Round speed readout (top-right of the map), using the user's speed unit. */
@Composable
fun SpeedBadge(speedMps: Float?, unit: SpeedUnit, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Column(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(colors.surface.copy(alpha = OVERLAY_ALPHA))
            .border(3.dp, colors.outline, CircleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = (speedMps?.let { speedIn(unit, it) } ?: 0).toString(),
            color = colors.text,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(if (unit == SpeedUnit.KMH) R.string.unit_kmh else R.string.unit_mph),
            color = colors.text,
            fontSize = 15.sp,
        )
    }
}

/**
 * Bottom trip bar: destination and remaining distance on the left, a progress track with a blue
 * marker over the green remaining line, and the ETA clock time plus remaining minutes on the right.
 */
@Composable
fun TripBar(
    state: NavUiState,
    distanceUnit: DistanceUnit,
    timeFormat: TimeFormat,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val now by rememberNow()
    val eta = remember(now / ETA_REFRESH_MS, state.remainingSeconds, timeFormat) {
        context.clockParts(timeFormat, now + state.remainingSeconds * 1000L)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface.copy(alpha = OVERLAY_ALPHA))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.widthIn(min = 96.dp, max = 160.dp)) {
            Text(
                text = state.destinationName,
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = context.formatDistance(distanceUnit, state.remainingMeters.toDouble()),
                color = colors.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        ProgressTrack(state.progress, Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = eta.time + (eta.suffix?.let { " $it" } ?: ""),
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = context.formatRemaining(state.remainingSeconds),
                color = colors.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ProgressTrack(progress: Float, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val thumb = 34.dp
    BoxWithConstraints(modifier = modifier.height(thumb)) {
        val travelled = (maxWidth - thumb) * progress
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
        ) {
            Box(Modifier.weight(progress.coerceIn(MIN_WEIGHT, 1f - MIN_WEIGHT)).height(5.dp).background(colors.textMuted))
            Box(Modifier.weight((1f - progress).coerceIn(MIN_WEIGHT, 1f - MIN_WEIGHT)).height(5.dp).background(colors.good))
        }
        Box(
            modifier = Modifier
                .offset(x = travelled)
                .size(thumb)
                .clip(CircleShape)
                .background(NavBlue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Navigation,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp).rotate(90f),
            )
        }
    }
}

/** Right-side round map buttons: recenter and, while guiding, route overview, voice mute and stop. */
@Composable
fun MapControls(
    guiding: Boolean,
    muted: Boolean,
    recenterHighlighted: Boolean,
    onRecenter: () -> Unit,
    onOverview: () -> Unit,
    onToggleMute: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MapRoundButton(
            icon = Icons.Rounded.NearMe,
            description = stringResource(R.string.nav_recenter),
            onClick = onRecenter,
            highlighted = recenterHighlighted,
        )
        if (guiding) {
            MapRoundButton(
                icon = Icons.Rounded.Route,
                description = stringResource(R.string.nav_overview),
                onClick = onOverview,
            )
            MapRoundButton(
                icon = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                description = stringResource(if (muted) R.string.nav_unmute else R.string.nav_mute),
                onClick = onToggleMute,
            )
            MapRoundButton(
                icon = Icons.Rounded.Close,
                description = stringResource(R.string.nav_stop),
                onClick = onStop,
                danger = true,
            )
        }
    }
}

@Composable
private fun MapRoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    danger: Boolean = false,
) {
    val colors = Auto.colors
    val background = when {
        danger -> colors.danger
        highlighted -> colors.accent
        else -> colors.surface.copy(alpha = OVERLAY_ALPHA)
    }
    val tint = when {
        danger -> Color.White
        highlighted -> colors.onAccent
        else -> colors.text
    }
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .clip(CircleShape)
            .background(background)
            .then(if (danger) Modifier else Modifier.border(2.dp, colors.outline, CircleShape))
            .tappable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(28.dp))
    }
}

/**
 * Transient message over the map (errors, hints). An optional [actionLabel] adds a text button.
 */
@Composable
fun MapMessage(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    extraActions: List<Pair<String, () -> Unit>> = emptyList(),
    maxLines: Int = 3,
) {
    val colors = Auto.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface.copy(alpha = OVERLAY_ALPHA))
            .border(1.dp, colors.outline, RoundedCornerShape(16.dp))
            .padding(start = 18.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = text,
            color = colors.text,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        extraActions.forEach { (label, action) ->
            Text(
                text = label,
                color = colors.accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .tappable(onClick = action)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = colors.accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .tappable(onClick = onAction)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(TouchTarget)
                .clip(CircleShape)
                .tappable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.nav_dismiss), tint = colors.textMuted)
        }
    }
}


/** Small pill on Home showing that guidance is running; tapping it returns to the map. */
@Composable
fun NavActivePill(destination: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(NavBlue)
            .tappable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(
            text = stringResource(R.string.nav_active_pill, destination),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MIN_WEIGHT = 0.001f
private const val ETA_REFRESH_MS = 15_000L
