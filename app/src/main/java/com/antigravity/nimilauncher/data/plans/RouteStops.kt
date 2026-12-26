package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.navigation.Destination
import com.antigravity.nimilauncher.navigation.StopRef

/** Most destinations requested in one route. */
const val MAX_WAYPOINTS = 25

/** The destinations to request, and whether unvisited stops were left out by [MAX_WAYPOINTS]. */
data class PlanRoute(val destinations: List<Destination>, val truncated: Boolean)

/**
 * The unvisited stops of the whole plan, or of the day [dayId], in order. Consecutive stops at the
 * same point become one destination that still refers to all of them, because the route request
 * rejects duplicates.
 */
fun TravelPlan.route(dayId: String? = null): PlanRoute {
    val merged = mutableListOf<Destination>()
    days.filter { dayId == null || it.id == dayId }
        .flatMap { it.stops }
        .filterNot { it.visited }
        .forEach { stop ->
            val next = Destination(
                name = stop.name,
                lat = stop.lat,
                lon = stop.lon,
                placeId = stop.googlePlaceId,
                stops = listOf(StopRef(id, stop.id)),
            )
            val last = merged.lastOrNull()
            if (last != null && last.samePointAs(next)) {
                merged[merged.lastIndex] =
                    last.copy(placeId = last.placeId ?: next.placeId, stops = last.stops + next.stops)
            } else {
                merged += next
            }
        }
    return PlanRoute(merged.take(MAX_WAYPOINTS), merged.size > MAX_WAYPOINTS)
}

private fun Destination.samePointAs(other: Destination): Boolean =
    (placeId != null && placeId == other.placeId) ||
        NavLinks.coordinates(lat, lon) == NavLinks.coordinates(other.lat, other.lon)
