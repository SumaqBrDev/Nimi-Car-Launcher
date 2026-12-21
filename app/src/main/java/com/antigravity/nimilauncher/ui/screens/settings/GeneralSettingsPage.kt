package com.antigravity.nimilauncher.ui.screens.settings

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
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
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppLanguage
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.OrientationMode
import com.antigravity.nimilauncher.data.SpeedUnit
import com.antigravity.nimilauncher.data.TemperatureUnit
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.openHomeChooser
import com.antigravity.nimilauncher.ui.openSystemScreen
import com.antigravity.nimilauncher.ui.theme.Auto

/** General: default launcher, language, units, clock, orientation and screen behaviour. */
@Composable
internal fun GeneralSettingsPage(vm: LauncherViewModel) {
    val colors = Auto.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tick by vm.tick.collectAsStateWithLifecycle()
    val canWriteSettings = remember(tick) { Settings.System.canWrite(context) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccountSection()

        SectionHeading(stringResource(R.string.settings_launcher))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.settings_default_launcher_hint),
                    color = colors.textMuted,
                    fontSize = 15.sp,
                )
                PrimaryButton(
                    text = stringResource(R.string.settings_default_launcher),
                    onClick = { context.openHomeChooser() },
                    icon = Icons.Rounded.Home,
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_language))
        AutoCard(Modifier.fillMaxWidth()) {
            LabeledChoice(
                title = stringResource(R.string.settings_language),
                options = AppLanguage.entries,
                selected = settings.appLanguage,
                label = { stringResource(languageLabel(it)) },
                onSelect = vm::setAppLanguage,
            )
        }

        SectionHeading(stringResource(R.string.settings_units))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LabeledChoice(
                    title = stringResource(R.string.settings_speed_unit),
                    options = SpeedUnit.entries,
                    selected = settings.speedUnit,
                    label = { stringResource(if (it == SpeedUnit.KMH) R.string.unit_kmh else R.string.unit_mph) },
                    onSelect = vm::setSpeedUnit,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_distance_unit),
                    options = DistanceUnit.entries,
                    selected = settings.distanceUnit,
                    label = { stringResource(if (it == DistanceUnit.KM) R.string.unit_km else R.string.unit_mi) },
                    onSelect = vm::setDistanceUnit,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_temperature_unit),
                    options = TemperatureUnit.entries,
                    selected = settings.temperatureUnit,
                    label = { stringResource(if (it == TemperatureUnit.CELSIUS) R.string.unit_celsius else R.string.unit_fahrenheit) },
                    onSelect = vm::setTemperatureUnit,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_time_format),
                    options = TimeFormat.entries,
                    selected = settings.timeFormat,
                    label = { stringResource(timeFormatLabel(it)) },
                    onSelect = vm::setTimeFormat,
                )
            }
        }

        SectionHeading(stringResource(R.string.settings_screen))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LabeledChoice(
                    title = stringResource(R.string.settings_orientation),
                    options = OrientationMode.entries,
                    selected = settings.orientation,
                    label = { stringResource(orientationLabel(it)) },
                    onSelect = vm::setOrientation,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_keep_screen_on),
                    checked = settings.keepScreenOn,
                    onChange = vm::setKeepScreenOn,
                )
                BrightnessControl(canWriteSettings) {
                    context.openSystemScreen(Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackage = true)
                }
            }
        }
    }
}
