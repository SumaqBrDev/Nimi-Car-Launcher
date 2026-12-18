package com.antigravity.nimilauncher.data.obd

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ParserTest {

    private fun value(raw: String, pid: ObdPid) = Elm327Parser.value(raw, pid)

    @Test
    fun `request text is mode 01 followed by the PID in hex`() {
        assertEquals("010C", ObdPid.RPM.request)
        assertEquals("010D", ObdPid.SPEED.request)
        assertEquals("0105", ObdPid.COOLANT_TEMP.request)
        assertEquals("0142", ObdPid.MODULE_VOLTAGE.request)
    }

    @Test
    fun `vehicle speed is the raw byte in km per hour`() {
        assertEquals(60.0, value("41 0D 3C", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `rpm is the 16 bit value divided by four`() {
        // 0x1AF8 = 6904, / 4 = 1726 rpm (SAE J1979 formula (256*A + B) / 4)
        assertEquals(1726.0, value("41 0C 1A F8", ObdPid.RPM)!!, 0.0)
    }

    @Test
    fun `coolant temperature subtracts the 40 degree offset`() {
        assertEquals(83.0, value("41 05 7B", ObdPid.COOLANT_TEMP)!!, 0.0)
        assertEquals(-40.0, value("41 05 00", ObdPid.COOLANT_TEMP)!!, 0.0)
    }

    @Test
    fun `engine load scales the byte to a percentage`() {
        assertEquals(100.0, value("41 04 FF", ObdPid.ENGINE_LOAD)!!, 0.0)
        assertEquals(0.0, value("41 04 00", ObdPid.ENGINE_LOAD)!!, 0.0)
        assertEquals(50.2, value("41 04 80", ObdPid.ENGINE_LOAD)!!, 0.05)
    }

    @Test
    fun `intake pressure is the raw byte in kilopascals`() {
        assertEquals(101.0, value("41 0B 65", ObdPid.INTAKE_PRESSURE)!!, 0.0)
    }

    @Test
    fun `control module voltage is the 16 bit value in millivolts`() {
        // 0x39D8 = 14808 mV
        assertEquals(14.808, value("41 42 39 D8", ObdPid.MODULE_VOLTAGE)!!, 0.0001)
    }

    @Test
    fun `payload returns the raw data bytes`() {
        assertArrayEquals(intArrayOf(0x1A, 0xF8), Elm327Parser.payload("41 0C 1A F8", ObdPid.RPM))
    }

    @Test
    fun `response without spaces is decoded`() {
        assertEquals(60.0, value("410D3C", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `lowercase hex is decoded`() {
        assertEquals(60.0, value("41 0d 3c", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `echoed command and prompt character are ignored`() {
        assertEquals(60.0, value("010D\r41 0D 3C\r\r>", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `CAN header before the response is skipped`() {
        assertEquals(60.0, value("7E8 03 41 0D 3C", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `searching banner before the response is ignored`() {
        assertEquals(60.0, value("SEARCHING...\r41 0D 3C\r>", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `when several ECUs answer the first valid line wins`() {
        assertEquals(60.0, value("7E8 03 41 0D 3C\r7E9 03 41 0D 50", ObdPid.SPEED)!!, 0.0)
    }

    @Test
    fun `reply for another PID gives no reading`() {
        assertNull(value("41 0C 1A F8", ObdPid.SPEED))
    }

    @Test
    fun `truncated frames give no reading`() {
        assertNull(value("41 0D", ObdPid.SPEED))
        assertNull(value("41 0C 1A", ObdPid.RPM))
        assertNull(value("41", ObdPid.SPEED))
        assertNull(value("41 0C 1A F", ObdPid.RPM))
    }

    @Test
    fun `garbage and empty input give no reading`() {
        assertNull(value("", ObdPid.SPEED))
        assertNull(value("   \r\n  ", ObdPid.SPEED))
        assertNull(value("ZZ 41 0D GG", ObdPid.SPEED))
        assertNull(value("hello world", ObdPid.SPEED))
        assertNull(value("41 0D 3G", ObdPid.SPEED))
    }

    @Test
    fun `NO DATA is reported as no data and gives no reading`() {
        assertTrue(Elm327Parser.isNoData("NO DATA"))
        assertTrue(Elm327Parser.isNoData("NO DATA\r\r>"))
        assertNull(value("NO DATA", ObdPid.SPEED))
    }

    @Test
    fun `adapter errors are reported as no data`() {
        assertTrue(Elm327Parser.isNoData("?"))
        assertTrue(Elm327Parser.isNoData("UNABLE TO CONNECT"))
        assertTrue(Elm327Parser.isNoData("SEARCHING...\rUNABLE TO CONNECT\r>"))
        assertTrue(Elm327Parser.isNoData("BUS ERROR"))
        assertTrue(Elm327Parser.isNoData("BUFFER FULL"))
    }

    @Test
    fun `unable to connect gives no reading`() {
        assertNull(value("SEARCHING...\rUNABLE TO CONNECT", ObdPid.SPEED))
    }

    @Test
    fun `a valid reply is not flagged as no data`() {
        assertFalse(Elm327Parser.isNoData("41 0D 3C"))
        assertFalse(Elm327Parser.isNoData("SEARCHING...\r41 0D 3C\r>"))
    }

    @Test
    fun `lines splits on carriage returns and newlines and drops blanks`() {
        assertEquals(listOf("A", "B", "C"), Elm327Parser.lines("A\r\n B \r\r\nC\n"))
    }

    @Test
    fun `battery voltage is parsed from an ATRV answer`() {
        assertEquals(12.6, Elm327Parser.batteryVoltage("12.6V")!!, 0.0)
        assertEquals(12.6, Elm327Parser.batteryVoltage("ATRV\r12.6V\r>")!!, 0.0)
        assertEquals(13.0, Elm327Parser.batteryVoltage("13V")!!, 0.0)
    }

    @Test
    fun `implausible or missing battery voltage gives no reading`() {
        assertNull(Elm327Parser.batteryVoltage("0.0V"))
        assertNull(Elm327Parser.batteryVoltage("99V"))
        assertNull(Elm327Parser.batteryVoltage("NO DATA"))
        assertNull(Elm327Parser.batteryVoltage(""))
    }

    @Test
    fun `a voltage with a stray leading digit is rejected instead of truncated`() {
        // "112.6V" must not be read as 12.6 V by dropping the first digit.
        assertNull(Elm327Parser.batteryVoltage("112.6V"))
        assertEquals(14.2, Elm327Parser.batteryVoltage("14.2 V")!!, 0.0)
        assertEquals(12.64, Elm327Parser.batteryVoltage("12.64V")!!, 0.0)
    }

    @Test
    fun `adapter error replies give no battery voltage`() {
        assertNull(Elm327Parser.batteryVoltage("?"))
        assertNull(Elm327Parser.batteryVoltage("ERROR"))
        assertNull(Elm327Parser.batteryVoltage("UNABLE TO CONNECT"))
    }

    @Test
    fun `question mark and ERROR replies give no PID reading`() {
        assertNull(value("?", ObdPid.RPM))
        assertNull(value("ERROR", ObdPid.RPM))
        assertTrue(Elm327Parser.isNoData("CAN ERROR"))
        assertFalse(Elm327Parser.isNoData("41 0C 1A F8"))
    }
}
