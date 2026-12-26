package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.data.DeviceLocation
import com.antigravity.nimilauncher.data.LocationSource
import java.net.URLEncoder
import java.util.Locale

/** Deep links handed to the external map apps. Coordinates always use a decimal point. */
object NavLinks {
    /** Organic Maps package names in order of preference: Play Store, then the website APK. */
    val ORGANIC_MAPS_PACKAGES = listOf("app.organicmaps", "app.organicmaps.web")

    private const val MAX_FIX_AGE_MS = 2 * 60 * 1000L
    private const val MAX_FIX_ACCURACY_M = 200f

    /**
     * The position usable as a route start: a recent, reasonably accurate satellite or network fix.
     * IP positions are city-level and never used.
     */
    fun routeStart(fix: DeviceLocation?, nowElapsedMs: Long): DeviceLocation? = fix?.takeIf {
        it.source != LocationSource.IP &&
            nowElapsedMs - it.elapsedMs <= MAX_FIX_AGE_MS &&
            (it.accuracyM ?: Float.MAX_VALUE) <= MAX_FIX_ACCURACY_M
    }

    /**
     * Organic Maps link for [stop]. With a [start] it plans a driving route (`om://route`, whose
     * parameter order is fixed); without one it shows the place (`om://map`).
     */
    fun organicMaps(stop: TravelStop, start: DeviceLocation?, startName: String): String {
        val destination = coordinates(stop.lat, stop.lon)
        val name = encode(stop.name)
        return if (start == null) {
            "om://map?v=1&ll=$destination&n=$name&appname=Nimi"
        } else {
            "om://route?sll=${coordinates(start.lat, start.lon)}&saddr=${encode(startName)}" +
                "&dll=$destination&daddr=$name&type=vehicle"
        }
    }

    /** Google Maps turn-by-turn link. */
    fun googleNavigation(stop: TravelStop): String = "google.navigation:q=${coordinates(stop.lat, stop.lon)}"

    /** "lat,lon" with six decimals, independent of the device language. */
    fun coordinates(lat: Double, lon: Double): String = String.format(Locale.ROOT, "%.6f,%.6f", lat, lon)

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
