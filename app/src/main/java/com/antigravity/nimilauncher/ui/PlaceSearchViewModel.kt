package com.antigravity.nimilauncher.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.data.plans.PlaceSearch
import com.antigravity.nimilauncher.data.plans.PlaceSearchResult
import com.antigravity.nimilauncher.data.plans.SearchPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The OpenStreetMap search of the stop dialogs. [result] is null before the first answer. */
data class PlaceSearchState(val searching: Boolean = false, val result: PlaceSearchResult? = null)

/** Runs one place search at a time; a newer query or [reset] cancels the pending one. */
class PlaceSearchViewModel : ViewModel() {
    private val _state = MutableStateFlow(PlaceSearchState())
    val state: StateFlow<PlaceSearchState> = _state.asStateFlow()

    private var job: Job? = null

    /** Searches what the user submitted. */
    fun search(query: String, near: SearchPoint?) {
        if (query.isBlank()) return
        job?.cancel()
        _state.value = PlaceSearchState(searching = true)
        job = viewModelScope.launch {
            _state.value = PlaceSearchState(result = PlaceSearch.search(query, near))
        }
    }

    /** Forgets the results when a dialog closes. */
    fun reset() {
        job?.cancel()
        _state.value = PlaceSearchState()
    }
}
