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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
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
 * Speedometer card: moving-time trip timer (top-left, only counts while above 2 km/h), reset button (top-right), the arc gauge, and the trip
 * distance plus average moving speed at the bottom. [speedMps] is the displayed speed (OBD when available, else GPS);
 * [location] only drives the permission prompt.
 */
@Composable
fun TripCard(
    location: LocationState,
    speedMps: Float?,
    trip: TripState,
    speedUnit: SpeedUnit,
    distanceUnit: DistanceUnit,
    cardStyle: CardStyle,
    onReset: () -> Unit,
    onGrantLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val speed = speedMps?.let { speedIn(speedUnit, it) }
    val speedLabel = stringResource(if (speedUnit == SpeedUnit.KMH) R.string.unit_kmh else R.string.unit_mph)
    val distanceLabel = stringResource(if (distanceUnit == DistanceUnit.KM) R.string.unit_km else R.string.unit_mi)
    val distance = String.format(Locale.US, "%.1f", distanceIn(distanceUnit, trip.distanceM))
    val average = speedIn(speedUnit, trip.averageSpeedMps.toFloat())
    val maxSpeed = speedIn(speedUnit, trip.maxSpeedMps)
    val gauge = cardStyle == CardStyle.GAUGE

    AutoCard(
        modifier = modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        containerColor = colors.surfaceHigh,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDuration(trip.movingMs),
                    color = colors.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .tappable(onClick = onReset),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Sync,
                        contentDescription = stringResource(R.string.trip_reset),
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
private fun TripStat(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = colors.textMuted, fontSize = 12.sp, maxLines = 1)
        Text(text = value, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
