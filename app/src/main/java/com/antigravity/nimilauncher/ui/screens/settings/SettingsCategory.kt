package com.antigravity.nimilauncher.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.antigravity.nimilauncher.R

/** Top-level groups of the settings screen; each opens its own page of controls. */
internal enum class SettingsCategory(
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val summary: Int,
) {
    GENERAL(Icons.Rounded.Tune, R.string.settings_cat_general, R.string.settings_cat_general_summary),
    APPEARANCE(Icons.Rounded.Palette, R.string.settings_cat_appearance, R.string.settings_cat_appearance_summary),
    NAVIGATION(Icons.Rounded.Navigation, R.string.settings_cat_navigation, R.string.settings_cat_navigation_summary),
    APPS(Icons.Rounded.Apps, R.string.settings_cat_apps, R.string.settings_cat_apps_summary),
    VEHICLE(Icons.Rounded.DirectionsCar, R.string.settings_cat_vehicle, R.string.settings_cat_vehicle_summary),
    WORKAROUNDS(Icons.Rounded.Build, R.string.settings_cat_workarounds, R.string.settings_cat_workarounds_summary),
    ABOUT(Icons.Rounded.Info, R.string.settings_cat_about, R.string.settings_cat_about_summary),
}
