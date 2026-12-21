package com.antigravity.nimilauncher.data.demo

import com.antigravity.nimilauncher.data.obd.ObdReadings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.sin

/**
 * Synthetic engine readings for demo builds, used instead of a Bluetooth adapter. Values drift smoothly
 * around a steady city-driving profile so gauges look alive.
 */
object DemoObdFeed {

    private const val TICK_MS = 500L
    private const val PERIOD_TICKS = 40.0

    /** Emits a new [ObdReadings] every half second, forever. */
    fun readings(): Flow<ObdReadings> = flow {
        var tick = 0
        while (true) {
            val wave = sin(tick * 2 * Math.PI / PERIOD_TICKS)
            emit(
                ObdReadings(
                    rpm = (2_150 + 350 * wave).toInt(),
                    speedKmh = (54 + 4 * wave).toInt(),
                    coolantC = 90,
                    intakeKpa = (48 + 6 * wave).toInt(),
                    voltage = 13.9,
                    loadPercent = (38 + 8 * wave).toInt(),
                ),
            )
            tick++
            delay(TICK_MS)
        }
    }
}
