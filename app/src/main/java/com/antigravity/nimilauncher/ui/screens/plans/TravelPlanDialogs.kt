package com.antigravity.nimilauncher.ui.screens.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.plans.CoordinateParser
import com.antigravity.nimilauncher.data.plans.CoordinateResult
import com.antigravity.nimilauncher.data.plans.MAX_NAME_LENGTH
import com.antigravity.nimilauncher.data.plans.NavLinks
import com.antigravity.nimilauncher.data.plans.TravelPlans
import com.antigravity.nimilauncher.data.plans.TravelStop
import com.antigravity.nimilauncher.data.plans.add
import com.antigravity.nimilauncher.data.plans.addDay
import com.antigravity.nimilauncher.data.plans.addStop
import com.antigravity.nimilauncher.data.plans.delete
import com.antigravity.nimilauncher.data.plans.deleteDay
import com.antigravity.nimilauncher.data.plans.deleteStop
import com.antigravity.nimilauncher.data.plans.moveStop
import com.antigravity.nimilauncher.data.plans.moveStopToDay
import com.antigravity.nimilauncher.data.plans.newId
import com.antigravity.nimilauncher.data.plans.newPlan
import com.antigravity.nimilauncher.data.plans.open
import com.antigravity.nimilauncher.data.plans.update
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.RoundIconButton
import com.antigravity.nimilauncher.ui.components.SecondaryButton
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto

/** Which dialog of the travel plans screen is open. */
internal sealed interface PlanDialogState {
    data object Plans : PlanDialogState
    data object NewPlan : PlanDialogState
    data class RenamePlan(val planId: String, val name: String) : PlanDialogState
    data class DeletePlan(val planId: String, val name: String) : PlanDialogState
    data class AddDay(val planId: String) : PlanDialogState
    data class DeleteDay(val planId: String, val dayId: String, val title: String) : PlanDialogState
    data class AddStop(val planId: String, val dayId: String) : PlanDialogState
    data class StopOptions(val planId: String, val stopId: String) : PlanDialogState
    data class DeleteStop(val planId: String, val stopId: String, val name: String) : PlanDialogState
}

/** Renders the open dialog. [onShow] replaces it, or closes it with null. */
@Composable
internal fun PlanDialogs(
    state: PlanDialogState,
    plans: TravelPlans,
    navigation: StopNavigation,
    onEdit: ((TravelPlans) -> TravelPlans) -> Unit,
    onImport: () -> Unit,
    onShow: (PlanDialogState?) -> Unit,
) {
    val close = { onShow(null) }
    val apply: ((TravelPlans) -> TravelPlans) -> Unit = {
        onEdit(it)
        close()
    }
    when (state) {
        PlanDialogState.Plans -> PlansDialog(plans, apply, onImport, onShow)
        PlanDialogState.NewPlan -> NameDialog(
            title = stringResource(R.string.plans_new),
            placeholder = stringResource(R.string.plans_name_hint),
            onDismiss = close,
        ) { name -> apply { it.add(newPlan(name)) } }
        is PlanDialogState.RenamePlan -> NameDialog(
            title = stringResource(R.string.plans_rename),
            placeholder = stringResource(R.string.plans_name_hint),
            initial = state.name,
            onDismiss = close,
        ) { name -> apply { all -> all.update(state.planId) { it.copy(name = name) } } }
        is PlanDialogState.DeletePlan -> ConfirmDelete(
            title = stringResource(R.string.plans_delete),
            message = stringResource(R.string.plans_delete_message, state.name),
            onDismiss = close,
        ) { apply { it.delete(state.planId) } }
        is PlanDialogState.AddDay -> NameDialog(
            title = stringResource(R.string.plans_add_day),
            placeholder = stringResource(R.string.plans_day_title_hint),
            allowBlank = true,
            onDismiss = close,
        ) { title -> apply { all -> all.update(state.planId) { it.addDay(title) } } }
        is PlanDialogState.DeleteDay -> ConfirmDelete(
            title = stringResource(R.string.plans_delete_day),
            message = stringResource(R.string.plans_delete_day_message, state.title),
            onDismiss = close,
        ) { apply { all -> all.update(state.planId) { it.deleteDay(state.dayId) } } }
        is PlanDialogState.AddStop -> AddStopDialog(close) { stop ->
            apply { all -> all.update(state.planId) { it.addStop(state.dayId, stop) } }
        }
        is PlanDialogState.StopOptions -> StopOptionsDialog(state, plans, navigation, onEdit, onShow)
        is PlanDialogState.DeleteStop -> ConfirmDelete(
            title = stringResource(R.string.plans_delete_stop),
            message = stringResource(R.string.plans_delete_stop_message, state.name),
            onDismiss = close,
        ) { apply { all -> all.update(state.planId) { it.deleteStop(state.stopId) } } }
    }
}

