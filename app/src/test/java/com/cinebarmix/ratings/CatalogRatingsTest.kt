package com.cinebarmix.ratings

import com.cinebarmix.ratings.Source.IMDB
import com.cinebarmix.ratings.Source.KINOPOISK
import com.cinebarmix.ratings.Source.TMDB
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogRatingsTest {
    private fun item(
        id: String, kp: Double? = null, imdb: Double? = null, tmdb: Double? = null,
        votes: Long? = null, kind: Kind = Kind.MOVIE
    ): RatedTitle {
        val title = Title(id, id, null, 2020, kind, mapOf(IMDB to "tt$id"))
        val ratings = listOfNotNull(
            kp?.let { Rating(id, KINOPOISK, id, it, 10L, 0L) },
            imdb?.let { Rating(id, IMDB, "tt$id", it, votes, 0L) },
            tmdb?.let { Rating(id, TMDB, id, it, null, 0L) }
        )
        return RatedTitle(title, ratings.associateBy { it.source })
    }

    @Test fun everyEnabledMinimumMustBeMetAndEqualityPasses() {
        val pass = item("1", 7.5, 8.0, 6.5)
        val items = listOf(pass, item("2", 7.4, 9.0, 9.0), item("3", 9.0, 7.9, 9.0),
            item("4", 9.0, 9.0, 6.4), item("5", 9.0, 9.0))
        val filters = Filters(mapOf(KINOPOISK to 7.5, IMDB to 8.0, TMDB to 6.5))
        assertEquals(listOf(pass), selectTitles(items, filters))
        assertEquals(items, selectTitles(items, Filters()))
    }

    @Test fun voteSortUsesRequestedSourceAndKeepsUnknownCountsAfterZero() {
        val none = item("1")
        val unknown = item("2", imdb = 9.9)
        val zero = item("3", imdb = 9.8, votes = 0)
        val popular = item("4", imdb = 6.5, votes = 4_000_000_000L)
        val items = listOf(none, unknown, zero, popular)
        assertEquals(listOf(popular, zero, none, unknown), selectTitles(items, Filters(sortBy = IMDB, byVotes = true)))
        assertEquals(listOf(unknown, zero, popular, none), selectTitles(items, Filters(sortBy = IMDB)))
    }

    @Test fun bestKinopoiskIncludesOnlyRatedMoviesInScoreOrder() {
        val first = item("1", 8.5, 6.3)
        val second = item("2", 7.8, 9.1)
        val items = listOf(second, item("3", 9.9, kind = Kind.SERIES), item("4", imdb = 10.0), first)
        assertEquals(listOf(first, second), bestKinopoisk(items))
    }

    @Test fun top250UsesChartOrderAndOnlyTheFirst250Positions() {
        val first = item("1", imdb = 6.3)
        val last = item("250", imdb = 9.1)
        val linked = last.copy(title = last.title.copy(ids = emptyMap()))
        val catalog = listOf(linked, item("2", kind = Kind.SERIES), item("251"), first)
        val chart = (1..251).map { "tt$it" }
        assertEquals(listOf(first, linked), imdbTop250(catalog, chart))
        assertEquals(listOf(first), imdbTop250(catalog, listOf("tt1", "tt1")))
        assertEquals(emptyList<RatedTitle>(), imdbTop250(catalog, emptyList()))
    }
}
