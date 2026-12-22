package com.antigravity.nimilauncher.data

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Pure helpers for the UTC month buckets used by [NavUsageRepository]. */
internal object NavUsageMonth {

    /** Month key (`yyyy-MM`, UTC) for [instant]. */
    fun key(instant: Instant): String {
        val utc = instant.atZone(ZoneOffset.UTC)
        return "%04d-%02d".format(utc.year, utc.monthValue)
    }

    /** Milliseconds from [instant] until the first instant of the next UTC month; always positive. */
    fun millisUntilNextMonth(instant: Instant): Long {
        val utc: ZonedDateTime = instant.atZone(ZoneOffset.UTC)
        val next = utc.withDayOfMonth(1).toLocalDate().plusMonths(1).atStartOfDay(ZoneOffset.UTC)
        return next.toInstant().toEpochMilli() - instant.toEpochMilli()
    }

    /** Count stored for [month] in the Firestore `counts` map; 0 when absent or malformed. */
    fun countFor(counts: Any?, month: String): Int =
        ((counts as? Map<*, *>)?.get(month) as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
}
