package com.antigravity.nimilauncher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {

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
}
