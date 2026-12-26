package com.antigravity.nimilauncher.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Atm
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.navigation.MapsConfig
import com.antigravity.nimilauncher.navigation.PlaceResult
import com.antigravity.nimilauncher.navigation.PlacesUnavailableException
import com.antigravity.nimilauncher.ui.NavigationRequest
import com.antigravity.nimilauncher.ui.PlaceCategory
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.tappable
import com.antigravity.nimilauncher.ui.theme.Auto
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import kotlinx.coroutines.delay

private const val MIN_SUGGEST_CHARS = 3
private const val SUGGEST_DEBOUNCE_MS = 300L
private const val MAX_SUGGESTIONS = 4

private data class Chip(val label: Int, val icon: ImageVector, val request: NavigationRequest)

private val chips = listOf(
    Chip(R.string.nav_home, Icons.Rounded.Home, NavigationRequest.Home),
    Chip(R.string.nav_work, Icons.Rounded.Work, NavigationRequest.Work),
    Chip(R.string.chip_restaurants, Icons.Rounded.Restaurant, NavigationRequest.Category(PlaceCategory.RESTAURANTS)),
    Chip(R.string.chip_gas_stations, Icons.Rounded.LocalGasStation, NavigationRequest.Category(PlaceCategory.GAS_STATIONS)),
    Chip(R.string.chip_atms, Icons.Rounded.Atm, NavigationRequest.Category(PlaceCategory.ATMS)),
    Chip(R.string.chip_hotels, Icons.Rounded.Hotel, NavigationRequest.Category(PlaceCategory.HOTELS)),
    Chip(R.string.chip_parking, Icons.Rounded.LocalParking, NavigationRequest.Category(PlaceCategory.PARKING)),
    Chip(R.string.chip_hospitals, Icons.Rounded.LocalHospital, NavigationRequest.Category(PlaceCategory.HOSPITALS)),
)

/**
 * Destination search field with a submit button, followed by a scrollable row of quick chips.
 * Everything is reported through [onRequest] as a [NavigationRequest].
 */
@Composable
fun DestinationPanel(onRequest: (NavigationRequest) -> Unit, near: LatLng?, modifier: Modifier = Modifier) {
    val colors = Auto.colors
    val places = (LocalContext.current.applicationContext as App).places
    var query by rememberSaveable { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var token by remember { mutableStateOf<AutocompleteSessionToken?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // As-you-type suggestions, debounced; each change cancels the pending request. Inert without a Maps key.
    LaunchedEffect(query) {
        val text = query.trim()
        if (!MapsConfig.hasKey || text.length < MIN_SUGGEST_CHARS) {
            suggestions = emptyList()
            searchError = null
            return@LaunchedEffect
        }
        delay(SUGGEST_DEBOUNCE_MS)
        val session = token ?: places.newSessionToken().also { token = it }
        suggestions = try {
            places.autocomplete(text, session, near).take(MAX_SUGGESTIONS).also { searchError = null }
        } catch (e: PlacesUnavailableException) {
            searchError = e.detail
            emptyList()
        }
    }

    val submit = {
        val text = query.trim()
        if (text.isNotEmpty()) {
            onRequest(NavigationRequest.Search(text))
            query = ""
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AutoTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.enter_destination),
            leadingIcon = Icons.Rounded.Search,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit() }),
            trailingContent = {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent)
                        .tappable(onClick = submit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.nav_go),
                        tint = colors.onAccent,
                    )
                }
            },
        )
        searchError?.let { detail ->
            Text(
                text = stringResource(R.string.nav_error_places) + "\n" + detail,
                color = colors.accent,
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (suggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                suggestions.forEach { place ->
                    SuggestionRow(place) {
                        val typed = query.trim()
                        token = null
                        suggestions = emptyList()
                        query = ""
                        onRequest(NavigationRequest.Place(place, typed))
                    }
                }
            }
        } else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips) { chip ->
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.surfaceHigh)
                        .tappable { onRequest(chip.request) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(chip.icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
                    Text(
                        text = stringResource(chip.label),
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(place: PlaceResult, onClick: () -> Unit) {
    val colors = Auto.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceHigh)
            .tappable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(place.name, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place.address.isNotBlank()) {
                Text(place.address, color = colors.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
