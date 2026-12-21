package com.antigravity.nimilauncher.ui

import com.antigravity.nimilauncher.ui.components.ArtSource
import com.antigravity.nimilauncher.ui.components.artSourceOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtSourceTest {

    @Test
    fun webSchemesAreAccepted() {
        assertEquals(ArtSource.WEB, artSourceOf("https://i.scdn.co/image/abc"))
        assertEquals(ArtSource.WEB, artSourceOf("HTTP://example.com/a.png"))
    }

    @Test
    fun localSchemesAreAccepted() {
        assertEquals(ArtSource.LOCAL, artSourceOf("file:///data/cache/demo-art/cover0.png"))
        assertEquals(ArtSource.LOCAL, artSourceOf("content://media/external/audio/albumart/1"))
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
