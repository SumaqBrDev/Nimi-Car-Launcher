package com.antigravity.nimilauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.MaintenanceItem
import com.antigravity.nimilauncher.data.MaintenanceState
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.screens.home.formatKm
import com.antigravity.nimilauncher.ui.screens.home.maintenanceKindName
import com.antigravity.nimilauncher.ui.screens.home.maintenanceLevelColor
import com.antigravity.nimilauncher.ui.screens.home.maintenanceStatusText
import com.antigravity.nimilauncher.ui.theme.Auto
import java.text.DateFormat
import java.util.Date

private val DialogMaxWidth = 720.dp
private val DialogMaxHeight = 560.dp

/**
 * Maintenance records: the odometer entry and, per item, its service interval, last service reading
 * and a "mark as done now" action. Distances are in kilometres.
 */
@Composable
fun MaintenanceDialog(vm: LauncherViewModel, onDismiss: () -> Unit) {
    val colors = Auto.colors
    val state by vm.maintenance.collectAsStateWithLifecycle()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = DialogMaxWidth)
                .fillMaxWidth()
                .heightIn(max = DialogMaxHeight)
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surface)
                .border(1.dp, colors.outline, RoundedCornerShape(28.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.maintenance_title),
                    color = colors.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                RoundIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.maintenance_close),
                    onClick = onDismiss,
                )
            }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OdometerEditor(state, vm::setOdometer)
                state.items.forEach { item ->
                    ItemEditor(
                        item = item,
                        state = state,
                        onSave = vm::updateMaintenanceItem,
                        onDone = { vm.markServiceDone(item.kind) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OdometerEditor(state: MaintenanceState, onSave: (Double) -> Unit) {
    val colors = Auto.colors
    var text by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.maintenance_odometer),
            color = colors.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = state.odometerKm?.let { stringResource(R.string.maintenance_odometer_current, formatKm(it)) }
                ?: stringResource(R.string.maintenance_odometer_unset),
            color = colors.textMuted,
            fontSize = 14.sp,
        )
        Text(
            text = stringResource(R.string.maintenance_odometer_hint),
            color = colors.textMuted,
            fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AutoTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = stringResource(R.string.maintenance_odometer_field),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
            SecondaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    parseKm(text)?.let {
                        onSave(it)
                        text = ""
                    }
                },
            )
        }
    }
}

@Composable
private fun ItemEditor(
    item: MaintenanceItem,
    state: MaintenanceState,
    onSave: (MaintenanceItem) -> Unit,
    onDone: () -> Unit,
) {
    val colors = Auto.colors
    var interval by remember(item.intervalKm) { mutableStateOf(item.intervalKm.toString()) }
    var last by remember(item.lastServiceKm) { mutableStateOf(item.lastServiceKm?.let { "%.0f".format(it) }.orEmpty()) }
    val status = state.statusOf(item)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(maintenanceKindName(item.kind)),
            color = colors.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
        )
        if (status != null) {
            Text(
                text = maintenanceStatusText(status),
                color = maintenanceLevelColor(status.level),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = item.lastServiceDateMs
                ?.let { stringResource(R.string.maintenance_last_date, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))) }
                ?: stringResource(R.string.maintenance_never),
            color = colors.textMuted,
            fontSize = 14.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LabeledNumberField(
                label = stringResource(R.string.maintenance_interval),
                value = interval,
                onValueChange = { interval = it },
                modifier = Modifier.weight(1f),
            )
            LabeledNumberField(
                label = stringResource(R.string.maintenance_last_km),
                value = last,
                onValueChange = { last = it },
                modifier = Modifier.weight(1f),
            )
        }
        Text(text = stringResource(R.string.maintenance_interval_hint), color = colors.textMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    onSave(
                        item.copy(
                            intervalKm = interval.trim().toIntOrNull()?.coerceAtLeast(0) ?: item.intervalKm,
                            lastServiceKm = parseKm(last),
                        ),
                    )
                },
            )
            PrimaryButton(
                text = stringResource(R.string.maintenance_mark_done),
                onClick = onDone,
                enabled = state.odometerKm != null || item.intervalKm == 0,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LabeledNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = Auto.colors.textMuted, fontSize = 13.sp)
        AutoTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = "0",
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        )
    }
}

/** Parses a non-negative kilometre reading, accepting a comma as the decimal mark; null when invalid or blank. */
private fun parseKm(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
