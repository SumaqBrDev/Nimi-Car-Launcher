package com.antigravity.nimilauncher.data

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Offline solar position helper used for sunrise/sunset based theming. */
object SunCalc {

    private const val SUNRISE_ELEVATION_DEG = -0.833
    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val UNIX_EPOCH_JULIAN_DAY = 2_440_587.5
    private const val J2000 = 2_451_545.0

    /**
     * Returns true when the sun is above the horizon at the given position and time.
     * Uses a low-precision solar position algorithm, accurate to about a minute.
     */
    fun isDaytime(lat: Double, lon: Double, timeMillis: Long): Boolean =
        solarElevationDeg(lat, lon, timeMillis) > SUNRISE_ELEVATION_DEG

    private fun solarElevationDeg(lat: Double, lon: Double, timeMillis: Long): Double {
        val days = timeMillis / MILLIS_PER_DAY + UNIX_EPOCH_JULIAN_DAY - J2000
        val meanLongitude = (280.460 + 0.9856474 * days).mod(360.0)
        val meanAnomaly = Math.toRadians((357.528 + 0.9856003 * days).mod(360.0))
        val eclipticLongitude = Math.toRadians(
            meanLongitude + 1.915 * sin(meanAnomaly) + 0.020 * sin(2 * meanAnomaly),
        )
        val obliquity = Math.toRadians(23.439 - 0.0000004 * days)
        val rightAscension = atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude))
        val declination = asin(sin(obliquity) * sin(eclipticLongitude))
        val gmstHours = (18.697374558 + 24.06570982441908 * days).mod(24.0)
        val localSiderealRad = Math.toRadians((gmstHours * 15.0 + lon).mod(360.0))
        val hourAngle = localSiderealRad - rightAscension
        val latRad = Math.toRadians(lat)
        val sinElevation = sin(latRad) * sin(declination) +
            cos(latRad) * cos(declination) * cos(hourAngle)
        return Math.toDegrees(asin(sinElevation.coerceIn(-1.0, 1.0)))
    }
}
