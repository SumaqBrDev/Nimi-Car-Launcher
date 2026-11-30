package com.antigravity.nimilauncher.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.Accent
import com.antigravity.nimilauncher.data.AppTheme
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.HomeLayout
import com.antigravity.nimilauncher.data.PanelPosition
import com.antigravity.nimilauncher.data.ThemeMode
import com.antigravity.nimilauncher.data.TripCardMode
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SectionHeading
import com.antigravity.nimilauncher.ui.components.SegmentedChoice
import com.antigravity.nimilauncher.ui.theme.Auto
import com.antigravity.nimilauncher.ui.theme.accentSwatch
import com.antigravity.nimilauncher.ui.theme.themePalette

/** Appearance: layout, card styles, themes, accent and the one-tap return to the original design. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettingsPage(vm: LauncherViewModel) {
    val colors = Auto.colors
    val settings by vm.settings.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.settings_appearance))
        AutoCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SecondaryButton(
                    text = stringResource(R.string.settings_restore_design),
                    onClick = vm::restoreOriginalDesign,
                    icon = Icons.Rounded.Restore,
                    modifier = Modifier.fillMaxWidth(),
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_home_layout),
                    options = HomeLayout.entries,
                    selected = settings.homeLayout,
                    label = { stringResource(homeLayoutName(it)) },
                    onSelect = vm::setHomeLayout,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_card_style),
                    options = CardStyle.entries,
                    selected = settings.cardStyle,
                    label = { stringResource(cardStyleName(it)) },
                    onSelect = vm::setCardStyle,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_trip_card),
                    options = TripCardMode.entries,
                    selected = settings.tripCardMode,
                    label = { stringResource(tripCardName(it)) },
                    onSelect = vm::setTripCardMode,
                )
                SwitchRow(
                    title = stringResource(R.string.settings_starfield),
                    checked = settings.starfield,
                    onChange = vm::setStarfield,
                )
                Text(stringResource(R.string.settings_theme), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                SegmentedChoice(
                    options = ThemeMode.entries,
                    selected = settings.themeMode,
                    label = { stringResource(themeLabel(it)) },
                    onSelect = vm::setThemeMode,
                    modifier = Modifier.fillMaxWidth(),
                )
                ThemeCards(
                    title = stringResource(R.string.settings_themes_light),
                    themes = AppTheme.entries.filter { !it.isDark },
                    selected = settings.lightTheme,
                    onSelect = vm::selectTheme,
                )
                ThemeCards(
                    title = stringResource(R.string.settings_themes_dark),
                    themes = AppTheme.entries.filter { it.isDark },
                    selected = settings.darkTheme,
                    onSelect = vm::selectTheme,
                )
                Text(stringResource(R.string.settings_accent), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                val themeAccent = themePalette(if (colors.isDark) settings.darkTheme else settings.lightTheme).accent
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Accent.entries.forEach { accent ->
                        AccentSwatch(
                            color = if (accent == Accent.THEME) themeAccent else accentSwatch(accent),
                            selected = accent == settings.accent,
                            description = if (accent == Accent.THEME) stringResource(R.string.settings_accent_theme) else null,
                        ) { vm.setAccent(accent) }
                    }
                }
                SwitchRow(
                    title = stringResource(R.string.settings_status_strip),
                    checked = settings.showStatusStrip,
                    onChange = vm::setShowStatusStrip,
                )
                LabeledChoice(
                    title = stringResource(R.string.settings_panel_position),
                    options = PanelPosition.entries,
                    selected = settings.panelPosition,
                    label = { stringResource(panelLabel(it)) },
                    onSelect = vm::setPanelPosition,
                )
            }
        }
    }
}
