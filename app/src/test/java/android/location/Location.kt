package android.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Test-only stand-in for the Android framework `Location` class, which is not available on the
 * plain JVM. Only the static `distanceBetween` used by the production code is provided, implemented
 * with the haversine formula (within about 0.5% of the WGS84 result the framework returns).
 */
class Location {
    companion object {
        private const val EARTH_RADIUS_M = 6_371_000.0

        @JvmStatic
        fun distanceBetween(
            startLatitude: Double,
            startLongitude: Double,
            endLatitude: Double,
            endLongitude: Double,
            results: FloatArray,
        ) {
            val dLat = Math.toRadians(endLatitude - startLatitude)
            val dLon = Math.toRadians(endLongitude - startLongitude)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(startLatitude)) * cos(Math.toRadians(endLatitude)) * sin(dLon / 2).pow(2)
            results[0] = (2 * EARTH_RADIUS_M * asin(sqrt(a))).toFloat()
        }
    }
}
