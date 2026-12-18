package com.antigravity.nimilauncher.data

import kotlin.math.abs

/**
 * Accumulates trip distance and moving time from GPS-class fixes.
 *
 * Distance is the sum of deltas between accepted anchor points. A point only becomes the new
 * anchor once it is farther than its reported accuracy from the previous one (jitter filter),
 * and nothing is counted below [MIN_MOVING_SPEED_MPS] (about 2 km/h).
 *
 * [distance] measures metres between two coordinates; it defaults to the pure-Kotlin [GeoMath] helper.
 */
class TripTracker(initial: TripState, private val distance: DistanceFunction = GeoMath::distanceMeters) {

    var state: TripState = initial
        private set

    private var anchor: DeviceLocation? = null
    private var lastSampleMs: Long? = null
    private var acceptedSpeedMps: Float? = null
    private var acceptedSpeedMs = 0L

    /** Feeds one fix and returns the updated trip. Non GPS-class or speedless fixes are ignored. */
    fun onLocation(fix: DeviceLocation): TripState {
        val speed = fix.speedMps
        if (!fix.isGpsClass || speed == null) return state
        if ((fix.accuracyM ?: 0f) > MAX_ACCURACY_M) return state
        val previousMs = lastSampleMs
        if (previousMs != null && fix.elapsedMs == previousMs) return state
        lastSampleMs = fix.elapsedMs

        val gap = previousMs?.let { fix.elapsedMs - it }
        if (gap == null || gap > MAX_GAP_MS || gap < 0) {
            anchor = fix
            acceptedSpeedMps = null
            return state
        }
        if (speed < MIN_MOVING_SPEED_MPS) {
            anchor = fix
            acceptedSpeedMps = null
            return state
        }

        val from = anchor ?: fix
        val moved = distanceBetween(from, fix)
        val threshold = fix.accuracyM ?: 0f
        var distance = state.distanceM
        if (moved >= threshold) {
            distance += moved
            anchor = fix
        }
        state = state.copy(
            distanceM = distance,
            movingMs = state.movingMs + gap,
            maxSpeedMps = if (isPlausibleSpeed(speed, fix.elapsedMs)) maxOf(state.maxSpeedMps, speed) else state.maxSpeedMps,
        )
        return state
    }

    /** Starts a fresh trip at [nowMs]. */
    fun reset(nowMs: Long): TripState {
        anchor = null
        lastSampleMs = null
        acceptedSpeedMps = null
        state = TripState(startMs = nowMs)
        return state
    }

    /** Accepts [speed] unless it implies more than [MAX_ACCEL_MPS2] of change since the last accepted speed. */
    private fun isPlausibleSpeed(speed: Float, nowMs: Long): Boolean {
        val previous = acceptedSpeedMps
        val seconds = ((nowMs - acceptedSpeedMs) / MS_PER_SECOND).coerceAtLeast(MIN_ACCEL_WINDOW_S)
        val plausible = previous == null || abs(speed - previous) / seconds <= MAX_ACCEL_MPS2
        if (plausible) {
            acceptedSpeedMps = speed
            acceptedSpeedMs = nowMs
        }
        return plausible
    }

    private fun distanceBetween(a: DeviceLocation, b: DeviceLocation): Float = distance(a.lat, a.lon, b.lat, b.lon)

    private companion object {
        const val MIN_MOVING_SPEED_MPS = 0.55f
        const val MAX_GAP_MS = 10_000L
        const val MAX_ACCURACY_M = 50f
        const val MAX_ACCEL_MPS2 = 8f
        const val MIN_ACCEL_WINDOW_S = 1f
        const val MS_PER_SECOND = 1000f
    }
}
