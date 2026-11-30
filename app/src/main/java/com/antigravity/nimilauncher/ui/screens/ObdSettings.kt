package com.antigravity.nimilauncher.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.LauncherSettings
import com.antigravity.nimilauncher.data.TemperatureUnit
import com.antigravity.nimilauncher.data.bleScanGranted
import com.antigravity.nimilauncher.data.bleScanRuntimePermission
import com.antigravity.nimilauncher.data.bluetoothAccessGranted
import com.antigravity.nimilauncher.data.bluetoothRuntimePermission
import com.antigravity.nimilauncher.data.obd.ObdAdapter
import com.antigravity.nimilauncher.data.obd.ObdDevice
import com.antigravity.nimilauncher.data.obd.ObdReadings
import com.antigravity.nimilauncher.data.obd.ObdStatus
import com.antigravity.nimilauncher.data.obd.ObdTransportKind
import com.antigravity.nimilauncher.data.temperatureIn
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.screens.settings.LabeledChoice
import com.antigravity.nimilauncher.ui.screens.settings.SwitchRow
import com.antigravity.nimilauncher.ui.theme.Auto
import java.util.Locale
import kotlin.math.roundToInt

private const val NO_VALUE = "--"

/**
 * OBD-II controls for the Vehicle section: the on/off switch (default off), adapter preset, device picker
 * (bonded devices for Classic presets, a BLE scan for the others), live status and a connection test.
 * [requestPermissions] launches the runtime permission dialog; [tick] changes when the activity resumes.
 */
@Composable
internal fun ObdSettings(
    vm: LauncherViewModel,
    settings: LauncherSettings,
    tick: Int,
    requestPermissions: (Array<String>) -> Unit,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { vm.stopObdScan() } }
    val state by vm.obd.collectAsStateWithLifecycle()
    val scan by vm.obdScan.collectAsStateWithLifecycle()
    val ble = settings.obdAdapter.transport == ObdTransportKind.BLE
    val missing = remember(tick, settings.obdAdapter) { missingObdPermissions(context, ble) }
    val connectGranted = remember(tick) { context.bluetoothAccessGranted() }
    val scanGranted = remember(tick) { context.bleScanGranted() }
    val bonded = remember(tick, settings.obdEnabled, connectGranted, ble) {
        if (ble) emptyList() else vm.bondedObdDevices()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwitchRow(
            title = stringResource(R.string.settings_obd_switch),
            checked = settings.obdEnabled,
            onChange = { enabled ->
                vm.setObdEnabled(enabled)
                if (enabled && missing.isNotEmpty()) requestPermissions(missing)
            },
        )
        Text(text = stringResource(R.string.settings_obd_hint), color = colors.textMuted, fontSize = 14.sp)
        if (!settings.obdEnabled) return@Column

        LabeledChoice(
            title = stringResource(R.string.settings_obd_model),
            options = ObdAdapter.entries,
            selected = settings.obdAdapter,
            label = { stringResource(obdAdapterName(it)) },
            onSelect = vm::setObdAdapter,
        )
        Text(
            text = stringResource(R.string.settings_obd_device),
            color = colors.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = if (settings.obdDeviceAddress.isBlank()) {
                stringResource(R.string.obd_device_none)
            } else {
                stringResource(R.string.obd_device_selected, settings.obdDeviceAddress)
            },
            color = colors.textMuted,
            fontSize = 14.sp,
        )
        if (!connectGranted) {
            PrimaryButton(
                text = stringResource(R.string.obd_grant_access),
                onClick = { requestPermissions(missing) },
            )
        } else if (ble) {
            BleDevicePicker(vm, settings.obdDeviceAddress, scanning = scan.scanning, devices = scan.devices, scanGranted = scanGranted) {
                requestPermissions(missing)
            }
        } else {
            if (bonded.isEmpty()) {
                Text(text = stringResource(R.string.obd_no_bonded), color = colors.textMuted, fontSize = 14.sp)
            }
            bonded.forEach { device ->
                ObdDeviceRow(device, device.address == settings.obdDeviceAddress) { vm.setObdDevice(device.address) }
            }
        }

        Text(
            text = stringResource(R.string.obd_status, obdStatusText(state.status)),
            color = if (state.status is ObdStatus.Error) colors.danger else colors.text,
            fontSize = 16.sp,
        )
        SecondaryButton(
            text = stringResource(R.string.obd_test),
            onClick = {
                if (missing.isNotEmpty()) requestPermissions(missing)
                vm.reconnectObd()
            },
        )
        if (state.connected) {
            Text(
                text = obdValuesText(state.readings, settings.temperatureUnit),
                color = colors.text,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun BleDevicePicker(
    vm: LauncherViewModel,
    selectedAddress: String,
    scanning: Boolean,
    devices: List<ObdDevice>,
    scanGranted: Boolean,
    onNeedPermission: () -> Unit,
) {
    val colors = Auto.colors
    SecondaryButton(
        text = stringResource(if (scanning) R.string.obd_scanning else R.string.obd_scan),
        onClick = { if (scanGranted) vm.startObdScan() else onNeedPermission() },
    )
    if (!scanGranted) {
        Text(text = stringResource(R.string.obd_scan_needs_permission), color = colors.textMuted, fontSize = 14.sp)
    } else if (devices.isEmpty() && !scanning) {
        Text(text = stringResource(R.string.obd_scan_empty), color = colors.textMuted, fontSize = 14.sp)
    }
    devices.forEach { device ->
        ObdDeviceRow(device, device.address == selectedAddress) { vm.setObdDevice(device.address) }
    }
}

@Composable
private fun ObdDeviceRow(device: ObdDevice, selected: Boolean, onClick: () -> Unit) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceHigh)
            .tappable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name ?: stringResource(R.string.obd_device_unnamed),
                color = colors.text,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = device.address, color = colors.textMuted, fontSize = 13.sp, maxLines = 1)
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.accent)
    }
}

