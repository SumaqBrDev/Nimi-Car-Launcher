package com.antigravity.nimilauncher.ui

import android.content.Context
import android.text.format.DateFormat
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** A formatted clock: [time] is "HH:mm" or "hh:mm"; [suffix] is AM/PM in 12-hour mode, else null. */
data class ClockParts(val time: String, val suffix: String?)

/** Resolves [format] to a 24-hour flag; [systemIs24Hour] is only consulted for [TimeFormat.SYSTEM]. */
internal fun resolve24Hour(format: TimeFormat, systemIs24Hour: Boolean): Boolean = when (format) {
    TimeFormat.SYSTEM -> systemIs24Hour
    TimeFormat.H12 -> false
    TimeFormat.H24 -> true
}

/** True when [format] resolves to a 24-hour clock for this device. */
fun Context.uses24Hour(format: TimeFormat): Boolean = resolve24Hour(format, DateFormat.is24HourFormat(this))

/** Formats [nowMs] according to the user's 12/24-hour preference. */
fun Context.clockParts(format: TimeFormat, nowMs: Long): ClockParts =
    formatClock(uses24Hour(format), nowMs, Locale.getDefault())

/** Context-free clock formatting: "HH:mm" when [is24Hour], otherwise "hh:mm" plus an upper-case AM/PM suffix. */
internal fun formatClock(
    is24Hour: Boolean,
    nowMs: Long,
    locale: Locale,
    timeZone: TimeZone = TimeZone.getDefault(),
): ClockParts {
    val date = Date(nowMs)
    fun render(pattern: String) = SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }.format(date)
    return if (is24Hour) {
        ClockParts(render("HH:mm"), null)
    } else {
        ClockParts(time = render("hh:mm"), suffix = render("a").uppercase(locale))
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

/** Localised unit labels used by [formatDistanceText]. */
internal data class DistanceLabels(val meters: String, val kilometers: String, val feet: String, val miles: String)

/**
 * Formats a route distance for the navigation UI: metres/feet when short, otherwise km/mi with
 * one decimal below 10 and whole numbers above (for example "850 m", "1.3 km", "34 km").
 * The decimal separator follows the device locale (for example "1,3 km" in Spanish).
 */
fun Context.formatDistance(unit: DistanceUnit, meters: Double): String = formatDistanceText(
    unit = unit,
    meters = meters,
    locale = Locale.getDefault(),
    labels = DistanceLabels(
        meters = getString(R.string.unit_m),
        kilometers = getString(R.string.unit_km),
        feet = getString(R.string.unit_ft),
        miles = getString(R.string.unit_mi),
    ),
)

/** Context-free implementation of [formatDistance]. */
internal fun formatDistanceText(unit: DistanceUnit, meters: Double, locale: Locale, labels: DistanceLabels): String {
    return if (unit == DistanceUnit.KM) {
        if (meters < 1000.0) {
            val rounded = (meters / SHORT_STEP_M).roundToInt() * SHORT_STEP_M
            "$rounded ${labels.meters}"
        } else {
            val km = meters / 1000.0
            val text = if (km < ONE_DECIMAL_LIMIT) String.format(locale, "%.1f", km) else km.roundToInt().toString()
            "$text ${labels.kilometers}"
        }
    } else {
        val miles = meters / METERS_PER_MILE
        if (miles < 0.2) {
            val feet = (meters / METERS_PER_FOOT / SHORT_STEP_M).roundToInt() * SHORT_STEP_M
            "$feet ${labels.feet}"
        } else {
            val text = if (miles < ONE_DECIMAL_LIMIT) String.format(locale, "%.1f", miles) else miles.roundToInt().toString()
            "$text ${labels.miles}"
        }
    }
}

/** Formats a remaining duration as "23 min" or "1 h 05 min". */
fun Context.formatRemaining(seconds: Int): String =
    formatRemainingText(seconds, Locale.getDefault(), getString(R.string.unit_h), getString(R.string.unit_min))

/** Context-free implementation of [formatRemaining]. */
internal fun formatRemainingText(seconds: Int, locale: Locale, unitHour: String, unitMinute: String): String {
    val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(0)
    return if (minutes < 60) {
        "$minutes $unitMinute"
    } else {
        String.format(locale, "%d %s %02d %s", minutes / 60, unitHour, minutes % 60, unitMinute)
    }
}
