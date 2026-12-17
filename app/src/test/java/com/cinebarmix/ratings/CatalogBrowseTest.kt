package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class CatalogBrowseTest {
    private val items = catalog.map { RatedTitle(it, emptyMap()) }
    private val bunny = catalog.first { it.key == "Q282456" }

    @Test fun reversedYearsAndBadge() {
        val draft = CatalogOptions(2020, 1990, genre = "Комедия")
        assertEquals(CatalogOptions(1990, 2020, genre = "Комедия"), draft.normalized())
        assertEquals("Фильтры · 3", draft.caption(false))
        assertEquals("Комедия", CatalogOptions(genre = "Комедия").caption(false))
    }

    @Test fun intersectSavedPlayableAndGenre() {
        val options = CatalogOptions(2008, 2008, format = Format.CARTOON, genre = "Комедия", available = true, later = true)
        assertTrue(options.matches(bunny, setOf(bunny.key)) { true })
        assertFalse(options.matches(bunny, emptySet()) { true })
        assertFalse(options.matches(bunny, setOf(bunny.key)) { false })
        assertFalse(options.copy(format = Format.SERIES).matches(bunny, setOf(bunny.key)) { true })
        assertFalse(options.copy(to = 2007).matches(bunny, setOf(bunny.key)) { true })
    }

    @Test fun orderAndMissingVotes() {
        val voted = items.first().copy(ratings = mapOf(Source.IMDB to Rating(bunny.key, Source.IMDB, "id", 7.0, 3, 0)))
        val rows = listOf(items.last(), voted)
        assertEquals(voted, orderCatalog(rows, CatalogOrder.POPULAR).first())
        assertEquals(voted, orderCatalog(rows, CatalogOrder.NEWEST).first())
        assertEquals(items.last(), orderCatalog(rows, CatalogOrder.OLDEST).first())
        assertEquals(voted, orderCatalog(rows, CatalogOrder.NAME).first())
    }

    @Test fun combinedSearchAndRecommendations() {
        assertEquals(listOf(bunny), searchTitles(items, "бак комедия 2008").map { it.title })
        val similar = relatedTitles(bunny, catalog)
        assertTrue(similar.isNotEmpty())
        assertTrue(similar.all { it.key != bunny.key && it.genres().any(bunny.genres()::contains) })
        assertTrue(relatedTitles(bunny, listOf(bunny)).isEmpty())
    }
}
