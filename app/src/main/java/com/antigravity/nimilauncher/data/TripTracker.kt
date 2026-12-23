package com.antigravity.nimilauncher.data

import kotlin.math.abs

/**
 * Accumulates trip distance and moving time from GPS-class fixes.
 *
 * Distance is the sum of deltas between accepted anchor points. A point only becomes the new
 * anchor once it is farther than its reported accuracy from the previous one (jitter filter),
 * and nothing is counted below [MIN_MOVING_SPEED_MPS] (about 2 km/h). A segment faster than
 * [MAX_PLAUSIBLE_SPEED_MPS] is a GPS glitch: it only moves the anchor.
 *
 * With [newTripAfterMs] set, moving again after at least that long without movement starts a new trip,
 * so the average speed describes the current drive. Null accumulates until [reset] is called.
 *
 * [distance] measures metres between two coordinates; it defaults to the pure-Kotlin [GeoMath] helper.
 */
class TripTracker(
    initial: TripState,
    private val distance: DistanceFunction = GeoMath::distanceMeters,
    private val newTripAfterMs: Long? = NEW_TRIP_AFTER_MS,
) {

    var state: TripState = initial
        private set

    private var anchor: DeviceLocation? = null
    private var lastSampleMs: Long? = null
    private var acceptedSpeedMps: Float? = null
    private var acceptedSpeedMs = 0L

    /**
     * Feeds one fix received at wall-clock time [nowMs] and returns the updated trip.
     * Non GPS-class or speedless fixes are ignored.
     */
    fun onLocation(fix: DeviceLocation, nowMs: Long = System.currentTimeMillis()): TripState {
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
        if (isImpossibleJump(from, fix, moved)) {
            anchor = fix
            return state
        }
        val trip = if (isParkedTooLong(nowMs)) TripState(startMs = nowMs) else state
        val threshold = fix.accuracyM ?: 0f
        var distance = trip.distanceM
        if (moved >= threshold) {
            distance += moved
            anchor = fix
        }
        state = trip.copy(
            distanceM = distance,
            movingMs = trip.movingMs + gap,
            maxSpeedMps = if (isPlausibleSpeed(speed, fix.elapsedMs)) maxOf(trip.maxSpeedMps, speed) else trip.maxSpeedMps,
            // Head units may boot with the clock in the past; keeping the latest time lets the check recover once it syncs.
            lastMovingMs = maxOf(trip.lastMovingMs, nowMs),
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

    /** True when the current trip has moved before and its last movement is at least [newTripAfterMs] old. */
    private fun isParkedTooLong(nowMs: Long): Boolean =
        newTripAfterMs != null && state.lastMovingMs > 0L && nowMs - state.lastMovingMs >= newTripAfterMs

    /** True when [movedM] is farther than any vehicle could travel between the two fixes, accuracy included. */
    private fun isImpossibleJump(from: DeviceLocation, to: DeviceLocation, movedM: Float): Boolean {
        val seconds = (to.elapsedMs - from.elapsedMs) / MS_PER_SECOND
        return movedM > MAX_PLAUSIBLE_SPEED_MPS * seconds + (from.accuracyM ?: 0f) + (to.accuracyM ?: 0f)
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
        const val NEW_TRIP_AFTER_MS = 2 * 60 * 60 * 1_000L
        const val MAX_GAP_MS = 10_000L
        const val MAX_ACCURACY_M = 50f
        const val MAX_PLAUSIBLE_SPEED_MPS = 70f
        const val MAX_ACCEL_MPS2 = 8f
        const val MIN_ACCEL_WINDOW_S = 1f
        const val MS_PER_SECOND = 1000f
    }
}
