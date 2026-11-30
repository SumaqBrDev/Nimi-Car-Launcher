package com.antigravity.nimilauncher.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.BuildConfig
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.locationSourceText
import com.antigravity.nimilauncher.ui.openAppDetails
import com.antigravity.nimilauncher.ui.theme.Auto

/** About and status: live connectivity status, permissions and the app version. */
@Composable
internal fun AboutSettingsPage(vm: LauncherViewModel, dashboard: DashboardViewModel) {
    val colors = Auto.colors
    val context = LocalContext.current
    val tick by vm.tick.collectAsStateWithLifecycle()
    val location by dashboard.location.collectAsStateWithLifecycle()
    val bluetooth by dashboard.bluetooth.collectAsStateWithLifecycle()
    val network by dashboard.network.collectAsStateWithLifecycle()

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.onResume() }
    val permissions = remember(tick) { buildPermissionRows(context, runtimeLauncher::launch) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.settings_status))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.settings_location_source, locationSourceText(location.location)),
                    color = colors.text,
                    fontSize = 16.sp,
                )
                Text(
                    text = stringResource(R.string.settings_location_hint),
                    color = colors.textMuted,
                    fontSize = 14.sp,
                )
                Text(
                    text = stringResource(
                        R.string.settings_status_bluetooth,
                        bluetooth.deviceName ?: stringResource(R.string.settings_status_none),
                    ),
                    color = colors.text,
                    fontSize = 16.sp,
                )
                Text(
                    text = stringResource(
                        R.string.settings_status_network,
                        stringResource(
                            when {
                                !network.connected -> R.string.settings_status_offline
                                network.wifi -> R.string.settings_status_wifi
                                network.cellular -> R.string.settings_status_cellular
                                else -> R.string.settings_status_connected
                            },
                        ),
                    ),
                    color = colors.text,
                    fontSize = 16.sp,
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_permissions))
        AutoCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                permissions.forEach { PermissionStatusRow(it) }
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = stringResource(R.string.settings_open_app_permissions),
                    onClick = { context.openAppDetails() },
                    icon = Icons.Rounded.Settings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            color = colors.textMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 24.dp),
        )
    }
}
