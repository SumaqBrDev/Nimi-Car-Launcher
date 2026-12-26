package com.antigravity.nimilauncher.data.plans

import java.util.UUID

/**
 * A place to drive to, kept locally so it works without a network. [name], [lat] and [lon] come from
 * OpenStreetMap, the user or an imported file.
 */
data class TravelStop(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val visited: Boolean = false,
    // Google Maps Platform terms: the place ID is the only Google content that may be stored. Never
    // persist Google names, addresses or coordinates, and use the ID only with the Google map.
    val googlePlaceId: String? = null,
)

/** Longest Google place ID that is kept. */
const val MAX_PLACE_ID_LENGTH = 512

/** One day of a plan. A blank [title] is shown as the day number. */
data class TravelDay(val id: String, val title: String = "", val stops: List<TravelStop> = emptyList())

/** A named, ordered list of days. */
data class TravelPlan(val id: String, val name: String, val days: List<TravelDay> = emptyList())

/** Every stored plan plus the one opened last. */
data class TravelPlans(val plans: List<TravelPlan> = emptyList(), val activeId: String? = null) {
    /** The last opened plan, or the first one when that id no longer exists. */
    val active: TravelPlan?
        get() = plans.firstOrNull { it.id == activeId } ?: plans.firstOrNull()
}

/** Longest plan, day or stop name that is kept. */
const val MAX_NAME_LENGTH = 200

/** A new random identifier for plans, days and stops. */
fun newId(): String = UUID.randomUUID().toString()

/** True when both values are finite and inside the WGS84 ranges. */
fun validCoordinates(lat: Double, lon: Double): Boolean =
    lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0

/** An empty plan with a first day, ready to receive stops. */
fun newPlan(name: String): TravelPlan = TravelPlan(newId(), name.trim().take(MAX_NAME_LENGTH), listOf(TravelDay(newId())))

/** Adds [plan] and makes it the active one. */
fun TravelPlans.add(plan: TravelPlan): TravelPlans = TravelPlans(plans + plan, plan.id)

/** Marks the plan [id] as opened. */
fun TravelPlans.open(id: String): TravelPlans = copy(activeId = id)

/** Removes the plan [id]; the first remaining plan becomes active when it was the active one. */
fun TravelPlans.delete(id: String): TravelPlans {
    val rest = plans.filterNot { it.id == id }
    return TravelPlans(rest, if (activeId == id) rest.firstOrNull()?.id else activeId)
}

/** Applies [transform] to the plan [id]. */
fun TravelPlans.update(id: String, transform: (TravelPlan) -> TravelPlan): TravelPlans =
    copy(plans = plans.map { if (it.id == id) transform(it) else it })

/** First stop not yet visited, in plan order, with the index of its day. */
fun TravelPlan.nextStop(): Pair<Int, TravelStop>? {
    days.forEachIndexed { index, day ->
        day.stops.firstOrNull { !it.visited }?.let { return index to it }
    }
    return null
}

/** Appends an empty day. */
fun TravelPlan.addDay(title: String): TravelPlan =
    copy(days = days + TravelDay(newId(), title.trim().take(MAX_NAME_LENGTH)))

/** Removes a day with its stops. */
fun TravelPlan.deleteDay(dayId: String): TravelPlan = copy(days = days.filterNot { it.id == dayId })

/** Appends [stop] to the day [dayId]. */
fun TravelPlan.addStop(dayId: String, stop: TravelStop): TravelPlan =
    mapDays { if (it.id == dayId) it.copy(stops = it.stops + stop) else it }

/** Removes a stop from whichever day holds it. */
fun TravelPlan.deleteStop(stopId: String): TravelPlan =
    mapDays { day -> day.copy(stops = day.stops.filterNot { it.id == stopId }) }

/** Sets the visited flag of one stop. */
fun TravelPlan.setVisited(stopId: String, visited: Boolean): TravelPlan =
    mapDays { day -> day.copy(stops = day.stops.map { if (it.id == stopId) it.copy(visited = visited) else it }) }

/** Moves a stop [delta] positions inside its day; moves past either end are ignored. */
fun TravelPlan.moveStop(stopId: String, delta: Int): TravelPlan = mapDays { day ->
    val from = day.stops.indexOfFirst { it.id == stopId }
    val to = from + delta
    if (from < 0 || to !in day.stops.indices) {
        day
    } else {
        day.copy(stops = day.stops.toMutableList().apply { add(to, removeAt(from)) })
    }
}

/** Moves a stop to the end of another day; unknown ids leave the plan unchanged. */
fun TravelPlan.moveStopToDay(stopId: String, dayId: String): TravelPlan {
    val source = days.firstOrNull { day -> day.stops.any { it.id == stopId } } ?: return this
    if (source.id == dayId || days.none { it.id == dayId }) return this
    val stop = source.stops.first { it.id == stopId }
    return deleteStop(stopId).addStop(dayId, stop)
}

private fun TravelPlan.mapDays(transform: (TravelDay) -> TravelDay): TravelPlan = copy(days = days.map(transform))
