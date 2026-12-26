package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.data.GeoMath

/** A chosen point farther than this from the map destination is treated as a different place. */
const val MAP_MATCH_LIMIT_M = 2_000f

/** Where a stop saved from the map goes. */
sealed interface TripTarget {
    data class New(val name: String) : TripTarget

    /** An existing plan; a null [dayId] appends a day, for plans without any. */
    data class Existing(val planId: String, val dayId: String?) : TripTarget
}

/**
 * Metres between [place] and the map destination when they are too far apart to be the same place,
 * otherwise null. The destination is only compared in memory.
 */
fun mismatchMeters(place: OsmPlace, destinationLat: Double, destinationLon: Double): Float? =
    GeoMath.distanceMeters(place.lat, place.lon, destinationLat, destinationLon).takeIf { it > MAP_MATCH_LIMIT_M }

/**
 * The stop to store for the OpenStreetMap [place] the user picked. [placeId] of the map destination
 * is attached only when both designate the same place.
 */
fun mapStop(
    name: String,
    place: OsmPlace,
    destinationLat: Double,
    destinationLon: Double,
    placeId: String?,
): TravelStop = TravelStop(
    id = newId(),
    name = name.trim().take(MAX_NAME_LENGTH).ifEmpty { place.name },
    lat = place.lat,
    lon = place.lon,
    googlePlaceId = placeId?.takeIf {
        it.isNotBlank() && it.length <= MAX_PLACE_ID_LENGTH &&
            mismatchMeters(place, destinationLat, destinationLon) == null
    },
)

/**
 * Adds [stop] to [target] and opens that plan. A new plan starts with [start], the position the trip
 * leaves from, when there is one.
 */
fun TravelPlans.saveStop(target: TripTarget, stop: TravelStop, start: TravelStop?): TravelPlans = when (target) {
    is TripTarget.New -> {
        val plan = newPlan(target.name)
        val dayId = plan.days.first().id
        add(listOfNotNull(start, stop).fold(plan) { result, item -> result.addStop(dayId, item) })
    }
    is TripTarget.Existing -> update(target.planId) { plan ->
        val dayId = target.dayId
        if (dayId != null) {
            plan.addStop(dayId, stop)
        } else {
            val extended = plan.addDay("")
            extended.addStop(extended.days.last().id, stop)
        }
    }.open(target.planId)
}
