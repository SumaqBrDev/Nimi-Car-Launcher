package com.antigravity.nimilauncher.data

import kotlin.math.roundToInt

/** Where a position came from, ordered by trust: GPS beats fused, network and IP. */
enum class LocationSource(val priority: Int) {
    GPS(4),
    FUSED(3),
    NETWORK(2),
    IP(1),
}

/**
 * A position sample from any provider.
 *
 * [speedMps] and [bearing] are only populated by GPS-class sources ([LocationSource.GPS],
 * [LocationSource.FUSED]); they are never synthesised from network or IP positions.
 * [elapsedMs] is a monotonic (SystemClock.elapsedRealtime based) timestamp used for freshness.
 */
data class DeviceLocation(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float?,
    val speedMps: Float?,
    val bearing: Float?,
    val source: LocationSource,
    val elapsedMs: Long,
) {
    /** True when the position comes from satellites (directly or through the fused provider). */
    val isGpsClass: Boolean
        get() = source == LocationSource.GPS || source == LocationSource.FUSED
}

/**
 * Current location situation. [permission] false means the user has not granted location
 * access (the IP fallback may still provide a coarse [location]); [location] null means still searching.
 */
data class LocationState(
    val permission: Boolean,
    val location: DeviceLocation? = null,
) {
    /** Speed in metres/second from a GPS-class fix, or null when unknown. */
    val speedMps: Float? get() = location?.speedMps

    /** True when the best position currently comes from satellites. */
    val gpsLocked: Boolean get() = location?.isGpsClass == true
}

private const val MPS_TO_KMH = 3.6f
private const val MPS_TO_MPH = 2.23694f
private const val M_TO_KM = 0.001
private const val M_TO_MI = 0.000621371

/** Converts metres/second to a rounded speed in the requested [unit]. */
fun speedIn(unit: SpeedUnit, mps: Float): Int =
    (mps * if (unit == SpeedUnit.KMH) MPS_TO_KMH else MPS_TO_MPH).roundToInt()

/** Converts metres to kilometres or miles. */
fun distanceIn(unit: DistanceUnit, meters: Double): Double =
    meters * if (unit == DistanceUnit.KM) M_TO_KM else M_TO_MI

/** Converts a Celsius reading to the requested [unit]. */
fun temperatureIn(unit: TemperatureUnit, celsius: Double): Double =
    if (unit == TemperatureUnit.CELSIUS) celsius else celsius * 9.0 / 5.0 + 32.0
