package com.antigravity.nimilauncher.data.plans

import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinateParserTest {

    private fun assertPoint(lat: Double, lon: Double, input: String) =
        assertEquals(input, CoordinateResult.Ok(lat, lon), CoordinateParser.parse(input))

    @Test
    fun plainPairs() {
        assertPoint(-13.1631, -72.545, "-13.1631, -72.545")
        assertPoint(-13.1631, -72.545, "  -13.1631 -72.545 ")
        assertPoint(1.0, 2.0, "(1,2)")
    }

    @Test
    fun geoUris() {
        assertPoint(-13.5, -72.5, "geo:-13.5,-72.5")
        assertPoint(-13.5, -72.5, "geo:-13.5,-72.5,100;u=35?z=12")
        assertPoint(-13.5, -72.5, "geo:0,0?q=-13.5,-72.5(Camp%20site)")
        assertPoint(-13.1, -72.1, "geo:-13.2,-72.6?q=-13.1,-72.1(Camp)")
    }

    @Test
    fun googleMapsLinksPreferThePlaceMarkerOverTheViewport() {
        assertPoint(
            -13.1631,
            -72.545,
            "https://www.google.com/maps/place/X/@-13.2,-72.6,15z/data=!3m1!4b1!4m6!3d-13.1631!4d-72.545",
        )
        assertPoint(-13.2, -72.6, "https://www.google.com/maps/@-13.2,-72.6,15z")
        assertPoint(-13.1, -72.1, "https://maps.google.com/?q=-13.1%2C-72.1")
        assertPoint(-13.1, -72.1, "https://www.google.com.br/maps/search/?api=1&query=-13.1,-72.1")
        assertPoint(-13.1, -72.1, "Camp site\nhttps://maps.google.com/maps?q=loc:-13.1,-72.1")
    }

    private fun assertNoPoint(input: String) =
        assertEquals(input, CoordinateResult.Invalid, CoordinateParser.parse(input))

    @Test
    fun directionLinksOnlyUseAnExplicitDestination() {
        assertPoint(-13.1, -72.1, "https://www.google.com/maps/dir/?api=1&origin=-12,-77&destination=-13.1,-72.1")
        assertNoPoint("https://www.google.com/maps/dir/-12.0,-77.0/Cusco/@-13.2,-72.6,8z")
        assertNoPoint("https://www.google.com/maps/dir/A/B/@-13.2,-72.6,8z/data=!3d-12.0!4d-77.0")
    }

    @Test
    fun searchLinksUseTheSearchedPoint() {
        assertPoint(-13.1, -72.1, "https://www.google.com/maps/search/-13.1,+-72.1/@-14,-73,10z")
        assertNoPoint("https://www.google.com/maps/search/hotels/@-13.2,-72.6,15z")
    }

    @Test
    fun placeLinksNeverUseTheViewport() {
        assertPoint(-13.1, -72.1, "https://www.google.com/maps/place/-13.1,-72.1/@-14,-73,10z")
        assertPoint(3.0, 4.0, "https://www.google.com/maps/place/X/data=!3d1!4d2!3m1!3d3!4d4")
        assertNoPoint("https://www.google.com/maps/place/Cusco/@-13.2,-72.6,13z")
        assertNoPoint("https://maps.google.com/?ll=-13.2,-72.6&z=13")
    }

    @Test
    fun shortLinksAreReported() {
        listOf("https://maps.app.goo.gl/AbC123", "maps.app.goo.gl/AbC123", "https://goo.gl/maps/xyz").forEach {
            assertEquals(it, CoordinateResult.ShortLink, CoordinateParser.parse(it))
        }
    }

    @Test
    fun invalidAndOutOfRangeInput() {
        listOf(
            "", "hello", "12", "91, 0", "0, 181", "44,1 5,2", "geo:0,0", "geo:95,3",
            "https://example.com/?q=1,2", "https://www.google.com/maps/place/Cusco", "1,2,3",
        ).forEach { assertEquals(it, CoordinateResult.Invalid, CoordinateParser.parse(it)) }
    }
}
