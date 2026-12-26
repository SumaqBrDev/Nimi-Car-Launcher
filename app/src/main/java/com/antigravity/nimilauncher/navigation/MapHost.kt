package com.antigravity.nimilauncher.navigation

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.Circle
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapColorScheme
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.libraries.navigation.ForceNightMode
import com.google.android.libraries.navigation.NavigationView

/**
 * Owns the single [NavigationView] (map plus Navigation SDK rendering) for an activity.
 *
 * Only one instance is ever alive: composables attach the same view to their own container with
 * [detach] and the host forwards the activity lifecycle to it. The SDK's built-in header, ETA card,
 * trip bar, speedometer and recenter button are disabled; the launcher draws its own. The SDK's
 * speed-limit sign is the one built-in overlay kept, toggled with [setSpeedLimitVisible].
 */
class MapHost private constructor(private val activity: ComponentActivity) {

    private val view = NavigationView(
        activity,
        GoogleMapOptions().mapColorScheme(MapColorScheme.DARK).backgroundColor(BACKDROP_COLOR),
    )
    private val markers = mutableListOf<Marker>()
    private var fallbackDot: Marker? = null
    private var fallbackAccuracy: Circle? = null
    private var markerClick: (Any?) -> Unit = {}
    private var destroyed = false
    private var darkMap = true

    /** The map once the SDK has finished loading it; null before that. */
    var map: GoogleMap? by mutableStateOf(null)
        private set

    /** True once the map has rendered its first complete frame of tiles; false while blank or failed. */
    var mapLoaded: Boolean by mutableStateOf(false)
        private set

    /** True after the user dragged the map, so it no longer follows the vehicle. */
    var userMoved: Boolean by mutableStateOf(false)
        private set

    /** True while the whole route is framed instead of following the vehicle. */
    var overview: Boolean by mutableStateOf(false)
        private set

    /** Whether the trip being started should open with its whole route in view. */
    var openWithOverview = false

