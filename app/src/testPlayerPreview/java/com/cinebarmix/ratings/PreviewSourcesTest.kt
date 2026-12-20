package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class PreviewSourcesTest {
    private val id = "495d066ddad79728924c601b6dadad9d"

    @Test fun seriesKeepsCatalogOrderAndRequiresAnExactCurrentVideo() {
        val other = "a".repeat(32)
        val ids = listOf(other, "invalid", id, other)
        val labels = listOf("Серия 1", "Ошибка", "Серия 2", "Повтор")
        assertEquals(listOf(other to "Серия 1", id to "Серия 2"), PreviewSources.videos(ids, labels, id))
        assertTrue(PreviewSources.videos(ids, labels.dropLast(1), id).isEmpty())
        assertTrue(PreviewSources.videos(ids, labels, "b".repeat(32)).isEmpty())
        assertTrue(PreviewSources.videos(ids, labels, "invalid").isEmpty())
    }

    @Test fun embeddedAnalyticsAreFilteredByDomain() {
        assertTrue(PreviewSources.isAnalyticsHost("ads.adfox.ru"))
        assertTrue(PreviewSources.isAnalyticsHost("pubads.g.doubleclick.net"))
        assertFalse(PreviewSources.isAnalyticsHost("notadfox.ru"))
        assertTrue(PreviewSources.isAnalyticsHost("MC.Yandex.ru."))
        assertTrue(PreviewSources.isAnalyticsHost("www.googletagmanager.com"))
        assertFalse(PreviewSources.isAnalyticsHost("static.rutube.ru"))
        assertFalse(PreviewSources.isAnalyticsHost("rutube.ru"))
    }

    @Test fun onlyVideoIdsCanEnterTheEmbed() {
        assertEquals("https://rutube.ru/play/embed/$id/?autoplay=1&getPlayOptions=duration", PreviewSources.embed(id))
        for (bad in listOf("123", "z".repeat(32), "$id/", "$id?x=1", "$id'", "https://rutube.ru/$id"))
            assertNull(PreviewSources.embed(bad))
    }
}
