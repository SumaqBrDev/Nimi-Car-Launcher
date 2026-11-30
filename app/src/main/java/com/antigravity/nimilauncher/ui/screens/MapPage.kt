package com.antigravity.nimilauncher.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.data.NavEngine
import com.antigravity.nimilauncher.navigation.MapsConfig
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.screens.nav.MapNavigationContent

/**
 * Second page of the home pager. With the built-in engine and a Maps key it shows the in-app map as
 * the big left panel next to the calendar, weather and media column (full width in portrait).
 * Otherwise it falls back to [NavigationScreen], which shows the external-app shortcuts.
 */
@Composable
fun MapPage(
    launcher: LauncherViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by launcher.settings.collectAsStateWithLifecycle()
    if (settings.navEngine != NavEngine.BUILT_IN || !MapsConfig.hasKey) {
        NavigationScreen(launcher, dashboard, modifier, handleRequests = false)
        return
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MapNavigationContent(
                    launcher = launcher,
                    dashboard = dashboard,
                    modifier = Modifier.weight(1.85f).fillMaxHeight(),
                    handleRequests = false,
                )
                HomeRightColumn(launcher, dashboard, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            MapNavigationContent(launcher, dashboard, Modifier.fillMaxSize(), handleRequests = false)
        }
    }
}
