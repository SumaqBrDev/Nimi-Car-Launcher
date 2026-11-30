package com.antigravity.nimilauncher.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.PanelPosition
import com.antigravity.nimilauncher.ui.components.AppsDotsIcon
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto

private val BarThickness = 72.dp

/** Glyph for each main destination. */
fun Screen.icon(): ImageVector = when (this) {
    Screen.HOME -> Icons.Rounded.Home
    Screen.PHONE -> Icons.Rounded.Phone
    Screen.APPS -> AppsDotsIcon
    Screen.MUSIC -> Icons.Rounded.MusicNote
    Screen.NAVIGATION -> Icons.Rounded.Navigation
    Screen.WEB -> Icons.Rounded.Public
    Screen.SETTINGS -> Icons.Rounded.Settings
}

/** Accessibility label for each main destination. */
fun Screen.label(): Int = when (this) {
    Screen.HOME -> R.string.nav_rail_home
    Screen.PHONE -> R.string.nav_rail_phone
    Screen.APPS -> R.string.nav_rail_apps
    Screen.MUSIC -> R.string.nav_rail_music
    Screen.NAVIGATION -> R.string.nav_rail_navigation
    Screen.WEB -> R.string.nav_rail_web
    Screen.SETTINGS -> R.string.nav_rail_settings
}

/**
 * The persistent main panel: seven equally spaced icons, laid out as a horizontal bar when
 * [position] is [PanelPosition.BOTTOM] and as a vertical rail for left or right.
 */
@Composable
fun MainPanel(
    position: PanelPosition,
    current: Screen,
    onSelect: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (position == PanelPosition.BOTTOM) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(BarThickness)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Screen.entries.forEach { screen ->
                PanelItem(screen, screen == current, onSelect, Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxHeight()
                .width(BarThickness)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Screen.entries.forEach { screen ->
                PanelItem(screen, screen == current, onSelect, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PanelItem(
    screen: Screen,
    selected: Boolean,
    onSelect: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Auto.colors
    val tint by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.text,
        animationSpec = tween(150),
        label = "panel-tint",
    )
    val pill by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.14f) else colors.surface.copy(alpha = 0f),
        animationSpec = tween(150),
        label = "panel-pill",
    )
    Box(
        modifier = modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(pill)
            .tappable { onSelect(screen) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = screen.icon(),
            contentDescription = stringResource(screen.label()),
            tint = tint,
            modifier = Modifier.size(32.dp),
        )
    }
}
