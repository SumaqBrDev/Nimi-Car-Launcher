package com.antigravity.nimilauncher.navigation

import android.content.Context
import android.location.Location
import android.util.Log
import com.google.android.gms.common.api.CommonStatusCodes
import com.antigravity.nimilauncher.ui.PlaceCategory
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.Task
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.model.PlaceTypes
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.IsOpenRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * A place shown in a result list. [lat]/[lon] are null for autocomplete predictions until
 * [PlacesRepository.resolve] fetches the details.
 */
data class PlaceResult(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double?,
    val lon: Double?,
    val rating: Double? = null,
    val openNow: Boolean? = null,
    val distanceM: Double? = null,
)

/**
 * Thrown when Places cannot be used (no key, quota, network or authorisation failure).
 * [detail] is a short technical description (status code and message) fit for showing on screen.
 */
class PlacesUnavailableException(cause: Throwable? = null) : Exception(cause) {

    /** Human-readable status or exception text describing why Places failed. */
    val detail: String = when (cause) {
        null -> "No Maps API key in this build"
        is ApiException -> {
            val status = CommonStatusCodes.getStatusCodeString(cause.statusCode)
            val message = cause.status.statusMessage?.takeIf { it.isNotBlank() } ?: cause.message.orEmpty()
            "$status (${cause.statusCode}) $message".trim()
        }
        else -> "${cause.javaClass.simpleName}: ${cause.message.orEmpty()}".trim()
    }
}

/**
 * Thin wrapper over Places API (New): autocomplete with session tokens, details, nearby
 * search by category and address geocoding. All calls fail with [PlacesUnavailableException]
 * when the key is missing or the API rejects the request.
 */
class PlacesRepository(context: Context) {

    private val appContext = context.applicationContext

    private val client: PlacesClient? by lazy {
        if (!MapsConfig.hasKey) return@lazy null
        if (!Places.isInitialized()) Places.initializeWithNewPlacesApiEnabled(appContext, MapsConfig.apiKey)
        Places.createClient(appContext)
    }

    /** Starts a new billing session; reuse it for every keystroke until a place is selected. */
    fun newSessionToken(): AutocompleteSessionToken = AutocompleteSessionToken.newInstance()

    /** Suggestions for [query], biased to [near] when known. */
    suspend fun autocomplete(query: String, token: AutocompleteSessionToken, near: LatLng?): List<PlaceResult> =
        call {
            val request = FindAutocompletePredictionsRequest.builder()
                .setQuery(query)
                .setSessionToken(token)
                .apply {
                    if (near != null) {
                        setOrigin(near)
                        setLocationBias(CircularBounds.newInstance(near, BIAS_RADIUS_M))
                    }
                }
                .build()
            requireClient().findAutocompletePredictions(request).await().autocompletePredictions.map {
                PlaceResult(
                    id = it.placeId,
                    name = it.getPrimaryText(null).toString(),
                    address = it.getSecondaryText(null).toString(),
                    lat = null,
                    lon = null,
                    distanceM = it.distanceMeters?.toDouble(),
                )
            }
        }

    /** Fetches coordinates for an autocomplete selection, closing its billing session. */
    suspend fun resolve(place: PlaceResult, token: AutocompleteSessionToken?, from: LatLng?): PlaceResult {
        if (place.lat != null && place.lon != null) return place
        return call {
            val request = FetchPlaceRequest.builder(place.id, DETAIL_FIELDS)
                .apply { if (token != null) setSessionToken(token) }
                .build()
            requireClient().fetchPlace(request).await().place.toResult(from)
        }
    }

    /** Nearby places for [category] around [center], closest first, with open-now when known. */
    suspend fun nearby(category: PlaceCategory, center: LatLng): List<PlaceResult> = call {
        val request = SearchNearbyRequest.builder(
            CircularBounds.newInstance(center, NEARBY_RADIUS_M),
            NEARBY_FIELDS,
        )
            .setIncludedTypes(category.placeTypes())
            .setMaxResultCount(NEARBY_MAX_RESULTS)
            .setRankPreference(SearchNearbyRequest.RankPreference.DISTANCE)
            .build()
        val places = requireClient().searchNearby(request).await().places
        coroutineScope {
            places.map { place -> async { place.toResult(center, openNow = isOpenNow(place)) } }.awaitAll()
        }
    }

    /** Resolves a free-form address (saved Home/Work) to its best match, or null when none. */
    suspend fun geocode(address: String, near: LatLng?): PlaceResult? = call {
        val request = SearchByTextRequest.builder(address, DETAIL_FIELDS)
            .setMaxResultCount(1)
            .apply { if (near != null) setLocationBias(CircularBounds.newInstance(near, BIAS_RADIUS_M)) }
            .build()
        requireClient().searchByText(request).await().places.firstOrNull()?.toResult(near)
    }

    private suspend fun isOpenNow(place: Place): Boolean? = try {
        requireClient().isOpen(IsOpenRequest.newInstance(place)).await().isOpen
    } catch (_: ApiException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun requireClient(): PlacesClient = client ?: throw PlacesUnavailableException()

    /** Runs [block], mapping Places failures to [PlacesUnavailableException] while letting cancellation through. */
    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PlacesUnavailableException) {
        Log.e(TAG, "Places unavailable: ${e.detail}")
        throw e
    } catch (e: ApiException) {
        throw unavailable(e)
    } catch (e: IllegalArgumentException) {
        throw unavailable(e)
    } catch (e: IllegalStateException) {
        throw unavailable(e)
    } catch (e: SecurityException) {
        throw unavailable(e)
    }

    private fun unavailable(cause: Exception): PlacesUnavailableException =
        PlacesUnavailableException(cause).also { Log.e(TAG, "Places call failed: ${it.detail}", cause) }

    private fun Place.toResult(from: LatLng?, openNow: Boolean? = null): PlaceResult {
        val position = location
        val distance = if (from != null && position != null) distanceBetween(from, position) else null
        return PlaceResult(
            id = id.orEmpty(),
            name = displayName.orEmpty(),
            address = formattedAddress.orEmpty(),
            lat = position?.latitude,
            lon = position?.longitude,
            rating = rating,
            openNow = openNow,
            distanceM = distance,
        )
    }

    private fun distanceBetween(a: LatLng, b: LatLng): Double {
        val out = FloatArray(1)
        Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, out)
        return out[0].toDouble()
    }

    private fun PlaceCategory.placeTypes(): List<String> = when (this) {
        PlaceCategory.RESTAURANTS -> listOf(PlaceTypes.RESTAURANT)
        PlaceCategory.GAS_STATIONS -> listOf(PlaceTypes.GAS_STATION)
        PlaceCategory.ATMS -> listOf(PlaceTypes.ATM)
        PlaceCategory.HOTELS -> listOf(PlaceTypes.LODGING)
        PlaceCategory.PARKING -> listOf(PlaceTypes.PARKING)
        PlaceCategory.HOSPITALS -> listOf(PlaceTypes.HOSPITAL)
    }

    private companion object {
        const val TAG = "NimiNav"
        const val BIAS_RADIUS_M = 50_000.0
        const val NEARBY_RADIUS_M = 8_000.0
        const val NEARBY_MAX_RESULTS = 15
        val DETAIL_FIELDS = listOf(Place.Field.ID, Place.Field.DISPLAY_NAME, Place.Field.FORMATTED_ADDRESS, Place.Field.LOCATION)
        val NEARBY_FIELDS = DETAIL_FIELDS + listOf(Place.Field.RATING, Place.Field.CURRENT_OPENING_HOURS, Place.Field.UTC_OFFSET)
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
