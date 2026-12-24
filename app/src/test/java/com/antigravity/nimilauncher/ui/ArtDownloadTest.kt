package com.antigravity.nimilauncher.ui

import com.antigravity.nimilauncher.ui.components.fetchBytes
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Artwork downloads against a hostile local server. */
class ArtDownloadTest {

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val base = "http://127.0.0.1:${server.localPort}"
    private val requests = AtomicInteger()
    private val image = byteArrayOf(1, 2, 3, 4)

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                runCatching {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val path = reader.readLine().split(' ')[1]
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        requests.incrementAndGet()
                        val out = socket.getOutputStream()
                        fun head(status: String, header: String) =
                            out.write("HTTP/1.1 $status\r\n$header\r\nConnection: close\r\n\r\n".toByteArray())
                        fun redirect(to: String) = head("302 Found", "Location: $to")
                        when (path) {
                            "/file" -> redirect("file:///etc/hosts")
                            "/jar" -> redirect("jar:file:///tmp/a.jar!/a.png")
                            "/ftp" -> redirect("ftp://127.0.0.1/a.png")
                            "/loop" -> redirect("/loop")
                            "/moved" -> redirect("/image")
                            "/image" -> {
                                head("200 OK", "Content-Length: ${image.size}")
                                out.write(image)
                            }
                            else -> {
                                head("200 OK", "Content-Type: image/png")
                                out.write(ByteArray(MAX_BYTES + 1))
                            }
                        }
                        out.flush()
                    }
                }
            }
        }
    }

    @After
    fun stop() = server.close()

    private fun fetch(path: String) = fetchBytes(base + path, MAX_BYTES, 2_000, MAX_REDIRECTS)

    @Test(timeout = 10_000)
    fun redirectToNonWebSchemeIsRefused() {
        assertNull(fetch("/file"))
        assertNull(fetch("/jar"))
        assertNull(fetch("/ftp"))
    }

    @Test(timeout = 10_000)
    fun redirectLoopStops() {
        assertNull(fetch("/loop"))
        assertEquals(MAX_REDIRECTS + 1, requests.get())
    }

    @Test(timeout = 10_000)
    fun oversizedBodyIsRefused() {
        assertNull(fetch("/big"))
    }

    @Test(timeout = 10_000)
    fun ordinaryRedirectStillWorks() {
        assertArrayEquals(image, fetch("/moved"))
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024
        const val MAX_REDIRECTS = 4
    }
}
