package com.antigravity.nimilauncher.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Location layer with four cooperating sources and one best-position output.
 *
 * Sources, strongest first: (1) GPS provider, (2) Google Play Services fused provider
 * (when available), (3) platform network provider (Wi-Fi / cell), (4) IP geolocation over HTTPS.
 * [locationUpdates] always emits the freshest position of the highest-ranked source that is
 * still fresh, falling back to older samples rather than to nothing.
 */
class LocationRepository(private val context: Context) {

    private val locationManager: LocationManager? =
        context.getSystemService(LocationManager::class.java)
    private val connectivity: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)
    private val ipGeolocator = IpGeolocator()

    /** True when precise location was granted. */
    fun hasFinePermission(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)

    /** True when precise or approximate location was granted. */
    fun hasAnyPermission(): Boolean =
        hasFinePermission() || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Streams the best known position. Platform and fused providers are only registered when a
     * location permission is held; the IP fallback runs regardless so weather and maps still work.
     * Collect it for as long as positions are needed; listeners are removed on cancellation.
     */
    fun locationUpdates(): Flow<LocationState> = channelFlow {
        val permission = hasAnyPermission()
        val candidates = MutableStateFlow<Map<LocationSource, DeviceLocation>>(emptyMap())
        val deriver = SpeedDeriver()
        val offer: (DeviceLocation) -> Unit = { raw ->
            val sample = deriver.fill(raw)
            candidates.update { current ->
                if (supersedes(current[sample.source], sample)) current + (sample.source to sample) else current
            }
        }
        val cleanups = mutableListOf<() -> Unit>()
        if (permission) {
            cleanups += registerPlatformProviders(offer)
            cleanups += registerFused(offer)
        }
        launch { runIpFallback(candidates, offer, permission) }
        launch {
            combine(candidates, ticker()) { samples, _ ->
                LocationState(permission, pickBest(samples))
            }.distinctUntilChanged().collect { send(it) }
        }
        awaitClose { cleanups.forEach { it() } }
    }

    @SuppressLint("MissingPermission")
    private fun registerPlatformProviders(offer: (DeviceLocation) -> Unit): () -> Unit {
        val manager = locationManager ?: return { }
        val registered = mutableListOf<LocationListener>()
        val fine = hasFinePermission()

        fun register(provider: String, source: LocationSource, intervalMs: Long) {
            if (!manager.allProviders.contains(provider)) return
            if (provider == LocationManager.GPS_PROVIDER && !fine) return
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = offer(location.toDevice(source))
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit

                @Suppress("OVERRIDE_DEPRECATION")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                manager.requestLocationUpdates(provider, intervalMs, 0f, listener, Looper.getMainLooper())
                registered += listener
                manager.getLastKnownLocation(provider)?.let { offer(it.toDevice(source)) }
            } catch (_: SecurityException) {
                // Permission revoked between the check and the request: stay on the other sources.
            } catch (_: IllegalArgumentException) {
                // Provider disappeared; nothing to register.
            }
        }

        register(LocationManager.GPS_PROVIDER, LocationSource.GPS, GPS_INTERVAL_MS)
        register(LocationManager.NETWORK_PROVIDER, LocationSource.NETWORK, NETWORK_INTERVAL_MS)
        return { registered.forEach { manager.removeUpdates(it) } }
    }

    @SuppressLint("MissingPermission")
    private fun registerFused(offer: (DeviceLocation) -> Unit): () -> Unit {
        val availability = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (availability != ConnectionResult.SUCCESS) return { }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, GPS_INTERVAL_MS)
            .setMinUpdateIntervalMillis(FUSED_MIN_INTERVAL_MS)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { location ->
                    val accurate = location.hasAccuracy() && location.accuracy <= FUSED_GPS_CLASS_ACCURACY_M
                    offer(location.toDevice(if (accurate) LocationSource.FUSED else LocationSource.NETWORK))
                }
            }
        }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            return { }
        }
        return { client.removeLocationUpdates(callback) }
    }

    /**
     * Keeps an IP-derived position available: queried right after every default-network change
     * (new Wi-Fi, hotspot or SIM) and, when no better fix exists after [IP_WAIT_MS] (or providers
     * are unusable), periodically while online.
     */
    private suspend fun runIpFallback(
        candidates: MutableStateFlow<Map<LocationSource, DeviceLocation>>,
        offer: (DeviceLocation) -> Unit,
        permission: Boolean,
    ) = coroutineScope {
        var lastAttemptMs = Long.MIN_VALUE / 2
        var lastSuccessMs = Long.MIN_VALUE / 2

        suspend fun query(forced: Boolean) {
            val now = SystemClock.elapsedRealtime()
            val throttled = now - lastAttemptMs < IP_RETRY_MS || now - lastSuccessMs < IP_REFRESH_MS
            if (!forced && throttled) return
            lastAttemptMs = now
            ipGeolocator.locate()?.let { position ->
                lastSuccessMs = SystemClock.elapsedRealtime()
                offer(
                    DeviceLocation(
                        lat = position.lat,
                        lon = position.lon,
                        accuracyM = IP_ACCURACY_M,
                        speedMps = null,
                        bearing = null,
                        source = LocationSource.IP,
                        elapsedMs = lastSuccessMs,
                    ),
                )
            }
        }

        launch {
            networkChanges().collectLatest {
                delay(NETWORK_SETTLE_MS)
                if (!hasFreshRealFix(candidates.value)) query(forced = true)
            }
        }
        launch {
            while (true) {
                if (isOnline()) {
                    if (permission && hasUsableProvider()) delay(IP_WAIT_MS)
                    if (!hasFreshRealFix(candidates.value)) query(forced = false)
                }
                delay(IP_POLL_MS)
            }
        }
    }

    private fun hasUsableProvider(): Boolean {
        val manager = locationManager ?: return false
        return try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: SecurityException) {
            false
        }
    }

    private fun isOnline(): Boolean {
        val manager = connectivity ?: return false
        val caps = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) } ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Emits each time the default network changes (also once on registration when online). */
    private fun networkChanges(): Flow<Unit> {
        val manager = connectivity ?: return flowOf()
        return callbackFlow {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(Unit)
                }
            }
            manager.registerDefaultNetworkCallback(callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }
    }

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(REEVALUATE_MS)
        }
    }

    private fun hasFreshRealFix(samples: Map<LocationSource, DeviceLocation>): Boolean {
        val now = SystemClock.elapsedRealtime()
        return samples.values.any { it.source != LocationSource.IP && now - it.elapsedMs <= freshnessMs(it.source) }
    }

    /**
     * Picks the highest-ranked fresh sample (ties broken by accuracy); when nothing is fresh,
     * the most recent sample that has not expired, stripped of speed and bearing (they are stale); otherwise null.
     */
    private fun pickBest(samples: Map<LocationSource, DeviceLocation>): DeviceLocation? {
        val now = SystemClock.elapsedRealtime()
        val fresh = samples.values.filter { now - it.elapsedMs <= freshnessMs(it.source) }
        if (fresh.isNotEmpty()) {
            return fresh.maxWithOrNull(
                compareBy<DeviceLocation> { it.source.priority }
                    .thenByDescending { it.accuracyM ?: Float.MAX_VALUE },
            )
        }
        return samples.values
            .filter { now - it.elapsedMs <= EXPIRY_MS }
            .maxByOrNull { it.elapsedMs }
            ?.copy(speedMps = null, bearing = null)
    }

    /**
     * True when [sample] should replace [old] for its source: it is newer, or clearly more accurate and
     * only a few seconds older (providers can deliver a cached fix out of order).
     */
    private fun supersedes(old: DeviceLocation?, sample: DeviceLocation): Boolean {
        if (old == null || sample.elapsedMs >= old.elapsedMs) return true
        val oldAccuracy = old.accuracyM ?: return false
        val newAccuracy = sample.accuracyM ?: return false
        return old.elapsedMs - sample.elapsedMs <= OUT_OF_ORDER_WINDOW_MS && newAccuracy <= oldAccuracy * CLEARLY_BETTER_RATIO
    }

    private fun freshnessMs(source: LocationSource): Long = when (source) {
        LocationSource.GPS, LocationSource.FUSED -> GPS_FRESH_MS
        LocationSource.NETWORK -> NETWORK_FRESH_MS
        LocationSource.IP -> IP_FRESH_MS
    }

    /**
     * Streams the device azimuth in degrees [0, 360) from the rotation-vector sensor,
     * assuming an upright (dashboard-mounted) screen. Emits null when the hardware has no such sensor.
     */
    fun compassHeading(): Flow<Float?> {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: return flowOf(null)
        return callbackFlow {
            val rotation = FloatArray(9)
            val remapped = FloatArray(9)
            val orientation = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    SensorManager.remapCoordinateSystem(
                        rotation, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped,
                    )
                    SensorManager.getOrientation(remapped, orientation)
                    val degrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
                    trySend((degrees + 360f) % 360f)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, sensor, SENSOR_PERIOD_US)
            awaitClose { sensorManager.unregisterListener(listener) }
        }
    }

    /** Maps a platform location, exposing speed/bearing only for GPS-class sources. */
    private fun Location.toDevice(source: LocationSource): DeviceLocation {
        val gpsClass = source == LocationSource.GPS || source == LocationSource.FUSED
        val speed = if (gpsClass && hasSpeed()) speed else null
        return DeviceLocation(
            lat = latitude,
            lon = longitude,
            accuracyM = if (hasAccuracy()) accuracy else null,
            speedMps = speed,
            bearing = if (gpsClass && hasBearing()) bearing else null,
            source = source,
            elapsedMs = elapsedRealtimeNanos / NANOS_PER_MS,
        )
    }

    private companion object {
        const val GPS_INTERVAL_MS = 1000L
        const val NETWORK_INTERVAL_MS = 5000L
        const val FUSED_MIN_INTERVAL_MS = 500L
        const val FUSED_GPS_CLASS_ACCURACY_M = 50f
        const val GPS_FRESH_MS = 10_000L
        const val NETWORK_FRESH_MS = 90_000L
        const val IP_FRESH_MS = 15 * 60_000L
        const val EXPIRY_MS = 30 * 60_000L
        const val OUT_OF_ORDER_WINDOW_MS = 5000L
        const val CLEARLY_BETTER_RATIO = 0.5f
        const val REEVALUATE_MS = 2000L
        const val IP_WAIT_MS = 15_000L
        const val IP_POLL_MS = 30_000L
        const val IP_RETRY_MS = 60_000L
        const val IP_REFRESH_MS = 5 * 60_000L
        const val IP_ACCURACY_M = 5000f
        const val NETWORK_SETTLE_MS = 2000L
        const val SENSOR_PERIOD_US = 200_000
        const val NANOS_PER_MS = 1_000_000L
    }
}
