package com.antigravity.nimilauncher.ui.screens.nav

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.LocationSource
import com.antigravity.nimilauncher.navigation.Destination
import com.antigravity.nimilauncher.navigation.GuidanceStatus
import com.antigravity.nimilauncher.navigation.MapHost
import com.antigravity.nimilauncher.navigation.NavError
import com.antigravity.nimilauncher.navigation.PlaceResult
import com.antigravity.nimilauncher.navigation.RouteOptions
import com.antigravity.nimilauncher.ui.DashboardViewModel
import com.antigravity.nimilauncher.ui.LauncherViewModel
import com.antigravity.nimilauncher.ui.MapNavViewModel
import com.antigravity.nimilauncher.ui.NavigationRequest
import com.antigravity.nimilauncher.ui.PanelKind
import com.antigravity.nimilauncher.ui.Screen
import com.antigravity.nimilauncher.ui.TravelPlansViewModel
import com.antigravity.nimilauncher.ui.screens.plans.SaveTripDialog
import com.antigravity.nimilauncher.ui.components.AutoTextField
import com.antigravity.nimilauncher.ui.components.PanelRadius
import com.antigravity.nimilauncher.ui.components.PrimaryButton
import com.antigravity.nimilauncher.ui.isGranted
import com.antigravity.nimilauncher.ui.navigateTo
import com.antigravity.nimilauncher.ui.openLocationSettings
import com.antigravity.nimilauncher.ui.theme.Auto
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.delay

private val MapBackdrop = Color(0xFF1B1C1F)
private val BannerMaxWidth = 560.dp
private val SideReserve = 100.dp
private const val TAG = "NimiNav"
private const val MESSAGE_VISIBLE_MS = 5_000L
private const val ERROR_VISIBLE_MS = 15_000L
private const val MAP_LOAD_TIMEOUT_MS = 20_000L
private const val DIAGNOSTICS_LINES = 14
private const val ZOOM_GPS = 16f
private const val ZOOM_NETWORK = 14f
private const val ZOOM_IP = 10f
private const val IP_HALO_RADIUS_M = 3_000.0

/**
 * The in-app map: dark Google map with search, nearby-place results, turn-by-turn banner, speed
 * badge, round controls and the trip bar. Only one instance should be composed at a time; the
 * underlying [MapHost] holds the single NavigationView and re-parents it on demand.
 *
 * [handleRequests] must be true only for the instance currently visible to the user so a
 * dashboard [NavigationRequest] is consumed exactly once.
 */
