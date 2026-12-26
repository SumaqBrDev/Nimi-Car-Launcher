package com.antigravity.nimilauncher.navigation

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.NavUsageRepository
import com.posthog.PostHog
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import com.google.android.libraries.navigation.ListenableResultFuture
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

/** Lifecycle of a guided trip. */
enum class GuidanceStatus { IDLE, ROUTING, GUIDING, REROUTING, ARRIVED }

/** Why the Navigation SDK could not start or keep a trip. */
enum class NavError {
    TERMS_DECLINED, NOT_AUTHORIZED, NETWORK, LOCATION_PERMISSION, NO_ROUTE, ROUTE_TIMEOUT, PLAY_SERVICES, UNKNOWN,
}

/** A stored plan stop, so arriving can mark it visited. */
data class StopRef(val planId: String, val stopId: String)

/**
 * A destination handed to [NavController.start]. [stops] is empty for map searches and lists the
 * stored stops it stands for on a plan route, which is then routed by [placeId] when there is one.
 * [typedQuery] is what the user typed to find a map destination. Held in memory only: names and
 * coordinates of map destinations are Google content.
 */
data class Destination(
    val name: String,
    val lat: Double,
    val lon: Double,
    val placeId: String? = null,
    val typedQuery: String? = null,
    val stops: List<StopRef> = emptyList(),
) {
    /** True when the route request identifies this point by place ID instead of coordinates. */
    val routedByPlaceId: Boolean
        get() = stops.isNotEmpty() && placeId != null
}

/** Route preferences applied when a trip starts. */
data class RouteOptions(val avoidTolls: Boolean, val avoidHighways: Boolean)

/** One arrow painted on a lane; [shape] is a `LaneDirection.LaneShape` constant. */
data class LaneArrow(val shape: Int, val recommended: Boolean)

/** A lane of the road at the upcoming step, with every direction it allows. */
data class LaneInfo(val arrows: List<LaneArrow>) {
    /** True when at least one of the lane's directions leads along the route. */
    val recommended: Boolean
        get() = arrows.any { it.recommended }
}

/** The next manoeuvre as delivered by the SDK's turn-by-turn feed. [lanes] is empty without lane data. */
data class ManeuverState(
    val maneuver: Int,
    val distanceToStepM: Int?,
    val road: String,
    val instruction: String,
    val lanes: List<LaneInfo> = emptyList(),
)

/** Everything the navigation UI needs to render a trip. */
data class NavUiState(
    val status: GuidanceStatus = GuidanceStatus.IDLE,
    val destinationName: String = "",
    /** The destination being driven to; null while idle or after a failure. */
    val destination: Destination? = null,
    val maneuver: ManeuverState? = null,
    val remainingMeters: Int = 0,
    val remainingSeconds: Int = 0,
    val totalMeters: Int = 0,
    val muted: Boolean = false,
    val error: NavError? = null,
    val errorDetail: String? = null,
) {
    /** True while a trip is being routed or guided (arrival and idle are not active). */
    val active: Boolean
        get() = status == GuidanceStatus.ROUTING || status == GuidanceStatus.GUIDING || status == GuidanceStatus.REROUTING

    /** Fraction of the route already travelled, 0..1. */
    val progress: Float
        get() = if (totalMeters <= 0) 0f else (1f - remainingMeters.toFloat() / totalMeters).coerceIn(0f, 1f)
}

/**
 * App-scoped owner of the Google [Navigator]. The Navigator is a process singleton, so holding
 * it here keeps guidance running while the user switches launcher tabs. UI observes [state].
 */
