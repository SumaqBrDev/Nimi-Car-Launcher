package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.navigation.StopRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteStopsTest {

    private fun stop(id: String, lat: Double, visited: Boolean = false, placeId: String? = null) =
        TravelStop(id, id, lat, 0.0, visited, placeId)

    private fun plan(vararg days: List<TravelStop>) =
        TravelPlan("p", "P", days.mapIndexed { index, stops -> TravelDay("d$index", stops = stops) })

    @Test
    fun takesUnvisitedStopsInOrder() {
        val plan = plan(listOf(stop("a", 1.0, visited = true), stop("b", 2.0)), listOf(stop("c", 3.0, placeId = "x")))
        val route = plan.route()
        assertEquals(listOf("b", "c"), route.destinations.map { it.name })
        assertEquals(listOf(false, true), route.destinations.map { it.routedByPlaceId })
        assertFalse(route.truncated)
        assertEquals(listOf("c"), plan.route("d1").destinations.map { it.name })
    }

    @Test
    fun mergesConsecutiveDuplicatesKeepingEveryStop() {
        val plan = plan(
            listOf(stop("a", 1.0), stop("b", 1.0, placeId = "x")),
            listOf(stop("c", 5.0, placeId = "x"), stop("d", 2.0), stop("e", 1.0)),
        )
        val destinations = plan.route().destinations
        assertEquals(listOf("a", "d", "e"), destinations.map { it.name })
        assertEquals("x", destinations.first().placeId)
        assertEquals(listOf("a", "b", "c").map { StopRef("p", it) }, destinations.first().stops)
    }

    @Test
    fun keepsTheFirstTwentyFive() {
        val stops = (1..MAX_WAYPOINTS + 1).map { stop("s$it", it.toDouble()) }
        val route = plan(stops).route()
        assertEquals(MAX_WAYPOINTS, route.destinations.size)
        assertEquals("s1", route.destinations.first().name)
        assertTrue(route.truncated)
        assertFalse(plan(stops.dropLast(1)).route().truncated)
    }
}