@Composable
fun MapNavigationContent(
    launcher: LauncherViewModel,
    dashboard: DashboardViewModel,
    modifier: Modifier = Modifier,
    handleRequests: Boolean = true,
    mapVm: MapNavViewModel = viewModel(),
    onTravelPlans: (() -> Unit)? = null,
    plansVm: TravelPlansViewModel = viewModel(),
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() } ?: return
    val host = remember(activity) { MapHost.obtain(activity) }

    val settings by launcher.settings.collectAsStateWithLifecycle()
    val nav by launcher.navState.collectAsStateWithLifecycle()
    val tick by launcher.tick.collectAsStateWithLifecycle()
    val request by launcher.navigationRequest.collectAsStateWithLifecycle()
    val locationState by dashboard.location.collectAsStateWithLifecycle()
    val panel by mapVm.panel.collectAsStateWithLifecycle()
    val query by mapVm.query.collectAsStateWithLifecycle()
    val message by mapVm.message.collectAsStateWithLifecycle()
    val messageDetail by mapVm.messageDetail.collectAsStateWithLifecycle()

    val fix = locationState.location
    val fineGranted = remember(tick, locationState.permission) { context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) }
    val map = host.map
    var pendingDestinations by remember { mutableStateOf<List<Destination>?>(null) }
    var saving by remember { mutableStateOf<Destination?>(null) }
    val plans by plansVm.state.collectAsStateWithLifecycle()
    var lastDestinationName by remember { mutableStateOf("") }
    var centeredWith by remember { mutableStateOf<LocationSource?>(null) }

    val routeOptions = RouteOptions(settings.avoidTolls, settings.avoidHighways)
    val startTrip: (List<Destination>) -> Unit = { destinations ->
        // Only map searches can be handed to an external app by name.
        lastDestinationName = destinations.singleOrNull()?.takeIf { it.stops.isEmpty() }?.name.orEmpty()
        // A saved trip opens with its whole route in view.
        host.openWithOverview = destinations.any { it.stops.isNotEmpty() }
        mapVm.closePanel()
        host.clearMarkers()
        launcher.navigation.start(activity, destinations, routeOptions)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        dashboard.refresh()
        launcher.onResume()
        val pending = pendingDestinations
        pendingDestinations = null
        if (pending != null && context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) startTrip(pending)
    }
    val requestFineLocation = {
        permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val beginRoute: (List<Destination>) -> Unit = { destinations ->
        if (fineGranted) {
            startTrip(destinations)
        } else {
            pendingDestinations = destinations
            requestFineLocation()
        }
    }
    val begin: (Destination) -> Unit = { destination -> beginRoute(listOf(destination)) }
    val pick: (PlaceResult) -> Unit = { place -> mapVm.pick(place, onReady = begin) }

    LaunchedEffect(fix?.lat, fix?.lon) { mapVm.updateLocation(fix?.lat, fix?.lon) }
    val guidanceUi = nav.status == GuidanceStatus.GUIDING || nav.status == GuidanceStatus.REROUTING
    LaunchedEffect(map, guidanceUi) { host.setGuidanceUi(guidanceUi) }
    // Before the first instruction the SDK is still moving the camera to the vehicle and undoes the overview.
    val instructed = guidanceUi && nav.maneuver != null
    LaunchedEffect(map, instructed) {
        if (map != null && instructed && host.openWithOverview) {
            host.openWithOverview = false
            host.showRouteOverview(launcher.navigation.multiStopPath())
        }
    }
    // The host is shared, so every composed map applies its own value, including zero.
    var tripBarHeightPx by remember { mutableIntStateOf(0) }
    val bottomPaddingPx = if (guidanceUi) tripBarHeightPx else 0
    LaunchedEffect(map, bottomPaddingPx) { host.setBottomPadding(bottomPaddingPx) }
    val darkTheme = Auto.colors.isDark
    LaunchedEffect(map, darkTheme) { host.setDarkMode(darkTheme) }
    LaunchedEffect(map, settings.showTraffic) { host.setTraffic(settings.showTraffic) }
    LaunchedEffect(map, guidanceUi, settings.showSpeedLimit) { host.setSpeedLimitVisible(settings.showSpeedLimit) }
    LaunchedEffect(map, fineGranted) { host.setMyLocation(fineGranted) }
    LaunchedEffect(map, fineGranted, fix?.lat, fix?.lon) {
        val position = if (!fineGranted && fix != null) LatLng(fix.lat, fix.lon) else null
        host.setFallbackPosition(position, fix?.accuracyM?.toDouble() ?: IP_HALO_RADIUS_M)
    }
    LaunchedEffect(map, fix?.lat, fix?.lon, nav.active, host.userMoved) {
        val current = fix ?: return@LaunchedEffect
        if (map == null || nav.active || host.userMoved) return@LaunchedEffect
        val zoom = if (centeredWith == current.source) null else zoomFor(current.source)
        host.moveTo(current.lat, current.lon, zoom, animate = centeredWith != null)
        centeredWith = current.source
    }
    LaunchedEffect(map, panel) {
        val places = panel.items.takeIf { panel.kind == PanelKind.CATEGORY }.orEmpty()
        host.onMarkerClick { tag -> (tag as? PlaceResult)?.let(pick) }
        val points = places.mapNotNull { place ->
            val lat = place.lat
            val lon = place.lon
            if (lat != null && lon != null) LatLng(lat, lon) to place else null
        }
        if (points.isEmpty()) host.clearMarkers() else host.showMarkers(points, fix?.let { LatLng(it.lat, it.lon) })
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(if (messageDetail != null) ERROR_VISIBLE_MS else MESSAGE_VISIBLE_MS)
            mapVm.clearMessage()
        }
    }
    LaunchedEffect(fineGranted) {
        if (fineGranted) launcher.navigation.prepare(activity)
    }
    var mapLoadTimedOut by remember { mutableStateOf(false) }
    LaunchedEffect(host.mapLoaded) {
        mapLoadTimedOut = false
        if (host.mapLoaded) return@LaunchedEffect
        delay(MAP_LOAD_TIMEOUT_MS)
        if (!host.mapLoaded) {
            Log.e(TAG, "Map did not load in ${MAP_LOAD_TIMEOUT_MS}ms (engine ready: ${host.map != null})")
            mapLoadTimedOut = true
        }
    }
    LaunchedEffect(request, handleRequests) {
        if (!handleRequests) return@LaunchedEffect
        val pending = request ?: return@LaunchedEffect
        launcher.consumeNavigationRequest()
        when (pending) {
            is NavigationRequest.Search -> mapVm.search(pending.query)
            is NavigationRequest.Place -> mapVm.pick(pending.place, pending.typedQuery, begin)
            is NavigationRequest.Route -> beginRoute(pending.destinations)
            is NavigationRequest.Category -> mapVm.showCategory(pending.category)
            NavigationRequest.Home -> startSaved(settings.homeAddress, R.string.nav_set_home, mapVm, begin)
            NavigationRequest.Work -> startSaved(settings.workAddress, R.string.nav_set_work, mapVm, begin)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(PanelRadius))
            .background(MapBackdrop),
    ) {
        AndroidView(factory = { host.detach() }, modifier = Modifier.fillMaxSize())

        val availableHeight = maxHeight
        val overlayWidth = Modifier.widthIn(max = BannerMaxWidth).padding(end = SideReserve)
        val showBanner = nav.status != GuidanceStatus.IDLE

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .then(overlayWidth),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showBanner) {
                ManeuverBanner(
                    state = nav,
                    distanceUnit = settings.distanceUnit,
                    onDismissArrival = launcher.navigation::dismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (guidanceUi) {
                    nav.maneuver?.lanes?.takeIf { it.isNotEmpty() }?.let { lanes -> LaneStrip(lanes) }
                }
                // Stops of a plan route are already saved.
                nav.destination?.takeIf { nav.active && it.stops.isEmpty() }?.let { destination ->
                    PrimaryButton(
                        text = stringResource(R.string.plans_save_trip),
                        onClick = { saving = destination },
                        icon = Icons.Rounded.BookmarkAdd,
                    )
                }
            } else {
                AutoTextField(
                    value = query,
                    onValueChange = mapVm::onQueryChange,
                    placeholder = stringResource(R.string.enter_destination),
                    leadingIcon = Icons.Rounded.Search,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { mapVm.search(query) }),
                )
                if (onTravelPlans != null && panel.kind == PanelKind.NONE && !nav.active) {
                    PrimaryButton(
                        text = stringResource(R.string.plans_title),
                        onClick = onTravelPlans,
                        icon = Icons.Rounded.Route,
                    )
                }
                if (panel.kind != PanelKind.NONE) {
                    PlaceList(
                        panel = panel,
                        distanceUnit = settings.distanceUnit,
                        onPick = pick,
                        onClose = {
                            mapVm.closePanel()
                            host.clearMarkers()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = availableHeight - 120.dp),
                    )
                }
            }
            if (mapLoadTimedOut && !host.mapLoaded) {
                MapMessage(
                    text = stringResource(
                        R.string.nav_error_map_not_loaded,
                        stringResource(if (host.map == null) R.string.nav_map_state_engine else R.string.nav_map_state_tiles),
                    ),
                    onDismiss = { mapLoadTimedOut = false },
                    modifier = Modifier.fillMaxWidth(),
                    actionLabel = stringResource(R.string.nav_open_external).takeIf { lastDestinationName.isNotBlank() },
                    onAction = { context.navigateTo(lastDestinationName, settings.navApp) },
                )
            }
            nav.error?.let { error ->
                val diagnostics = if (error == NavError.ROUTE_TIMEOUT || error == NavError.PLAY_SERVICES) {
                    navDiagnosticsText(launcher.navigation, fix, tick)
                } else {
                    null
                }
                MapMessage(
                    text = withDetail(withDetail(stringResource(errorText(error)), nav.errorDetail), diagnostics),
                    onDismiss = launcher.navigation::dismiss,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = if (diagnostics != null) DIAGNOSTICS_LINES else 3,
                    extraActions = if (diagnostics != null) {
                        listOf(
                            stringResource(R.string.nav_open_location_settings) to { context.openLocationSettings() },
                            stringResource(R.string.settings_cat_workarounds) to {
                                launcher.navigation.dismiss()
                                launcher.showWorkarounds()
                            },
                        )
                    } else {
                        emptyList()
                    },
                    actionLabel = stringResource(R.string.nav_open_external).takeIf { lastDestinationName.isNotBlank() },
                    onAction = {
                        context.navigateTo(lastDestinationName, settings.navApp)
                        launcher.navigation.dismiss()
                    },
                )
            }
            message?.let { resId ->
                MapMessage(
                    text = withDetail(stringResource(resId), messageDetail),
                    onDismiss = mapVm::clearMessage,
                    modifier = Modifier.fillMaxWidth(),
                    actionLabel = stringResource(R.string.nav_open_settings).takeIf { resId.isAddressPrompt() },
                    onAction = { launcher.navigate(Screen.SETTINGS) },
                )
            }
        }

        SpeedBadge(
            speedMps = fix?.speedMps,
            unit = settings.speedUnit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        )

        MapControls(
            guiding = nav.active,
            muted = nav.muted,
            recenterHighlighted = host.userMoved || host.overview,
            onRecenter = {
                centeredWith = null
                host.recenter(nav.active, fix?.lat, fix?.lon)
            },
            onOverview = { host.showRouteOverview(launcher.navigation.multiStopPath()) },
            onToggleMute = { launcher.navigation.setMuted(!nav.muted) },
            onStop = {
                launcher.navigation.stop()
                host.clearMarkers()
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        )

        if (guidanceUi) {
            TripBar(
                state = nav,
                distanceUnit = settings.distanceUnit,
                timeFormat = settings.timeFormat,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    // Before the padding, so the measured height includes the bottom margin.
                    .onSizeChanged { tripBarHeightPx = it.height }
                    .padding(start = 12.dp, bottom = 16.dp, end = SideReserve)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            )
        } else if (!fineGranted && nav.status == GuidanceStatus.IDLE && panel.kind == PanelKind.NONE) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 16.dp, end = SideReserve)
                    .widthIn(max = 460.dp),
            ) {
                MapMessage(
                    text = stringResource(R.string.nav_location_needed),
                    onDismiss = {},
                    modifier = Modifier.fillMaxWidth(),
                    actionLabel = stringResource(R.string.nav_grant),
                    onAction = requestFineLocation,
                )
            }
        }
    }

    saving?.let { destination ->
        SaveTripDialog(
            destination = destination,
            plans = plans,
            location = fix,
            distanceUnit = settings.distanceUnit,
            onSave = { change ->
                plansVm.edit(change)
                saving = null
                mapVm.post(R.string.plans_trip_saved)
            },
            onDismiss = { saving = null },
        )
    }
}

