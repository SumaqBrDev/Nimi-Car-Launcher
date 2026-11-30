package com.antigravity.nimilauncher.ui.screens.settings

import android.Manifest
import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.FloatingButtonMode
import com.antigravity.nimilauncher.service.AutoStart
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AppPickerDialog
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.openSystemScreen
import com.antigravity.nimilauncher.ui.theme.Auto

private enum class PickerTarget { DOCK, AUTO_START }

/** Apps: floating button, pinned home apps and apps opened at boot. */
@Composable
internal fun AppsSettingsPage(vm: LauncherViewModel) {
    val colors = Auto.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val autoStart by vm.autoStartApps.collectAsStateWithLifecycle()
    val tick by vm.tick.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf<PickerTarget?>(null) }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.onResume() }
    val overlayReady = remember(tick) { Settings.canDrawOverlays(context) }
    val locationReady = remember(tick) { context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.settings_floating))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledChoice(
                    title = stringResource(R.string.settings_floating_button),
                    options = FloatingButtonMode.entries,
                    selected = settings.floatingButton,
                    label = { stringResource(floatingLabel(it)) },
                    onSelect = { mode ->
                        if (mode != FloatingButtonMode.OFF && !overlayReady) {
                            context.openSystemScreen(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, withPackage = true)
                        }
                        if (mode == FloatingButtonMode.SPEED_HOME && !locationReady) {
                            runtimeLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        }
                        vm.setFloatingButton(mode)
                    },
                )
                Text(
                    text = stringResource(
                        when {
                            settings.floatingButton == FloatingButtonMode.OFF -> R.string.settings_floating_hint
                            !overlayReady -> R.string.settings_floating_needs_overlay
                            settings.floatingButton == FloatingButtonMode.SPEED_HOME && !locationReady ->
                                R.string.settings_overlay_needs_permissions
                            else -> R.string.settings_floating_hint
                        },
                    ),
                    color = colors.textMuted,
                    fontSize = 14.sp,
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_dock))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OrderedAppList(
                    apps = favorites,
                    emptyText = stringResource(R.string.settings_dock_empty),
                    onMove = { pkg, delta -> vm.moveFavorite(pkg, delta) },
                    onRemove = { vm.toggleFavorite(it) },
                )
                SecondaryButton(
                    text = stringResource(R.string.settings_add_app),
                    onClick = { picker = PickerTarget.DOCK },
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_autostart))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        if (AutoStart.canRun(context)) R.string.settings_autostart_hint else R.string.settings_autostart_needs_overlay,
                    ),
                    color = colors.textMuted,
                    fontSize = 14.sp,
                )
                OrderedAppList(
                    apps = autoStart,
                    emptyText = stringResource(R.string.settings_autostart_empty),
                    onMove = { pkg, delta -> vm.moveAutoStart(pkg, delta) },
                    onRemove = { vm.toggleAutoStart(it) },
                )
                SecondaryButton(
                    text = stringResource(R.string.settings_add_app),
                    onClick = { picker = PickerTarget.AUTO_START },
                )
            }
        }
    }

    picker?.let { target ->
        AppPickerDialog(
            apps = apps,
            onPick = { app ->
                val already = if (target == PickerTarget.DOCK) {
                    app.packageName in settings.favorites
                } else {
                    app.packageName in settings.autoStartApps
                }
                if (!already) {
                    if (target == PickerTarget.DOCK) vm.toggleFavorite(app.packageName) else vm.toggleAutoStart(app.packageName)
                }
                picker = null
            },
            onDismiss = { picker = null },
        )
    }
}
