package com.antigravity.nimilauncher.data.plans

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.ParserConfigurationException
import javax.xml.parsers.SAXParserFactory

/** Why a file could not be imported. */
enum class ImportError { TOO_LARGE, TOO_MANY_STOPS, UNSAFE, UNREADABLE, NO_STOPS, ONLINE_LINK }

/** Result of importing one file. */
sealed interface ImportResult {
    data class Success(val plan: TravelPlan, val stops: Int, val skipped: Int) : ImportResult
    data class Failure(val error: ImportError) : ImportResult
}

private class ImportFailure(val error: ImportError) : SAXException()

/**
 * Turns GPX, KML and KMZ files into a [TravelPlan]. The input is untrusted: size, expanded size and
 * stop count are limited, DOCTYPE is refused and [import] never throws. The format is detected from
 * the content, not from the file name.
 */
object PlanImporter {
    const val MAX_BYTES = 5 * 1024 * 1024
    const val MAX_KMZ_BYTES = 50 * 1024 * 1024
    const val MAX_SKIPPED_BYTES = 100L * 1024 * 1024
    const val MAX_KMZ_ENTRIES = 5_000
    const val MAX_STOPS = 2_000

    /** Reads [input]; [fallbackName] names the plan when the document has no name. */
    fun import(input: InputStream, fallbackName: String): ImportResult = try {
        val stream = BufferedInputStream(input)
        stream.mark(2)
        val zipped = stream.read() == 'P'.code && stream.read() == 'K'.code
        stream.reset()
        parse(if (zipped) unzipKml(stream) else readCapped(stream, MAX_BYTES), fallbackName)
    } catch (e: ImportFailure) {
        ImportResult.Failure(e.error)
    } catch (_: IOException) {
        ImportResult.Failure(ImportError.UNREADABLE)
    } catch (_: SAXException) {
        ImportResult.Failure(ImportError.UNREADABLE)
    } catch (_: ParserConfigurationException) {
        ImportResult.Failure(ImportError.UNREADABLE)
    } catch (_: RuntimeException) {
        // Parsers report some malformed input (bad zip names, encodings) as unchecked exceptions.
        ImportResult.Failure(ImportError.UNREADABLE)
    }

