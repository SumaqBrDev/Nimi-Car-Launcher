package com.antigravity.nimilauncher.ui.screens.plans

import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DeviceLocation
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.LocationSource
import com.antigravity.nimilauncher.data.plans.MAX_NAME_LENGTH
import com.antigravity.nimilauncher.data.plans.NavLinks
import com.antigravity.nimilauncher.data.plans.OsmPlace
import com.antigravity.nimilauncher.data.plans.PlansState
import com.antigravity.nimilauncher.data.plans.SearchPoint
import com.antigravity.nimilauncher.data.plans.TravelPlans
import com.antigravity.nimilauncher.data.plans.TravelStop
import com.antigravity.nimilauncher.data.plans.TripTarget
import com.antigravity.nimilauncher.data.plans.mapStop
import com.antigravity.nimilauncher.data.plans.mismatchMeters
import com.antigravity.nimilauncher.data.plans.newId
import com.antigravity.nimilauncher.data.plans.saveStop
import com.antigravity.nimilauncher.navigation.Destination
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.formatDistance
import com.antigravity.nimilauncher.ui.theme.Auto

/**
 * Saves the map [destination] to a travel plan. The user looks it up in OpenStreetMap because only
 * the Google place ID of the destination may be stored.
 */
@Composable
fun SaveTripDialog(
    destination: Destination,
    plans: PlansState,
    location: DeviceLocation?,
    distanceUnit: DistanceUnit,
    onSave: ((TravelPlans) -> TravelPlans) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Auto.colors
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(destination.typedQuery.orEmpty()) }
    var picked by remember { mutableStateOf<OsmPlace?>(null) }
    var stopName by rememberSaveable { mutableStateOf("") }
    var planId by rememberSaveable { mutableStateOf<String?>(null) }
    var dayId by rememberSaveable { mutableStateOf<String?>(null) }
    var planName by rememberSaveable { mutableStateOf("") }
    val startName = stringResource(R.string.plans_start_name)

    ResetSearchOnClose()
    PlanDialog(stringResource(R.string.plans_save_trip), onDismiss) {
        if (plans.readOnly) {
            Text(text = stringResource(R.string.plans_unreadable), color = colors.danger, fontSize = 17.sp)
            SecondaryButton(text = stringResource(R.string.plans_close), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            return@PlanDialog
        }
        val place = picked
        if (place == null) {
            Text(text = stringResource(R.string.plans_save_help), color = colors.textMuted, fontSize = 16.sp)
            PlaceSearchFields(
                near = deviceBias(location),
                distanceUnit = distanceUnit,
                onPick = {
                    picked = it
                    stopName = it.name
                },
                query = query,
                onQueryChange = { query = it },
                destination = SearchPoint(destination.lat, destination.lon),
            )
            SecondaryButton(text = stringResource(R.string.plans_cancel), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            return@PlanDialog
        }

        PickedPlace(place)
        mismatchMeters(place, destination.lat, destination.lon)?.let { meters ->
            Text(
                text = stringResource(R.string.plans_mismatch, context.formatDistance(distanceUnit, meters.toDouble())),
                color = colors.danger,
                fontSize = 17.sp,
            )
        }
        AutoTextField(
            value = stopName,
            onValueChange = { stopName = it.take(MAX_NAME_LENGTH) },
            placeholder = stringResource(R.string.plans_stop_name_hint),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )

        val plan = plans.plans.plans.firstOrNull { it.id == planId }
        Choice(stringResource(R.string.plans_new), selected = plan == null) { planId = null }
        plans.plans.plans.forEach { option ->
            Choice(option.name, selected = option.id == plan?.id) {
                planId = option.id
                dayId = option.days.lastOrNull()?.id
            }
        }
        if (plan == null) {
            AutoTextField(
                value = planName,
                onValueChange = { planName = it.take(MAX_NAME_LENGTH) },
                placeholder = stringResource(R.string.plans_trip_name_hint),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        } else {
            plan.days.forEachIndexed { index, day ->
                Choice(dayTitle(day, index), selected = day.id == dayId) { dayId = day.id }
            }
        }

        PrimaryButton(
            text = stringResource(R.string.action_save),
            onClick = {
                val target = if (plan == null) {
                    TripTarget.New(planName)
                } else {
                    TripTarget.Existing(plan.id, plan.days.firstOrNull { it.id == dayId }?.id ?: plan.days.lastOrNull()?.id)
                }
                val stop = mapStop(stopName, place, destination.lat, destination.lon, destination.placeId)
                val start = NavLinks.routeStart(location, SystemClock.elapsedRealtime())
                    ?.let { TravelStop(newId(), startName, it.lat, it.lon, visited = true) }
                onSave { it.saveStop(target, stop, start) }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = plans.loaded && (plan != null || planName.isNotBlank()),
        )
        SecondaryButton(
            text = stringResource(R.string.plans_search_again),
            onClick = { picked = null },
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryButton(text = stringResource(R.string.plans_cancel), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** The position used to rank results when there is no stop to start from. */
internal fun deviceBias(location: DeviceLocation?): SearchPoint? =
    location?.takeIf { it.source != LocationSource.IP }?.let { SearchPoint(it.lat, it.lon) }

/** One selectable row of the plan and day lists. */
@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        PrimaryButton(text = label, onClick = onClick, modifier = Modifier.fillMaxWidth())
    } else {
        SecondaryButton(text = label, onClick = onClick, modifier = Modifier.fillMaxWidth())
    }
}
