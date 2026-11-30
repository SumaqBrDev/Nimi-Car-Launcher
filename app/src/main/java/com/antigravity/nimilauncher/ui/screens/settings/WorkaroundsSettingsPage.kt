package com.antigravity.nimilauncher.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.openLocationSettings
import com.antigravity.nimilauncher.ui.screens.nav.asActivity
import com.antigravity.nimilauncher.ui.screens.nav.navDiagnosticsText
import com.antigravity.nimilauncher.ui.theme.Auto

/** Workarounds: head-unit diagnostics and shortcuts to system pages the device's Settings app may hide. */
@Composable
internal fun WorkaroundsSettingsPage(vm: LauncherViewModel, dashboard: DashboardViewModel) {
    val colors = Auto.colors
    val context = LocalContext.current
    val tick by vm.tick.collectAsStateWithLifecycle()
    val location by dashboard.location.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.nav_diag_title))
        AutoCard(Modifier.fillMaxWidth()) {
            Text(
                text = navDiagnosticsText(vm.navigation, location.location, tick),
                color = colors.text,
                fontSize = 15.sp,
            )
        }
        SectionHeading(stringResource(R.string.settings_cat_workarounds))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = stringResource(R.string.nav_open_location_settings),
                    onClick = { context.openLocationSettings() },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(R.string.nav_show_terms),
                    onClick = { context.asActivity()?.let(vm.navigation::showTerms) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
