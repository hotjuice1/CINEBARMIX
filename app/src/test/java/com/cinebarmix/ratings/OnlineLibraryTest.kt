package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class OnlineLibraryTest {
    private val release = OnlineCatalog.releases("""[
        {"id":42,"name":{"main":"Космическая станция","english":"Space Station"},
         "type":{"value":"TV"},"year":2024,"genres":[{"name":"Приключения"}]}
    ]""").single()
    private val show = OnlineCatalog.videos("""[{"content_type":{"model":"tv"},
        "object":{"id":42,"name":"Сериал","video_count":5,"view_url":"/api/metainfo/tv/42/video/"}}]""",
        rtFeeds[1]).single()

    @Test fun automaticRefreshUsesLastSuccessAcrossRestarts() {
        val now = 2000000L
        assertEquals(0L, OnlineLibrary.animeRefreshDelay(0, now, true))
        assertEquals(0L, OnlineLibrary.animeRefreshDelay(now, now, false))
        assertEquals(0L, OnlineLibrary.animeRefreshDelay(now + 1, now, true))
        assertEquals(1L, OnlineLibrary.animeRefreshDelay(now - 899999, now, true))
        assertEquals(0L, OnlineLibrary.animeRefreshDelay(now - 900000, now, true))
    }

    @Test fun latestAnimeRefreshPreservesArtworkAndOrdersHomeAfterRestart() = kotlinx.coroutines.runBlocking {
        val fresh = OnlineCatalog.load(aniFeed) { url ->
            assertEquals("https://aniliberty.top/api/v1/anime/releases/latest?limit=30", url)
            """[{"id":1,"name":"A","year":2026,"updated_at":"2026-03-01T10:00:00+00:00"},
                {"id":2,"name":"B","year":2026,"updated_at":"2026-03-01T11:00:00+00:00",
                 "poster":{"src":"/storage/releases/posters/2/test.jpg"}}]"""
        }
        val cache = OnlineLibrary.decode(OnlineLibrary.encode(fresh))
        val row = OnlineLibrary.recentAnime(listOf(show) + cache + (3..30).map { release.copy(id = it.toString()) })
        assertEquals(24, row.size)
        assertEquals(listOf("ani:2", "ani:1"), row.take(2).map { it.title.key })
        assertNotNull(row.first().title.posterUrl)
        assertTrue(row.none { it.title.key == show.key })
        try {
            OnlineCatalog.load(aniFeed) { "[]" }
            fail("Empty refresh must not replace the cache")
        } catch (_: java.io.IOException) { }
    }

    @Test fun resumeSurvivesFeedReplacementAndSeparatesProvidersWithTheSameId() {
        val video = "a".repeat(32)
        val store = mutableMapOf<String, Any>()
        for ((card, episode) in listOf(release to "1.5", show to video)) {
            store[card.key] = 42000L
            store["online/${card.key}"] = OnlineLibrary.encode(listOf(card))
            store["episode/${card.key}"] = episode
            store["label/${card.key}"] = "Серия 2"
        }
        val restored = OnlineLibrary.merge(emptyMap(), OnlineLibrary.history(store.toMap()))
        assertEquals(setOf(release.key, show.key), restored.keys)
        assertEquals("1.5", OnlineLibrary.resumeEpisode(release, store)?.key)
        assertEquals(video, OnlineLibrary.resumeEpisode(show, store)?.key)
        store.remove(release.key)
        assertEquals(mapOf(show.key to show), OnlineLibrary.history(store))
        store["episode/${show.key}"] = "invalid"
        assertNull(OnlineLibrary.resumeEpisode(show, store))
        store["online/${show.key}"] = OnlineLibrary.encode(listOf(release))
        assertTrue(OnlineLibrary.history(store).isEmpty())
    }

    @Test fun standaloneVideoNeedsNoEpisodeAndHistoryClearKeepsFavorites() {
        val video = show.copy(id = "a".repeat(32), seriesUrl = null, slug = rtSearch.slug)
        val encoded = OnlineLibrary.encode(listOf(video))
        val favorites = mapOf(video.key to encoded)
        val playback = mutableMapOf<String, Any>(video.key to 8100L, "online/${video.key}" to encoded)
        assertEquals(video, OnlineLibrary.history(playback)[video.key])
        assertNull(OnlineLibrary.resumeEpisode(video, playback))
        playback.clear()
        assertTrue(OnlineLibrary.history(playback).isEmpty())
        assertEquals(video, OnlineLibrary.pinned(favorites)[video.key])
    }

    @Test fun restoredFeedSupportsSearchAndFiltersWithoutApprovingStreams() {
        val cards = OnlineLibrary.decode(OnlineLibrary.encode(listOf(release, show)))
        assertEquals(listOf(release, show), cards)
        val items = cards.map { RatedTitle(it.title(), emptyMap()) }
        assertEquals("ani:42", searchTitles(items, "Space Station 2024").single().title.key)
        val options = CatalogOptions(provider = "AniLiberty", format = Format.ANIME, genre = "Приключения")
        assertTrue(options.matches(release.title(), emptySet()) { false })
        assertFalse(options.matches(show.title(), emptySet()) { false })
        assertTrue(CatalogOptions(provider = "RUTUBE").matches(show.title(), emptySet()) { false })
        val engine = SmartSourceEngine()
        for (item in items) {
            assertFalse(engine.supports(item.title))
            assertFalse(CatalogOptions(available = true).matches(item.title, emptySet(), engine::supports))
            assertFalse(CatalogOptions(provider = "Открытые источники").matches(item.title, emptySet(), engine::supports))
        }
    }

    @Test fun savedItemsSurviveFeedReplacementAndRemovalAcrossRestarts() {
        val favorites = mutableMapOf<String, Any>("Q282456" to true)
        val later = mutableMapOf<String, Any>()
        fun restart() = OnlineLibrary.merge(emptyMap(), OnlineLibrary.pinned(favorites.toMap(), later.toMap()))
        favorites[release.key] = OnlineLibrary.encode(listOf(release))
        favorites[show.key] = OnlineLibrary.encode(listOf(show))
        later[show.key] = OnlineLibrary.encode(listOf(show))
        assertEquals(setOf("ani:42", "rt:show:42"), restart().keys)
        favorites.clear()
        assertEquals(mapOf(show.key to show), restart())
        later.clear()
        assertTrue(restart().isEmpty())
    }

    @Test fun freshMetadataWinsAndInvalidSavedRecordsAreIgnored() {
        val newer = release.copy(name = "Новое название")
        val merged = OnlineLibrary.merge(mapOf("latest" to listOf(newer)), mapOf(release.key to release))
        assertEquals(listOf(newer), merged.values.toList())
        assertTrue(OnlineLibrary.pinned(mapOf(show.key to OnlineLibrary.encode(listOf(release)))).isEmpty())
        for (value in listOf("", "[null]", "[{}]", "null", "{broken")) {
            assertTrue(OnlineLibrary.decode(value).isEmpty())
        }
    }

    @Test fun aBookmarkRestoresItsLoadedPagesAndClearingItDropsTheList() {
        val entries = listOf(Episode("1", "Начало", "23 мин"), Episode("2", "Финал", "24 мин"))
        val saved = OnlineLibrary.saveEpisodes(entries + entries.last())
        assertEquals(entries, OnlineLibrary.markedEpisodes(saved, "2"))
        assertTrue(OnlineLibrary.markedEpisodes(saved, null).isEmpty())
        assertTrue(OnlineLibrary.markedEpisodes(saved, "3").isEmpty())
        assertTrue(OnlineLibrary.markedEpisodes("[null]", "1").isEmpty())
    }

    @Test fun bookmarkedShowsRemainDiscoverableWhenTheFeedChanges() {
        val stored = mutableMapOf("ani:42" to "1.0", "rt:42" to "video",
            "card/ani:42" to OnlineLibrary.encode(listOf(release)),
            "card/rt:42" to OnlineLibrary.encode(listOf(show)))
        assertEquals(setOf(release.key, show.key), OnlineLibrary.markedCards(stored).keys)
        stored.remove("ani:42")
        assertEquals(mapOf(show.key to show), OnlineLibrary.markedCards(stored))
        stored.remove("rt:42")
        assertTrue(OnlineLibrary.markedCards(stored).isEmpty())
    }
}
