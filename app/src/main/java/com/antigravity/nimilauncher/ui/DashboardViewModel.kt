package com.antigravity.nimilauncher.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.data.BluetoothState
import com.antigravity.nimilauncher.data.CityRepository
import com.antigravity.nimilauncher.data.LocationRepository
import com.antigravity.nimilauncher.data.LocationState
import com.antigravity.nimilauncher.data.MediaSessionRepository
import com.antigravity.nimilauncher.data.MediaState
import com.antigravity.nimilauncher.data.NetworkState
import com.antigravity.nimilauncher.data.StatusRepository
import com.antigravity.nimilauncher.data.TripCounters
import com.antigravity.nimilauncher.data.TripState
import com.antigravity.nimilauncher.data.TripTracker
import com.antigravity.nimilauncher.data.Weather
import com.antigravity.nimilauncher.data.WeatherRepository
import com.antigravity.nimilauncher.data.obd.ObdState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Where the weather widget is in its lifecycle. */
enum class WeatherStatus { LOADING, OK, OFFLINE, NO_LOCATION }

data class WeatherUi(
    val status: WeatherStatus = WeatherStatus.LOADING,
    val weather: Weather? = null,
)

/** State behind the home dashboard and status bar: location, trip, compass, weather, media, connectivity. */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as App
    private val locationRepo = LocationRepository(application)
    private val mediaRepo = MediaSessionRepository(application)
    private val statusRepo = StatusRepository(application)
    private val weatherRepo = WeatherRepository()
    private val cityRepo = CityRepository(application)

    private val refreshTick = MutableStateFlow(0)

    /**
     * Best available position (GPS, fused, network or IP) with its source and accuracy.
     * The upstream is restarted only when the location permission set changes, never on every resume.
     */
    val location: StateFlow<LocationState> = refreshTick
        .map { locationRepo.hasFinePermission() to locationRepo.hasAnyPermission() }
        .distinctUntilChanged()
        .flatMapLatest { locationRepo.locationUpdates() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LocationState(locationRepo.hasAnyPermission()))

    /** Heading in degrees: GPS bearing while moving, otherwise the compass sensor. */
    val heading: StateFlow<Float?> = combine(
        refreshTick.flatMapLatest { locationRepo.compassHeading() },
        location,
    ) { sensor, state ->
        val fix = state.location
        val bearing = fix?.bearing
        val speed = fix?.speedMps
        if (bearing != null && speed != null && speed >= MIN_BEARING_SPEED_MPS) bearing else sensor
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** OBD-II link state; stays [com.antigravity.nimilauncher.data.obd.ObdStatus.Disabled] unless the user enabled it. */
    val obd: StateFlow<ObdState> = app.obd.state

    /**
     * Vehicle speed in metres per second for display: the OBD reading while the adapter is connected and
     * answering, otherwise the GPS speed. Trip distance keeps using GPS only.
     */
    val speedMps: StateFlow<Float?> = combine(location, obd) { gps, link ->
        val kmh = link.readings.speedKmh
        if (link.connected && kmh != null) kmh / KMH_PER_MPS else gps.speedMps
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val media: StateFlow<MediaState> = refreshTick
        .flatMapLatest { mediaRepo.state() }
        .onEach { state -> rememberMusicApp(state) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MediaState(mediaRepo.hasAccess()))

    val network: StateFlow<NetworkState> = statusRepo.network()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NetworkState())

    val bluetooth: StateFlow<BluetoothState> = refreshTick
        .flatMapLatest { statusRepo.bluetooth() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BluetoothState())

    private val _weather = MutableStateFlow(WeatherUi())
    val weather: StateFlow<WeatherUi> = _weather

    private val _city = MutableStateFlow<String?>(null)

    /** City name for the current position, or null while unknown or when geocoding is unavailable. */
    val city: StateFlow<String?> = _city

    private val _trip = MutableStateFlow(TripState(startMs = System.currentTimeMillis()))

    /** Current trip: restarts on its own after a long stop. */
    val trip: StateFlow<TripState> = _trip

    private val _tripTotal = MutableStateFlow(TripState(startMs = System.currentTimeMillis()))

    /** Running total over every trip: only [resetTripTotal] clears it. */
    val tripTotal: StateFlow<TripState> = _tripTotal

    private var tracker: TripTracker? = null
    private var totalTracker: TripTracker? = null
    private var lastTripSaveMs = 0L
    private var lastTripDistanceM = 0.0
    private var pendingOdometerM = 0.0

    init {
        app.obd.setActive(true)
        viewModelScope.launch { trackTrip() }
        viewModelScope.launch { weatherLoop() }
    }

    override fun onCleared() {
        app.obd.setActive(false)
        // Until the saved counters load, the flows hold empty placeholders that must not overwrite them.
        val snapshot = if (tracker != null) tripCounters() else null
        val odometerDelta = takePendingOdometer()
        app.appScope.launch {
            if (snapshot != null) app.settings.saveTrips(snapshot)
            if (odometerDelta > 0.0) app.settings.addOdometerDistance(odometerDelta)
        }
    }

    /** Re-evaluates permission-dependent sources, called when the activity resumes. */
    fun refresh() {
        refreshTick.update { it + 1 }
    }

    /** Starts a new trip from zero and persists it. The running total is kept. */
    fun resetTrip() {
        val fresh = tracker?.reset(System.currentTimeMillis()) ?: return
        lastTripDistanceM = 0.0
        _trip.value = fresh
        viewModelScope.launch { app.settings.saveTrips(tripCounters()) }
    }

    /** Clears the running total and persists it. The current trip is kept. */
    fun resetTripTotal() {
        _tripTotal.value = totalTracker?.reset(System.currentTimeMillis()) ?: return
        viewModelScope.launch { app.settings.saveTrips(tripCounters()) }
    }

    private fun tripCounters() = TripCounters(trip = _trip.value, total = _tripTotal.value)

    fun togglePlayPause() {
        media.value.nowPlaying?.let { now ->
            val controls = now.controller.transportControls
            if (now.playing) controls.pause() else controls.play()
        }
    }

    fun next() {
        media.value.nowPlaying?.controller?.transportControls?.skipToNext()
    }

    fun previous() {
        media.value.nowPlaying?.controller?.transportControls?.skipToPrevious()
    }

    /** Seeks the active media session to [positionMs]. */
    fun seekTo(positionMs: Long) {
        media.value.nowPlaying?.controller?.transportControls?.seekTo(positionMs)
    }

    private suspend fun rememberMusicApp(state: MediaState) {
        val pkg = state.nowPlaying?.packageName ?: return
        if (pkg == app.packageName) return
        if (app.settings.current().lastMusicApp != pkg) app.settings.setLastMusicApp(pkg)
    }

    private suspend fun trackTrip() {
        val loaded = app.settings.loadTrips(System.currentTimeMillis())
        val trackerInstance = TripTracker(loaded.trip)
        val totalInstance = TripTracker(loaded.total, newTripAfterMs = null)
        _trip.value = loaded.trip
        _tripTotal.value = loaded.total
        lastTripDistanceM = loaded.trip.distanceM
        tracker = trackerInstance
        totalTracker = totalInstance
        location.collect { state ->
            val fix = state.location ?: return@collect
            _tripTotal.value = totalInstance.onLocation(fix)
            val updated = trackerInstance.onLocation(fix)
            if (updated == _trip.value) return@collect
            if (updated.startMs != _trip.value.startMs) lastTripDistanceM = 0.0
            _trip.value = updated
            val moved = updated.distanceM - lastTripDistanceM
            lastTripDistanceM = updated.distanceM
            if (moved > 0.0) pendingOdometerM += moved
            val now = System.currentTimeMillis()
            if (now - lastTripSaveMs >= TRIP_SAVE_INTERVAL_MS) {
                lastTripSaveMs = now
                app.settings.saveTrips(tripCounters())
                val odometerDelta = takePendingOdometer()
                if (odometerDelta > 0.0) app.settings.addOdometerDistance(odometerDelta)
            }
        }
    }

    /** Returns the distance measured since the last odometer flush and clears it. */
    private fun takePendingOdometer(): Double {
        val delta = pendingOdometerM
        pendingOdometerM = 0.0
        return delta
    }

    /** Position for weather and sun theming: live best fix, otherwise the persisted last position. */
    private suspend fun currentPosition(): Pair<Double, Double>? {
        location.value.location?.let { fix ->
            app.settings.setLastLocation(fix.lat, fix.lon)
            return fix.lat to fix.lon
        }
        val saved = app.settings.current()
        val lat = saved.lastLat
        val lon = saved.lastLon
        return if (lat != null && lon != null) lat to lon else null
    }

    private suspend fun weatherLoop() {
        var cityAnchor: Pair<Double, Double>? = null
        while (viewModelScope.isActive) {
            val position = currentPosition()
            val fetched = position?.let { weatherRepo.fetch(it.first, it.second) }
            _weather.value = when {
                fetched != null -> WeatherUi(WeatherStatus.OK, fetched)
                position == null -> WeatherUi(WeatherStatus.NO_LOCATION, _weather.value.weather)
                else -> WeatherUi(WeatherStatus.OFFLINE, _weather.value.weather)
            }
            if (position != null && cityMoved(cityAnchor, position)) {
                cityRepo.cityFor(position.first, position.second)?.let {
                    _city.value = it
                    cityAnchor = position
                }
            }
            if (position == null) {
                withTimeoutOrNull(RETRY_DELAY_MS) { location.first { it.location != null } }
            } else {
                delay(if (fetched == null) RETRY_DELAY_MS else REFRESH_DELAY_MS)
            }
        }
    }

    private fun cityMoved(anchor: Pair<Double, Double>?, now: Pair<Double, Double>): Boolean =
        anchor == null ||
            abs(anchor.first - now.first) > CITY_MOVE_DEGREES ||
            abs(anchor.second - now.second) > CITY_MOVE_DEGREES

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MIN_BEARING_SPEED_MPS = 2.5f
        const val KMH_PER_MPS = 3.6f
        const val RETRY_DELAY_MS = 30_000L
        const val REFRESH_DELAY_MS = 15 * 60 * 1000L
        const val TRIP_SAVE_INTERVAL_MS = 10_000L
        const val CITY_MOVE_DEGREES = 0.05
    }
}
