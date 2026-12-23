package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.LocationState
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.TripState
import com.antigravity.nimilauncher.data.distanceIn
import com.antigravity.nimilauncher.data.speedIn
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.Speedometer
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatDuration
import com.antigravity.nimilauncher.ui.theme.Auto
import java.util.Locale

/**
 * Speedometer card: moving-time timer (top-left, only counts while above 2 km/h), a Trip / Total selector, a reset button (top-right) for the
 * selected counter, the arc gauge, and the distance plus average moving speed of the selected counter at the bottom. Clearing the total asks first. [speedMps] is the displayed speed (OBD when available, else GPS);
 * [location] only drives the permission prompt.
 */
@Composable
fun TripCard(
    location: LocationState,
    speedMps: Float?,
    trip: TripState,
    total: TripState,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
    cardStyle: CardStyle,
    onResetTrip: () -> Unit,
    onResetTotal: () -> Unit,
    onGrantLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    var showTotal by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val shown = if (showTotal) total else trip
    val speed = speedMps?.let { speedIn(speedUnit, it) }
    val speedLabel = stringResource(if (speedUnit == SpeedUnit.KMH) R.string.unit_kmh else R.string.unit_mph)
    val distanceLabel = stringResource(if (distanceUnit == DistanceUnit.KM) R.string.unit_km else R.string.unit_mi)
    val distance = String.format(Locale.US, "%.1f", distanceIn(distanceUnit, shown.distanceM))
    val average = speedIn(speedUnit, shown.averageSpeedMps.toFloat())
    val maxSpeed = speedIn(speedUnit, shown.maxSpeedMps)
    val gauge = cardStyle == CardStyle.GAUGE

    if (confirmReset) {
        ResetTotalDialog(
            onConfirm = {
                confirmReset = false
                onResetTotal()
            },
            onDismiss = { confirmReset = false },
        )
    }

    AutoCard(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        containerColor = colors.surfaceHigh,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatDuration(shown.movingMs),
                    color = colors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                CounterTab(stringResource(R.string.trip_tab_trip), selected = !showTotal) { showTotal = false }
                CounterTab(stringResource(R.string.trip_tab_total), selected = showTotal) { showTotal = true }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .tappable(onClick = { if (showTotal) confirmReset = true else onResetTrip() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Sync,
                        contentDescription = stringResource(if (showTotal) R.string.trip_total_reset else R.string.trip_reset),
                        tint = colors.textMuted,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (gauge) {
                    GaugeSpeedometer(speed = speed, unit = speedUnit, unitLabel = speedLabel)
                } else {
                    Speedometer(speed = speed, unit = speedUnit, unitLabel = speedLabel)
                }
                if (!location.permission) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceHigh)
                            .tappable(onClick = onGrantLocation)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.GpsOff, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.grant_location), color = colors.text, fontSize = 12.sp)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TripStat(stringResource(R.string.trip_distance), "$distance $distanceLabel", Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(colors.outline),
                )
                TripStat(stringResource(R.string.trip_avg_speed), "$average $speedLabel", Modifier.weight(1f))
                if (gauge) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(30.dp)
                            .background(colors.outline),
                    )
                    TripStat(stringResource(R.string.trip_max_speed), "$maxSpeed $speedLabel", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CounterTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Auto.colors
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.22f) else colors.surfaceHigh)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .tappable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) colors.accent else colors.textMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ResetTotalDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = Auto.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceHigh,
        titleContentColor = colors.text,
        textContentColor = colors.textMuted,
        title = { Text(stringResource(R.string.trip_total_reset_title)) },
        text = { Text(stringResource(R.string.trip_total_reset_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.trip_total_reset), color = colors.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = colors.text) }
        },
    )
}

@Composable
private fun TripStat(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = colors.textMuted, fontSize = 12.sp, maxLines = 1)
        Text(text = value, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
