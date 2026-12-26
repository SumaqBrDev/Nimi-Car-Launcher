package com.antigravity.nimilauncher.ui

import android.app.Application
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.navigation.Destination
import com.antigravity.nimilauncher.navigation.PlaceResult
import com.antigravity.nimilauncher.navigation.PlacesUnavailableException
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the result list overlay is showing. */
enum class PanelKind { NONE, SUGGESTIONS, CATEGORY }

/** State of the place-result overlay on the map. */
data class PlacePanel(
    val kind: PanelKind = PanelKind.NONE,
    @param:StringRes val titleRes: Int? = null,
    val items: List<PlaceResult> = emptyList(),
    val loading: Boolean = false,
)

/**
 * Search state behind the in-app map: debounced autocomplete, category lookups, selection and
 * saved-address geocoding. Activity-scoped so the home map panel and the NAVIGATION screen share it.
 */
class MapNavViewModel(application: Application) : AndroidViewModel(application) {

    private val places = (application as App).places

    private val _query = MutableStateFlow("")

    /** Text in the map search field. */
    val query: StateFlow<String> = _query.asStateFlow()

    private val _panel = MutableStateFlow(PlacePanel())

    /** Result list currently overlaid on the map. */
    val panel: StateFlow<PlacePanel> = _panel.asStateFlow()

    private val _message = MutableStateFlow<Int?>(null)

    /** Transient error or hint (string resource) to show over the map; null when none. */
    val message: StateFlow<Int?> = _message.asStateFlow()

    private val _messageDetail = MutableStateFlow<String?>(null)

    /** Technical status text (API status code and message) accompanying [message]; null when none. */
    val messageDetail: StateFlow<String?> = _messageDetail.asStateFlow()

    private var searchJob: Job? = null
    private var token: AutocompleteSessionToken? = null
    private var near: LatLng? = null

    /** Records the latest device position used to bias and rank results. */
    fun updateLocation(lat: Double?, lon: Double?) {
        near = if (lat != null && lon != null) LatLng(lat, lon) else null
    }

    /** Typing in the search field: debounced as-you-type suggestions (300 ms). */
    fun onQueryChange(text: String) {
        _query.value = text
        searchJob?.cancel()
        if (text.isBlank()) {
            if (_panel.value.kind == PanelKind.SUGGESTIONS) _panel.value = PlacePanel()
            return
        }
        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            loadSuggestions(text.trim())
        }
    }

    /** Submits [text] immediately (keyboard Go or a dashboard request). */
    fun search(text: String) {
        _query.value = text
        searchJob?.cancel()
        if (text.isBlank()) return
        searchJob = viewModelScope.launch { loadSuggestions(text.trim()) }
    }

    /** Loads nearby places for [category] around the current position. */
    fun showCategory(category: PlaceCategory) {
        val center = near
        if (center == null) {
            setMessage(R.string.nav_error_no_location)
            return
        }
        searchJob?.cancel()
        _query.value = ""
        _panel.value = PlacePanel(PanelKind.CATEGORY, category.label, loading = true)
        searchJob = viewModelScope.launch {
            try {
                val items = places.nearby(category, center)
                _panel.value = PlacePanel(PanelKind.CATEGORY, category.label, items)
                if (items.isEmpty()) setMessage(R.string.nav_no_results)
            } catch (e: PlacesUnavailableException) {
                _panel.value = PlacePanel()
                reportPlacesError(e)
            }
        }
    }

    /** Resolves [place] to coordinates and hands the destination to [onReady]. */
    fun pick(place: PlaceResult, typed: String? = null, onReady: (Destination) -> Unit) {
        // Kept for saving the trip later; closing the panel clears the field.
        val typedQuery = (typed ?: _query.value).trim().ifEmpty { null }
        viewModelScope.launch {
            try {
                val resolved = places.resolve(place, token, near)
                val lat = resolved.lat
                val lon = resolved.lon
                if (lat == null || lon == null) {
                    setMessage(R.string.nav_error_places, "Place has no coordinates")
                    return@launch
                }
                closePanel()
                val name = place.name.ifBlank { resolved.name }
                onReady(Destination(name, lat, lon, place.id.ifEmpty { null }, typedQuery))
            } catch (e: PlacesUnavailableException) {
                reportPlacesError(e)
            }
        }
    }

    /** Geocodes a saved Home/Work [address] and hands the destination to [onReady]. */
    fun resolveAddress(address: String, onReady: (Destination) -> Unit) {
        viewModelScope.launch {
            try {
                val found = places.geocode(address, near)
                val lat = found?.lat
                val lon = found?.lon
                if (found == null || lat == null || lon == null) {
                    setMessage(R.string.nav_error_address_not_found)
                    return@launch
                }
                onReady(Destination(address, lat, lon, found.id.ifEmpty { null }, typedQuery = address))
            } catch (e: PlacesUnavailableException) {
                reportPlacesError(e)
            }
        }
    }

    /** Hides the result list and clears the search text. */
    fun closePanel() {
        searchJob?.cancel()
        token = null
        _query.value = ""
        _panel.value = PlacePanel()
    }

    /** Shows a message (string resource) over the map. */
    fun post(@StringRes resId: Int) = setMessage(resId)

    /** Clears the transient message. */
    fun clearMessage() {
        _message.value = null
        _messageDetail.value = null
    }

    private fun setMessage(@StringRes resId: Int, detail: String? = null) {
        _messageDetail.value = detail
        _message.value = resId
    }

    private fun reportPlacesError(error: PlacesUnavailableException) {
        Log.e(TAG, "Place search failed: ${error.detail}")
        setMessage(R.string.nav_error_places, error.detail)
    }

    private suspend fun loadSuggestions(text: String) {
        val session = token ?: places.newSessionToken().also { token = it }
        _panel.value = _panel.value.let {
            if (it.kind == PanelKind.SUGGESTIONS) it.copy(loading = true) else PlacePanel(PanelKind.SUGGESTIONS, loading = true)
        }
        try {
            val items = places.autocomplete(text, session, near)
            _panel.value = PlacePanel(PanelKind.SUGGESTIONS, null, items)
            if (items.isEmpty()) setMessage(R.string.nav_no_results)
        } catch (e: PlacesUnavailableException) {
            _panel.value = PlacePanel()
            reportPlacesError(e)
        }
    }

    private companion object {
        const val TAG = "NimiNav"
        const val DEBOUNCE_MS = 300L
    }
}
