package com.antigravity.nimilauncher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.AppInfo
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.components.AppTile
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.openAppDetails
import com.antigravity.nimilauncher.ui.theme.Auto

/** App drawer: searchable grid; long-press opens pin / auto-start / navigation actions. */
@Composable
fun AppsScreen(vm: LauncherViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<AppInfo?>(null) }
    val filtered = remember(apps, query) {
        apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val columns = if (maxWidth > maxHeight) 5 else 4
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AutoTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.search_apps),
            leadingIcon = Icons.Rounded.Search,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Auto.colors.outline),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filtered, key = { it.packageName }) { app ->
                AppTile(
                    app = app,
                    pinned = app.packageName in settings.favorites,
                    onClick = { context.launchPackage(app.packageName) },
                    onLongClick = { selected = app },
                )
            }
        }
    }
    }

    selected?.let { app ->
        AppActionsDialog(
            app = app,
            pinned = app.packageName in settings.favorites,
            autoStart = app.packageName in settings.autoStartApps,
            onDismiss = { selected = null },
            onOpen = { context.launchPackage(app.packageName) },
            onTogglePin = { vm.toggleFavorite(app.packageName) },
            onToggleAutoStart = { vm.toggleAutoStart(app.packageName) },
            onSetNavApp = { vm.setNavApp(app.packageName) },
            onInfo = { context.openAppDetails(app.packageName) },
        )
    }
}

@Composable
private fun AppActionsDialog(
    app: AppInfo,
    pinned: Boolean,
    autoStart: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleAutoStart: () -> Unit,
    onSetNavApp: () -> Unit,
    onInfo: () -> Unit,
) {
    val colors = Auto.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surface)
                .border(1.dp, colors.outline, RoundedCornerShape(28.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(48.dp))
                Text(
                    text = app.label,
                    color = colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ActionRow(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.action_open)) {
                onOpen()
                onDismiss()
            }
            ActionRow(
                Icons.Rounded.PushPin,
                stringResource(if (pinned) R.string.action_unpin else R.string.action_pin),
            ) {
                onTogglePin()
                onDismiss()
            }
            ActionRow(
                Icons.Rounded.RocketLaunch,
                stringResource(if (autoStart) R.string.action_autostart_remove else R.string.action_autostart_add),
            ) {
                onToggleAutoStart()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Navigation, stringResource(R.string.action_set_nav_app)) {
                onSetNavApp()
                onDismiss()
            }
            ActionRow(Icons.Rounded.Info, stringResource(R.string.action_app_info)) {
                onInfo()
                onDismiss()
            }
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .tappable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.accent)
        Spacer(Modifier.width(16.dp))
        Text(text = text, color = colors.text, fontSize = 17.sp)
    }
}
