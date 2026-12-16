package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleSearchTest {
    private fun film(name: String, original: String? = null, year: Int = 0) =
        RatedTitle(Title(name, name, original, year, Kind.MOVIE), emptyMap())

    private val tears = film("Слёзы стали", "Tears of Steel", 2012)
    private val buck = film("Большой Бак", "Big Buck Bunny", 2008)
    private val items = listOf(buck, tears)

    @Test fun normalizedAliasesAndKeyboardLayouts() {
        for (query in listOf("СЛЕЗЫ — стали", "Téars.of STEEL", "slezy", "cktps", "ыеууд", "steel 2012 tears")) {
            assertEquals(query, listOf(tears), searchTitles(items, query))
        }
    }

    @Test fun relevanceThenExistingOrder() {
        val exact = film("Сталь", "Steel")
        val prefix = film("Steel City")
        val typo = film("Steal")
        val tied = film("Blue Steel")
        assertEquals(
            listOf(exact, prefix, tied, tears, typo),
            searchTitles(listOf(typo, tied, tears, prefix, exact), "steel")
        )
    }

    @Test fun typoAndYearBoundaries() {
        assertEquals(listOf(tears), searchTitles(items, "stele"))
        assertEquals(listOf(buck), searchTitles(items, "2008"))
        assertEquals(listOf(buck), searchTitles(items, "болшои"))
        for (query in listOf("201", "2013", "steel 2008", "big steel", "bix", "stxxx", "!!!")) {
            assertTrue(query, searchTitles(items, query).isEmpty())
        }
        assertTrue(searchTitles(listOf(film("Фильм 12")), "1").isEmpty())
    }

    @Test fun restrictedInputAndQueryLimit() {
        assertEquals(items, searchTitles(items, "  "))
        assertTrue(searchTitles(listOf(buck), "tears").isEmpty())
        assertEquals(listOf(tears), searchTitles(items, "steel".padEnd(160) + "buck"))
    }

    @Test fun metadataAfterTitles() {
        val animation = buck.copy(title = buck.title.copy(key = "Q282456"))
        val exact = film("Анимация")
        val series = tears.copy(title = tears.title.copy(kind = Kind.SERIES))
        val all = listOf(animation, series, exact)
        assertEquals(listOf(exact, animation), searchTitles(all, "анимация"))
        assertEquals(listOf(series), searchTitles(all, "сериалы 2012"))
        assertEquals(listOf(animation), searchTitles(all, "фильмы bunny"))
        assertTrue(searchTitles(all, "анимация 200").isEmpty())
    }
}
