package com.antigravity.nimilauncher.data.obd

import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.math.roundToInt

/** What one poll step asks the adapter for. */
private enum class PollSlot(val pid: ObdPid?) {
    RPM(ObdPid.RPM),
    SPEED(ObdPid.SPEED),
    COOLANT(ObdPid.COOLANT_TEMP),
    INTAKE(ObdPid.INTAKE_PRESSURE),
    LOAD(ObdPid.ENGINE_LOAD),
    VOLTAGE(null),
}

/** Round-robin order: RPM and speed every other step, the slow-moving values once per round. */
private val PollSchedule = listOf(
    PollSlot.RPM, PollSlot.SPEED, PollSlot.INTAKE,
    PollSlot.RPM, PollSlot.SPEED, PollSlot.COOLANT,
    PollSlot.RPM, PollSlot.SPEED, PollSlot.VOLTAGE,
    PollSlot.RPM, PollSlot.SPEED, PollSlot.LOAD,
)

private const val RESET_TIMEOUT_MS = 4_000L
private const val INIT_TIMEOUT_MS = 2_000L
private const val PROTOCOL_SEARCH_TIMEOUT_MS = 12_000L
private const val MAX_CONSECUTIVE_TIMEOUTS = 3
private const val NANOS_PER_MS = 1_000_000L
private const val VOLTAGE_PID_MAX_MISSES = 3

/** Adapter replies that mean the vehicle bus is silent (ignition off, no ECU), not just a missing PID. */
private val BUS_ERROR_MARKERS = listOf("UNABLE TO CONNECT", "CAN ERROR", "BUS INIT", "BUS ERROR", "STOPPED")

/**
 * ELM327 session on top of an [ObdTransport]: runs the init sequence, then polls the dashboard PIDs in a
 * loop. Not thread-safe; one client drives one connection from a single coroutine.
 */
class Elm327Client(
    private val transport: ObdTransport,
    private val adapter: ObdAdapter,
) {
    private var readings = ObdReadings()
    private var protocolLocked = false
    private var consecutiveTimeouts = 0
    private var voltagePidSupported = true
    private var voltagePidMisses = 0

    /** Resets the adapter and configures it (no echo, no headers, automatic protocol). */
    suspend fun initialize() {
        send("ATZ", RESET_TIMEOUT_MS)
        pause()
        if (!send("ATE0", INIT_TIMEOUT_MS).contains("OK", ignoreCase = true)) {
            throw IOException("The device did not answer like an ELM327 adapter")
        }
        val setup = listOf("ATL0", "ATS0", "ATH0") + adapter.extraInit + "ATSP0"
        for (command in setup) {
            pause()
            send(command, INIT_TIMEOUT_MS)
        }
    }

    /**
     * Polls forever, calling [onReadings] after every request with the merged latest values. Returns only by
     * throwing: [IOException] when the link or adapter fails, or the cancellation of the calling coroutine.
     */
    suspend fun poll(onReadings: (ObdReadings) -> Unit) {
        var step = 0
        while (true) {
            val startedNs = System.nanoTime()
            readings = request(PollSchedule[step % PollSchedule.size])
            step++
            onReadings(readings)
            val elapsedMs = (System.nanoTime() - startedNs) / NANOS_PER_MS
            val remaining = adapter.pollIntervalMs - elapsedMs
            if (remaining > 0) delay(remaining)
        }
    }

    private suspend fun request(slot: PollSlot): ObdReadings {
        val pid = slot.pid
        return if (pid != null) readPid(pid) else readVoltage()
    }

    private suspend fun readPid(pid: ObdPid): ObdReadings {
        val raw = sendPoll(pid.request) ?: return readings
        val value = Elm327Parser.value(raw, pid)
        if (value != null) protocolLocked = true
        return readings.with(pid, value)
    }

    /** Control module voltage (0142), or the adapter's own ATRV measurement when the vehicle lacks that PID. */
    private suspend fun readVoltage(): ObdReadings {
        if (voltagePidSupported) {
            val raw = sendPoll(ObdPid.MODULE_VOLTAGE.request) ?: return readings
            val value = Elm327Parser.value(raw, ObdPid.MODULE_VOLTAGE)
            if (value != null) {
                protocolLocked = true
                voltagePidMisses = 0
                return readings.with(ObdPid.MODULE_VOLTAGE, value)
            }
            if (++voltagePidMisses >= VOLTAGE_PID_MAX_MISSES) voltagePidSupported = false
            return readings
        }
        val raw = sendPoll("ATRV") ?: return readings
        return readings.copy(voltage = Elm327Parser.batteryVoltage(raw))
    }

    /** Sends a poll request; null means it timed out (tolerated a few times in a row before giving up). */
    private suspend fun sendPoll(command: String): String? {
        val timeout = if (protocolLocked) adapter.requestTimeoutMs else PROTOCOL_SEARCH_TIMEOUT_MS
        return try {
            val reply = send(command, timeout)
            if (BUS_ERROR_MARKERS.any { reply.contains(it, ignoreCase = true) }) {
                throw ObdTimeoutException("Vehicle bus not responding")
            }
            consecutiveTimeouts = 0
            reply
        } catch (e: ObdTimeoutException) {
            consecutiveTimeouts++
            if (consecutiveTimeouts >= MAX_CONSECUTIVE_TIMEOUTS) throw e
            null
        }
    }

    private suspend fun send(command: String, timeoutMs: Long): String {
        transport.drain()
        transport.write("$command\r")
        return transport.readUntilPrompt(timeoutMs)
    }

    private suspend fun pause() {
        if (adapter.interCommandDelayMs > 0) delay(adapter.interCommandDelayMs)
    }

    private fun ObdReadings.with(pid: ObdPid, value: Double?): ObdReadings {
        val rounded = value?.roundToInt()
        return when (pid) {
            ObdPid.RPM -> copy(rpm = rounded)
            ObdPid.SPEED -> copy(speedKmh = rounded)
            ObdPid.COOLANT_TEMP -> copy(coolantC = rounded)
            ObdPid.INTAKE_PRESSURE -> copy(intakeKpa = rounded)
            ObdPid.ENGINE_LOAD -> copy(loadPercent = rounded)
            ObdPid.MODULE_VOLTAGE -> copy(voltage = value)
        }
    }
}
