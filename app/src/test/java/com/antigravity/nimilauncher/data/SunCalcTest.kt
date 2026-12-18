package com.antigravity.nimilauncher.data

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reference times are the published sunrise/sunset values (timeanddate.com / NOAA solar calculator,
 * rounded to the minute) converted to UTC. SunCalc is a low-precision algorithm, so a tolerance of a
 * few minutes is allowed.
 */
class SunCalcTest {

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Minute-level bisection for the moment between [from] and [to] where the day/night state flips. */
    private fun transition(lat: Double, lon: Double, from: Long, to: Long): Long {
        val startsDay = SunCalc.isDaytime(lat, lon, from)
        assertTrue("expected exactly one transition", SunCalc.isDaytime(lat, lon, to) != startsDay)
        var lo = from
        var hi = to
        while (hi - lo > MINUTE_MS) {
            val mid = (lo + hi) / 2
            if (SunCalc.isDaytime(lat, lon, mid) == startsDay) lo = mid else hi = mid
        }
        return hi
    }

    private fun assertWithinMinutes(expected: Long, actual: Long, minutes: Int) {
        assertEquals(expected.toDouble(), actual.toDouble(), minutes * MINUTE_MS.toDouble())
    }

    @Test
    fun `london summer solstice sunrise is about 0343 UTC`() {
        // timeanddate.com: 04:43 BST
        val rise = transition(LONDON_LAT, LONDON_LON, utc(2024, 6, 21, 0), utc(2024, 6, 21, 12))
        assertWithinMinutes(utc(2024, 6, 21, 3, 43), rise, TOLERANCE_MIN)
    }

    @Test
    fun `london summer solstice sunset is about 2021 UTC`() {
        // timeanddate.com: 21:21 BST
        val set = transition(LONDON_LAT, LONDON_LON, utc(2024, 6, 21, 12), utc(2024, 6, 21, 23, 59))
        assertWithinMinutes(utc(2024, 6, 21, 20, 21), set, TOLERANCE_MIN)
    }

    @Test
    fun `london winter solstice sunrise is about 0804 UTC`() {
        // timeanddate.com: 08:04 GMT
        val rise = transition(LONDON_LAT, LONDON_LON, utc(2024, 12, 21, 0), utc(2024, 12, 21, 12))
        assertWithinMinutes(utc(2024, 12, 21, 8, 4), rise, TOLERANCE_MIN)
    }

    @Test
    fun `london winter solstice sunset is about 1553 UTC`() {
        // timeanddate.com: 15:53 GMT
        val set = transition(LONDON_LAT, LONDON_LON, utc(2024, 12, 21, 12), utc(2024, 12, 21, 23, 59))
        assertWithinMinutes(utc(2024, 12, 21, 15, 53), set, TOLERANCE_MIN)
    }

    @Test
    fun `london is night at local midnight and day at noon in summer`() {
        assertFalse(SunCalc.isDaytime(LONDON_LAT, LONDON_LON, utc(2024, 6, 21, 0)))
        assertTrue(SunCalc.isDaytime(LONDON_LAT, LONDON_LON, utc(2024, 6, 21, 12)))
    }

    @Test
    fun `longitude shifts the result so lima is still dark at 0600 UTC and bright at 1800 UTC`() {
        // Lima is UTC-5: 06:00 UTC is 01:00 local (night), 18:00 UTC is 13:00 local (day).
        assertFalse(SunCalc.isDaytime(-12.0464, -77.0428, utc(2024, 6, 21, 6)))
        assertTrue(SunCalc.isDaytime(-12.0464, -77.0428, utc(2024, 6, 21, 18)))
    }

    @Test
    fun `southern hemisphere has long days in december`() {
        // Sydney (UTC+11 in December): 18:00 local is 07:00 UTC, about two hours before sunset.
        assertTrue(SunCalc.isDaytime(-33.8688, 151.2093, utc(2024, 12, 21, 7)))
    }

    @Test
    fun `midnight sun north of the arctic circle stays up at midnight`() {
        // Tromso, summer solstice: the sun never sets.
        assertTrue(SunCalc.isDaytime(TROMSO_LAT, TROMSO_LON, utc(2024, 6, 21, 23)))
        assertTrue(SunCalc.isDaytime(TROMSO_LAT, TROMSO_LON, utc(2024, 6, 21, 11)))
    }

    @Test
    fun `polar night north of the arctic circle stays down at noon`() {
        // Tromso, winter solstice: solar noon elevation is about -3 degrees, below the horizon.
        assertFalse(SunCalc.isDaytime(TROMSO_LAT, TROMSO_LON, utc(2024, 12, 21, 11)))
        assertFalse(SunCalc.isDaytime(TROMSO_LAT, TROMSO_LON, utc(2024, 12, 21, 23)))
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val TOLERANCE_MIN = 5
        const val LONDON_LAT = 51.5074
        const val LONDON_LON = -0.1278
        const val TROMSO_LAT = 69.6496
        const val TROMSO_LON = 18.956
    }
}
