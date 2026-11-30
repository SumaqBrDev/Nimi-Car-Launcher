package com.antigravity.nimilauncher.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

/** Reverse geocodes coordinates into a short city name using the platform [Geocoder]. */
class CityRepository(private val context: Context) {

    /**
     * Returns the locality (or the best available area name) for the coordinates, or null when
     * no geocoder backend exists, the device is offline, or nothing was found.
     */
    @Suppress("DEPRECATION")
    suspend fun cityFor(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            val addresses: List<Address>? = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
            val address = addresses?.firstOrNull() ?: return@withContext null
            address.locality ?: address.subAdminArea ?: address.adminArea
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
