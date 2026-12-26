package com.antigravity.nimilauncher.data.plans

import com.antigravity.nimilauncher.data.HttpResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceSearchTest {

    private fun collection(vararg features: String) =
        """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""

    private fun feature(properties: String, coordinates: String = "[-66.8255307,-20.4638835]") =
        """{"type":"Feature","properties":{$properties},"geometry":{"type":"Point","coordinates":$coordinates}}"""

    @Test
    fun readsARealFeatureWithLongitudeFirst() {
        val body = collection(
            feature(
                """"osm_type":"N","osm_id":1764510169,"type":"house","name":"Hotel Jardines de Uyuni",
                    "street":"Avenida Potosí","city":"Uyuni","state":"Potosí","country":"Bolivia"""",
            ),
        )
        assertEquals(
            listOf(
                OsmPlace(
                    "Hotel Jardines de Uyuni",
                    "Avenida Potosí, Uyuni, Potosí, Bolivia",
                    -20.4638835,
                    -66.8255307,
                ),
            ),
            PlaceSearch.parse(body),
        )
    }

    @Test
    fun subtitleHasNoDuplicatesAndStreetReplacesAMissingName() {
        val body = collection(
            feature(""""name":"Uyuni","city":"Uyuni","state":"Potosí","country":"Bolivia""""),
            feature(""""street":"Calle Sucre","housenumber":"179","city":"Uyuni""""),
            feature(""""name":"Potosí","city":"Potosí","state":"Potosí""""),
        )
        val places = PlaceSearch.parse(body).orEmpty()
        assertEquals(listOf("Uyuni", "Calle Sucre 179", "Potosí"), places.map { it.name })
        assertEquals(listOf("Potosí, Bolivia", "Uyuni", ""), places.map { it.detail })
    }

    @Test
    fun skipsBadFeaturesAndCapsNames() {
        val body = collection(
            feature(""""city":"Uyuni""""),
            feature(""""name":"Swapped"""", "[-20.4,-166.8]"),
            feature(""""name":"Short"""", "[1.0]"),
            feature(""""name":"Text"""", """["1","2"]"""),
            """{"type":"Feature","properties":{"name":"No geometry"}}""",
            "5",
            feature(""""name":"${"x".repeat(MAX_NAME_LENGTH + 5)}""""),
        )
        assertEquals(listOf("x".repeat(MAX_NAME_LENGTH)), PlaceSearch.parse(body)?.map { it.name })
    }

    @Test
    fun tellsFailuresApart() {
        assertEquals(PlaceSearchResult.Offline, PlaceSearch.read(null))
        assertEquals(PlaceSearchResult.ServerError(429), PlaceSearch.read(HttpResult(429, "")))
        assertEquals(PlaceSearchResult.ServerError(200), PlaceSearch.read(HttpResult(200, "<html>")))
        assertEquals(PlaceSearchResult.NoResults, PlaceSearch.read(HttpResult(200, collection())))
        assertNull(PlaceSearch.parse("{}"))
    }

    @Test
    fun urlEncodesTheQueryAndRoundsTheBias() {
        assertEquals(
            "https://photon.komoot.io/api/?q=caf%C3%A9+%26+m%C3%A1s&limit=10&lat=-20.5&lon=-66.8",
            PlaceSearch.url(" café & más ", SearchPoint(-20.4638835, -66.8255307)),
        )
        assertEquals("https://photon.komoot.io/api/?q=Uyuni&limit=10", PlaceSearch.url("Uyuni", null))
    }
}
