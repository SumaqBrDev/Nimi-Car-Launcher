package com.antigravity.nimilauncher.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class HttpJsonTest {

    @Test
    fun bodyUpToTheCapIsRead() {
        val body = ByteArray(20_000) { it.toByte() }
        assertArrayEquals(body, ByteArrayInputStream(body).readBytesCapped(body.size))
    }

    @Test
    fun oversizedBodyIsRefused() {
        assertNull(ByteArrayInputStream(ByteArray(20_001)).readBytesCapped(20_000))
    }
}
