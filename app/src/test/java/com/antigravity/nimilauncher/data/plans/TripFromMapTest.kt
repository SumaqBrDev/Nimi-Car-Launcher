package com.antigravity.nimilauncher.data.plans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TripFromMapTest {

    private val place = OsmPlace("Hotel", "Uyuni", -20.4600, -66.8250)
    private val stop = TravelStop("s", "Hotel", place.lat, place.lon)
    private val start = TravelStop("g", "Start", -19.5, -65.7, visited = true)

    @Test
    fun placeIdIsKeptOnlyForTheSamePlace() {
        assertNull(mismatchMeters(place, -20.4700, -66.8250))
        assertNotNull(mismatchMeters(place, -20.4900, -66.8250))
        assertEquals("id", mapStop("A", place, -20.4700, -66.8250, "id").googlePlaceId)
        assertNull(mapStop("A", place, -20.4900, -66.8250, "id").googlePlaceId)
        assertNull(mapStop("A", place, place.lat, place.lon, " ").googlePlaceId)
    }

    @Test
    fun savedStopTakesThePointFromOpenStreetMap() {
        val saved = mapStop("  ", place, -20.4700, -66.8260, null)
        assertEquals("Hotel", saved.name)
        assertEquals(place.lat, saved.lat, 0.0)
        assertEquals(place.lon, saved.lon, 0.0)
    }

    @Test
    fun newPlanStartsAtTheStartPosition() {
        val saved = TravelPlans().saveStop(TripTarget.New("Sur"), stop, start)
        val plan = saved.plans.single()
        assertEquals(plan.id, saved.activeId)
        assertEquals("Sur", plan.name)
        assertEquals(listOf(start, stop), plan.days.single().stops)
        assertEquals(listOf(stop), TravelPlans().saveStop(TripTarget.New("Sur"), stop, null).plans.single().days.single().stops)
    }

    @Test
    fun existingPlanReceivesOnlyTheStop() {
        val plans = TravelPlans(listOf(TravelPlan("p", "P", listOf(TravelDay("d"))), TravelPlan("q", "Q")), "q")
        val saved = plans.saveStop(TripTarget.Existing("p", "d"), stop, start)
        assertEquals("p", saved.activeId)
        assertEquals(listOf(stop), saved.plans.first().days.single().stops)
        val withoutDays = plans.saveStop(TripTarget.Existing("q", null), stop, start)
        assertEquals(listOf(stop), withoutDays.plans.last().days.single().stops)
    }
}
