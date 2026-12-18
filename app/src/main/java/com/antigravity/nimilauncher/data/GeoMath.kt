package com.antigravity.nimilauncher.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Signature of a distance function: (lat1, lon1, lat2, lon2) in degrees to metres. */
typealias DistanceFunction = (Double, Double, Double, Double) -> Float

/** Pure-Kotlin geodesy helpers with no Android dependency, so they run on the plain JVM. */
object GeoMath {

    /** IUGG mean Earth radius in metres. */
    private const val EARTH_RADIUS_M = 6_371_008.8

    /**
     * Great-circle (haversine) distance in metres between two WGS84 coordinates in degrees.
     *
     * Numeric note: this treats the Earth as a sphere, while `android.location.Location.distanceBetween`
     * uses the WGS84 ellipsoid. The two differ by at most about 0.5% (roughly 5 m per km), well below
     * GPS error, so speed derivation and trip distance are equivalent for this app's purposes.
     */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return (2 * EARTH_RADIUS_M * asin(sqrt(a.coerceIn(0.0, 1.0)))).toFloat()
    }
}