class NavController(
    private val app: Application,
    private val scope: CoroutineScope,
    private val navUsage: NavUsageRepository,
    /** Called on the main thread when a plan stop is reached. */
    private val onStopReached: (StopRef) -> Unit,
) {

    private val _state = MutableStateFlow(NavUiState())

    /** Current trip state. */
    val state: StateFlow<NavUiState> = _state.asStateFlow()

    private var navigator: Navigator? = null
    private var initializing = false
    private var prepareAttempted = false
    private val pendingReady = mutableListOf<(Navigator?) -> Unit>()
    private var arrivalReset: Job? = null
    private var initTimeout: Job? = null
    private var routeTimeout: Job? = null
    private var initRequestedAt = 0L

    private val _lastInit = MutableStateFlow(INIT_NONE)

    /** Technical outcome of the latest Navigator initialisation, shown in the diagnostics line. */
    val lastInit: StateFlow<String> = _lastInit.asStateFlow()

    /** Bumped by every [start] and [stop]; callbacks from an older generation are ignored. */
    private var generation = 0

    /** The route being guided; [ahead] starts with the destination currently driven to. */
    private data class Trip(val token: Int, val ahead: List<Destination>, val multiStop: Boolean)

    private var trip: Trip? = null

    private val arrivalListener = Navigator.ArrivalListener { event ->
        scope.launch { onArrival(event.isFinalDestination) }
    }

    /**
     * Starts guidance through [destinations] in order. Terms of service and Navigator initialisation
     * happen on first use; failures are reported through [NavUiState.error].
     */
    fun start(activity: Activity, destinations: List<Destination>, options: RouteOptions) {
        val first = destinations.firstOrNull() ?: return
        trip = null
        arrivalReset?.cancel()
        routeTimeout?.cancel()
        prepareAttempted = true
        val token = ++generation
        val services = playServicesStatus(app)
        if (services != ConnectionResult.SUCCESS) {
            val name = GoogleApiAvailability.getInstance().getErrorString(services)
            Log.e(TAG, "Google Play services unavailable: $name ($services)")
            fail(NavError.PLAY_SERVICES, "Play services status: $name ($services)")
            return
        }
        _state.update {
            NavUiState(
                status = GuidanceStatus.ROUTING,
                destinationName = first.name,
                destination = first,
                muted = it.muted,
            )
        }
        withNavigator(activity) { nav ->
            if (token != generation) return@withNavigator
            if (nav == null) {
                fail(_state.value.error ?: NavError.UNKNOWN, _state.value.errorDetail)
            } else {
                // Late updates and arrivals of the previous trip must not reach the new one.
                release(nav)
                route(nav, destinations, options, token, usePlaceIds = true)
            }
        }
    }

    /**
     * Initialises the Navigation SDK ahead of the first trip: shows the Google terms dialog when it
     * has not been accepted yet and surfaces authorisation failures through [NavUiState.error].
     * Runs at most once until a trip is started, so a declined dialog is not shown repeatedly.
     */
    fun prepare(activity: Activity) {
        if (navigator != null || initializing || prepareAttempted) return
        prepareAttempted = true
        withNavigator(activity) { nav ->
            if (nav != null) Log.i(TAG, "Navigator ready")
        }
    }

    /** True once the user accepted the Google Navigation terms of service. */
    fun termsAccepted(): Boolean = NavigationApi.areTermsAccepted(app)

    /** Shows the Google Navigation terms dialog again, e.g. when it was dismissed on a head unit. */
    fun showTerms(activity: Activity) {
        NavigationApi.showTermsAndConditionsDialog(activity, app.getString(R.string.app_name)) { accepted ->
            Log.i(TAG, "Terms dialog answered: accepted=$accepted")
        }
    }

    /** Stops guidance and clears the route. */
    fun stop() {
        generation++
        trip = null
        arrivalReset?.cancel()
        routeTimeout?.cancel()
        navigator?.let { release(it) }
        _state.update { NavUiState(muted = it.muted) }
    }

    /** Points of the whole remaining route when it has several stops ahead; empty otherwise. */
    fun multiStopPath(): List<LatLng> {
        if ((trip?.ahead?.size ?: 0) < 2) return emptyList()
        return navigator?.routeSegments.orEmpty().flatMap { it.latLngs.orEmpty() }
    }

    /** Mutes or restores spoken guidance. */
    fun setMuted(muted: Boolean) {
        navigator?.setAudioGuidance(audioMode(muted))
        _state.update { it.copy(muted = muted) }
    }

    /** Dismisses a failure or arrival message. */
    fun dismiss() {
        arrivalReset?.cancel()
        if (!_state.value.active) _state.update { NavUiState(muted = it.muted) }
    }

    /** Receives a turn-by-turn update from [NavInfoService]. */
    internal fun onNavInfo(info: NavInfo) {
        _state.update { current ->
            if (!current.active || current.status == GuidanceStatus.ROUTING) return@update current
            val step = info.currentStep
            // With several stops the bar describes the next one, the destination it names.
            val multiStop = trip?.multiStop == true
            val remaining = info.distanceToNextDestinationMeters.takeIf { multiStop }
                ?: info.distanceToFinalDestinationMeters ?: current.remainingMeters
            val seconds = info.timeToNextDestinationSeconds.takeIf { multiStop }
                ?: info.timeToFinalDestinationSeconds ?: current.remainingSeconds
            current.copy(
                status = if (info.navState == NavState.REROUTING) GuidanceStatus.REROUTING else GuidanceStatus.GUIDING,
                maneuver = step?.let {
                    ManeuverState(
                        maneuver = it.maneuver,
                        distanceToStepM = info.distanceToCurrentStepMeters,
                        road = it.fullRoadName.orEmpty().ifBlank { it.simpleRoadName.orEmpty() },
                        instruction = it.fullInstructionText.orEmpty(),
                        lanes = it.lanes.orEmpty().map { lane ->
                            LaneInfo(
                                lane.laneDirections().orEmpty().map { direction ->
                                    LaneArrow(direction.laneShape(), direction.isRecommended() == true)
                                },
                            )
                        }.filter { lane -> lane.arrows.isNotEmpty() },
                    )
                } ?: current.maneuver,
                remainingMeters = remaining,
                remainingSeconds = seconds,
                totalMeters = max(current.totalMeters, remaining),
            )
        }
    }

    private fun waypoint(destination: Destination, usePlaceIds: Boolean): Waypoint {
        val builder = Waypoint.builder().setTitle(destination.name)
        val placeId = destination.placeId.takeIf { usePlaceIds && destination.routedByPlaceId }
        if (placeId != null) {
            try {
                return builder.setPlaceIdString(placeId).build()
            } catch (_: Waypoint.UnsupportedPlaceIdException) {
                Log.w(TAG, "Unsupported place ID, using coordinates")
            }
        }
        return builder.setLatLng(destination.lat, destination.lon).build()
    }

    private fun route(
        nav: Navigator,
        destinations: List<Destination>,
        options: RouteOptions,
        token: Int,
        usePlaceIds: Boolean,
    ) {
        val waypoints = destinations.map { waypoint(it, usePlaceIds) }
        val routing = RoutingOptions().avoidTolls(options.avoidTolls).avoidHighways(options.avoidHighways)
        val future: ListenableResultFuture<Navigator.RouteStatus> = nav.setDestinations(waypoints, routing)
        val sentAt = SystemClock.elapsedRealtime()
        Log.i(TAG, "setDestinations sent (${waypoints.size})")
        routeTimeout?.cancel()
        routeTimeout = scope.launch {
            delay(ROUTE_TIMEOUT_MS)
            if (token != generation || _state.value.status != GuidanceStatus.ROUTING) return@launch
            Log.e(TAG, "Route timeout (stage=route)")
            generation++
            future.cancel(true)
            release(nav)
            fail(NavError.ROUTE_TIMEOUT, "stage=route, no result after ${ROUTE_TIMEOUT_MS / MS_PER_SECOND} s")
        }
        future.setOnResultListener { status ->
            if (token != generation || _state.value.status != GuidanceStatus.ROUTING) return@setOnResultListener
            routeTimeout?.cancel()
            Log.i(TAG, "RouteStatus=$status after ${SystemClock.elapsedRealtime() - sentAt} ms")
            trackDestinationRequest(status, waypoints.size)
            // A stored place ID can become obsolete; try once more with coordinates only.
            val obsoleteId = status == Navigator.RouteStatus.NO_ROUTE_FOUND ||
                status == Navigator.RouteStatus.WAYPOINT_ERROR
            if (obsoleteId && waypoints.any { !it.placeId.isNullOrEmpty() }) {
                route(nav, destinations, options, token, usePlaceIds = false)
            } else if (status == Navigator.RouteStatus.OK) {
                if (!NavigationApi.areTermsAccepted(app)) {
                    Log.e(TAG, "startGuidance reached but the Google Navigation terms were never accepted")
                }
                nav.setAudioGuidance(audioMode(_state.value.muted))
                trip = Trip(token, destinations, multiStop = destinations.size > 1)
                nav.startGuidance()
                nav.registerServiceForNavUpdates(app.packageName, NavInfoService::class.java.name, 1)
                val total = nav.currentTimeAndDistance
                _state.update {
                    it.copy(
                        status = GuidanceStatus.GUIDING,
                        remainingMeters = total?.meters ?: 0,
                        remainingSeconds = total?.seconds ?: 0,
                        totalMeters = total?.meters ?: 0,
                    )
                }
            } else {
                release(nav)
                Log.e(TAG, "setDestinations failed: $status")
                fail(errorFor(status), "RouteStatus.$status")
            }
        }
    }

    /**
     * Sends the PostHog `nav_destination_requested` event and, when Google processed the request
     * (routes found or not), counts its [destinations] as billable. Never affects guidance.
     */
    private fun trackDestinationRequest(status: Navigator.RouteStatus?, destinations: Int) {
        val billable = status == Navigator.RouteStatus.OK || status == Navigator.RouteStatus.NO_ROUTE_FOUND
        PostHog.capture(
            "nav_destination_requested",
            properties = mapOf("status" to status.toString(), "billable" to billable, "destinations" to destinations),
        )
        if (billable) navUsage.recordBillableDestinations(destinations)
    }

    /** Marks the reached stop visited, then heads to the next one or ends the trip. */
    private fun onArrival(finalDestination: Boolean) {
        val current = trip?.takeIf { it.token == generation } ?: return
        current.ahead.first().stops.forEach(onStopReached)
        val rest = current.ahead.drop(1)
        val nav = navigator
        if (finalDestination || rest.isEmpty() || nav?.continueToNextDestination() == null) {
            onArrived()
            return
        }
        trip = current.copy(ahead = rest)
        nav.startGuidance()
        val next = rest.first()
        val leg = nav.currentTimeAndDistance
        _state.update {
            it.copy(
                destinationName = next.name,
                destination = next,
                maneuver = null,
                remainingMeters = leg?.meters ?: 0,
                remainingSeconds = leg?.seconds ?: 0,
                totalMeters = leg?.meters ?: 0,
            )
        }
    }

    private fun onArrived() {
        trip = null
        navigator?.let { release(it) }
        _state.update {
            it.copy(status = GuidanceStatus.ARRIVED, maneuver = null, remainingMeters = 0, remainingSeconds = 0)
        }
        arrivalReset?.cancel()
        arrivalReset = scope.launch {
            delay(ARRIVED_VISIBLE_MS)
            if (_state.value.status == GuidanceStatus.ARRIVED) _state.update { NavUiState(muted = it.muted) }
        }
    }

    private fun release(nav: Navigator) {
        nav.stopGuidance()
        nav.clearDestinations()
        nav.unregisterServiceForNavUpdates()
    }

    private fun fail(error: NavError, detail: String? = null) {
        _state.update { NavUiState(muted = it.muted, error = error, errorDetail = detail) }
    }

    private fun errorFor(status: Navigator.RouteStatus?): NavError = when (status) {
        Navigator.RouteStatus.NO_ROUTE_FOUND, Navigator.RouteStatus.WAYPOINT_ERROR,
        Navigator.RouteStatus.DUPLICATE_WAYPOINTS_ERROR -> NavError.NO_ROUTE
        Navigator.RouteStatus.NETWORK_ERROR -> NavError.NETWORK
        Navigator.RouteStatus.LOCATION_DISABLED, Navigator.RouteStatus.LOCATION_UNKNOWN -> NavError.LOCATION_PERMISSION
        Navigator.RouteStatus.QUOTA_CHECK_FAILED -> NavError.NOT_AUTHORIZED
        else -> NavError.UNKNOWN
    }

    private fun audioMode(muted: Boolean): Int =
        if (muted) Navigator.AudioGuidance.SILENT else Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE

    /** Runs [block] with the ready Navigator, initialising it (and the terms dialog) once. */
    private fun withNavigator(activity: Activity, block: (Navigator?) -> Unit) {
        navigator?.let { block(it); return }
        pendingReady += block
        if (initializing) return
        initializing = true
        if (NavigationApi.areTermsAccepted(app)) {
            fetchNavigator(activity)
        } else {
            startInitTimeout()
            NavigationApi.showTermsAndConditionsDialog(activity, app.getString(R.string.app_name)) { accepted ->
                if (!initializing) return@showTermsAndConditionsDialog
                if (accepted) {
                    fetchNavigator(activity)
                } else {
                    _lastInit.value = "failed: TERMS_DECLINED"
                    finishInit(null, NavError.TERMS_DECLINED, "Terms and conditions dialog was declined")
                }
            }
        }
    }

    /** (Re)starts the init watchdog; it covers the terms dialog as well as the Navigator fetch. */
    private fun startInitTimeout() {
        initTimeout?.cancel()
        initTimeout = scope.launch {
            delay(INIT_TIMEOUT_MS)
            if (!initializing) return@launch
            Log.e(TAG, "Route timeout (stage=init)")
            _lastInit.value = "timeout after ${INIT_TIMEOUT_MS / MS_PER_SECOND} s"
            finishInit(null, NavError.ROUTE_TIMEOUT, "stage=init, no answer after ${INIT_TIMEOUT_MS / MS_PER_SECOND} s")
        }
    }

    private fun fetchNavigator(activity: Activity) {
        Log.i(TAG, "Navigator init requested")
        initRequestedAt = SystemClock.elapsedRealtime()
        startInitTimeout()
        NavigationApi.getNavigator(
            activity,
            object : NavigationApi.NavigatorListener {
                override fun onNavigatorReady(navigator: Navigator) {
                    val elapsed = SystemClock.elapsedRealtime() - initRequestedAt
                    Log.i(TAG, "Navigator ready")
                    _lastInit.value = "ready ($elapsed ms)"
                    // The Navigator is a singleton and this callback can fire again after a retry: register once.
                    navigator.removeArrivalListener(arrivalListener)
                    navigator.addArrivalListener(arrivalListener)
                    finishInit(navigator, null, null)
                }

                override fun onError(errorCode: Int) {
                    Log.e(TAG, "Navigator init failed: ${errorName(errorCode)}")
                    _lastInit.value = "failed: ${errorName(errorCode)}"
                    finishInit(null, initError(errorCode), "NavigationApi error ${errorName(errorCode)}")
                }
            },
        )
    }

    private fun finishInit(ready: Navigator?, error: NavError?, detail: String?) {
        initTimeout?.cancel()
        navigator = ready
        initializing = false
        if (error != null) _state.update { it.copy(error = error, errorDetail = detail) }
        val callbacks = pendingReady.toList()
        pendingReady.clear()
        callbacks.forEach { it(ready) }
    }

    private fun initError(code: Int): NavError = when (code) {
        NavigationApi.ErrorCode.NOT_AUTHORIZED -> NavError.NOT_AUTHORIZED
        NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> NavError.TERMS_DECLINED
        NavigationApi.ErrorCode.NETWORK_ERROR -> NavError.NETWORK
        NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> NavError.LOCATION_PERMISSION
        else -> NavError.UNKNOWN
    }

    private fun errorName(code: Int): String = when (code) {
        NavigationApi.ErrorCode.NOT_AUTHORIZED -> "NOT_AUTHORIZED"
        NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "TERMS_NOT_ACCEPTED"
        NavigationApi.ErrorCode.NETWORK_ERROR -> "NETWORK_ERROR"
        NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "LOCATION_PERMISSION_MISSING"
        else -> "code $code"
    }

    companion object {
        private const val TAG = "NimiNav"
        private const val ARRIVED_VISIBLE_MS = 8_000L
        private const val INIT_TIMEOUT_MS = 20_000L
        private const val ROUTE_TIMEOUT_MS = 30_000L
        private const val MS_PER_SECOND = 1_000L
        private const val INIT_NONE = "not requested"

        /** `ConnectionResult` code for the device's Google Play services; `SUCCESS` when usable. */
        fun playServicesStatus(context: Context): Int =
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)

        /** Installed Play services version code, or null when the package is missing or hidden. */
        fun playServicesVersion(context: Context): Long? = try {
            context.packageManager.getPackageInfo(GoogleApiAvailability.GOOGLE_PLAY_SERVICES_PACKAGE, 0).longVersionCode
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        /** Readable Play services availability, e.g. `SUCCESS (v254712034)` or `SERVICE_MISSING`. */
        fun playServicesSummary(context: Context): String {
            val code = playServicesStatus(context)
            val name = GoogleApiAvailability.getInstance().getErrorString(code)
            val version = playServicesVersion(context)?.let { " (v$it)" }.orEmpty()
            return "$name$version"
        }
    }
}