private fun obdAdapterName(adapter: ObdAdapter): Int = when (adapter) {
    ObdAdapter.GENERIC_ELM327_CLASSIC -> R.string.obd_adapter_generic
    ObdAdapter.VGATE_ICAR_PRO_BLE -> R.string.obd_adapter_vgate
    ObdAdapter.VEEPEAK_BLE -> R.string.obd_adapter_veepeak
    ObdAdapter.OBDLINK_MX_CLASSIC -> R.string.obd_adapter_obdlink
}

@Composable
private fun obdStatusText(status: ObdStatus): String = when (status) {
    ObdStatus.Disabled -> stringResource(R.string.obd_status_disabled)
    ObdStatus.NoPermission -> stringResource(R.string.obd_status_no_permission)
    ObdStatus.BluetoothOff -> stringResource(R.string.obd_status_bluetooth_off)
    ObdStatus.NoDevice -> stringResource(R.string.obd_status_no_device)
    ObdStatus.Connecting -> stringResource(R.string.obd_status_connecting)
    ObdStatus.Connected -> stringResource(R.string.obd_status_connected)
    is ObdStatus.Error -> stringResource(R.string.obd_status_error, status.message)
}

/** Runtime permissions the chosen preset still needs: Bluetooth access, plus scanning for BLE presets. */
private fun missingObdPermissions(context: Context, ble: Boolean): Array<String> {
    val needed = buildList {
        bluetoothRuntimePermission()?.let { add(it) }
        if (ble) add(bleScanRuntimePermission())
    }
    return needed.filterNot { context.isGranted(it) }.toTypedArray()
}

@Composable
private fun obdValuesText(readings: ObdReadings, temperatureUnit: TemperatureUnit): String {
    val tempUnit = stringResource(if (temperatureUnit == TemperatureUnit.CELSIUS) R.string.unit_celsius else R.string.unit_fahrenheit)
    val rpm = readings.rpm?.toString() ?: NO_VALUE
    val coolant = readings.coolantC
        ?.let { "${temperatureIn(temperatureUnit, it.toDouble()).roundToInt()} $tempUnit" } ?: NO_VALUE
    val battery = readings.voltage
        ?.let { String.format(Locale.US, "%.1f %s", it, stringResource(R.string.unit_volt)) } ?: NO_VALUE
    val intake = readings.intakeKpa?.let { "$it ${stringResource(R.string.unit_kpa)}" } ?: NO_VALUE
    return stringResource(R.string.obd_last_values, rpm, coolant, battery, intake)
}