/** Geocodes a saved Home/Work address and starts the trip, or prompts to set it in Settings. */
private fun startSaved(
    address: String,
    @StringRes missingMessage: Int,
    mapVm: MapNavViewModel,
    begin: (Destination) -> Unit,
) {
    if (address.isBlank()) mapVm.post(missingMessage) else mapVm.resolveAddress(address, begin)
}

/** Appends the technical [detail] (API status or exception text) under a user-facing message. */
private fun withDetail(text: String, detail: String?): String =
    if (detail.isNullOrBlank()) text else "$text\n$detail"

private fun Int.isAddressPrompt(): Boolean = this == R.string.nav_set_home || this == R.string.nav_set_work

private fun zoomFor(source: LocationSource): Float = when (source) {
    LocationSource.GPS, LocationSource.FUSED -> ZOOM_GPS
    LocationSource.NETWORK -> ZOOM_NETWORK
    LocationSource.IP -> ZOOM_IP
}

@StringRes
private fun errorText(error: NavError): Int = when (error) {
    NavError.TERMS_DECLINED -> R.string.nav_error_terms
    NavError.NOT_AUTHORIZED -> R.string.nav_error_key_rejected
    NavError.NETWORK -> R.string.nav_error_network
    NavError.LOCATION_PERMISSION -> R.string.nav_error_location_permission
    NavError.NO_ROUTE -> R.string.nav_error_no_route
    NavError.ROUTE_TIMEOUT -> R.string.nav_error_route_timeout
    NavError.PLAY_SERVICES -> R.string.nav_error_play_services
    NavError.UNKNOWN -> R.string.nav_error_generic
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
