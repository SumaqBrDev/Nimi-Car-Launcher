package com.antigravity.nimilauncher.ui.screens.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.GeoMath
import com.antigravity.nimilauncher.data.plans.OsmPlace
import com.antigravity.nimilauncher.data.plans.PlaceSearchResult
import com.antigravity.nimilauncher.data.plans.SearchPoint
import com.antigravity.nimilauncher.ui.PlaceSearchViewModel
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.components.TouchTarget
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.formatDistance
import com.antigravity.nimilauncher.ui.theme.Auto

private const val TOO_MANY_REQUESTS = 429

/**
 * OpenStreetMap search field and its results. It searches only when the user submits. Results are
 * biased to [near] and show their distance from it. When [destination] is given they are sorted by, and
 * show, their distance to it instead; it is never sent. The caller also needs [ResetSearchOnClose].
 */
@Composable
internal fun PlaceSearchFields(
    near: SearchPoint?,
    distanceUnit: DistanceUnit,
    onPick: (OsmPlace) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    destination: SearchPoint? = null,
    search: PlaceSearchViewModel = viewModel(),
) {
    val colors = Auto.colors
    val state by search.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        // Hide the keyboard so that the results fit on a short screen.
        keyboard?.hide()
        focus.clearFocus()
        search.search(query, near)
    }

    AutoTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.plans_search_hint),
        leadingIcon = Icons.Rounded.Search,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
    )
    PrimaryButton(
        text = stringResource(R.string.plans_search),
        onClick = submit,
        modifier = Modifier.fillMaxWidth(),
        enabled = query.isNotBlank() && !state.searching,
    )
    if (state.searching) CircularProgressIndicator(color = colors.accent)
    when (val result = state.result) {
        is PlaceSearchResult.Found -> {
            val places = if (destination == null) result.places else result.places.sortedBy { it.metersTo(destination) }
            places.forEach { PlaceRow(it, destination ?: near, distanceUnit, onPick) }
            Text(text = stringResource(R.string.osm_attribution), color = colors.textMuted, fontSize = 13.sp)
        }
        PlaceSearchResult.NoResults -> Message(stringResource(R.string.nav_no_results))
        PlaceSearchResult.Offline -> Message(stringResource(R.string.plans_search_offline))
        is PlaceSearchResult.ServerError -> Message(
            if (result.code == TOO_MANY_REQUESTS) {
                stringResource(R.string.plans_search_busy)
            } else {
                stringResource(R.string.plans_search_server, result.code)
            },
        )
        null -> Unit
    }
}

private fun OsmPlace.metersTo(point: SearchPoint): Float = GeoMath.distanceMeters(lat, lon, point.lat, point.lon)

/** Forgets the results when the dialog closes, but keeps them while the user reviews one. */
@Composable
internal fun ResetSearchOnClose(search: PlaceSearchViewModel = viewModel()) {
    DisposableEffect(search) { onDispose { search.reset() } }
}

@Composable
private fun Message(text: String) {
    Text(text = text, color = Auto.colors.danger, fontSize = 16.sp)
}

@Composable
private fun PlaceRow(place: OsmPlace, origin: SearchPoint?, distanceUnit: DistanceUnit, onPick: (OsmPlace) -> Unit) {
    val colors = Auto.colors
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceHigh)
            .tappable { onPick(place) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.name,
                color = colors.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (place.detail.isNotEmpty()) {
                Text(
                    text = place.detail,
                    color = colors.textMuted,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (origin != null) {
            Text(
                text = context.formatDistance(distanceUnit, place.metersTo(origin).toDouble()),
                color = colors.text,
                fontSize = 15.sp,
            )
        }
    }
}
