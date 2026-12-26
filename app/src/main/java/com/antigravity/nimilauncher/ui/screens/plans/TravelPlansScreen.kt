package com.antigravity.nimilauncher.ui.screens.plans

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.plans.NavLinks
import com.antigravity.nimilauncher.data.plans.TravelDay
import com.antigravity.nimilauncher.data.plans.TravelPlan
import com.antigravity.nimilauncher.data.plans.TravelStop
import com.antigravity.nimilauncher.data.plans.nextStop
import com.antigravity.nimilauncher.data.plans.setVisited
import com.antigravity.nimilauncher.data.plans.update
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.NavigationRequest
import com.antigravity.nimilauncher.ui.PlanMessage
import com.antigravity.nimilauncher.ui.TravelPlansViewModel
import com.antigravity.nimilauncher.ui.components.AutoCard
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.navigateWithGoogleMaps
import com.antigravity.nimilauncher.ui.openOrganicMaps
import com.antigravity.nimilauncher.ui.openOrganicMapsStore
import com.antigravity.nimilauncher.ui.organicMapsPackage
import com.antigravity.nimilauncher.ui.theme.Auto

private val BigButtonHeight = 80.dp

/**
 * Offline travel plans: the next stop with its navigation buttons and the days of the active plan.
 * Nothing here needs a network; guidance is delegated to Organic Maps or Google Maps.
 */
@Composable
fun TravelPlansScreen(
    launcher: LauncherViewModel,
    dashboard: DashboardViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    mapAvailable: Boolean = false,
    plansVm: TravelPlansViewModel = viewModel(),
) {
    val colors = Auto.colors
    val context = LocalContext.current
    val state by plansVm.state.collectAsStateWithLifecycle()
    val message by plansVm.message.collectAsStateWithLifecycle()
    // Bumped on resume, so an Organic Maps installation is noticed when coming back.
    val tick by launcher.tick.collectAsStateWithLifecycle()
    val settings by launcher.settings.collectAsStateWithLifecycle()
    val organicMaps = remember(tick) { context.organicMapsPackage() }
    var dialog by remember { mutableStateOf<PlanDialogState?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let(plansVm::import)
    }
    val pickFile: () -> Unit = {
        // Many head units ship without the document picker.
        val opened = listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT).any { action ->
            try {
                picker.launch(Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"))
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
        if (!opened) plansVm.reportNoPicker()
    }
    val location by dashboard.location.collectAsStateWithLifecycle()
    val myLocation = stringResource(R.string.plans_my_location)
    val navigation = StopNavigation(
        organicMapsInstalled = organicMaps != null,
        organicMaps = { stop ->
            organicMaps?.let { target ->
                val start = NavLinks.routeStart(location.location, SystemClock.elapsedRealtime())
                context.openOrganicMaps(NavLinks.organicMaps(stop, start, myLocation), target)
            }
        },
        getOrganicMaps = { context.openOrganicMapsStore() },
        googleMaps = { context.navigateWithGoogleMaps(it) },
    )
    val plan = state.plans.active

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.plans_back),
                onClick = onClose,
            )
            Text(
                text = plan?.name ?: stringResource(R.string.plans_title),
                color = colors.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (plan != null) {
                SecondaryButton(text = stringResource(R.string.plans_manage), onClick = { dialog = PlanDialogState.Plans })
            }
        }

        val notices = listOfNotNull(
            state.keptAside?.let { stringResource(R.string.plans_corrupt, it) },
            if (state.restored) stringResource(R.string.plans_restored) else null,
            when (val current = message) {
                is PlanMessage.Imported -> if (current.skipped == 0) {
                    stringResource(R.string.plans_imported, current.stops)
                } else {
                    stringResource(R.string.plans_imported_skipped, current.stops, current.skipped)
                }
                is PlanMessage.Failed -> stringResource(current.messageRes)
                null -> null
            },
        )
        if (state.readOnly || state.saveFailed) {
            StorageProblem(
                text = stringResource(if (state.readOnly) R.string.plans_unreadable else R.string.plans_save_failed),
                onRetry = plansVm::retry,
            )
        }
        if (notices.isNotEmpty()) Notice(notices.joinToString("\n"), plansVm::dismissNotices)

        when {
            !state.loaded -> CircularProgressIndicator(color = colors.accent)
            plan == null -> EmptyPlans(onNew = { dialog = PlanDialogState.NewPlan }, onImport = pickFile)
            else -> {
                val toggle: (TravelStop) -> Unit = { stop ->
                    plansVm.edit { all -> all.update(plan.id) { it.setVisited(stop.id, !stop.visited) } }
                }
                val days: LazyListScope.() -> Unit = { days(plan, mapAvailable, toggle) { dialog = it } }
                val showRoute: (() -> Unit)? =
                    if (mapAvailable) ({ dialog = PlanDialogState.ShowRoute(plan.id, null) }) else null
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (maxWidth > maxHeight) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                                NextStopCard(plan, navigation, toggle, showRoute)
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1.2f).fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                content = days,
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { NextStopCard(plan, navigation, toggle, showRoute) }
                            days()
                        }
                    }
                }
            }
        }
    }

    dialog?.let { current ->
        PlanDialogs(
            state = current,
            plans = state.plans,
            navigation = navigation,
            location = location.location,
            distanceUnit = settings.distanceUnit,
            onEdit = { plansVm.edit(it) },
            onImport = pickFile,
            onRoute = { launcher.requestNavigation(NavigationRequest.Route(it)) },
            onShow = { dialog = it },
        )
    }
}

