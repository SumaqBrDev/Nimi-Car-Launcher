package com.antigravity.nimilauncher.ui

import com.antigravity.nimilauncher.data.DistanceUnit
import com.antigravity.nimilauncher.data.TimeFormat
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FormattingTest {

    private val labels = DistanceLabels(meters = "m", kilometers = "km", feet = "ft", miles = "mi")
    private lateinit var savedLocale: Locale

    @Before
    fun saveLocale() {
        savedLocale = Locale.getDefault()
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(savedLocale)
    }

    private fun km(meters: Double, locale: Locale = Locale.US) =
        formatDistanceText(DistanceUnit.KM, meters, locale, labels)

    private fun mi(meters: Double, locale: Locale = Locale.US) =
        formatDistanceText(DistanceUnit.MI, meters, locale, labels)

    private fun remaining(seconds: Int, locale: Locale = Locale.US) =
        formatRemainingText(seconds, locale, unitHour = "h", unitMinute = "min")

    private fun utcMillis(hour: Int, minute: Int) =
        LocalDateTime.of(2024, 6, 1, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `duration is formatted as hours minutes seconds`() {
        assertEquals("0:00:00", formatDuration(0))
        assertEquals("0:00:59", formatDuration(59_999))
        assertEquals("0:01:05", formatDuration(65_000))
        assertEquals("1:01:01", formatDuration(3_661_000))
        assertEquals("12:00:00", formatDuration(43_200_000))
    }

    @Test
    fun `negative duration is clamped to zero`() {
        assertEquals("0:00:00", formatDuration(-5_000))
    }

    @Test
    fun `media time is formatted as minutes and seconds`() {
        assertEquals("0:00", formatMediaTime(0))
        assertEquals("0:07", formatMediaTime(7_000))
        assertEquals("3:25", formatMediaTime(205_000))
        assertEquals("75:00", formatMediaTime(4_500_000))
    }

    @Test
    fun `negative media time is clamped to zero`() {
        assertEquals("0:00", formatMediaTime(-1_000))
    }

    @Test
    fun `short metric distances round to the nearest 10 m`() {
        assertEquals("0 m", km(0.0))
        assertEquals("0 m", km(4.0))
        assertEquals("10 m", km(5.0))
        assertEquals("850 m", km(849.0))
        assertEquals("860 m", km(855.0))
    }

    @Test
    fun `metric distance switches to kilometres at 1000 m`() {
        assertEquals("990 m", km(994.0))
        assertEquals("1.0 km", km(1_000.0))
        assertEquals("1.3 km", km(1_340.0))
    }

    @Test
    fun `a distance just under one kilometre can round up to 1000 m`() {
        // Current behaviour: the 10 m rounding runs before the km switch, so 999 m reads "1000 m".
        assertEquals("1000 m", km(999.0))
    }

    @Test
    fun `kilometres use one decimal below 10 and whole numbers from 10`() {
        assertEquals("9.9 km", km(9_940.0))
        // Current behaviour: 9.96 km is still below the 10 km limit, so one-decimal rounding prints "10.0 km".
        assertEquals("10.0 km", km(9_960.0))
        assertEquals("10 km", km(10_000.0))
        assertEquals("34 km", km(34_400.0))
        assertEquals("505 km", km(505_000.0))
    }

    @Test
    fun `short imperial distances are shown in feet rounded to 10`() {
        assertEquals("0 ft", mi(0.0))
        assertEquals("160 ft", mi(50.0))
        assertEquals("1050 ft", mi(320.0))
    }

    @Test
    fun `imperial distance switches to miles at 0 point 2 miles`() {
        assertEquals("0.2 mi", mi(322.0))
        assertEquals("1.0 mi", mi(1_609.344))
        assertEquals("9.9 mi", mi(15_900.0))
        assertEquals("10 mi", mi(16_100.0))
        assertEquals("62 mi", mi(100_000.0))
    }

    @Test
    fun `decimal separator follows the locale`() {
        // The one-decimal values use the device locale, so a decimal-comma locale prints "1,3 km".
        assertEquals("1,3 km", km(1_340.0, Locale.GERMANY))
        assertEquals("1.3 km", km(1_340.0, Locale.US))
        assertEquals("0,2 mi", mi(322.0, Locale.GERMANY))
        assertEquals("34 km", km(34_400.0, Locale.GERMANY))
    }

    @Test
    fun `short remaining times show minutes only`() {
        assertEquals("0 min", remaining(0))
        assertEquals("0 min", remaining(29))
        assertEquals("1 min", remaining(30))
        assertEquals("23 min", remaining(23 * 60))
        assertEquals("59 min", remaining(59 * 60 + 20))
    }

    @Test
    fun `long remaining times show hours and zero padded minutes`() {
        assertEquals("1 h 00 min", remaining(3_600))
        assertEquals("1 h 05 min", remaining(65 * 60))
        assertEquals("2 h 30 min", remaining(150 * 60))
        assertEquals("1 h 00 min", remaining(59 * 60 + 40))
    }

    @Test
    fun `negative remaining time is clamped to zero`() {
        assertEquals("0 min", remaining(-120))
    }

    @Test
    fun `remaining time is stable under a decimal comma default locale`() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("1 h 05 min", remaining(65 * 60, Locale.getDefault()))
        assertEquals("1,3 km", km(1_340.0, Locale.getDefault()))
    }

    @Test
    fun `24 hour clock has no suffix`() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals(ClockParts("00:05", null), formatClock(true, utcMillis(0, 5), Locale.US, utc))
        assertEquals(ClockParts("13:07", null), formatClock(true, utcMillis(13, 7), Locale.US, utc))
    }

    @Test
    fun `12 hour clock uses an upper case AM PM suffix`() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals(ClockParts("12:05", "AM"), formatClock(false, utcMillis(0, 5), Locale.US, utc))
        assertEquals(ClockParts("12:00", "PM"), formatClock(false, utcMillis(12, 0), Locale.US, utc))
        assertEquals(ClockParts("01:07", "PM"), formatClock(false, utcMillis(13, 7), Locale.US, utc))
        assertNull(formatClock(true, utcMillis(13, 7), Locale.US, utc).suffix)
    }

    @Test
    fun `clock digits are ASCII under a decimal comma locale`() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals("13:07", formatClock(true, utcMillis(13, 7), Locale.GERMANY, utc).time)
    }

    @Test
    fun `clock honours the supplied time zone`() {
        val madrid = TimeZone.getTimeZone("Europe/Madrid")
        assertEquals("14:00", formatClock(true, utcMillis(12, 0), Locale.US, madrid).time)
    }

    @Test
    fun `time format preference resolves to a 24 hour flag`() {
        assertTrue(resolve24Hour(TimeFormat.H24, systemIs24Hour = false))
        assertFalse(resolve24Hour(TimeFormat.H12, systemIs24Hour = true))
        assertTrue(resolve24Hour(TimeFormat.SYSTEM, systemIs24Hour = true))
        assertFalse(resolve24Hour(TimeFormat.SYSTEM, systemIs24Hour = false))
    }
}
