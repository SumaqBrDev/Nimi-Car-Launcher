package com.antigravity.nimilauncher.data.obd

/** Mode 01 parameter IDs read by the dashboard, with their ELM327 request text and decoding formula. */
enum class ObdPid(val code: Int, val byteCount: Int) {
    ENGINE_LOAD(0x04, 1),
    COOLANT_TEMP(0x05, 1),
    INTAKE_PRESSURE(0x0B, 1),
    RPM(0x0C, 2),
    SPEED(0x0D, 1),
    MODULE_VOLTAGE(0x42, 2),
    ;

    /** The request line without the trailing carriage return, e.g. "010C". */
    val request: String get() = "01%02X".format(code)

    /** Decodes the data bytes that follow the "41 PP" header. */
    fun decode(bytes: IntArray): Double = when (this) {
        ENGINE_LOAD -> bytes[0] * PERCENT_SCALE / BYTE_MAX
        COOLANT_TEMP -> (bytes[0] - COOLANT_OFFSET).toDouble()
        INTAKE_PRESSURE -> bytes[0].toDouble()
        RPM -> (bytes[0] * BYTE_RANGE + bytes[1]) / RPM_DIVISOR
        SPEED -> bytes[0].toDouble()
        MODULE_VOLTAGE -> (bytes[0] * BYTE_RANGE + bytes[1]) / MILLIVOLTS
    }

    private companion object {
        const val PERCENT_SCALE = 100.0
        const val BYTE_MAX = 255.0
        const val BYTE_RANGE = 256
        const val COOLANT_OFFSET = 40
        const val RPM_DIVISOR = 4.0
        const val MILLIVOLTS = 1000.0
    }
}

/** Pure text handling for ELM327 responses; no Android or I/O dependencies. */
object Elm327Parser {

    private val voltageRegex = Regex("""(?<![\d.])(\d{1,2}(?:\.\d{1,2})?)\s*V""", RegexOption.IGNORE_CASE)
    private val hexRegex = Regex("^[0-9A-F]+$")

    /** Status lines the adapter prints that carry no data. */
    private val noiseMarkers = listOf("SEARCHING", "BUSINIT", "STOPPED")

    /** Splits a raw response into non-empty lines with surrounding whitespace removed. */
    fun lines(raw: String): List<String> =
        raw.split('\r', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * True when the response says the vehicle has nothing to report: NO DATA, a failed bus connection,
     * any "... ERROR" status, or the adapter's "?" for an unknown command.
     */
    fun isNoData(raw: String): Boolean {
        val compact = raw.uppercase().filterNot { it.isWhitespace() }
        return compact.contains("NODATA") ||
            compact.contains("UNABLETOCONNECT") ||
            compact.contains("ERROR") ||
            compact.contains("BUFFERFULL") ||
            compact.contains("?")
    }

    /**
     * Extracts the data bytes of a mode 01 reply for [pid], or null when the reply holds no valid
     * "41 PP ..." line. Spaces, the "SEARCHING..." banner and echoed commands are ignored; when several
     * ECUs answer, the first valid line wins.
     */
    fun payload(raw: String, pid: ObdPid): IntArray? {
        val header = "41%02X".format(pid.code)
        for (line in lines(raw)) {
            val compact = line.uppercase().filterNot { it.isWhitespace() }
            if (noiseMarkers.any { compact.startsWith(it) }) continue
            val start = compact.indexOf(header)
            if (start < 0) continue
            val data = compact.substring(start + header.length)
            if (data.length < pid.byteCount * 2 || !hexRegex.matches(data)) continue
            return IntArray(pid.byteCount) { data.substring(it * 2, it * 2 + 2).toInt(HEX_RADIX) }
        }
        return null
    }

    /** Decoded value of [pid] in its natural unit, or null when [raw] holds no valid reply. */
    fun value(raw: String, pid: ObdPid): Double? = payload(raw, pid)?.let { pid.decode(it) }

    /** Parses an ATRV answer such as "12.6V" into volts, or null when none is present or it is implausible. */
    fun batteryVoltage(raw: String): Double? {
        val match = voltageRegex.find(raw) ?: return null
        val volts = match.groupValues[1].toDoubleOrNull() ?: return null
        return volts.takeIf { it in MIN_VOLTS..MAX_VOLTS }
    }

    private const val HEX_RADIX = 16
    private const val MIN_VOLTS = 1.0
    private const val MAX_VOLTS = 40.0
}
