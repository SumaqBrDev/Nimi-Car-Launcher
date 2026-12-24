package com.antigravity.nimilauncher.data

import com.antigravity.nimilauncher.data.radio.isWebStreamUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlTest {

    @Test
    fun webStreamsAreAccepted() {
        assertTrue(isWebStreamUrl("http://example.com:8000/live"))
        assertTrue(isWebStreamUrl("HTTPS://example.com/stream.mp3"))
    }

    @Test
    fun otherSchemesAreRejected() {
        listOf("file:///sdcard/a.mp3", "content://media/1", "asset:///a.mp3", "data:audio/mp3;base64,AA", "rtsp://h/s", "/sdcard/a.mp3", "")
            .forEach { assertFalse(it, isWebStreamUrl(it)) }
    }
}
