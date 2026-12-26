package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.data.DeviceLocation
import com.antigravity.nimilauncher.data.LocationSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

class NavLinksTest {
    private val previous = Locale.getDefault()
    private val stop = TravelStop("s", "Café (north) & co", -13.1631, -72.545)

    private fun fix(source: LocationSource = LocationSource.GPS, accuracy: Float? = 10f, elapsed: Long = 1_000_000) =
        DeviceLocation(-12.0, -77.0, accuracy, null, null, source, elapsed)

    @Before
    fun spanishLocale() = Locale.setDefault(Locale.forLanguageTag("es-ES"))

    @After
    fun restoreLocale() = Locale.setDefault(previous)

    @Test
    fun linksUseDecimalPointsInASpanishLocale() {
        assertEquals("google.navigation:q=-13.163100,-72.545000", NavLinks.googleNavigation(stop))
        assertEquals(
            "om://map?v=1&ll=-13.163100,-72.545000&n=Caf%C3%A9%20%28north%29%20%26%20co&appname=Nimi",
            NavLinks.organicMaps(stop, null, "Mi ubicación"),
        )
        assertEquals(
            "om://route?sll=-12.000000,-77.000000&saddr=Mi%20ubicaci%C3%B3n" +
                "&dll=-13.163100,-72.545000&daddr=Caf%C3%A9%20%28north%29%20%26%20co&type=vehicle",
            NavLinks.organicMaps(stop, fix(), "Mi ubicación"),
        )
    }

    @Test
    fun onlyRecentAccurateRealFixesStartARoute() {
        val now = 1_000_000L
        assertEquals(fix(), NavLinks.routeStart(fix(), now + 120_000))
        assertNull(NavLinks.routeStart(null, now))
        assertNull(NavLinks.routeStart(fix(), now + 120_001))
        assertNull(NavLinks.routeStart(fix(LocationSource.IP), now))
        assertNull(NavLinks.routeStart(fix(accuracy = 500f), now))
        assertNull(NavLinks.routeStart(fix(accuracy = null), now))
    }
}
