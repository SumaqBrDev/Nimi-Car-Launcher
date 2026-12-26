package com.antigravity.nimilauncher.data.plans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TravelPlanTest {

    private fun stop(id: String) = TravelStop(id, id, 0.0, 0.0)

    private val plan = TravelPlan(
        "p",
        "Trip",
        listOf(TravelDay("empty"), TravelDay("d1", stops = listOf(stop("a"), stop("b"))), TravelDay("d2")),
    )

    private fun TravelPlan.ids() = days.map { day -> day.stops.map { it.id } }

    @Test
    fun nextStopIsTheFirstUnvisitedInOrder() {
        assertEquals(1 to stop("a"), plan.nextStop())
        assertEquals("b", plan.setVisited("a", true).nextStop()?.second?.id)
        assertNull(plan.setVisited("a", true).setVisited("b", true).nextStop())
        assertEquals("a", plan.setVisited("a", true).setVisited("a", false).nextStop()?.second?.id)
    }

    @Test
    fun stopsMoveWithinAndAcrossDays() {
        assertEquals(listOf(emptyList(), listOf("b", "a"), emptyList()), plan.moveStop("a", 1).ids())
        assertEquals(plan, plan.moveStop("a", -1))
        assertEquals(plan, plan.moveStop("b", 1))
        assertEquals(listOf(emptyList(), listOf("b"), listOf("a")), plan.moveStopToDay("a", "d2").ids())
        assertEquals(plan, plan.moveStopToDay("a", "missing"))
        assertEquals(plan, plan.moveStopToDay("a", "d1"))
    }

    @Test
    fun deletingTheActivePlanActivatesAnother() {
        val both = TravelPlans().add(plan).add(plan.copy(id = "q"))
        assertEquals("q", both.active?.id)
        assertEquals("p", both.delete("q").activeId)
        assertEquals("q", both.open("p").open("q").delete("p").activeId)
        assertNull(both.delete("p").delete("q").active)
    }
}
