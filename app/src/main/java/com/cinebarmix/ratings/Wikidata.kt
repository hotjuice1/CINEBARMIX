package com.cinebarmix.ratings

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URL
import java.time.LocalDate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val reviewers = mapOf(
    "Q2389071" to Source.KINOPOISK, "Q37312" to Source.IMDB, "Q20828898" to Source.TMDB
)
private val entityId = Regex("Q[1-9][0-9]{0,11}")
private val tenPoint = Regex("""([0-9]+(?:[.,][0-9]+)?)\s*/\s*10""")

// A catalog key addresses an entity, but only an independent external ID can confirm its identity.
internal fun wikidataEntries(json: String, titles: List<Title>): List<NfoEntry> {
    val entities = JsonParser.parseString(json).asJsonObject.getAsJsonObject("entities")
        ?: return emptyList()
    fun JsonElement?.value(): JsonElement? =
        this?.asJsonObject?.getAsJsonObject("datavalue")?.get("value")
    fun JsonObject.rows(property: String) = getAsJsonArray(property)?.toList().orEmpty().map { it.asJsonObject }
        .filterNot { it.get("rank")?.asString == "deprecated" }

    return titles.mapNotNull { requested ->
        val claims = entities.getAsJsonObject(requested.key)?.getAsJsonObject("claims")
            ?: return@mapNotNull null
        val props = mapOf(Source.IMDB to "P345", Source.KINOPOISK to "P2603",
            Source.TMDB to if (requested.kind == Kind.MOVIE) "P4947" else "P4983")
        val ids = props.mapNotNull prop@{ (source, prop) ->
            val values = claims.rows(prop).mapNotNull { it.get("mainsnak").value()?.asString }.distinct()
            if (values.size > 1) return@prop null
            values.singleOrNull()?.let { source to it }
        }.toMap()
        if (ids.none { (src, id) -> requested.ids[src] == id } ||
            ids.any { (src, id) -> src in requested.ids && requested.ids[src] != id }) {
            return@mapNotNull null
        }
        val title = requested.copy(ids = ids)
        val scores = claims.rows("P444").mapNotNull score@{ row ->
            val qualifiers = row.getAsJsonObject("qualifiers") ?: return@score null
            fun qualifier(prop: String) = qualifiers.getAsJsonArray(prop)?.singleOrNull().value()
                ?.asJsonObject
            val src = reviewers[qualifier("P447")?.get("id")?.asString] ?: return@score null
            if (src !in ids) return@score null
            val raw = row.get("mainsnak").value()?.asString ?: return@score null
            val score = tenPoint.matchEntire(raw.trim())?.groupValues?.get(1)
                ?.replace(',', '.')?.toDoubleOrNull() ?: return@score null
            if (score !in 1.0..10.0) return@score null
            val votes = qualifier("P7887")?.get("amount")?.asString?.toLongOrNull()
            if (votes != null && votes <= 0) return@score null
            val at = qualifier("P585")?.get("time")?.asString?.removePrefix("+")?.substringBefore('T')
                ?.let { runCatching { LocalDate.parse(it).toString() }.getOrNull() }
            src to Candidate(title, score, votes, at)
        }.groupBy({ it.first }, { it.second }).mapNotNull { (source, records) ->
            val latest = records.maxOf { it.asOf.orEmpty() }
            records.filter { it.asOf.orEmpty() == latest }.distinct().singleOrNull()?.let { source to it }
        }.toMap()
        title to scores
    }
}

internal fun downloadClaims(ids: List<String>): String {
    require(ids.size in 1..12 && ids.all(entityId::matches))
    val query = "action=wbgetentities&format=json&props=claims&maxlag=5&ids=" + ids.joinToString("%7C")
    val connection = URL("https://www.wikidata.org/w/api.php?$query").openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "CINEBARMIX/0.1 (https://github.com/hotjuice1)")
        check(connection.responseCode == 200)
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { input ->
            val result = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val size = input.read(buffer)
                if (size == -1) break
                require(result.length + size <= 8 * 1024 * 1024)
                result.append(buffer, 0, size)
            }
            result.toString()
        }
    } finally {
        connection.disconnect()
    }
}

/** Coalesce overlapping source requests, including misses. Room owns the durable 24-hour cache. */
class Wikidata(private val load: (List<String>) -> String = ::downloadClaims) {
    private val lock = Mutex()
    private val recent = mutableMapOf<Title, Pair<Long, Map<Source, Candidate>>>()

    fun backend(source: Source): RatingsBackend = { titles ->
        withContext(Dispatchers.IO) {
            lock.withLock {
                val now = System.nanoTime()
                recent.entries.removeAll { now - it.value.first > 300_000_000_000L }
                val known = titles.distinct().filter { it.key.matches(entityId) }
                for (batch in known.filterNot { it in recent }.chunked(12)) {
                    val data = try {
                        wikidataEntries(load(batch.map { it.key }), batch).associate { it.first.key to it.second }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    for (title in batch) recent[title] = now to data[title.key].orEmpty()
                }
                known.mapNotNull { recent[it]?.second?.get(source) }
            }
        }
    }
}
