package com.cinebarmix.ratings

import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2

typealias NfoEntry = Pair<Title, Map<Source, Candidate>>
typealias RatingsBackend = suspend (List<Title>) -> List<Candidate>

class KinopoiskRatingProvider(entries: List<NfoEntry> = emptyList(), backend: RatingsBackend? = null) :
    RatingProvider by LocalRatings(Source.KINOPOISK, entries, backend)

class ImdbRatingProvider(entries: List<NfoEntry> = emptyList(), backend: RatingsBackend? = null) :
    RatingProvider by LocalRatings(Source.IMDB, entries, backend)

class TmdbRatingProvider(entries: List<NfoEntry> = emptyList(), backend: RatingsBackend? = null) :
    RatingProvider by LocalRatings(Source.TMDB, entries, backend)

private class LocalRatings(
    override val source: Source,
    entries: List<NfoEntry>,
    private val backend: RatingsBackend?
) : RatingProvider {
    private val candidates = entries.mapNotNull { it.second[source] }.filter { it.valid() }
    private val byId = candidates.flatMap { candidate ->
        candidate.title.identifiers().map { (src, id) -> Triple(candidate.title.kind, src, id) to candidate }
    }.groupBy({ it.first }, { it.second })
    private val byName = candidates.flatMap { candidate ->
        candidate.title.names().map { Triple(candidate.title.kind, candidate.title.year, it) to candidate }
    }.groupBy({ it.first }, { it.second })

    private fun Candidate.valid() = !title.ids[source].isNullOrBlank() &&
        score in 0.0..10.0 && (votes == null || votes >= 0)

    private fun Title.names() = listOfNotNull(name, original)
        .map(::normalizedTitle).filter { it.isNotEmpty() }.distinct()

    private fun Title.identifiers() = ids.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }

    override suspend fun fetch(titles: List<Title>): List<Candidate> {
        val results = linkedSetOf<Candidate>()
        val missing = mutableListOf<Title>()
        for (title in titles) {
            val ids = title.identifiers()
            val direct = ids.flatMap { (src, id) -> byId[Triple(title.kind, src, id)].orEmpty() }
            val matches = direct.ifEmpty {
                title.names().flatMap { byName[Triple(title.kind, title.year, it)].orEmpty() }
            }.filter { candidate ->
                val other = candidate.title.identifiers()
                ids.none { (src, id) -> src in other && other[src] != id }
            }
            if (matches.isEmpty()) missing.add(title) else results.addAll(matches)
        }
        if (missing.isNotEmpty() && backend != null) {
            try {
                backend.invoke(missing).filterTo(results) { it.valid() }
            } catch (e: IOException) {
                if (results.isEmpty()) throw e
            }
        }
        return results.toList()
    }
}

private val imdbId = Regex("tt[0-9]+")
private val numericId = Regex("[1-9][0-9]*")
private val decimal = Regex("[0-9]+(?:\\.[0-9]+)?")

private fun source(name: String?) = when (name?.trim()?.lowercase()) {
    "kinopoisk" -> Source.KINOPOISK
    "imdb" -> Source.IMDB
    "tmdb", "themoviedb" -> Source.TMDB
    else -> null
}

/** Parse a single local Kodi movie or TV show. Reject DTDs even on Android's Expat SAX reader. */
fun parseNfo(input: InputStream, key: String): NfoEntry {
    require(key.isNotBlank())
    val handler = NfoHandler()
    val reader = SAXParserFactory.newInstance().newSAXParser().xmlReader
    try {
        reader.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    } catch (_: SAXException) {
        // Expat lacks the Xerces feature. Fail closed if neither safeguard is available.
        reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
    }
    reader.entityResolver = handler
    reader.contentHandler = handler
    reader.errorHandler = handler
    reader.parse(InputSource(input))
    return handler.entry(key)
}

private class NfoHandler : DefaultHandler2() {
    private val path = mutableListOf<String>()
    private val text = StringBuilder()
    private var title = ""
    private var original: String? = null
    private var year: Int? = null
    private lateinit var kind: Kind
    private var idSource: Source? = null
    private var ratingSource: Source? = null
    private var maximum: Double? = null
    private var value: Double? = null
    private var votes: Long? = null
    private val ids = mutableMapOf<Source, String>()
    private val ratings = mutableMapOf<Source, Pair<Double, Long?>>()

