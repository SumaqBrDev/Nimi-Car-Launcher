package com.antigravity.nimilauncher.ui

import android.content.Context
import android.text.format.DateFormat
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** A formatted clock: [time] is "HH:mm" or "hh:mm"; [suffix] is AM/PM in 12-hour mode, else null. */
data class ClockParts(val time: String, val suffix: String?)

/** True when [format] resolves to a 24-hour clock for this device. */
fun Context.uses24Hour(format: TimeFormat): Boolean = when (format) {
    TimeFormat.SYSTEM -> DateFormat.is24HourFormat(this)
    TimeFormat.H12 -> false
    TimeFormat.H24 -> true
}

/** Formats [nowMs] according to the user's 12/24-hour preference. */
fun Context.clockParts(format: TimeFormat, nowMs: Long): ClockParts {
    val locale = Locale.getDefault()
    val date = Date(nowMs)
    return if (uses24Hour(format)) {
        ClockParts(SimpleDateFormat("HH:mm", locale).format(date), null)
    } else {
        ClockParts(
            time = SimpleDateFormat("hh:mm", locale).format(date),
            suffix = SimpleDateFormat("a", locale).format(date).uppercase(locale),
        )
    }
}

/** Formats a duration as H:MM:SS. */
fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
}

/** Formats a media position as M:SS. */
fun formatMediaTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

private const val METERS_PER_FOOT = 0.3048
private const val FEET_PER_MILE = 5280.0
private const val METERS_PER_MILE = 1609.344
private const val SHORT_STEP_M = 10
private const val ONE_DECIMAL_LIMIT = 10.0

/**
 * Formats a route distance for the navigation UI: metres/feet when short, otherwise km/mi with
 * one decimal below 10 and whole numbers above (for example "850 m", "1.3 km", "34 km").
 */
fun Context.formatDistance(unit: DistanceUnit, meters: Double): String {
    val locale = Locale.getDefault()
    return if (unit == DistanceUnit.KM) {
        if (meters < 1000.0) {
            val rounded = (meters / SHORT_STEP_M).roundToInt() * SHORT_STEP_M
            "$rounded ${getString(R.string.unit_m)}"
        } else {
            val km = meters / 1000.0
            val text = if (km < ONE_DECIMAL_LIMIT) String.format(locale, "%.1f", km) else km.roundToInt().toString()
            "$text ${getString(R.string.unit_km)}"
        }
    } else {
        val miles = meters / METERS_PER_MILE
        if (miles < 0.2) {
            val feet = (meters / METERS_PER_FOOT / SHORT_STEP_M).roundToInt() * SHORT_STEP_M
            "$feet ${getString(R.string.unit_ft)}"
        } else {
            val text = if (miles < ONE_DECIMAL_LIMIT) String.format(locale, "%.1f", miles) else miles.roundToInt().toString()
            "$text ${getString(R.string.unit_mi)}"
        }
    }
}

/** Formats a remaining duration as "23 min" or "1 h 05 min". */
fun Context.formatRemaining(seconds: Int): String {
    val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(0)
    val unitMin = getString(R.string.unit_min)
    return if (minutes < 60) {
        "$minutes $unitMin"
    } else {
        String.format(Locale.getDefault(), "%d %s %02d %s", minutes / 60, getString(R.string.unit_h), minutes % 60, unitMin)
    }
}
