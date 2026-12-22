package com.antigravity.nimilauncher.ui

import com.antigravity.nimilauncher.ui.components.ArtSource
import com.antigravity.nimilauncher.ui.components.artSourceOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtSourceTest {

    private val demoDir = "/data/cache/demo-art"

    @Test
    fun webSchemesAreAccepted() {
        assertEquals(ArtSource.WEB, artSourceOf("https://i.scdn.co/image/abc"))
        assertEquals(ArtSource.WEB, artSourceOf("HTTP://example.com/a.png"))
    }

    @Test
    fun contentSchemeIsAccepted() {
        assertEquals(ArtSource.LOCAL, artSourceOf("content://media/external/audio/albumart/1"))
    }

    @Test
    fun fileInsideAllowedDirIsAccepted() {
        assertEquals(ArtSource.LOCAL, artSourceOf("file:///data/cache/demo-art/cover0.png", demoDir))
    }

    @Test
    fun fileIsRejectedWithoutAllowedDir() {
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art/cover0.png"))
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art/cover0.png", null))
    }

    @Test
    fun fileOutsideAllowedDirIsRejected() {
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/data/app/shared_prefs/x.xml", demoDir))
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art-evil/a.png", demoDir))
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art", demoDir))
        assertEquals(ArtSource.NONE, artSourceOf("file://host/data/cache/demo-art/a.png", demoDir))
    }

    @Test
    fun pathTraversalIsRejected() {
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art/../secret", demoDir))
        assertEquals(ArtSource.NONE, artSourceOf("file:///data/cache/demo-art/%2e%2e/secret", demoDir))
    }

    @Test
    fun blankAndUnknownSchemesAreRejected() {
        assertEquals(ArtSource.NONE, artSourceOf(""))
        assertEquals(ArtSource.NONE, artSourceOf("   "))
        assertEquals(ArtSource.NONE, artSourceOf("javascript:alert(1)"))
        assertEquals(ArtSource.NONE, artSourceOf("ftp://host/a.png"))
        assertEquals(ArtSource.NONE, artSourceOf("/sdcard/a.png"))
        assertEquals(ArtSource.NONE, artSourceOf("httpfoo"))
    }
}
