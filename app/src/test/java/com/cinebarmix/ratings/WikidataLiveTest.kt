package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Optional network probe. Service unavailability skips the probe, never the deterministic tests. */
class WikidataLiveTest {
    @Test fun identifiesIndependentScoresForElektronic() {
        assumeTrue(System.getenv("CINEBARMIX_LIVE") == "1")
        val title = Title("Q3500392", "Приключения Электроника", null, 1979, Kind.SERIES,
            mapOf(Source.IMDB to "tt0078673", Source.KINOPOISK to "77284", Source.TMDB to "65518"))
        val data = try {
            downloadClaims(listOf(title.key))
        } catch (e: java.io.IOException) {
            println("Wikidata probe unavailable: ${e.message}")
            assumeTrue(false)
            return
        }
        val found = wikidataEntries(data, listOf(title)).singleOrNull()?.second.orEmpty()
        println("Wikidata probe: ${found.mapValues { it.value.asOf }}")
        assumeTrue("Required statements are unavailable", found.keys.containsAll(listOf(Source.IMDB, Source.KINOPOISK)))
        assertEquals("77284", found.getValue(Source.KINOPOISK).title.ids[Source.KINOPOISK])
        assertEquals("tt0078673", found.getValue(Source.IMDB).title.ids[Source.IMDB])
    }
}
