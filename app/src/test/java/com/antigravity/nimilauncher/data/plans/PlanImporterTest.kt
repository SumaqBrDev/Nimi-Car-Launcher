package com.antigravity.nimilauncher.data.plans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class PlanImporterTest {

    private fun import(bytes: ByteArray) = PlanImporter.import(bytes.inputStream(), "fallback")

    private fun import(text: String) = import(text.toByteArray())

    private fun success(text: String) = import(text) as ImportResult.Success

    private fun error(bytes: ByteArray) = (import(bytes) as ImportResult.Failure).error

    private fun error(text: String) = error(text.toByteArray())

    private fun kml(body: String) =
        """<?xml version="1.0" encoding="UTF-8"?><kml xmlns="http://www.opengis.net/kml/2.2"><Document>$body</Document></kml>"""

    private fun point(name: String, coordinates: String) =
        "<Placemark><name>$name</name><Point><coordinates>$coordinates</coordinates></Point></Placemark>"

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun gpxWaypointsAndRoutesBecomeStopsAndDaysAndTracksAreIgnored() {
        val result = success(
            """<?xml version="1.0"?><gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1">
            <metadata><name>South trip</name></metadata>
            <wpt lat="-25.5" lon="-49.2"><name>Fuel</name></wpt>
            <rte><name>Monday</name><rtept lat="-26.0" lon="-49.0"><name>A</name></rtept><rtept lat="-27.0" lon="-48.5"/></rte>
            <rte><rtept lat="-28.0" lon="-48.0"><name>C</name></rtept></rte>
            <trk><name>ignored</name><trkseg><trkpt lat="1" lon="2"/></trkseg></trk>
            </gpx>""",
        )
        assertEquals("South trip", result.plan.name)
        assertEquals(4, result.stops)
        assertEquals(listOf("", "Monday", ""), result.plan.days.map { it.title })
        assertEquals(listOf("A", "2"), result.plan.days[1].stops.map { it.name })
        assertEquals(-25.5, result.plan.days[0].stops[0].lat, 0.0)
    }

    @Test
    fun kmlFoldersAreDaysAndCoordinatesAreLongitudeFirst() {
        val result = success(
            kml(
                "<name>Trip</name><Folder><name>Day one</name>${point("A", "-49.5,-25.25,900")}" +
                    "<Placemark><name>road</name><LineString><coordinates>1,2 3,4</coordinates></LineString></Placemark>" +
                    "<Placemark><Polygon><outerBoundaryIs><LinearRing><coordinates>1,2</coordinates></LinearRing>" +
                    "</outerBoundaryIs></Polygon></Placemark></Folder>" +
                    "<Folder><name>Day two</name>${point("B", " -48.0,-27.0 ")}</Folder><Folder><name>Empty</name></Folder>",
            ),
        )
        assertEquals(listOf("Day one", "Day two"), result.plan.days.map { it.title })
        val first = result.plan.days[0].stops.single()
        assertEquals(-25.25, first.lat, 0.0)
        assertEquals(-49.5, first.lon, 0.0)
        assertEquals(0, result.skipped)
    }

    @Test
    fun kmzReadsTheFirstKmlEntryAndUsesTheFallbackName() {
        val bytes = zip("images/a.png" to ByteArray(10), "doc.kml" to kml(point("A", "1,2")).toByteArray())
        val result = import(bytes) as ImportResult.Success
        assertEquals("fallback", result.plan.name)
        assertEquals(2.0, result.plan.days.single().stops.single().lat, 0.0)
    }

    @Test
    fun kmzPrefersARootKmlAndFallsBackToANestedOne() {
        val overlay = "files/overlay.kml" to kml(point("overlay", "1,2")).toByteArray()
        val doc = "doc.kml" to kml(point("main", "1,2")).toByteArray()
        fun stopName(bytes: ByteArray) = (import(bytes) as ImportResult.Success).plan.days.single().stops.single().name
        assertEquals("main", stopName(zip(overlay, doc)))
        assertEquals("overlay", stopName(zip(overlay, "files/a.png" to ByteArray(10))))
    }

    @Test
    fun htmlInsideCdataDoesNotCountAsDoctype() {
        val body = "<Placemark><description><![CDATA[<!DOCTYPE html>]]></description>" +
            "<Point><coordinates>1,2</coordinates></Point></Placemark>"
        assertEquals(1, success(kml(body)).stops)
    }

    @Test
    fun invalidCoordinatesAreSkippedAndCounted() {
        val result = success(
            kml(point("ok", "1,2") + point("lat", "1,91") + point("lon", "181,2") + point("nan", "NaN,2") + point("one", "5")),
        )
        assertEquals(1, result.stops)
        assertEquals(4, result.skipped)
        assertEquals(ImportError.NO_STOPS, error("""<gpx><wpt lat="Infinity" lon="0"/></gpx>"""))
    }

    @Test
    fun doctypeAndEntitiesAreRefused() {
        val bomb = """<?xml version="1.0"?><!-- c --><!DOCTYPE kml [<!ENTITY a "aaaaaaaaaa">]><kml>&a;</kml>"""
        assertEquals(ImportError.UNSAFE, error(bomb))
        val external = """<!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/passwd">]><gpx>&x;</gpx>"""
        assertEquals(ImportError.UNSAFE, error(external))
        assertEquals(ImportError.UNSAFE, error(zip("doc.kml" to bomb.toByteArray())))
        assertEquals(ImportError.UNREADABLE, error(bomb.toByteArray(Charsets.UTF_16)))
    }

    @Test
    fun malformedInputFailsWithoutThrowing() {
        listOf("", "not xml", "<kml><Document>", "<html></html>", "PK garbage").forEach {
            assertEquals(it, ImportError.UNREADABLE, error(it))
        }
        assertEquals(ImportError.UNREADABLE, error(zip("readme.txt" to ByteArray(1))))
        val truncated = zip("doc.kml" to kml(point("A", "1,2")).toByteArray())
        assertNull((import(truncated.copyOf(40)) as? ImportResult.Success))
    }

    @Test
    fun oversizedFilesAndZipBombsAreRefused() {
        assertEquals(ImportError.TOO_LARGE, error(ByteArray(PlanImporter.MAX_BYTES + 1) { 'a'.code.toByte() }))
        val huge = ByteArray(PlanImporter.MAX_BYTES + 1) { ' '.code.toByte() }
        assertEquals(ImportError.TOO_LARGE, error(zip("doc.kml" to huge)))
    }

    @Test
    fun kmzWithLargePhotosBeforeTheKmlIsAccepted() {
        val photo = Random(1).nextBytes(PlanImporter.MAX_BYTES + 1)
        val bytes = zip("images/a.jpg" to photo, "doc.kml" to kml(point("A", "1,2")).toByteArray())
        assertEquals(1, (import(bytes) as ImportResult.Success).stops)
    }

    @Test
    fun kmzContainerSkippedBytesAndEntryCountAreLimited() {
        val doc = "doc.kml" to kml(point("A", "1,2")).toByteArray()
        val random = Random(1).nextBytes(PlanImporter.MAX_KMZ_BYTES + 1)
        assertEquals(ImportError.TOO_LARGE, error(zip("a.jpg" to random, doc)))
        val zeros = ByteArray((PlanImporter.MAX_SKIPPED_BYTES / 2 + 1).toInt())
        assertEquals(ImportError.TOO_LARGE, error(zip("a.bin" to zeros, "b.bin" to zeros, doc)))
        val many = Array(PlanImporter.MAX_KMZ_ENTRIES) { "f$it" to ByteArray(0) }
        assertEquals(ImportError.TOO_LARGE, error(zip(*many, doc)))
    }

    @Test
    fun networkLinkOnlyKmlHasItsOwnError() {
        val link = "<NetworkLink><name>Map</name><Link><href>https://example.com/a.kml</href></Link></NetworkLink>"
        assertEquals(ImportError.ONLINE_LINK, error(kml(link)))
        assertEquals(1, success(kml(link + point("A", "1,2"))).stops)
    }

    @Test
    fun stopCountIsLimited() {
        val atLimit = kml(point("p", "1,2").repeat(PlanImporter.MAX_STOPS))
        assertEquals(PlanImporter.MAX_STOPS, success(atLimit).stops)
        assertEquals(ImportError.TOO_MANY_STOPS, error(kml(point("p", "1,2").repeat(PlanImporter.MAX_STOPS + 1))))
    }
}
