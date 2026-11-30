package com.antigravity.nimilauncher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.data.IpGeolocator
import com.antigravity.nimilauncher.data.radio.RadioBrowserApi
import com.antigravity.nimilauncher.data.radio.RadioFacet
import com.antigravity.nimilauncher.data.radio.RadioSort
import com.antigravity.nimilauncher.data.radio.RadioStation
import com.antigravity.nimilauncher.data.radio.RadioStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/** Sort choices of the radio home view; [NEARBY] needs a known position. */
enum class RadioHomeSort(val api: RadioSort, val nearby: Boolean = false) {
    POPULARITY(RadioSort.POPULARITY),
    VOTES(RadioSort.VOTES),
    NAME(RadioSort.NAME),
    RECENT(RadioSort.RECENT),
    NEARBY(RadioSort.POPULARITY, nearby = true),
}

/** Which view the radio pane shows. */
enum class RadioPage { HOME, LIKED, RECENTS, SEARCH, RESULTS }

/** Tabs of the radio search view. */
enum class RadioSearchTab { NAME, COUNTRY, GENRE }

/** Everything the radio pane renders. [error] is true when the last network request failed. */
data class RadioState(
    val page: RadioPage = RadioPage.HOME,
    val sort: RadioHomeSort = RadioHomeSort.POPULARITY,
    val countryCode: String = "",
    val loading: Boolean = false,
    val error: Boolean = false,
    val home: List<RadioStation> = emptyList(),
    val searchTab: RadioSearchTab = RadioSearchTab.NAME,
    val query: String = "",
    val results: List<RadioStation> = emptyList(),
    val resultsTitle: String = "",
    val countries: List<RadioFacet> = emptyList(),
    val genres: List<RadioFacet> = emptyList(),
    val canUseNearby: Boolean = false,
)

/** Browses the Radio Browser directory and owns liked and recent stations. Playback goes through [MusicViewModel]. */
class RadioViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as App
    private val api = RadioBrowserApi()
    private val store = RadioStore(application)

    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state.asStateFlow()

    val favorites: StateFlow<List<RadioStation>> =
        store.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recents: StateFlow<List<RadioStation>> =
        store.recents.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _queue = MutableStateFlow<List<RadioStation>>(emptyList())

    /** The list that was playing when the user last picked a station; next/previous move within it. */
    val queue: StateFlow<List<RadioStation>> = _queue.asStateFlow()

    private var homeJob: Job? = null
    private var resultsJob: Job? = null
    private var near: Pair<Double, Double>? = null

    init {
        viewModelScope.launch {
            val saved = app.settings.current()
            val lat = saved.lastLat
            val lon = saved.lastLon
            if (lat != null && lon != null) {
                near = lat to lon
                _state.update { it.copy(canUseNearby = true) }
            }
            val seed = Locale.getDefault().country.takeIf { it.length == 2 } ?: DEFAULT_COUNTRY
            _state.update { it.copy(countryCode = seed.uppercase()) }
            loadHome()
            refineCountry()
        }
    }

    /** Replaces the locale-based country with the one the IP lookup reports, reloading the home list on a change. */
    private suspend fun refineCountry() {
        val ipCountry = IpGeolocator().locate()?.countryCode ?: return
        if (ipCountry == _state.value.countryCode) return
        _state.update { it.copy(countryCode = ipCountry) }
        loadHome()
    }

    /** Opens [page]; the home page reloads when it has no stations yet. */
    fun openPage(page: RadioPage) {
        _state.update { it.copy(page = page) }
        if (page == RadioPage.HOME && _state.value.home.isEmpty() && !_state.value.loading) loadHome()
        if (page == RadioPage.SEARCH) loadFacets()
    }

    /** Changes the home sort order and reloads. */
    fun setSort(sort: RadioHomeSort) {
        _state.update { it.copy(sort = sort) }
        loadHome()
    }

    /** Reloads the home list for the current country and sort. */
    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            val current = _state.value
            if (current.countryCode.isEmpty()) return@launch
            _state.update { it.copy(loading = true, error = false) }
            val position = if (current.sort.nearby) near else null
            val stations = api.byCountry(current.countryCode, current.sort.api, position)
            _state.update {
                it.copy(
                    loading = false,
                    error = stations.isEmpty() && it.home.isEmpty(),
                    home = stations.ifEmpty { it.home },
                )
            }
        }
    }

    fun setSearchTab(tab: RadioSearchTab) {
        _state.update { it.copy(searchTab = tab) }
        loadFacets()
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    /** Searches stations by the typed name. */
    fun searchByName() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        showResults(query) { api.byName(query) }
    }

    /** Lists the stations of one country picked from the browse tab. */
    fun openCountry(facet: RadioFacet) = showResults(facet.label) { api.byCountry(facet.key, RadioSort.POPULARITY) }

    /** Lists the stations of one genre picked from the browse tab. */
    fun openGenre(facet: RadioFacet) = showResults(facet.label) { api.byTag(facet.key) }

    private fun showResults(title: String, load: suspend () -> List<RadioStation>) {
        resultsJob?.cancel()
        resultsJob = viewModelScope.launch {
            _state.update { it.copy(page = RadioPage.RESULTS, resultsTitle = title, results = emptyList(), loading = true, error = false) }
            val found = load()
            _state.update { it.copy(loading = false, error = found.isEmpty(), results = found) }
        }
    }

    private fun loadFacets() {
        val current = _state.value
        viewModelScope.launch {
            if (current.searchTab == RadioSearchTab.COUNTRY && current.countries.isEmpty()) {
                val countries = api.countries()
                _state.update { it.copy(countries = countries) }
            }
            if (current.searchTab == RadioSearchTab.GENRE && current.genres.isEmpty()) {
                val genres = api.tags()
                _state.update { it.copy(genres = genres) }
            }
        }
    }

    /** Plays [station] from [list] through [music], remembering it as recent and reporting the click. */
    fun play(station: RadioStation, list: List<RadioStation>, music: MusicViewModel) {
        val index = list.indexOfFirst { it.uuid == station.uuid }
        if (index < 0) return
        _queue.value = list
        music.playStations(list, index)
        viewModelScope.launch {
            store.addRecent(station)
            api.reportClick(station.uuid)
        }
    }

    /** Likes or unlikes [station]. */
    fun toggleFavorite(station: RadioStation) {
        viewModelScope.launch { store.toggleFavorite(station) }
    }

    /** Finds a station by [uuid] among the queue, favorites and recents. */
    fun stationFor(uuid: String?): RadioStation? {
        if (uuid == null) return null
        return _queue.value.firstOrNull { it.uuid == uuid }
            ?: favorites.value.firstOrNull { it.uuid == uuid }
            ?: recents.value.firstOrNull { it.uuid == uuid }
    }

    private companion object {
        const val DEFAULT_COUNTRY = "US"
    }
}
