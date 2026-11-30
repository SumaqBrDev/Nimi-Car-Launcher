package com.antigravity.nimilauncher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DeviceLocation
import com.antigravity.nimilauncher.data.LocationSource
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.ui.components.rememberNow
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlin.math.roundToInt

private val StatusBarHeight = 36.dp

/** Localised, subtle description of where the current position comes from, with accuracy. */
@Composable
fun locationSourceText(location: DeviceLocation?): String {
    if (location == null) return stringResource(R.string.location_source_none)
    val label = stringResource(
        when (location.source) {
            LocationSource.GPS -> R.string.location_source_gps
            LocationSource.FUSED -> R.string.location_source_fused
            LocationSource.NETWORK -> R.string.location_source_network
            LocationSource.IP -> R.string.location_source_ip
        },
    )
    val accuracy = location.accuracyM
    return if (accuracy != null && location.source != LocationSource.IP) {
        stringResource(R.string.location_source_with_accuracy, label, accuracy.roundToInt())
    } else {
        label
    }
}

/** Slim top bar: clock, location source and the GPS, Bluetooth and network indicators. */
@Composable
fun StatusBar(dashboard: DashboardViewModel, timeFormat: TimeFormat, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val context = LocalContext.current
    val now by rememberNow()
    val location by dashboard.location.collectAsStateWithLifecycle()
    val bluetooth by dashboard.bluetooth.collectAsStateWithLifecycle()
    val network by dashboard.network.collectAsStateWithLifecycle()
    val clock = remember(now / 1000, timeFormat) { context.clockParts(timeFormat, now) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(StatusBarHeight)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = clock.time + (clock.suffix?.let { " $it" } ?: ""),
            color = colors.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = locationSourceText(location.location),
            color = colors.textMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        StatusIcon(
            icon = if (location.gpsLocked) Icons.Rounded.GpsFixed else Icons.Rounded.GpsOff,
            description = stringResource(if (location.gpsLocked) R.string.gps_locked else R.string.gps_searching),
            active = location.gpsLocked,
        )

        val btIcon = when {
            !bluetooth.available || !bluetooth.permission || !bluetooth.enabled -> Icons.Rounded.BluetoothDisabled
            bluetooth.deviceName != null -> Icons.Rounded.BluetoothConnected
            else -> Icons.Rounded.Bluetooth
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusIcon(btIcon, stringResource(R.string.status_bluetooth), active = bluetooth.deviceName != null)
            bluetooth.deviceName?.let {
                Text(
                    text = it,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
        }

        val netIcon = when {
            network.wifi && network.connected -> Icons.Rounded.Wifi
            network.cellular && network.connected -> Icons.Rounded.SignalCellularAlt
            network.connected -> Icons.Rounded.SettingsEthernet
            else -> Icons.Rounded.WifiOff
        }
        StatusIcon(netIcon, stringResource(R.string.status_network), active = network.connected)
    }
}

@Composable
private fun StatusIcon(icon: ImageVector, description: String, active: Boolean) {
    val colors = Auto.colors
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (active) colors.accent else colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}
