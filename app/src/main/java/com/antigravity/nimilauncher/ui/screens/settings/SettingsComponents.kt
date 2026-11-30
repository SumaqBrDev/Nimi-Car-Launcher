package com.antigravity.nimilauncher.ui.screens.settings

import android.Manifest
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.data.AppLanguage
import com.antigravity.nimilauncher.data.AppTheme
import com.antigravity.nimilauncher.data.CardStyle
import com.antigravity.nimilauncher.data.FloatingButtonMode
import com.antigravity.nimilauncher.data.HomeLayout
import com.antigravity.nimilauncher.data.MediaSessionRepository
import com.antigravity.nimilauncher.data.OrientationMode
import com.antigravity.nimilauncher.data.PanelPosition
import com.antigravity.nimilauncher.data.ThemeMode
import com.antigravity.nimilauncher.data.TimeFormat
import com.antigravity.nimilauncher.data.TripCardMode
import com.antigravity.nimilauncher.data.bluetoothAccessGranted
import com.antigravity.nimilauncher.data.bluetoothRuntimePermission
import com.antigravity.nimilauncher.data.notificationRuntimePermission
import com.antigravity.nimilauncher.ui.audioPermission
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.SegmentedChoice
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.notificationsGranted
import com.antigravity.nimilauncher.ui.openNotificationAccess
import com.antigravity.nimilauncher.ui.openSystemScreen
import com.antigravity.nimilauncher.ui.theme.Auto
import com.antigravity.nimilauncher.ui.theme.themePalette

/** One row of the permissions list: label, current state and the action that requests it. */
internal data class PermissionRow(val label: Int, val granted: Boolean, val onGrant: () -> Unit)

/** A caption above a segmented single-choice selector. */
@Composable
internal fun <T> LabeledChoice(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Auto.colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        SegmentedChoice(
            options = options,
            selected = selected,
            label = label,
            onSelect = onSelect,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .tappable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = title, color = colors.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.accent,
                checkedThumbColor = colors.onAccent,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedThumbColor = colors.textMuted,
                uncheckedBorderColor = colors.outline,
            ),
        )
    }
}

@Composable
internal fun AccentSwatch(color: Color, selected: Boolean, description: String?, onClick: () -> Unit) {
    val colors = Auto.colors
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .clip(CircleShape)
            .background(color)
            .then(if (selected) Modifier.border(3.dp, colors.text, CircleShape) else Modifier.border(1.dp, colors.outline, CircleShape))
            .tappable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = description, tint = Color.Black.copy(alpha = 0.75f))
        }
    }
}

/** A captioned row of theme preview cards; each card paints a miniature of the real palette. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeCards(title: String, themes: List<AppTheme>, selected: AppTheme, onSelect: (AppTheme) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Auto.colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            themes.forEach { theme -> ThemeCard(theme, theme == selected) { onSelect(theme) } }
        }
    }
}

@Composable
private fun ThemeCard(theme: AppTheme, selected: Boolean, onClick: () -> Unit) {
    val colors = Auto.colors
    val palette = themePalette(theme)
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(shape)
            .background(palette.bg)
            .border(if (selected) 3.dp else 1.dp, if (selected) colors.accent else palette.outline, shape)
            .tappable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(palette.accent))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.width(44.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(palette.text))
                Box(modifier = Modifier.width(30.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(palette.textMuted))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(themeName(theme)),
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun BrightnessControl(canWrite: Boolean, onGrant: () -> Unit) {
    val colors = Auto.colors
    val context = LocalContext.current
    if (!canWrite) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_brightness_grant), color = colors.textMuted, fontSize = 14.sp)
            SecondaryButton(text = stringResource(R.string.perm_grant), onClick = onGrant)
        }
        return
    }
    var level by remember {
        mutableFloatStateOf(
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat(),
        )
    }
    Column {
        Text(stringResource(R.string.settings_brightness), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = {
                try {
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                    )
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, level.toInt())
                } catch (_: SecurityException) {
                    // The write grant was revoked while the slider was open; the next resume shows the grant prompt.
                }
            },
            valueRange = 10f..255f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.surfaceHigh,
            ),
            modifier = Modifier.heightIn(min = TouchTarget),
        )
    }
}

@Composable
internal fun OrderedAppList(
    apps: List<AppInfo>,
    emptyText: String,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
) {
    val colors = Auto.colors
    if (apps.isEmpty()) {
        Text(text = emptyText, color = colors.textMuted, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        apps.forEachIndexed { index, app ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceHigh)
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
                Text(
                    text = "${index + 1}. ${app.label}",
                    color = colors.text,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                RoundIconButton(
                    icon = Icons.Rounded.ArrowUpward,
                    contentDescription = stringResource(R.string.action_move_up),
                    onClick = { onMove(app.packageName, -1) },
                )
                RoundIconButton(
                    icon = Icons.Rounded.ArrowDownward,
                    contentDescription = stringResource(R.string.action_move_down),
                    onClick = { onMove(app.packageName, 1) },
                )
                RoundIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_remove),
                    onClick = { onRemove(app.packageName) },
                )
            }
        }
    }
}

/** A labelled text field with a save button for the Home or Work address. */
@Composable
internal fun SavedAddressField(title: String, saved: String, onSave: (String) -> Unit) {
    var text by remember(saved) { mutableStateOf(saved) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Auto.colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AutoTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = stringResource(R.string.nav_address_hint),
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            SecondaryButton(text = stringResource(R.string.action_save), onClick = { onSave(text.trim()) })
        }
    }
}

