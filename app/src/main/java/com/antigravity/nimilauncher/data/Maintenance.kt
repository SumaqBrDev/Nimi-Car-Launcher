package com.antigravity.nimilauncher.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Service items tracked by the maintenance records. */
enum class MaintenanceKind(val defaultIntervalKm: Int) {
    OIL(10_000),
    TIRES(40_000),
    FILTERS(15_000),
    BATTERY(0),
}

/**
 * One maintenance item. [intervalKm] of 0 means "no interval": only the last service date is shown.
 * [lastServiceKm] is an odometer reading, [lastServiceDateMs] an epoch timestamp.
 */
data class MaintenanceItem(
    val kind: MaintenanceKind,
    val intervalKm: Int = kind.defaultIntervalKm,
    val lastServiceKm: Double? = null,
    val lastServiceDateMs: Long? = null,
)

/** How close a service is: [OK] is plenty of margin, [SOON] under a quarter of the interval, [DUE] under a tenth or overdue. */
enum class MaintenanceLevel { OK, SOON, DUE }

/** Computed progress of one [MaintenanceItem] against the current odometer. */
data class MaintenanceStatus(
    val item: MaintenanceItem,
    val kmLeft: Double,
    val level: MaintenanceLevel,
) {
    /** Fraction of the interval already used, 0..1. */
    val usedFraction: Float
        get() = (1.0 - kmLeft / item.intervalKm).coerceIn(0.0, 1.0).toFloat()
}

/**
 * Persisted maintenance records. The launcher has no real odometer, so the reading is the value the
 * user entered ([odometerOffsetKm] plus [accumulatedM]) advanced by every metre the trip tracker
 * measured since; [accumulatedM] is never reset by a trip reset.
 */
data class MaintenanceState(
    val odometerOffsetKm: Double? = null,
    val accumulatedM: Double = 0.0,
    val items: List<MaintenanceItem> = MaintenanceKind.entries.map { MaintenanceItem(it) },
) {
    /** Estimated odometer in km, or null until the user enters it. */
    val odometerKm: Double?
        get() = odometerOffsetKm?.let { it + accumulatedM / METERS_PER_KM }

    /** Returns the progress of [item], or null when it has no interval, no last service or no odometer. */
    fun statusOf(item: MaintenanceItem): MaintenanceStatus? {
        val odometer = odometerKm ?: return null
        val last = item.lastServiceKm ?: return null
        if (item.intervalKm <= 0) return null
        val left = last + item.intervalKm - odometer
        val level = when {
            left <= item.intervalKm * DUE_FRACTION -> MaintenanceLevel.DUE
            left <= item.intervalKm * SOON_FRACTION -> MaintenanceLevel.SOON
            else -> MaintenanceLevel.OK
        }
        return MaintenanceStatus(item, left, level)
    }

    /** The tracked item closest to its service, or null when none can be computed yet. */
    val mostUrgent: MaintenanceStatus?
        get() = items.mapNotNull(::statusOf).minByOrNull { it.kmLeft / it.item.intervalKm }

    private companion object {
        const val METERS_PER_KM = 1000.0
        const val DUE_FRACTION = 0.10
        const val SOON_FRACTION = 0.25
    }
}

/** Serialises [items] to the JSON array stored in the preferences. */
internal fun maintenanceItemsToJson(items: List<MaintenanceItem>): String {
    val array = JSONArray()
    items.forEach { item ->
        array.put(
            JSONObject().apply {
                put("kind", item.kind.name)
                put("interval", item.intervalKm)
                item.lastServiceKm?.takeIf { it.isFinite() }?.let { put("km", it) }
                item.lastServiceDateMs?.let { put("date", it) }
            },
        )
    }
    return array.toString()
}

/**
 * Reads the stored JSON array, keeping one item per [MaintenanceKind] in declaration order. Missing,
 * unknown or malformed entries fall back to the kind's defaults.
 */
internal fun maintenanceItemsFromJson(raw: String?): List<MaintenanceItem> {
    val stored = mutableMapOf<MaintenanceKind, MaintenanceItem>()
    if (!raw.isNullOrBlank()) {
        try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val kind = MaintenanceKind.entries.firstOrNull { it.name == json.optString("kind") } ?: continue
                stored[kind] = MaintenanceItem(
                    kind = kind,
                    intervalKm = json.optInt("interval", kind.defaultIntervalKm).coerceAtLeast(0),
                    lastServiceKm = if (json.has("km")) json.optDouble("km").takeIf { it.isFinite() && it >= 0.0 } else null,
                    lastServiceDateMs = if (json.has("date")) json.optLong("date") else null,
                )
            }
        } catch (_: JSONException) {
            stored.clear()
        }
    }
    return MaintenanceKind.entries.map { stored[it] ?: MaintenanceItem(it) }
}
