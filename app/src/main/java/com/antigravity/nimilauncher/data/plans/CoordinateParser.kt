package com.antigravity.nimilauncher.data.plans

import java.net.URLDecoder

/** Outcome of reading what the user pasted in the coordinate field. */
sealed interface CoordinateResult {
    data class Ok(val lat: Double, val lon: Double) : CoordinateResult

    /** A shortened link: it can only be resolved online. */
    data object ShortLink : CoordinateResult

    data object Invalid : CoordinateResult
}

/** Reads "lat, lon", "lat lon", geo: URIs and full Google Maps links, without any network access. */
object CoordinateParser {
    private const val MAX_INPUT = 4_000
    private const val NUMBER = """([+-]?\d+(?:\.\d+)?)"""
    private val pair = Regex("""$NUMBER(?:\s*[,;]\s*|\s+)$NUMBER""")
    private val link = Regex("""(?i)(?:https?://|(?:maps\.app\.)?goo\.gl/)\S+""")
    private val geo = Regex("""(?i)geo:$NUMBER,$NUMBER[^?]*(?:\?(.*))?""")
    private val shortHosts = setOf("maps.app.goo.gl", "goo.gl", "g.co", "g.page")
    private val googleHost = Regex("""(?:[a-z0-9-]+\.)*google(?:\.[a-z]{2,3}){1,2}""")
    private val placeData = Regex("""!3d$NUMBER!4d$NUMBER""")
    private val queryParam = Regex("""[?&](?:q|query)=([^&#]*)""")
    private val destinationParam = Regex("""[?&]destination=([^&#]*)""")
    private val viewport = Regex("""@$NUMBER,$NUMBER""")
    private val labelled = Regex("""\s*(?:loc:)?\s*$NUMBER\s*,\s*$NUMBER\s*(?:\(.*\))?\s*""")

    /** Interprets [input]; never throws. */
    fun parse(input: String): CoordinateResult {
        val text = input.trim()
        if (text.isEmpty() || text.length > MAX_INPUT) return CoordinateResult.Invalid
        if (text.startsWith("geo:", ignoreCase = true)) return parseGeo(text)
        link.find(text)?.let { return parseLink(it.value) }
        val plain = text.removeSurrounding("(", ")").trim()
        return pair.matchEntire(plain)?.let(::toResult) ?: CoordinateResult.Invalid
    }

    private fun parseGeo(text: String): CoordinateResult {
        val match = geo.matchEntire(text) ?: return CoordinateResult.Invalid
        val (lat, lon, query) = match.destructured
        // "geo:0,0?q=lat,lon(name)" is how Android apps share a labelled point.
        val fromQuery = queryParam.find("?$query")?.let { labelled.matchEntire(decode(it.groupValues[1])) }
        // The query names the point; the leading pair is then only where the map was centred.
        if (fromQuery != null) return toResult(fromQuery)
        val zero = lat.toDouble() == 0.0 && lon.toDouble() == 0.0
        return if (zero) CoordinateResult.Invalid else result(lat, lon)
    }

    private fun parseLink(url: String): CoordinateResult {
        val address = url.substringAfter("://").substringBefore('?').substringBefore('#')
        val host = address.substringBefore('/').lowercase()
        if (host in shortHosts) return CoordinateResult.ShortLink
        if (!googleHost.matches(host)) return CoordinateResult.Invalid
        var path = address.substringAfter('/', "").split('/').filter { it.isNotEmpty() }
        if (path.firstOrNull() == "maps") path = path.drop(1)
        if (path.firstOrNull() == "u") path = path.drop(2)
        return exactPoint(url, path)?.let(::toResult) ?: CoordinateResult.Invalid
    }

    /**
     * The point a link really designates, chosen by the kind of link. The "@lat,lon" of the visible
     * map is only used on a bare map link, which names no place; anywhere else it would silently
     * store a destination that may be kilometres away.
     */
    private fun exactPoint(url: String, path: List<String>): MatchResult? {
        val first = path.firstOrNull().orEmpty()
        val segment = path.getOrNull(1)?.let { labelled.matchEntire(decode(it)) }
        // With several markers in a place link, the last one is the place being shown.
        val marker = placeData.findAll(url).lastOrNull()
        return when {
            first == "dir" -> param(destinationParam, url)
            first == "place" -> marker ?: segment
            first == "search" -> segment ?: param(queryParam, url)
            first.startsWith("@") -> marker ?: viewport.find(first)
            else -> param(queryParam, url) ?: param(destinationParam, url) ?: marker
        }
    }

    private fun param(regex: Regex, url: String): MatchResult? =
        regex.findAll(url).firstNotNullOfOrNull { labelled.matchEntire(decode(it.groupValues[1])) }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun toResult(match: MatchResult): CoordinateResult = result(match.groupValues[1], match.groupValues[2])

    private fun result(lat: String, lon: String): CoordinateResult {
        val y = lat.toDoubleOrNull()
        val x = lon.toDoubleOrNull()
        return if (y != null && x != null && validCoordinates(y, x)) CoordinateResult.Ok(y, x) else CoordinateResult.Invalid
    }
}