@Composable
internal fun PermissionStatusRow(row: PermissionRow) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (row.granted) Icons.Rounded.Check else Icons.Rounded.Close,
            contentDescription = null,
            tint = if (row.granted) colors.good else colors.danger,
        )
        Text(
            text = stringResource(row.label),
            color = colors.text,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        if (row.granted) {
            Text(stringResource(R.string.perm_granted), color = colors.good, fontSize = 14.sp)
        } else {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.accent)
                    .tappable(onClick = row.onGrant)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.perm_grant),
                    color = colors.onAccent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

internal fun buildPermissionRows(
    context: Context,
    requestRuntime: (Array<String>) -> Unit,
): List<PermissionRow> = listOf(
    PermissionRow(
        R.string.perm_location,
        context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION),
    ) {
        requestRuntime(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    },
    PermissionRow(R.string.perm_notifications, context.notificationsGranted()) {
        notificationRuntimePermission()?.let { requestRuntime(arrayOf(it)) }
    },
    PermissionRow(R.string.perm_notification_access, MediaSessionRepository(context).hasAccess()) {
        context.openNotificationAccess()
    },
    PermissionRow(R.string.perm_overlay, Settings.canDrawOverlays(context)) {
        context.openSystemScreen(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, withPackage = true)
    },
    PermissionRow(R.string.perm_write_settings, Settings.System.canWrite(context)) {
        context.openSystemScreen(Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackage = true)
    },
    PermissionRow(R.string.perm_contacts, context.isGranted(Manifest.permission.READ_CONTACTS)) {
        requestRuntime(arrayOf(Manifest.permission.READ_CONTACTS))
    },
    PermissionRow(R.string.perm_call_log, context.isGranted(Manifest.permission.READ_CALL_LOG)) {
        requestRuntime(arrayOf(Manifest.permission.READ_CALL_LOG))
    },
    PermissionRow(R.string.perm_phone, context.isGranted(Manifest.permission.CALL_PHONE)) {
        requestRuntime(arrayOf(Manifest.permission.CALL_PHONE))
    },
    PermissionRow(R.string.perm_bluetooth, context.bluetoothAccessGranted()) {
        bluetoothRuntimePermission()?.let { requestRuntime(arrayOf(it)) }
    },
    PermissionRow(R.string.perm_audio, context.isGranted(audioPermission())) {
        requestRuntime(arrayOf(audioPermission()))
    },
)

internal fun timeFormatLabel(format: TimeFormat): Int = when (format) {
    TimeFormat.SYSTEM -> R.string.time_format_system
    TimeFormat.H12 -> R.string.time_format_12
    TimeFormat.H24 -> R.string.time_format_24
}

internal fun panelLabel(position: PanelPosition): Int = when (position) {
    PanelPosition.BOTTOM -> R.string.panel_bottom
    PanelPosition.LEFT -> R.string.panel_left
    PanelPosition.RIGHT -> R.string.panel_right
}

internal fun orientationLabel(mode: OrientationMode): Int = when (mode) {
    OrientationMode.AUTO -> R.string.orientation_auto
    OrientationMode.LANDSCAPE -> R.string.orientation_landscape
    OrientationMode.PORTRAIT -> R.string.orientation_portrait
}

internal fun floatingLabel(mode: FloatingButtonMode): Int = when (mode) {
    FloatingButtonMode.OFF -> R.string.floating_off
    FloatingButtonMode.HOME -> R.string.floating_home
    FloatingButtonMode.SPEED_HOME -> R.string.floating_speed_home
}

internal fun homeLayoutName(layout: HomeLayout): Int = when (layout) {
    HomeLayout.ORIGINAL -> R.string.home_layout_original
    HomeLayout.CLASSIC -> R.string.home_layout_classic
    HomeLayout.MAP_FIRST -> R.string.home_layout_map_first
    HomeLayout.MINIMAL -> R.string.home_layout_minimal
    HomeLayout.MEDIA -> R.string.home_layout_media
    HomeLayout.DOCK -> R.string.home_layout_dock
    HomeLayout.RAIL -> R.string.home_layout_rail
}

internal fun tripCardName(mode: TripCardMode): Int = when (mode) {
    TripCardMode.TRIP_COMPUTER -> R.string.trip_card_computer
    TripCardMode.ROAD_VIEW -> R.string.trip_card_road
}

private fun themeName(theme: AppTheme): Int = when (theme) {
    AppTheme.LIGHT -> R.string.theme_name_light
    AppTheme.DARK -> R.string.theme_name_dark
    AppTheme.FROST -> R.string.theme_name_frost
    AppTheme.SUNSET -> R.string.theme_name_sunset
    AppTheme.POLAR -> R.string.theme_name_polar
    AppTheme.FOREST_NIGHT -> R.string.theme_name_forest_night
    AppTheme.DEEP_OCEAN -> R.string.theme_name_deep_ocean
    AppTheme.BLOSSOM -> R.string.theme_name_blossom
    AppTheme.ESPRESSO -> R.string.theme_name_espresso
    AppTheme.ONYX -> R.string.theme_name_onyx
    AppTheme.FERN -> R.string.theme_name_fern
}

internal fun cardStyleName(style: CardStyle): Int = when (style) {
    CardStyle.STANDARD -> R.string.card_style_standard
    CardStyle.GAUGE -> R.string.card_style_gauge
}

internal fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.AUTO_SYSTEM -> R.string.theme_auto_system
    ThemeMode.AUTO_SUN -> R.string.theme_auto_sun
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

internal fun languageLabel(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.SPANISH -> R.string.language_spanish
}