    override fun startDTD(name: String?, publicId: String?, systemId: String?) {
        throw SAXException("DTD not allowed")
    }

    override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
        throw SAXException("External entity not allowed")

    override fun startElement(uri: String?, localName: String?, qName: String, attrs: Attributes) {
        require(path.size < 64) { "NFO nesting limit exceeded" }
        path.add(qName)
        text.setLength(0)
        when (path.size) {
            1 -> kind = when (qName) {
                "movie" -> Kind.MOVIE
                "tvshow" -> Kind.SERIES
                else -> throw SAXException("Expected movie or tvshow")
            }
            2 -> if (qName == "uniqueid") idSource = source(attrs.getValue("type"))
            3 -> if (path[1] == "ratings" && qName == "rating") {
                ratingSource = source(attrs.getValue("name"))
                maximum = (attrs.getValue("max") ?: "10").takeIf(decimal::matches)?.toDoubleOrNull()
                value = null
                votes = null
            }
        }
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        require(text.length + length <= 65536) { "NFO field too large" }
        text.append(ch, start, length)
    }

    override fun endElement(uri: String?, localName: String?, qName: String) {
        val field = text.toString().trim()
        when (path.size) {
            2 -> when (qName) {
                "title" -> title = field
                "originaltitle" -> original = field.ifBlank { null }
                "year" -> year = field.toIntOrNull()
                "uniqueid" -> idSource?.let { source ->
                    if (field.matches(if (source == Source.IMDB) imdbId else numericId)) {
                        ids[source] = field
                    }
                }
            }
            3 -> if (path[1] == "ratings" && qName == "rating") {
                val scale = maximum
                val score = value
                val source = ratingSource
                if (source != null && scale != null && scale.isFinite() && scale > 0 &&
                    score != null && score in 0.0..scale && (votes ?: 0L) >= 0
                ) {
                    ratings[source] = (if (scale == 10.0) score else score / scale * 10.0) to votes
                }
                ratingSource = null
            }
            4 -> if (ratingSource != null) when (qName) {
                "value" -> value = field.takeIf(decimal::matches)?.toDoubleOrNull()
                "votes" -> votes = field.toLongOrNull()
            }
        }
        path.removeAt(path.lastIndex)
        text.setLength(0)
    }

    fun entry(key: String): NfoEntry {
        val name = title.ifBlank { original.orEmpty() }
        val release = requireNotNull(year) { "NFO year required" }
        require(name.isNotBlank() && release in 1..9999) { "Invalid NFO title or year" }
        val item = Title(key, name, original, release, kind, ids.toMap())
        return item to ratings.filterKeys { it in ids }.mapValues { (_, rating) ->
            Candidate(item, rating.first, rating.second)
        }
    }
}

/** For personal offline use with the user's own title.ratings.tsv.gz. Consumes and closes input. */
fun readImdbRatings(input: InputStream, titles: List<Title>): List<Candidate> = input.use {
    val selected = titles.mapNotNull { title ->
        title.ids[Source.IMDB]?.takeIf(imdbId::matches)?.let { it to title }
    }.groupBy({ it.first }, { it.second }).toMutableMap()
    if (selected.isEmpty()) return emptyList()
    val results = mutableListOf<Candidate>()
    GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use { reader ->
        require(reader.readLine() == "tconst\taverageRating\tnumVotes") { "Unexpected IMDb header" }
        while (selected.isNotEmpty()) {
            val row = reader.readLine() ?: break
            val id = row.substringBefore('\t')
            val matches = selected[id] ?: continue
            val fields = row.split('\t')
            if (fields.size != 3) continue
            val score = fields[1].takeIf(decimal::matches)?.toDoubleOrNull() ?: continue
            val votes = fields[2].toLongOrNull() ?: continue
            if (score !in 1.0..10.0 || votes < 0) continue
            matches.forEach { results.add(Candidate(it, score, votes)) }
            selected.remove(id)
        }
    }
    results
}
