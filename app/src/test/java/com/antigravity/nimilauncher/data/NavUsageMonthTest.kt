package com.antigravity.nimilauncher.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class NavUsageMonthTest {

    @Test
    fun keyIsUtcYearMonth() {
        assertEquals("2026-01", NavUsageMonth.key(Instant.parse("2026-01-31T23:59:59Z")))
        assertEquals("2026-02", NavUsageMonth.key(Instant.parse("2026-02-01T00:00:00Z")))
        assertEquals("2026-12", NavUsageMonth.key(Instant.parse("2026-12-15T12:00:00Z")))
    }

    @Test
    fun rolloverChangesKeyAtTheBoundary() {
        val before = Instant.parse("2026-12-31T23:59:59.999Z")
        val after = before.plusMillis(1)
        assertEquals("2026-12", NavUsageMonth.key(before))
        assertEquals("2027-01", NavUsageMonth.key(after))
    }

    @Test
    fun millisUntilNextMonthLandsOnTheBoundary() {
        assertEquals(1L, NavUsageMonth.millisUntilNextMonth(Instant.parse("2026-12-31T23:59:59.999Z")))
        assertEquals(31L * 24 * 3_600_000, NavUsageMonth.millisUntilNextMonth(Instant.parse("2026-12-01T00:00:00Z")))
        assertEquals(28L * 24 * 3_600_000, NavUsageMonth.millisUntilNextMonth(Instant.parse("2027-02-01T00:00:00Z")))
    }

    @Test
    fun countForReadsOnlyTheRequestedMonth() {
        val counts = mapOf("2026-11" to 7L, "2026-12" to 3L)
        assertEquals(3, NavUsageMonth.countFor(counts, "2026-12"))
        assertEquals(0, NavUsageMonth.countFor(counts, "2027-01"))
    }

    @Test
    fun countForToleratesMissingOrMalformedData() {
        assertEquals(0, NavUsageMonth.countFor(null, "2026-12"))
        assertEquals(0, NavUsageMonth.countFor("oops", "2026-12"))
        assertEquals(0, NavUsageMonth.countFor(mapOf("2026-12" to "x"), "2026-12"))
        assertEquals(0, NavUsageMonth.countFor(mapOf("2026-12" to -4L), "2026-12"))
    }
}
