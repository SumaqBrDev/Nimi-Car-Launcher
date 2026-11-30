package com.antigravity.nimilauncher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.antigravity.nimilauncher.data.AppTheme
import com.antigravity.nimilauncher.data.LauncherSettings
import com.antigravity.nimilauncher.data.PanelPosition
import com.antigravity.nimilauncher.data.SunCalc
import com.antigravity.nimilauncher.data.ThemeMode
import com.antigravity.nimilauncher.ui.screens.AppsScreen
import com.antigravity.nimilauncher.ui.screens.HomeScreen
import com.antigravity.nimilauncher.ui.screens.NavigationScreen
import com.antigravity.nimilauncher.ui.screens.PhoneScreen
import com.antigravity.nimilauncher.ui.screens.SettingsScreen
import com.antigravity.nimilauncher.ui.screens.WebScreen
import com.antigravity.nimilauncher.ui.screens.music.MusicScreen
import com.antigravity.nimilauncher.ui.components.Starfield
import com.antigravity.nimilauncher.ui.theme.AntigravityTheme
import com.antigravity.nimilauncher.ui.theme.Auto
import kotlinx.coroutines.delay

/** Resolves the palette: the mode picks the light or dark slot, the user chose what sits in each slot. */
@Composable
private fun rememberTheme(settings: LauncherSettings): AppTheme {
    val system = androidx.compose.foundation.isSystemInDarkTheme()
    val minute by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000L)
        }
    }
    val dark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO_SYSTEM -> system
        ThemeMode.AUTO_SUN -> {
            val lat = settings.lastLat
            val lon = settings.lastLon
            if (lat == null || lon == null) system else !SunCalc.isDaytime(lat, lon, minute)
        }
    }
    return if (dark) settings.darkTheme else settings.lightTheme
}

/** Root composable: theme, status bar, main panel (bottom, left or right) and the active screen. */
@Composable
fun LauncherApp(
    launcher: LauncherViewModel = viewModel(),
    dashboard: DashboardViewModel = viewModel(),
    phone: PhoneViewModel = viewModel(),
    music: MusicViewModel = viewModel(),
    radio: RadioViewModel = viewModel(),
    spotify: SpotifyViewModel = viewModel(),
    web: WebViewModel = viewModel(),
) {
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val screen by launcher.screen.collectAsStateWithLifecycle()
    val tick by launcher.tick.collectAsStateWithLifecycle()
    val theme = rememberTheme(settings)

    AntigravityTheme(theme = theme, accent = settings.accent) {
        val colors = Auto.colors
        // The launcher is the root of the task: Back never leaves it, it only returns to Home.
        BackHandler(enabled = true) {
            if (screen != Screen.HOME) launcher.navigate(Screen.HOME)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
        ) {
            if (settings.starfield) Starfield()
            val content: @Composable (Modifier) -> Unit = { modifier ->
                Crossfade(targetState = screen, animationSpec = tween(120), label = "screen", modifier = modifier) { target ->
                    val pad = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 4.dp)
                    when (target) {
                        Screen.HOME -> HomeScreen(launcher, dashboard, pad)
                        Screen.PHONE -> PhoneScreen(phone, dashboard, tick, pad)
                        Screen.APPS -> AppsScreen(launcher, pad)
                        Screen.MUSIC -> MusicScreen(launcher, music, radio, spotify, dashboard, tick, pad)
                        Screen.NAVIGATION -> NavigationScreen(launcher, dashboard, pad)
                        Screen.WEB -> WebScreen(web, pad)
                        Screen.SETTINGS -> SettingsScreen(launcher, dashboard, pad)
                    }
                }
            }
            val panel: @Composable () -> Unit = {
                MainPanel(settings.panelPosition, screen, launcher::navigate)
            }
            when (settings.panelPosition) {
                PanelPosition.BOTTOM -> Column(modifier = Modifier.fillMaxSize()) {
                    if (settings.showStatusStrip) StatusBar(dashboard, settings.timeFormat)
                    content(Modifier.weight(1f))
                    panel()
                }
                PanelPosition.LEFT -> Row(modifier = Modifier.fillMaxSize()) {
                    panel()
                    Column(modifier = Modifier.weight(1f)) {
                        if (settings.showStatusStrip) StatusBar(dashboard, settings.timeFormat)
                        content(Modifier.weight(1f))
                    }
                }
                PanelPosition.RIGHT -> Row(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (settings.showStatusStrip) StatusBar(dashboard, settings.timeFormat)
                        content(Modifier.weight(1f))
                    }
                    panel()
                }
            }
        }
    }
}
