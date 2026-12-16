package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTitlesTest {
    @Test fun recentFirstWithLegacyBookmarksAndFilteredCatalog() {
        val titles = catalog.take(4).map { RatedTitle(it, emptyMap()) }
        val watched = mapOf(titles[0].title.key to 0L, titles[2].title.key to 0L,
            titles[3].title.key to 55L, "absent" to 99L)
        assertEquals(listOf(titles[3], titles[0], titles[2]), recentTitles(titles, watched))
        assertEquals(emptyList<RatedTitle>(), recentTitles(titles, emptyMap()))
    }
}
