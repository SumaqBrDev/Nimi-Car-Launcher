package com.antigravity.nimilauncher.data

import kotlin.math.abs

/**
 * Fills in [DeviceLocation.speedMps] for GPS-class fixes whose provider did not report one
 * (common on head units, where `Location.hasSpeed()` is often false).
 *
 * Speed is derived from the distance between the current fix and an earlier GPS-class fix that is
 * at least [MIN_BASELINE_MS] old, so metre-level jitter does not read as movement. Fixes with poor
 * accuracy are never used, and results above [MAX_SPEED_MPS] (about 300 km/h) are discarded.
 *
 * A derived value that implies an acceleration no car can reach (a position jump after a cold start,
 * a tunnel or a stale cached fix) is held back: the baseline restarts at the current fix and the value
 * is only shown once the next derivation confirms it. Network and IP fixes pass through untouched.
 * Safe to call from several threads.
 *
 * [distance] measures metres between two coordinates; it defaults to the pure-Kotlin [GeoMath] helper.
 */
internal class SpeedDeriver(private val distance: DistanceFunction = GeoMath::distanceMeters) {

    private val history = ArrayDeque<DeviceLocation>()
    private var lastSpeed: Float? = null
    private var lastSpeedMs = 0L
    private var pending: Float? = null
    private var pendingMs = 0L

    /** Returns [fix] with a reported or derived speed, or with a null speed when none is trustworthy. */
    @Synchronized
    fun fill(fix: DeviceLocation): DeviceLocation {
        if (!fix.isGpsClass) return fix
        val accuracy = fix.accuracyM
        if (accuracy != null && accuracy > MAX_ACCURACY_M) return fix.copy(speedMps = null)

        val reported = fix.speedMps?.takeIf { it in 0f..MAX_SPEED_MPS }
        val derived = derive(fix)?.let { confirm(it, fix) }
        record(fix)

        val speed = when {
            reported == null -> derived
            reported <= STATIONARY_MPS && derived != null && derived >= MOVING_OVERRIDE_MPS -> derived
            else -> reported
        }
        if (speed != null) {
            lastSpeed = speed
            lastSpeedMs = fix.elapsedMs
        }
        return fix.copy(speedMps = speed)
    }

    private fun derive(fix: DeviceLocation): Float? {
        val base = history.lastOrNull { fix.elapsedMs - it.elapsedMs in MIN_BASELINE_MS..HISTORY_MS } ?: return null
        val seconds = (fix.elapsedMs - base.elapsedMs) / MS_PER_SECOND
        val meters = distance(base.lat, base.lon, fix.lat, fix.lon)
        val noiseFloor = maxOf(base.accuracyM ?: 0f, fix.accuracyM ?: 0f, MIN_NOISE_M)
        if (meters <= noiseFloor) return 0f
        val speed = meters / seconds
        return speed.takeIf { it <= MAX_SPEED_MPS }
    }

    /**
     * Passes [speed] through when it is physically reachable from the last known speed (or from the
     * value held back by the previous call); otherwise holds it back, restarts the baseline and returns null.
     */
    private fun confirm(speed: Float, fix: DeviceLocation): Float? {
        if (reachable(lastSpeed ?: 0f, lastSpeedMs, speed, fix.elapsedMs, assumeAt = fix.elapsedMs - MIN_BASELINE_MS)) {
            pending = null
            return speed
        }
        val held = pending
        if (held != null && reachable(held, pendingMs, speed, fix.elapsedMs, assumeAt = pendingMs)) {
            pending = null
            return speed
        }
        pending = speed
        pendingMs = fix.elapsedMs
        history.clear()
        return null
    }

    /** True when going from [from] (measured at [fromMs], or at [assumeAt] when unknown) to [to] needs at most [MAX_ACCEL_MPS2]. */
    private fun reachable(from: Float, fromMs: Long, to: Float, toMs: Long, assumeAt: Long): Boolean {
        val startMs = if (fromMs > 0L && toMs - fromMs <= SPEED_MEMORY_MS) fromMs else assumeAt
        val seconds = ((toMs - startMs) / MS_PER_SECOND).coerceAtLeast(MIN_ACCEL_WINDOW_S)
        return abs(to - from) / seconds <= MAX_ACCEL_MPS2
    }

    private fun record(fix: DeviceLocation) {
        if (history.isNotEmpty() && fix.elapsedMs < history.last().elapsedMs) return
        history.addLast(fix)
        while (history.isNotEmpty() && fix.elapsedMs - history.first().elapsedMs > HISTORY_MS) history.removeFirst()
    }

    private companion object {
        const val MAX_ACCURACY_M = 50f
        const val MAX_SPEED_MPS = 83.3f
        const val MAX_ACCEL_MPS2 = 8f
        const val MIN_ACCEL_WINDOW_S = 1f
        const val MIN_BASELINE_MS = 3_000L
        const val HISTORY_MS = 12_000L
        const val SPEED_MEMORY_MS = 15_000L
        const val MIN_NOISE_M = 3f
        const val STATIONARY_MPS = 0.5f
        const val MOVING_OVERRIDE_MPS = 1.5f
        const val MS_PER_SECOND = 1000f
    }
}
