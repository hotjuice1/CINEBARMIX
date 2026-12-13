package com.cinebarmix.ratings

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WikidataTest {
    // Synthetic statements model the Wikibase API shape. No fixture is packaged with the app.
    private val title = Title("Q123", "Film", null, 2020, Kind.MOVIE, mapOf(Source.IMDB to "tt0012345"))
    private fun snak(value: String) = """{"datavalue":{"value":$value}}"""
    private fun claim(value: String) = """"mainsnak":${snak("\"$value\"")}"""
    private fun statement(source: String, score: String, year: Int = 2025) = """
        { ${claim(score)}, "rank":"normal", "qualifiers":{
            "P447":[${snak("""{"id":"$source"}""")}],
            "P585":[${snak("""{"time":"+${year}-06-01T00:00:00Z"}""")}],
            "P7887":[${snak("""{"amount":"+1234"}""")}]
        }}
    """
    private fun data(vararg statements: String) = """
        {"entities":{"Q123":{"claims":{
            "P345":[{${claim("tt0012345")}}],
            "P2603":[{${claim("12")}}],
            "P4947":[{${claim("13")}}],
            "P444":[${statements.joinToString(",")}]
        }}}}
    """

    @Test fun sharedBatchIndependentSourcesAndDates() = runBlocking {
        var requests = 0
        val feed = Wikidata {
            assertEquals(listOf("Q123"), it)
            requests++
            data(statement("Q2389071", "7,9/10"), statement("Q37312", "7.4/10", 2023),
                statement("Q37312", "8.6/10"), statement("Q20828898", "6.1/10"))
        }
        val values = Source.values().map { source ->
            async { feed.backend(source)(listOf(title)).single() }
        }.awaitAll()
        assertEquals(1, requests)
        assertEquals(listOf(7.9, 8.6, 6.1), values.map { it.score })
        assertTrue(values.all { it.votes == 1234L && it.asOf == "2025-06-01" })
    }

    @Test fun rejectsConflictsUnknownReviewersOtherScalesAndTies() {
        val json = data(statement("Q2389071", "7/10"), statement("Q2389071", "8/10"),
            statement("Q37312", "95/100"), statement("Q9", "9/10"))
        assertTrue(wikidataEntries(json, listOf(title)).single().second.isEmpty())
        val conflict = title.copy(ids = title.ids + (Source.KINOPOISK to "99"))
        assertTrue(wikidataEntries(json, listOf(conflict)).isEmpty())
    }

    @Test fun failuresAndMissingEntitiesDoNotFabricateRatings() = runBlocking {
        for (body in listOf("not json", "{}", """{"entities":{}}""")) {
            val feed = Wikidata { body }
            assertTrue(feed.backend(Source.IMDB)(listOf(title)).isEmpty())
        }
    }
}
