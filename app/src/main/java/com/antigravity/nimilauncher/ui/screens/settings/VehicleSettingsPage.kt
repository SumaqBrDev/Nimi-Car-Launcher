package com.antigravity.nimilauncher.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.screens.MaintenanceDialog
import com.antigravity.nimilauncher.ui.screens.ObdSettings
import com.antigravity.nimilauncher.ui.screens.home.formatKm
import com.antigravity.nimilauncher.ui.theme.Auto

/** Vehicle: maintenance records, odometer and the OBD-II adapter. */
@Composable
internal fun VehicleSettingsPage(vm: LauncherViewModel) {
    val colors = Auto.colors
    val settings by vm.settings.collectAsStateWithLifecycle()
    val maintenance by vm.maintenance.collectAsStateWithLifecycle()
    val tick by vm.tick.collectAsStateWithLifecycle()
    var showMaintenance by remember { mutableStateOf(false) }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.onResume() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.settings_vehicle))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = maintenance.odometerKm?.let { stringResource(R.string.maintenance_odometer_current, formatKm(it)) }
                        ?: stringResource(R.string.maintenance_odometer_unset),
                    color = colors.textMuted,
                    fontSize = 15.sp,
                )
                SecondaryButton(
                    text = stringResource(R.string.settings_maintenance_open),
                    onClick = { showMaintenance = true },
                )
                ObdSettings(vm, settings, tick, runtimeLauncher::launch)
            }
        }
    }

    if (showMaintenance) MaintenanceDialog(vm) { showMaintenance = false }
}