/** Every plan, with open, rename and delete, plus creating and importing. */
@Composable
private fun PlansDialog(
    plans: TravelPlans,
    apply: ((TravelPlans) -> TravelPlans) -> Unit,
    onImport: () -> Unit,
    onShow: (PlanDialogState?) -> Unit,
) {
    PlanDialog(stringResource(R.string.plans_title), onDismiss = { onShow(null) }) {
        plans.plans.forEach { plan ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = plan.name,
                    color = if (plan.id == plans.active?.id) Auto.colors.accent else Auto.colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = TouchTarget)
                        .tappable { apply { it.open(plan.id) } }
                        .padding(vertical = 18.dp),
                )
                RoundIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.plans_rename),
                    onClick = { onShow(PlanDialogState.RenamePlan(plan.id, plan.name)) },
                )
                RoundIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.plans_delete),
                    onClick = { onShow(PlanDialogState.DeletePlan(plan.id, plan.name)) },
                )
            }
        }
        PrimaryButton(
            text = stringResource(R.string.plans_new),
            onClick = { onShow(PlanDialogState.NewPlan) },
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryButton(
            text = stringResource(R.string.plans_import),
            onClick = {
                onShow(null)
                onImport()
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Navigation buttons and reordering for one stop. */
@Composable
private fun StopOptionsDialog(
    state: PlanDialogState.StopOptions,
    plans: TravelPlans,
    navigation: StopNavigation,
    onEdit: ((TravelPlans) -> TravelPlans) -> Unit,
    onShow: (PlanDialogState?) -> Unit,
) {
    val plan = plans.plans.firstOrNull { it.id == state.planId } ?: return
    val dayIndex = plan.days.indexOfFirst { day -> day.stops.any { it.id == state.stopId } }
    if (dayIndex < 0) return
    val stop = plan.days[dayIndex].stops.first { it.id == state.stopId }
    PlanDialog(stop.name, onDismiss = { onShow(null) }) {
        Text(text = NavLinks.coordinates(stop.lat, stop.lon), color = Auto.colors.textMuted, fontSize = 16.sp)
        NavigateButtons(stop, navigation)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                text = stringResource(R.string.plans_move_up),
                onClick = { onEdit { all -> all.update(plan.id) { it.moveStop(stop.id, -1) } } },
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.plans_move_down),
                onClick = { onEdit { all -> all.update(plan.id) { it.moveStop(stop.id, 1) } } },
                modifier = Modifier.weight(1f),
            )
        }
        plan.days.forEachIndexed { index, day ->
            if (index != dayIndex) {
                SecondaryButton(
                    text = stringResource(R.string.plans_move_to, dayTitle(day, index)),
                    onClick = {
                        onEdit { all -> all.update(plan.id) { it.moveStopToDay(stop.id, day.id) } }
                        onShow(null)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SecondaryButton(
            text = stringResource(R.string.plans_delete_stop),
            onClick = { onShow(PlanDialogState.DeleteStop(plan.id, stop.id, stop.name)) },
            icon = Icons.Rounded.Delete,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Name plus pasted coordinates; the dialog stays open with an explanation when they cannot be read. */
@Composable
private fun AddStopDialog(onDismiss: () -> Unit, onAdd: (TravelStop) -> Unit) {
    var name by remember { mutableStateOf("") }
    var coordinates by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    PlanDialog(stringResource(R.string.plans_add_stop), onDismiss) {
        AutoTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.plans_stop_name_hint),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        AutoTextField(
            value = coordinates,
            onValueChange = {
                coordinates = it
                error = null
            },
            placeholder = stringResource(R.string.plans_coordinates_hint),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        )
        Text(
            text = stringResource(error ?: R.string.plans_coordinates_help),
            color = if (error == null) Auto.colors.textMuted else Auto.colors.danger,
            fontSize = 16.sp,
        )
        DialogButtons(stringResource(R.string.plans_add_stop), onDismiss) {
            when (val result = CoordinateParser.parse(coordinates)) {
                is CoordinateResult.Ok -> {
                    val label = name.trim().take(MAX_NAME_LENGTH)
                        .ifEmpty { NavLinks.coordinates(result.lat, result.lon) }
                    onAdd(TravelStop(newId(), label, result.lat, result.lon))
                }
                CoordinateResult.ShortLink -> error = R.string.plans_error_short_link
                CoordinateResult.Invalid -> error = R.string.plans_error_coordinates
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    placeholder: String,
    onDismiss: () -> Unit,
    initial: String = "",
    allowBlank: Boolean = false,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    PlanDialog(title, onDismiss) {
        AutoTextField(
            value = text,
            onValueChange = { text = it.take(MAX_NAME_LENGTH) },
            placeholder = placeholder,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        DialogButtons(stringResource(R.string.action_save), onDismiss) {
            if (allowBlank || text.isNotBlank()) onConfirm(text.trim())
        }
    }
}

@Composable
private fun ConfirmDelete(title: String, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    PlanDialog(title, onDismiss) {
        Text(text = message, color = Auto.colors.text, fontSize = 18.sp)
        DialogButtons(stringResource(R.string.plans_delete_confirm), onDismiss, onConfirm)
    }
}

@Composable
private fun DialogButtons(confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryButton(text = stringResource(R.string.plans_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
        PrimaryButton(text = confirm, onClick = onConfirm, modifier = Modifier.weight(1f))
    }
}

/** Scrollable themed dialog, wide enough for landscape head units. */
@Composable
private fun PlanDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = Auto.colors
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface)
                .border(1.dp, colors.outline, shape)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                color = colors.text,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            content()
        }
    }
}
