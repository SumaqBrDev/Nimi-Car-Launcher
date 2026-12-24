package com.antigravity.nimilauncher.data.obd

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** Reply reading against adapters that stream without ever sending the prompt. */
class ObdReadTest {

    /** Never runs dry and never sends '>'; [pauseMs] throttles it so only the deadline can end a read. */
    private class EndlessStream(private val pauseMs: Long = 0) : InputStream() {
        var served = 0L
        override fun available(): Int = 64
        override fun read(): Int = 'A'.code.also { served++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pauseMs > 0) Thread.sleep(pauseMs)
            b.fill('A'.code.toByte(), off, off + len)
            served += len
            return len
        }
    }

    @Test(timeout = 5_000)
    fun floodWithoutPromptFailsAsLinkError() {
        val stream = EndlessStream()
        val error = assertThrows(IOException::class.java) {
            runBlocking { readReply(stream, PromptBuffer(), 60_000) }
        }
        assertTrue(error !is ObdTimeoutException)
        assertTrue(stream.served < 8_192)
    }

    @Test(timeout = 5_000)
    fun slowTrickleWithoutPromptTimesOut() {
        assertThrows(ObdTimeoutException::class.java) {
            runBlocking { readReply(EndlessStream(pauseMs = 20), PromptBuffer(), 200) }
        }
    }

    @Test(timeout = 5_000)
    fun drainOfEndlessInputReturns() {
        val stream = EndlessStream()
        discardInput(stream)
        assertTrue(stream.served <= 8_192)
    }

    @Test(timeout = 5_000)
    fun multiLineReplyStillReads() = runBlocking {
        val input = ByteArrayInputStream("SEARCHING...\r41 0C 1A F8\r\r>OK\r>".toByteArray())
        val buffer = PromptBuffer()
        assertEquals("SEARCHING...\r41 0C 1A F8\r\r", readReply(input, buffer, 1_000))
        assertEquals("OK\r", readReply(input, buffer, 1_000))
    }

    @Test
    fun bufferIsUsableAfterOverflow() {
        val buffer = PromptBuffer()
        assertThrows(IOException::class.java) { buffer.append("A".repeat(5_000)) }
        buffer.append("OK>")
        assertEquals("OK", buffer.takeReply())
    }
}