    private fun readCapped(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > limit) throw ImportFailure(ImportError.TOO_LARGE)
            out.write(buffer, 0, read)
        }
    }

    /**
     * Returns the first .kml entry at the root (normally doc.kml), or else the first nested one,
     * streaming the archive so that photos are never held in memory.
     * The container, the KML, the bytes inflated only to skip other entries and the number of
     * entries are all limited, whatever the zip headers claim.
     */
    private fun unzipKml(input: InputStream): ByteArray {
        ZipInputStream(CappedInputStream(input, MAX_KMZ_BYTES)).use { zip ->
            val scratch = ByteArray(8_192)
            var skipped = 0L
            var entries = 0
            var nested: ByteArray? = null
            while (true) {
                val entry = zip.nextEntry ?: return nested ?: throw ImportFailure(ImportError.UNREADABLE)
                if (++entries > MAX_KMZ_ENTRIES) throw ImportFailure(ImportError.TOO_LARGE)
                if (entry.name.endsWith(".kml", ignoreCase = true)) {
                    if ('/' !in entry.name) return readCapped(zip, MAX_BYTES)
                    if (nested == null) {
                        nested = readCapped(zip, MAX_BYTES)
                        continue
                    }
                }
                while (true) {
                    val read = zip.read(scratch)
                    if (read < 0) break
                    skipped += read
                    if (skipped > MAX_SKIPPED_BYTES) throw ImportFailure(ImportError.TOO_LARGE)
                }
            }
        }
    }

    /** Fails once more than [limit] bytes have been read from the wrapped stream. */
    private class CappedInputStream(input: InputStream, private val limit: Int) : FilterInputStream(input) {
        private var total = 0L

        override fun read(): Int = super.read().also { if (it >= 0) count(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count(it) }

        private fun count(read: Int) {
            total += read
            if (total > limit) throw ImportFailure(ImportError.TOO_LARGE)
        }
    }

    private fun parse(bytes: ByteArray, fallbackName: String): ImportResult {
        rejectDoctype(bytes)
        val handler = PlacesHandler()
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newSAXParser()
        // Second line of defence: the parser reports any DOCTYPE the prolog scan did not recognise.
        parser.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
        parser.parse(bytes.inputStream(), handler)
        val days = handler.days.filter { it.stops.isNotEmpty() }
        if (days.isEmpty()) {
            return ImportResult.Failure(if (handler.linksOnline) ImportError.ONLINE_LINK else ImportError.NO_STOPS)
        }
        val name = handler.documentName.ifBlank { fallbackName }.trim().take(MAX_NAME_LENGTH)
        val plan = TravelPlan(newId(), name, days.map { TravelDay(newId(), it.title.trim(), it.stops) })
        return ImportResult.Success(plan, handler.count, handler.skipped)
    }

    /** Refuses a DOCTYPE, which can only appear in the prolog, before the parser sees any entity. */
    private fun rejectDoctype(bytes: ByteArray) {
        // NUL bytes mean UTF-16/32, which would hide the declaration from this scan.
        if (bytes.any { it == 0.toByte() }) throw ImportFailure(ImportError.UNREADABLE)
        val text = String(bytes, Charsets.ISO_8859_1)
        var pos = 0
        while (pos < text.length) {
            val start = text.indexOf('<', pos)
            if (start < 0) return
            pos = when {
                text.startsWith("<?", start) -> text.indexOf("?>", start)
                text.startsWith("<!--", start) -> text.indexOf("-->", start)
                text.startsWith("<!", start) -> throw ImportFailure(ImportError.UNSAFE)
                else -> return
            }
            if (pos < 0) return
        }
    }

    private class DayBuilder(var title: String = "") {
        val stops = ArrayList<TravelStop>()
    }

    /** Streaming reader for both formats; the root element decides which rules apply. */
    private class PlacesHandler : DefaultHandler2() {
        val days = ArrayList<DayBuilder>()
        var documentName = ""
        var count = 0
        var skipped = 0
        var linksOnline = false

        private var gpx = false
        private val path = ArrayList<String>()
        private val text = StringBuilder()
        private val folders = ArrayList<DayBuilder>()
        private var loose: DayBuilder? = null
        private var route: DayBuilder? = null

        private var inPlace = false
        private var placeName = ""
        private var lat: Double? = null
        private var lon: Double? = null
        private var hasPoint = false

        override fun startDTD(name: String?, publicId: String?, systemId: String?) {
            throw ImportFailure(ImportError.UNSAFE)
        }

        override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            if (path.isEmpty()) {
                if (localName != "gpx" && localName != "kml") throw ImportFailure(ImportError.UNREADABLE)
                gpx = localName == "gpx"
            }
            path += localName
            text.setLength(0)
            when {
                gpx && (localName == "wpt" || localName == "rtept") -> {
                    startPlace()
                    lat = attributes.getValue("lat")?.trim()?.toDoubleOrNull()
                    lon = attributes.getValue("lon")?.trim()?.toDoubleOrNull()
                    hasPoint = true
                }
                gpx && localName == "rte" -> route = DayBuilder().also { days += it }
                !gpx && localName == "Folder" -> DayBuilder().also {
                    folders += it
                    days += it
                }
                !gpx && localName == "Placemark" -> startPlace()
                !gpx && localName == "NetworkLink" -> linksOnline = true
            }
        }

        private fun startPlace() {
            inPlace = true
            placeName = ""
            lat = null
            lon = null
            hasPoint = false
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            path.removeAt(path.lastIndex)
            val parent = path.lastOrNull()
            when {
                localName == "name" -> name(parent)
                !gpx && localName == "coordinates" && parent == "Point" && inPlace && !hasPoint -> {
                    // KML order is longitude, latitude[, altitude].
                    val values = text.toString().trim().split(',')
                    lon = values.getOrNull(0)?.trim()?.toDoubleOrNull()
                    lat = values.getOrNull(1)?.trim()?.toDoubleOrNull()
                    hasPoint = true
                }
                gpx && localName == "wpt" -> endPlace(looseDay())
                gpx && localName == "rtept" -> endPlace(route ?: looseDay())
                gpx && localName == "rte" -> route = null
                !gpx && localName == "Placemark" -> endPlace(folders.lastOrNull() ?: looseDay())
                !gpx && localName == "Folder" -> folders.removeAt(folders.lastIndex)
            }
            text.setLength(0)
        }

        private fun name(parent: String?) {
            val value = text.toString().trim().take(MAX_NAME_LENGTH)
            when {
                inPlace && (parent == "wpt" || parent == "rtept" || parent == "Placemark") -> placeName = value
                parent == "rte" -> route?.title = value
                parent == "Folder" -> folders.lastOrNull()?.title = value
                parent == "Document" || parent == "metadata" || parent == "gpx" -> documentName = value
            }
        }

        private fun looseDay(): DayBuilder = loose ?: DayBuilder().also {
            loose = it
            days += it
        }

        /** Stores the current place; lines and polygons have no point and are ignored silently. */
        private fun endPlace(day: DayBuilder) {
            inPlace = false
            if (!hasPoint) return
            val y = lat
            val x = lon
            if (y == null || x == null || !validCoordinates(y, x)) {
                skipped++
                return
            }
            if (++count > MAX_STOPS) throw ImportFailure(ImportError.TOO_MANY_STOPS)
            // An unnamed place is labelled by its position in the day.
            val label = placeName.ifBlank { "${day.stops.size + 1}" }
            day.stops += TravelStop(newId(), label, y, x)
        }
    }
}
