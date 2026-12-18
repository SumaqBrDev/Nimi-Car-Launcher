package com.antigravity.nimilauncher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TripTrackerTest {

    private val tracker = TripTracker(TripState(startMs = 0L))

    private fun fix(
        tMs: Long,
        northM: Double,
        speed: Float? = 10f,
        accuracy: Float? = 5f,
        source: LocationSource = LocationSource.GPS,
    ) = DeviceLocation(
        lat = 40.0 + northM / METERS_PER_DEGREE,
        lon = -3.0,
        accuracyM = accuracy,
        speedMps = speed,
        bearing = null,
        source = source,
        elapsedMs = T0 + tMs,
    )

    @Test
    fun `distance and moving time accumulate while driving at constant speed`() {
        for (second in 0..10) tracker.onLocation(fix(second * 1_000L, second * 10.0))
        assertEquals(100.0, tracker.state.distanceM, 1.0)
        assertEquals(10_000L, tracker.state.movingMs)
        assertEquals(10f, tracker.state.maxSpeedMps, 0.001f)
    }

    @Test
    fun `the first fix only sets the anchor`() {
        tracker.onLocation(fix(0, 0.0))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
        assertEquals(0L, tracker.state.movingMs)
    }

    @Test
    fun `fixes below the moving threshold add nothing`() {
        for (second in 0..5) tracker.onLocation(fix(second * 1_000L, second * 0.2, speed = 0.2f))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
        assertEquals(0L, tracker.state.movingMs)
    }

    @Test
    fun `jitter smaller than the reported accuracy is not counted as distance`() {
        tracker.onLocation(fix(0, 0.0, speed = 3f, accuracy = 20f))
        tracker.onLocation(fix(1_000, 5.0, speed = 3f, accuracy = 20f))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
    }

    @Test
    fun `a long gap between fixes restarts the anchor without counting the jump`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0))
        tracker.onLocation(fix(60_000, 5_000.0))
        assertEquals(10.0, tracker.state.distanceM, 1.0)
    }

    @Test
    fun `network fixes and speedless fixes are ignored`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0, source = LocationSource.NETWORK))
        tracker.onLocation(fix(2_000, 20.0, speed = null))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
        assertEquals(0L, tracker.state.movingMs)
    }

    @Test
    fun `fixes with poor accuracy are ignored`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0, accuracy = 80f))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
    }

    @Test
    fun `a repeated timestamp is not counted twice`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0))
        tracker.onLocation(fix(1_000, 20.0))
        assertEquals(10.0, tracker.state.distanceM, 1.0)
        assertEquals(1_000L, tracker.state.movingMs)
    }

    @Test
    fun `an implausible speed spike does not raise the maximum speed`() {
        tracker.onLocation(fix(0, 0.0, speed = 10f))
        tracker.onLocation(fix(1_000, 10.0, speed = 10f))
        tracker.onLocation(fix(2_000, 40.0, speed = 30f))
        assertEquals(10f, tracker.state.maxSpeedMps, 0.001f)
    }

    @Test
    fun `reset starts a fresh trip`() {
        for (second in 0..5) tracker.onLocation(fix(second * 1_000L, second * 10.0))
        val fresh = tracker.reset(nowMs = 99L)
        assertEquals(TripState(startMs = 99L), fresh)
        tracker.onLocation(fix(10_000, 100.0))
        assertEquals(0.0, tracker.state.distanceM, 0.0)
    }

    @Test
    fun `a backwards timestamp restarts the anchor without counting it`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0))
        tracker.onLocation(fix(500, 500.0))
        assertEquals(10.0, tracker.state.distanceM, 1.0)
        assertEquals(1_000L, tracker.state.movingMs)
        tracker.onLocation(fix(1_500, 510.0))
        assertEquals(20.0, tracker.state.distanceM, 1.0)
        assertEquals(2_000L, tracker.state.movingMs)
    }

    @Test
    fun `a slow fix resets the anchor so the standstill drift is not counted`() {
        tracker.onLocation(fix(0, 0.0))
        tracker.onLocation(fix(1_000, 10.0))
        tracker.onLocation(fix(2_000, 20.0, speed = 0.2f))
        tracker.onLocation(fix(3_000, 30.0))
        assertEquals(20.0, tracker.state.distanceM, 1.0)
        assertEquals(2_000L, tracker.state.movingMs)
    }

    @Test
    fun `a fix without accuracy counts any movement`() {
        tracker.onLocation(fix(0, 0.0, accuracy = null))
        tracker.onLocation(fix(1_000, 0.5, accuracy = null))
        assertEquals(0.5, tracker.state.distanceM, 0.05)
    }

    @Test
    fun `accumulation continues on top of a non-empty initial trip`() {
        val resumed = TripTracker(TripState(startMs = 7L, distanceM = 1_000.0, movingMs = 60_000L, maxSpeedMps = 20f))
        resumed.onLocation(fix(0, 0.0))
        resumed.onLocation(fix(1_000, 10.0))
        assertEquals(1_010.0, resumed.state.distanceM, 1.0)
        assertEquals(61_000L, resumed.state.movingMs)
        assertEquals(20f, resumed.state.maxSpeedMps, 0.001f)
        assertEquals(7L, resumed.state.startMs)
    }

    @Test
    fun `the injected distance function drives the accumulated distance`() {
        val fake = TripTracker(TripState(startMs = 0L), distance = { _, _, _, _ -> 42f })
        fake.onLocation(fix(0, 0.0))
        fake.onLocation(fix(1_000, 10.0))
        fake.onLocation(fix(2_000, 20.0))
        assertEquals(84.0, fake.state.distanceM, 0.001)
    }

    private companion object {
        const val T0 = 100_000L
        const val METERS_PER_DEGREE = 111_195.0
    }
}
