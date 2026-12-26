package com.antigravity.nimilauncher.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.NavEngine
import com.antigravity.nimilauncher.navigation.MapsConfig
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.NavigationRequest
import com.antigravity.nimilauncher.ui.components.AppPickerDialog
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.screens.nav.MapNavigationContent
import com.antigravity.nimilauncher.ui.screens.plans.TravelPlansScreen
import com.antigravity.nimilauncher.ui.launchPackage
import com.antigravity.nimilauncher.ui.navigateTo
import com.antigravity.nimilauncher.ui.theme.Auto

private const val GOOGLE_MAPS = "com.google.android.apps.maps"
private const val WAZE = "com.waze"

/**
 * Navigation entry point. Uses the in-app Google map when the engine is Built-in and a Maps key is
 * configured; otherwise shows the external-app shortcuts (with a key-missing notice when relevant).
 * [handleRequests] must be true only for the visible instance so dashboard requests are consumed once;
 * only that instance offers the offline travel plans.
 */
@Composable
fun NavigationScreen(
    vm: LauncherViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
    handleRequests: Boolean = true,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val builtIn = settings.navEngine == NavEngine.BUILT_IN
    val plansOpen by vm.travelPlansOpen.collectAsStateWithLifecycle()
    val openPlans: (() -> Unit)? = if (handleRequests) ({ vm.setTravelPlansOpen(true) }) else null
    if (handleRequests && plansOpen) {
        BackHandler { vm.setTravelPlansOpen(false) }
        TravelPlansScreen(
            vm,
            dashboard,
            onClose = { vm.setTravelPlansOpen(false) },
            modifier = modifier,
            mapAvailable = builtIn && MapsConfig.hasKey,
        )
    } else if (builtIn && MapsConfig.hasKey) {
        MapNavigationContent(vm, dashboard, modifier, handleRequests, onTravelPlans = openPlans)
    } else {
        ExternalNavigationPanel(vm, modifier, handleRequests, keyMissing = builtIn, onTravelPlans = openPlans)
    }
}

/** External navigation shortcuts: open a nav app, search a destination, go home or to work. */
@Composable
fun ExternalNavigationPanel(
    vm: LauncherViewModel,
    modifier: Modifier = Modifier,
    handleRequests: Boolean = true,
    keyMissing: Boolean = false,
    onTravelPlans: (() -> Unit)? = null,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val chosenApp = remember(apps, settings.navApp) {
        apps.firstOrNull { it.packageName == settings.navApp }
    }
    val navTarget = settings.navApp
    val request by vm.navigationRequest.collectAsStateWithLifecycle()

    // Hand the dashboard request to the external navigation app.
    LaunchedEffect(request, handleRequests) {
        if (!handleRequests) return@LaunchedEffect
        val pending = request ?: return@LaunchedEffect
        vm.consumeNavigationRequest()
        val target = when (pending) {
            // Plan routes are only offered with the built-in map.
            is NavigationRequest.Route -> return@LaunchedEffect
            is NavigationRequest.Search -> pending.query.also { destination = it }
            is NavigationRequest.Place -> listOf(pending.place.name, pending.place.address)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .also { destination = it }
            is NavigationRequest.Category -> context.getString(pending.category.label)
            NavigationRequest.Home -> settings.homeAddress
            NavigationRequest.Work -> settings.workAddress
        }
        context.navigateTo(target, navTarget)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onTravelPlans != null) {
            PrimaryButton(
                text = stringResource(R.string.plans_title),
                onClick = onTravelPlans,
                icon = Icons.Rounded.Route,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (keyMissing) {
            AutoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.accent, modifier = Modifier.size(32.dp))
                    Text(
                        text = stringResource(R.string.nav_key_missing),
                        color = colors.text,
                        fontSize = 16.sp,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            NavTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.nav_google_maps),
                icon = { Icon(Icons.Rounded.Map, contentDescription = null, tint = colors.accent, modifier = Modifier.size(36.dp)) },
                onClick = { context.launchPackage(GOOGLE_MAPS) },
            )
            NavTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.nav_waze),
                icon = { Icon(Icons.Rounded.Directions, contentDescription = null, tint = colors.accent, modifier = Modifier.size(36.dp)) },
                onClick = { context.launchPackage(WAZE) },
            )
            NavTile(
                modifier = Modifier.weight(1f),
                label = chosenApp?.label ?: stringResource(R.string.nav_choose_app),
                icon = {
                    if (chosenApp != null) {
                        Image(bitmap = chosenApp.icon, contentDescription = null, modifier = Modifier.size(36.dp))
                    } else {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = colors.accent, modifier = Modifier.size(36.dp))
                    }
                },
                onClick = { if (chosenApp != null) context.launchPackage(chosenApp.packageName) else picking = true },
                onLongClick = { picking = true },
            )
        }
        Text(
            text = stringResource(R.string.nav_choose_hint),
            color = colors.textMuted,
            fontSize = 13.sp,
        )

        AutoCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.nav_destination),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AutoTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        placeholder = stringResource(R.string.nav_destination_hint),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    )
                    PrimaryButton(
                        text = stringResource(R.string.nav_go),
                        onClick = { context.navigateTo(destination, navTarget) },
                        icon = Icons.Rounded.Navigation,
                    )
                }
            }
        }

        SavedAddressCard(
            title = stringResource(R.string.nav_home),
            icon = Icons.Rounded.Home,
            saved = settings.homeAddress,
            onSave = vm::setHomeAddress,
            onNavigate = { context.navigateTo(it, navTarget) },
        )
        SavedAddressCard(
            title = stringResource(R.string.nav_work),
            icon = Icons.Rounded.Work,
            saved = settings.workAddress,
            onSave = vm::setWorkAddress,
            onNavigate = { context.navigateTo(it, navTarget) },
        )
    }

    if (picking) {
        AppPickerDialog(
            apps = apps,
            onPick = {
                vm.setNavApp(it.packageName)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun NavTile(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = Auto.colors
    Column(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surface)
            .tappable(onLongClick = onLongClick, onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        icon()
        Text(
            text = label,
            color = colors.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
private fun SavedAddressCard(
    title: String,
    icon: ImageVector,
    saved: String,
    onSave: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val colors = Auto.colors
    var text by remember(saved) { mutableStateOf(saved) }
    AutoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = colors.accent)
                Text(text = title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            AutoTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = stringResource(R.string.nav_address_hint),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onSave(text.trim()) },
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.nav_navigate),
                    onClick = {
                        onSave(text.trim())
                        onNavigate(text)
                    },
                    icon = Icons.Rounded.Navigation,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
