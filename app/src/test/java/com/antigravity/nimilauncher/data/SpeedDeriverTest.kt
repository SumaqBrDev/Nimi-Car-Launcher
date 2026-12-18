package com.antigravity.nimilauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SpeedDeriverTest {

    private val deriver = SpeedDeriver()

    /** One degree of latitude is about 111,195 m with the haversine helper used by default. */
    private fun fix(
        tMs: Long,
        northM: Double = 0.0,
        speed: Float? = null,
        accuracy: Float? = 5f,
        source: LocationSource = LocationSource.GPS,
    ) = DeviceLocation(
        lat = BASE_LAT + northM / METERS_PER_DEGREE,
        lon = BASE_LON,
        accuracyM = accuracy,
        speedMps = speed,
        bearing = null,
        source = source,
        elapsedMs = T0 + tMs,
    )

    @Test
    fun `network fixes pass through untouched`() {
        val input = fix(0, speed = 12f, source = LocationSource.NETWORK)
        assertSame(input, deriver.fill(input))
    }

    @Test
    fun `provider reported speed is kept`() {
        val out = deriver.fill(fix(0, speed = 12f))
        assertEquals(12f, out.speedMps!!, 0.001f)
    }

    @Test
    fun `fix with poor accuracy loses its speed`() {
        val out = deriver.fill(fix(0, speed = 12f, accuracy = 60f))
        assertNull(out.speedMps)
    }

    @Test
    fun `reported speed above the plausible maximum is ignored`() {
        val out = deriver.fill(fix(0, speed = 200f))
        assertNull(out.speedMps)
    }

    @Test
    fun `first fixes have no derived speed until a baseline exists`() {
        assertNull(deriver.fill(fix(0)).speedMps)
        assertNull(deriver.fill(fix(1_000, northM = 10.0)).speedMps)
        assertNull(deriver.fill(fix(2_000, northM = 20.0)).speedMps)
    }

    @Test
    fun `speed is derived from distance over the baseline once it is old enough`() {
        var last: DeviceLocation? = null
        for (second in 0..6) last = deriver.fill(fix(second * 1_000L, northM = second * 10.0))
        assertEquals(10f, last!!.speedMps!!, 0.2f)
    }

    @Test
    fun `stationary positions derive zero speed`() {
        var last: DeviceLocation? = null
        for (second in 0..5) last = deriver.fill(fix(second * 1_000L))
        assertEquals(0f, last!!.speedMps!!, 0.001f)
    }

    @Test
    fun `movement inside the accuracy noise floor derives zero speed`() {
        deriver.fill(fix(0, accuracy = 40f))
        deriver.fill(fix(1_000, northM = 10.0, accuracy = 40f))
        deriver.fill(fix(2_000, northM = 20.0, accuracy = 40f))
        val out = deriver.fill(fix(3_000, northM = 30.0, accuracy = 40f))
        assertEquals(0f, out.speedMps!!, 0.001f)
    }

    @Test
    fun `derived speed overrides a reported zero when the car is clearly moving`() {
        // The first derived value contradicts the "0" the provider kept reporting, so the acceleration guard
        // holds it back once and the override only appears after the next derivation confirms it.
        var last: DeviceLocation? = null
        for (second in 0..8) last = deriver.fill(fix(second * 1_000L, northM = second * 10.0, speed = 0f))
        assertEquals(10f, last!!.speedMps!!, 0.2f)
    }

    @Test
    fun `phantom speed from a teleport is held back and not reported`() {
        // Stationary for 3 s, then the position jumps 100 m in one second (about 120 km/h out of nowhere,
        // like the emulator `geo fix` jumps that once showed ~122 km/h).
        for (second in 0..3) deriver.fill(fix(second * 1_000L))
        val jump = deriver.fill(fix(4_000, northM = 100.0))
        assertNull(jump.speedMps)
    }

    @Test
    fun `phantom speed never shows up when the car stays at the new position`() {
        for (second in 0..3) deriver.fill(fix(second * 1_000L))
        deriver.fill(fix(4_000, northM = 100.0))
        val settled = deriver.fill(fix(7_000, northM = 100.0))
        assertEquals(0f, settled.speedMps!!, 0.001f)
    }

    @Test
    fun `a held back speed is reported once the next fix confirms it`() {
        for (second in 0..3) deriver.fill(fix(second * 1_000L))
        assertNull(deriver.fill(fix(4_000, northM = 100.0)).speedMps)
        val confirmed = deriver.fill(fix(7_000, northM = 200.0))
        assertNotNull(confirmed.speedMps)
        assertEquals(33.3f, confirmed.speedMps!!, 0.5f)
    }

    @Test
    fun `speed implying more than the physical maximum is discarded`() {
        for (second in 0..3) deriver.fill(fix(second * 1_000L))
        val out = deriver.fill(fix(4_000, northM = 3_000.0))
        assertNull(out.speedMps)
    }

    @Test
    fun `zero time delta between fixes does not produce a speed or crash`() {
        deriver.fill(fix(0))
        val out = deriver.fill(fix(0, northM = 50.0))
        assertNull(out.speedMps)
    }

    @Test
    fun `fixes with going-backwards timestamps do not produce a speed or crash`() {
        deriver.fill(fix(10_000))
        val out = deriver.fill(fix(5_000, northM = 50.0))
        assertNull(out.speedMps)
    }

    @Test
    fun `the injected distance function drives the derived speed`() {
        val fake = SpeedDeriver(distance = { _, _, _, _ -> 40f })
        fake.fill(fix(0))
        val out = fake.fill(fix(4_000))
        assertEquals(10f, out.speedMps!!, 0.001f)
    }

    @Test
    fun `a reported speed above half a metre per second wins over a contradicting derived speed`() {
        var last: DeviceLocation? = null
        for (second in 0..6) last = deriver.fill(fix(second * 1_000L, northM = second * 10.0, speed = 5f))
        assertEquals(5f, last!!.speedMps!!, 0.001f)
    }

    @Test
    fun `a recent speed makes a fast acceleration reachable`() {
        deriver.fill(fix(0, speed = 0f))
        deriver.fill(fix(5_000))
        val out = deriver.fill(fix(9_000, northM = 112.0))
        assertEquals(28f, out.speedMps!!, 0.5f)
    }

    @Test
    fun `the last known speed is forgotten after the speed memory expires`() {
        deriver.fill(fix(0, speed = 0f))
        assertNull(deriver.fill(fix(20_000)).speedMps)
        // 28 m/s from a speed last seen 24 s ago is judged against a 3 s window (9.3 m/s2), so it is held back.
        assertNull(deriver.fill(fix(24_000, northM = 112.0)).speedMps)
    }

    @Test
    fun `a baseline older than the history window is not used`() {
        deriver.fill(fix(0))
        assertNull(deriver.fill(fix(13_000, northM = 130.0)).speedMps)
        val out = deriver.fill(fix(16_000, northM = 160.0))
        assertEquals(10f, out.speedMps!!, 0.2f)
    }

    private companion object {
        const val T0 = 100_000L
        const val BASE_LAT = 40.0
        const val BASE_LON = -3.0
        const val METERS_PER_DEGREE = 111_195.0
    }
}