    private val trimCallbacks = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) = view.onTrimMemory(level)
        override fun onConfigurationChanged(newConfig: Configuration) = view.onConfigurationChanged(newConfig)
        override fun onLowMemory() = view.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> view.onStart()
            Lifecycle.Event.ON_RESUME -> view.onResume()
            Lifecycle.Event.ON_PAUSE -> view.onPause()
            Lifecycle.Event.ON_STOP -> view.onStop()
            Lifecycle.Event.ON_DESTROY -> destroy()
            else -> Unit
        }
    }

    init {
        val registry = activity.savedStateRegistry
        view.onCreate(registry.consumeRestoredStateForKey(STATE_KEY))
        registry.unregisterSavedStateProvider(STATE_KEY)
        registry.registerSavedStateProvider(STATE_KEY) { Bundle().also(view::onSaveInstanceState) }
        activity.registerComponentCallbacks(trimCallbacks)
        view.setForceNightMode(ForceNightMode.FORCE_NIGHT)
        view.setHeaderEnabled(false)
        view.setEtaCardEnabled(false)
        view.setTripProgressBarEnabled(false)
        view.setSpeedometerEnabled(false)
        view.setSpeedLimitIconEnabled(false)
        view.setRecenterButtonEnabled(false)
        view.setReportIncidentButtonEnabled(false)
        view.getMapAsync { googleMap ->
            if (destroyed) return@getMapAsync
            Log.i(TAG, "Map engine ready")
            configure(googleMap)
            map = googleMap
        }
        activity.lifecycle.addObserver(lifecycleObserver)
    }

    /** Removes the view from its current parent so another container can adopt it. */
    fun detach(): NavigationView {
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    /** Switches the SDK's guidance rendering (route line, follow camera) on or off. */
    fun setGuidanceUi(enabled: Boolean) {
        if (map == null) return
        view.setNavigationUiEnabled(enabled)
        if (enabled) userMoved = false else overview = false
    }

    /** Renders the map and guidance UI in night mode when [dark] is true, in day mode otherwise. */
    fun setDarkMode(dark: Boolean) {
        darkMap = dark
        view.setForceNightMode(if (dark) ForceNightMode.FORCE_NIGHT else ForceNightMode.FORCE_DAY)
        map?.mapColorScheme = if (dark) MapColorScheme.DARK else MapColorScheme.LIGHT
    }

    /** Shows or hides the SDK's road speed-limit sign while guiding. */
    fun setSpeedLimitVisible(enabled: Boolean) {
        view.setSpeedLimitIconEnabled(enabled)
    }

    /** Shows or hides the traffic layer. */
    fun setTraffic(enabled: Boolean) {
        map?.isTrafficEnabled = enabled
    }

    /** Keeps the SDK logo and the followed vehicle above a bottom overlay [bottomPx] tall. */
    fun setBottomPadding(bottomPx: Int) {
        map?.setPadding(0, 0, 0, bottomPx)
    }

    /** Enables the SDK's own location puck; requires the fine-location permission. */
    fun setMyLocation(enabled: Boolean) {
        map?.isMyLocationEnabled = enabled
    }

    /** Receives taps on result markers; the argument is the tag given to [showMarkers]. */
    fun onMarkerClick(listener: (Any?) -> Unit) {
        markerClick = listener
    }

    /** Centres the map on a point, zooming only when [zoom] is given. */
    fun moveTo(lat: Double, lon: Double, zoom: Float?, animate: Boolean) {
        val googleMap = map ?: return
        val target = LatLng(lat, lon)
        val update = if (zoom != null) CameraUpdateFactory.newLatLngZoom(target, zoom) else CameraUpdateFactory.newLatLng(target)
        if (animate) googleMap.animateCamera(update) else googleMap.moveCamera(update)
        userMoved = false
    }

    /** Resumes following the vehicle: the SDK follow camera while guiding, else a plain recentre. */
    fun recenter(guiding: Boolean, lat: Double?, lon: Double?) {
        val googleMap = map ?: return
        if (guiding) {
            googleMap.followMyLocation(GoogleMap.CameraPerspective.TILTED)
            userMoved = false
            overview = false
        } else if (lat != null && lon != null) {
            moveTo(lat, lon, null, animate = true)
        }
    }

    /**
     * Frames the whole remaining route while guiding; [recenter] goes back to following the vehicle.
     * The SDK's own overview ends at the next stop, so a route with more of them passes its [path].
     */
    fun showRouteOverview(path: List<LatLng>) {
        val googleMap = map ?: return
        if (path.isEmpty()) {
            view.showRouteOverview()
        } else {
            val bounds = LatLngBounds.builder().apply { path.forEach(::include) }.build()
            try {
                googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, ROUTE_PADDING_PX))
            } catch (_: IllegalStateException) {
                // The map has no size yet or is smaller than the padding.
                view.showRouteOverview()
            }
        }
        overview = true
    }

    /** Draws one marker per place (tagged with the place) and frames them with [origin]. */
    fun showMarkers(places: List<Pair<LatLng, Any>>, origin: LatLng?) {
        val googleMap = map ?: return
        clearMarkers()
        places.forEach { (position, tag) ->
            googleMap.addMarker(MarkerOptions().position(position))?.also {
                it.tag = tag
                markers += it
            }
        }
        val points = places.map { it.first } + listOfNotNull(origin)
        if (points.size < 2) return
        val bounds = LatLngBounds.builder().apply { points.forEach(::include) }.build()
        try {
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, FIT_PADDING_PX))
        } catch (_: IllegalStateException) {
            googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), FALLBACK_ZOOM))
        }
    }

    /** Removes result markers. */
    fun clearMarkers() {
        markers.forEach { it.remove() }
        markers.clear()
    }

    /**
     * Draws a stand-in position dot (with an accuracy halo) for fixes the SDK puck cannot show,
     * such as IP-based locations. Pass null to remove it.
     */
    fun setFallbackPosition(position: LatLng?, accuracyM: Double) {
        val googleMap = map ?: return
        if (position == null) {
            fallbackDot?.remove()
            fallbackAccuracy?.remove()
            fallbackDot = null
            fallbackAccuracy = null
            return
        }
        val dot = fallbackDot
        if (dot == null) {
            fallbackDot = googleMap.addMarker(
                MarkerOptions().position(position).icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)),
            )
            fallbackAccuracy = googleMap.addCircle(
                CircleOptions()
                    .center(position)
                    .radius(accuracyM)
                    .fillColor(HALO_FILL)
                    .strokeColor(HALO_STROKE)
                    .strokeWidth(HALO_STROKE_WIDTH),
            )
        } else {
            dot.position = position
            fallbackAccuracy?.center = position
            fallbackAccuracy?.radius = accuracyM
        }
    }

    private fun configure(googleMap: GoogleMap) {
        googleMap.mapColorScheme = if (darkMap) MapColorScheme.DARK else MapColorScheme.LIGHT
        googleMap.uiSettings.apply {
            isMyLocationButtonEnabled = false
            isZoomControlsEnabled = false
            isCompassEnabled = false
            isMapToolbarEnabled = false
            isIndoorLevelPickerEnabled = false
        }
        googleMap.setOnMapLoadedCallback {
            Log.i(TAG, "Map tiles loaded")
            mapLoaded = true
        }
        googleMap.setOnCameraMoveStartedListener { reason ->
            if (reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE) userMoved = true
        }
        googleMap.setOnMarkerClickListener { marker ->
            markerClick(marker.tag)
            true
        }
    }

    private fun destroy() {
        if (destroyed) return
        destroyed = true
        activity.lifecycle.removeObserver(lifecycleObserver)
        activity.unregisterComponentCallbacks(trimCallbacks)
        activity.savedStateRegistry.unregisterSavedStateProvider(STATE_KEY)
        (view.parent as? ViewGroup)?.removeView(view)
        view.onDestroy()
        map = null
        mapLoaded = false
        if (current === this) current = null
    }

    companion object {
        private const val TAG = "NimiNav"
        private const val STATE_KEY = "nav_map_host"
        private const val BACKDROP_COLOR = 0xFF1B1C1F.toInt()
        private const val FIT_PADDING_PX = 140
        private const val ROUTE_PADDING_PX = 80
        private const val FALLBACK_ZOOM = 13f
        private const val HALO_FILL = 0x332188EE
        private const val HALO_STROKE = 0xAA2188EE.toInt()
        private const val HALO_STROKE_WIDTH = 3f

        private var current: MapHost? = null

        /** Returns the host for [activity], replacing a stale one left by a previous activity. */
        fun obtain(activity: ComponentActivity): MapHost {
            current?.takeIf { it.activity === activity && !it.destroyed }?.let { return it }
            current?.destroy()
            return MapHost(activity).also { current = it }
        }
    }
}
