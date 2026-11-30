package com.antigravity.nimilauncher.data.obd

/** How an adapter talks to the phone: Bluetooth Classic serial (SPP) or a BLE UART service. */
enum class ObdTransportKind { CLASSIC, BLE }

/**
 * Supported adapter presets. All of them speak the ELM327 AT protocol; they differ in transport and in
 * timing quirks. Timeouts are in milliseconds.
 *
 * @property extraInit AT commands sent after the common init sequence and before the protocol search.
 * @property requestTimeoutMs how long a normal PID request may take before the adapter is considered stuck.
 * @property pollIntervalMs minimum spacing between two PID requests, which caps the overall poll rate.
 * @property interCommandDelayMs pause between init commands for slow clones.
 */
enum class ObdAdapter(
    val transport: ObdTransportKind,
    val extraInit: List<String>,
    val requestTimeoutMs: Long,
    val pollIntervalMs: Long,
    val interCommandDelayMs: Long,
) {
    GENERIC_ELM327_CLASSIC(ObdTransportKind.CLASSIC, emptyList(), 3_000L, 350L, 80L),
    VGATE_ICAR_PRO_BLE(ObdTransportKind.BLE, listOf("ATAT1"), 2_000L, 250L, 30L),
    VEEPEAK_BLE(ObdTransportKind.BLE, listOf("ATAT1"), 2_000L, 250L, 30L),
    OBDLINK_MX_CLASSIC(ObdTransportKind.CLASSIC, listOf("ATAT1", "ATST32"), 1_500L, 250L, 20L),
}

/** Connection phase of the OBD-II link. */
sealed interface ObdStatus {
    /** The feature switch is off; nothing touches Bluetooth. */
    data object Disabled : ObdStatus

    /** The feature is on but the Bluetooth runtime permission has not been granted. */
    data object NoPermission : ObdStatus

    /** The phone's Bluetooth radio is switched off. */
    data object BluetoothOff : ObdStatus

    /** No adapter address has been chosen in settings. */
    data object NoDevice : ObdStatus

    data object Connecting : ObdStatus

    data object Connected : ObdStatus

    /** The last attempt failed; a retry is scheduled. [message] is a short technical description. */
    data class Error(val message: String) : ObdStatus
}

/** Latest decoded engine values; a null field means the vehicle did not answer that request. */
data class ObdReadings(
    val rpm: Int? = null,
    val speedKmh: Int? = null,
    val coolantC: Int? = null,
    val intakeKpa: Int? = null,
    val voltage: Double? = null,
    val loadPercent: Int? = null,
)

/** Everything the UI needs from the OBD-II link. */
data class ObdState(
    val status: ObdStatus = ObdStatus.Disabled,
    val readings: ObdReadings = ObdReadings(),
    val lastUpdateMs: Long = 0L,
) {
    val connected: Boolean get() = status == ObdStatus.Connected
}

/** A selectable adapter: a bonded Classic device or a device found by a BLE scan. */
data class ObdDevice(val name: String?, val address: String)

/** State of the BLE scan used to pick an adapter. */
data class ObdScanState(
    val scanning: Boolean = false,
    val devices: List<ObdDevice> = emptyList(),
)
