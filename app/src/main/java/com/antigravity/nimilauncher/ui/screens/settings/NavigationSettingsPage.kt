package com.antigravity.nimilauncher.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.NavEngine
import com.antigravity.nimilauncher.navigation.MapsConfig
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.theme.Auto

/** Navigation: engine, route preferences and saved places. */
@Composable
internal fun NavigationSettingsPage(vm: LauncherViewModel) {
    val colors = Auto.colors
    val settings by vm.settings.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.settings_navigation))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (!MapsConfig.hasKey) {
                    Text(
                        text = stringResource(R.string.nav_key_missing),
                        color = colors.danger,
                        fontSize = 15.sp,
                    )
                }
                LabeledChoice(
                    title = stringResource(R.string.settings_nav_engine),
                    options = NavEngine.entries,
                    selected = settings.navEngine,
                    label = { stringResource(if (it == NavEngine.BUILT_IN) R.string.nav_engine_builtin else R.string.nav_engine_external) },
                    onSelect = vm::setNavEngine,
                )
                Text(
                    text = stringResource(R.string.nav_choose_hint),
                    color = colors.textMuted,
                    fontSize = 14.sp,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_avoid_tolls),
                    checked = settings.avoidTolls,
                    onChange = vm::setAvoidTolls,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_avoid_highways),
                    checked = settings.avoidHighways,
                    onChange = vm::setAvoidHighways,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_show_traffic),
                    checked = settings.showTraffic,
                    onChange = vm::setShowTraffic,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_show_speed_limit),
                    checked = settings.showSpeedLimit,
                    onChange = vm::setShowSpeedLimit,
                )
                SavedAddressField(stringResource(R.string.nav_home), settings.homeAddress, vm::setHomeAddress)
                SavedAddressField(stringResource(R.string.nav_work), settings.workAddress, vm::setWorkAddress)
            }
        }
    }
}