/** How a stop can be opened in an external map app. */
internal class StopNavigation(
    val organicMapsInstalled: Boolean,
    val organicMaps: (TravelStop) -> Unit,
    val getOrganicMaps: () -> Unit,
    val googleMaps: (TravelStop) -> Unit,
)

/** Organic Maps first; without it, an explanation and the store button. Google Maps is always offered. */
@Composable
internal fun NavigateButtons(stop: TravelStop, navigation: StopNavigation) {
    if (navigation.organicMapsInstalled) {
        PrimaryButton(
            text = stringResource(R.string.plans_navigate),
            onClick = { navigation.organicMaps(stop) },
            icon = Icons.Rounded.Navigation,
            modifier = Modifier.fillMaxWidth().heightIn(min = BigButtonHeight),
        )
    } else {
        Text(text = stringResource(R.string.plans_organic_needed), color = Auto.colors.textMuted, fontSize = 16.sp)
        PrimaryButton(
            text = stringResource(R.string.plans_organic_get),
            onClick = navigation.getOrganicMaps,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    SecondaryButton(
        text = stringResource(R.string.nav_google_maps),
        onClick = { navigation.googleMaps(stop) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Title of a day, falling back to its position. */
@Composable
internal fun dayTitle(day: TravelDay, index: Int): String =
    day.title.ifBlank { stringResource(R.string.plans_day_number, index + 1) }

@Composable
private fun NextStopCard(
    plan: TravelPlan,
    navigation: StopNavigation,
    onToggle: (TravelStop) -> Unit,
    onShowRoute: (() -> Unit)?,
) {
    val colors = Auto.colors
    AutoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val next = plan.nextStop()
            if (next == null) {
                val empty = plan.days.all { it.stops.isEmpty() }
                Text(
                    text = stringResource(if (empty) R.string.plans_no_stops else R.string.plans_all_visited),
                    color = colors.text,
                    fontSize = 20.sp,
                )
            } else {
                val (index, stop) = next
                Text(
                    text = stringResource(R.string.plans_next_stop, dayTitle(plan.days[index], index)),
                    color = colors.accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                StopRow(stop, onToggle = { onToggle(stop) }, nameSize = 28)
                NavigateButtons(stop, navigation)
            }
            if (onShowRoute != null) {
                SecondaryButton(
                    text = stringResource(R.string.plans_show_route),
                    onClick = onShowRoute,
                    icon = Icons.Rounded.Map,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = next != null,
                )
            }
        }
    }
}

/** Day headers and their stops, followed by the button that adds a day. */
private fun LazyListScope.days(
    plan: TravelPlan,
    mapAvailable: Boolean,
    onToggle: (TravelStop) -> Unit,
    show: (PlanDialogState) -> Unit,
) {
    plan.days.forEachIndexed { index, day ->
        item(key = day.id) {
            val title = dayTitle(day, index)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = title,
                    color = Auto.colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (mapAvailable) {
                    RoundIconButton(
                        icon = Icons.Rounded.Map,
                        contentDescription = stringResource(R.string.plans_show_route),
                        onClick = { show(PlanDialogState.ShowRoute(plan.id, day.id)) },
                        enabled = day.stops.any { !it.visited },
                    )
                }
                RoundIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.plans_add_stop),
                    onClick = { show(PlanDialogState.AddStop(plan.id, day.id)) },
                )
                RoundIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.plans_delete_day),
                    onClick = { show(PlanDialogState.DeleteDay(plan.id, day.id, title)) },
                )
            }
        }
        items(day.stops, key = { it.id }) { stop ->
            StopRow(
                stop = stop,
                onToggle = { onToggle(stop) },
                onOptions = { show(PlanDialogState.StopOptions(plan.id, stop.id)) },
            )
        }
    }
    item(key = "add-day") {
        SecondaryButton(
            text = stringResource(R.string.plans_add_day),
            onClick = { show(PlanDialogState.AddDay(plan.id)) },
            icon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One stop; tapping it toggles the visited mark. */
@Composable
private fun StopRow(stop: TravelStop, onToggle: () -> Unit, nameSize: Int = 20, onOptions: (() -> Unit)? = null) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceHigh)
            .tappable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (stop.visited) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = stringResource(if (stop.visited) R.string.plans_visited else R.string.plans_not_visited),
            tint = if (stop.visited) colors.good else colors.textMuted,
            modifier = Modifier.size(32.dp),
        )
        Text(
            text = stop.name,
            color = if (stop.visited) colors.textMuted else colors.text,
            fontSize = nameSize.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onOptions != null) {
            RoundIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.plans_stop_options),
                onClick = onOptions,
            )
        }
    }
}

/** Stays on screen until the problem is gone; there is deliberately no close button. */
@Composable
private fun StorageProblem(text: String, onRetry: () -> Unit) {
    AutoCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = text, color = Auto.colors.danger, fontSize = 17.sp, modifier = Modifier.weight(1f))
            PrimaryButton(text = stringResource(R.string.plans_retry), onClick = onRetry)
        }
    }
}

@Composable
private fun Notice(text: String, onDismiss: () -> Unit) {
    AutoCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = text, color = Auto.colors.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
            RoundIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.plans_close),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun EmptyPlans(onNew: () -> Unit, onImport: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = stringResource(R.string.plans_empty), color = Auto.colors.textMuted, fontSize = 18.sp)
        PrimaryButton(text = stringResource(R.string.plans_import), onClick = onImport, modifier = Modifier.fillMaxWidth())
        SecondaryButton(text = stringResource(R.string.plans_new), onClick = onNew, modifier = Modifier.fillMaxWidth())
    }
}
