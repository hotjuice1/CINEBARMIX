package com.cinebarmix.ratings

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class OnlineCatalogTest {
    @Test fun rutubeLinksForOldCacheAndExternalPlayback() {
        val id = "ab".repeat(16)
        val card = OnlineCard(id, "Film", "", "", slug = "movies")
        assertEquals("https://rutube.ru/api/video/$id/thumbnail/?redirect=1", card.thumbnailFallback)
        assertEquals("https://rutube.ru/video/$id/", rutubeLink(id))
        assertNull(card.copy(seriesUrl = "series").thumbnailFallback)
        assertNull(card.copy(slug = aniFeed.slug).thumbnailFallback)
        assertNull(rutubeLink("$id?url=x"))
        assertNull(rutubeLink("123"))
    }

    @Test fun rutubeCoversAndPromotions() {
        val image = "https://pic.rutube.ru/video/aa/bb/cover.jpg"
        val video = """{"id":"${"a".repeat(32)}","duration":180,"title":"Concert","thumbnail_url":"$image?token=drop"}"""
        val card = OnlineCatalog.videos("[$video]", rtSearch).single()
        assertEquals(image, OnlineLibrary.decode(OnlineLibrary.encode(listOf(card))).single().posterUrl)
        assertNull(card.copy(posterPath = "https://pic.rutube.ru.evil.org/video/x").posterUrl)
        assertTrue(OnlineCatalog.videos("""[{"content_type":{"model":"sdkadvert"},"object":$video}]""", rtSearch).isEmpty())
        assertTrue(OnlineCatalog.videos("""[{"is_sponsored":true,"object":$video}]""", rtSearch).isEmpty())
    }

    @Test fun animeArtworkSurvivesCacheAndMatchesPlayableEpisode() {
        val poster = "/storage/releases/posters/42/art.webp"
        val frame = "/storage/releases/episodes/previews/42/1/frame.jpg"
        val json = """{"id":42,"name":"Show","poster":{"optimized":{"preview":"$poster"}},
            "episodes":[{"ordinal":1,"preview":{"src":"$frame"},"hls_720":"https://libria.fun/1.m3u8"}]}"""
        val saved = OnlineLibrary.encode(OnlineCatalog.releases("[$json]"))
        assertEquals("https://aniliberty.top$poster", OnlineLibrary.decode(saved).single().title().posterUrl)
        val episodes = OnlineLibrary.saveEpisodes(OnlineCatalog.episodes(json, "42"))
        assertFalse(episodes.contains("m3u8"))
        assertEquals(frame, OnlineLibrary.markedEpisodes(episodes, "1.0").single().previewPath)
        assertEquals(frame, AnimeSources.playlist(json, "42").single().previewPath)
    }

    @Test fun missingOrUntrustedArtworkLeavesCardsUsable() {
        for (src in listOf("", "https://other.example/x.jpg", "/storage/releases/posters/1/../x.jpg",
            "/storage/releases/posters/1/art.jpg?token=bad", "/storage/releases/posters/1/stream.m3u8")) {
            val card = OnlineCatalog.releases("""[{"id":1,"name":"Show","poster":{"src":"$src"}}]""").single()
            assertNull(card.posterUrl)
        }
    }

    @Test fun onlyOfficialApi() {
        listOf("https://rutube.ru.example/api/x", "//other.org/api/y", "/video/1", "/api/%2e%2e/x",
            "http://rutube.ru/api/x").forEach { assertNull(OnlineCatalog.resource(it)) }
        assertEquals("https://rutube.ru/api/x?limit=1&format=json", OnlineCatalog.resource("/api/x?limit=1"))
    }

    @Test fun fallbackAndRestrictions() = runBlocking {
        val movie = """{"id":"0123456789abcdef0123456789abcdef","title":"Фильм","duration":3500}"""
        val paid = movie.replace("Фильм","Платный").replace("3500","3500,\"is_paid\":true")
        val result = OnlineCatalog.load(rtFeeds.first()) { url ->
            when {
                "/feeds/" in url -> """{"tabs":[{"resources":[{"url":"/api/a"},{"url":"/api/b"}]}]}"""
                "/api/a?" in url -> """{"results":[]}"""
                else -> """{"results":[$paid,{"object":$movie},$movie]}"""
            }
        }
        assertEquals(listOf("Фильм"), result.map { it.name })
    }

    @Test fun releasesAndEpisodes() {
        val data = """[{"id":2,"name":{"main":"Тест"}},{"id":3,"name":"X","is_blocked_by_geo":true}]"""
        assertEquals(listOf("Тест"), OnlineCatalog.releases(data).map { it.name })
        val series = """{"id":2,"episodes":[{"ordinal":2},{"ordinal":1,"name":"Старт"}]}"""
        assertEquals(listOf("Серия 1 · Старт","Серия 2"), OnlineCatalog.episodes(series,"2").map { it.label })
        assertTrue(OnlineCatalog.episodes(series,"3").isEmpty())
    }

    @Test fun seriesLinksStayOnTheSameShow() {
        val item = """{"content_type":{"model":"tv"},"object":{"id":42,"name":"Сериал","video_count":5,"view_url":"/api/metainfo/tv/42/video/"}}"""
        val cards = OnlineCatalog.videos("[$item]", rtFeeds[1])
        assertEquals("https://rutube.ru/api/metainfo/tv/42/video/?format=json", cards.single().seriesUrl)
        assertTrue(OnlineCatalog.videos("[${item.replace("/42/", "/43/")}]", rtFeeds[1]).isEmpty())
        assertTrue(OnlineCatalog.videos("[${item.replace("5,", "5,\"is_paid\":true,")}]", rtFeeds[1]).isEmpty())
        val page = """{"results":[],"has_next":true,"next":"https://rutube.ru/api/metainfo/tv/42/video?format=json&page=2"}"""
        assertEquals(cards.single().seriesUrl + "&page=2", OnlineCatalog.showPage(page,"42").next)
        assertNull(OnlineCatalog.showPage(page,"43").next)
        assertNull(OnlineCatalog.showPage(page.replace("rutube.ru","other.org"),"42").next)
    }

    @Test fun episodeMetadataUsesOnlyReportedFormats() {
        val json = """{"id":7,"episodes":[{"ordinal":1,"duration":1422,"hls_480":null,"hls_720":"https://example.org/a"}]}"""
        assertEquals("23 мин · 720p", OnlineCatalog.episodes(json,"7").single().details)
    }
}

class ProviderPagingTest {
    @Test fun animeSearchEncodesInputAndUsesServerPageCount() {
        val page = OnlineCatalog.catalogPage("  Меч & меч  ", 2) { url ->
            assertEquals("https://aniliberty.top/api/v1/anime/catalog/releases?page=2&limit=30&f%5Bsearch%5D=" +
                java.net.URLEncoder.encode("Меч & меч", "UTF-8"), url)
            """{"data":[{"id":7,"name":"Меч"},{"id":8,"name":"X","is_blocked_by_geo":true}],
                "meta":{"pagination":{"current_page":2,"total_pages":3,"total":68}}}"""
        }
        assertEquals(listOf("Меч"), page.cards.map { it.name })
        assertEquals("3", page.next)
        assertEquals(68, page.total)
    }

    @Test fun emptyLastPageDoesNotLoop() {
        val page = OnlineCatalog.catalogPage("", 1) {
            assertFalse(it.contains("search"))
            """{"data":[],"meta":{"pagination":{"current_page":1,"total_pages":0,"total":0}}}"""
        }
        assertNull(page.next)
        assertTrue(page.cards.isEmpty())
    }

    @Test fun collectionsKeepNamesAndSkipPromosAndForeignHosts() {
        val shelves = OnlineCatalog.shelves("""{"tabs":[{"resources":[
            {"name":"Новинки","url":"/api/tags/video/1/"},
            {"name":"Повтор","url":"/api/tags/video/1/?format=json"},
            {"name":"Промо","content_type":{"model":"sdkadvert"},"url":"/api/ad/"},
            {"name":"Другое","url":"https://other.invalid/api/"},
            {"title":"Фильмы","object":{"api_url":"/api/films/"}}
        ]}]}""")
        assertEquals(listOf("Новинки","Фильмы"), shelves.map { it.name })
    }

    @Test fun rutubeDoesNotFollowAnotherShelfOrExternalNext() {
        fun next(link: String) = OnlineCatalog.shelfPage(rtFeeds.first(), "/api/tags/1/") {
            """{"results":[],"has_next":true,"next":"$link"}"""
        }.next
        assertEquals("https://rutube.ru/api/tags/1?page=2&format=json", next("/api/tags/1?page=2"))
        assertNull(next("/api/tags/1/"))
        assertNull(next("/api/tags/2/?page=2"))
        assertNull(next("https://other.invalid/api/tags/1/?page=2"))
    }
}

class RutubeSeasonTest {
    private fun row(id: Int, title: String, show: Int = 42, fields: String = "") =
        """{"id":"${id.toString().padStart(32, '0')}","title":"$title","duration":2900,
            "tv_show":{"id":$show,"name":"Сериал"}$fields}"""

    @Test fun seriesGroupedByIdButMoviesAndDifferentShowsStaySeparate() {
        val data = """[${row(1,"Один")},${row(2,"Два")},${row(3,"Три",43)}]"""
        val cards = OnlineCatalog.videos(data, rtFeeds[1])
        assertEquals(listOf("rt:show:42", "rt:show:43"), cards.map { it.key })
        assertEquals("https://rutube.ru/api/metainfo/tv/42/video/?format=json", cards.first().seriesUrl)
        assertEquals(3, OnlineCatalog.videos(data, rtFeeds.first()).size)
    }

    @Test fun numericAndNestedMetadataWinOverTitlesAndZeroFallsBackToText() {
        val a = row(1,"Сериал — 4 сезон 12 серия", fields = ""","season":0,"episode":0""")
        val b = row(2,"S02E08", fields = ""","season":{"number":1},"episode":3""")
        val c = row(3,"S02E10")
        val json = """{"results":[$a,$b,$c,$a,${row(4,"Чужая",43)},${row(5,"Тизер")}] }"""
        val rows = OnlineCatalog.showPage(json, "42").entries
        assertEquals(listOf(1 to 3, 2 to 10, 4 to 12), rows.map { it.season to it.number })
    }

    @Test fun crossPageOrderKeepsUnknownNumbersAndBookmarks() {
        val special = Episode("extra", "Интервью", "")
        val late = Episode("late","Финал","",2,10)
        val early = Episode("early","Начало","",2,2)
        val sorted = orderedEpisodes(listOf(special,late,early,late))
        assertEquals(listOf(early,late,special), sorted)
        assertEquals(sorted, OnlineLibrary.markedEpisodes(OnlineLibrary.saveEpisodes(sorted), "late"))
    }
}

class FranchiseTest {
    private fun entry(id: Int, order: Int, extra: String = "") =
        """{"release_id":$id,"sort_order":$order,"release":{"id":$id,"name":"Релиз $id"$extra}}"""

    @Test fun followsOrderIgnoresUnrelatedGroupsAndKeepsIndependentMarks() {
        val cards = OnlineCatalog.franchise("2") { url ->
            assertEquals("https://aniliberty.top/api/v1/anime/franchises/release/2", url)
            """[{"total_releases":1,"franchise_releases":[${entry(2,2)},${entry(1,1)},${entry(1,1)}]},
               {"franchise_releases":[${entry(3,1)}]}]"""
        }
        assertEquals(listOf("ani:1", "ani:2"), cards.map { it.markKey })
        assertEquals(cards, OnlineLibrary.decode(OnlineLibrary.encode(cards)))
    }

    @Test fun blockedAndMismatchedLinksAreNotOffered() {
        val cards = OnlineCatalog.franchise("1") {
            """[{"franchise_releases":[${entry(1,1)},${entry(2,2,",\"is_blocked_by_geo\":true")},
                {"release_id":3,"release":{"id":4,"name":"Ошибка"}}]}]"""
        }
        assertEquals(listOf("1"), cards.map { it.id })
    }

    @Test fun noFeedLimitOnLongSeries() {
        val links = (1..35).joinToString(",") { entry(it,it) }
        assertEquals(35, OnlineCatalog.franchise("35") { """[{"franchise_releases":[$links]}]""" }.size)
    }
}

class AnimeFiltersTest {
    @Test fun combineWithSearchOnNextPageAndNormalizeYears() {
        val filters = mapOf(AnimeField.GENRE to AnimeOption("14","Экшен"),
            AnimeField.FROM to AnimeOption("2025","2025"), AnimeField.TO to AnimeOption("2020","2020"),
            AnimeField.TYPE to AnimeOption("TV","ТВ"), AnimeField.SEASON to AnimeOption("winter","Зима"),
            AnimeField.SORT to AnimeOption("RATING_DESC","Рейтинг"))
        OnlineCatalog.catalogPage("меч",2,filters) { url ->
            val params = java.net.URLDecoder.decode(url.substringAfter('?'), "UTF-8").split('&').toSet()
            assertEquals(setOf("page=2","limit=30","f[search]=меч","f[genres][]=14","f[types][]=TV",
                "f[seasons][]=winter","f[years][from_year]=2020","f[years][to_year]=2025","f[sorting]=RATING_DESC"),params)
            """{"data":[],"meta":{"pagination":{"current_page":2,"total_pages":2}}}"""
        }
        assertEquals("2025",filters[AnimeField.FROM]?.value)
    }

    @Test fun referencesSupportDifferentSchemas() {
        assertEquals(listOf("2026","2020"),OnlineCatalog.options(AnimeField.FROM) { "[2020,2026,2020,null]" }.map { it.value })
        assertEquals("Экшен",OnlineCatalog.options(AnimeField.GENRE) { """[{"id":14,"name":"Экшен"}]""" }.single().label)
        assertEquals("Фильм",OnlineCatalog.options(AnimeField.TYPE) { """[{"value":"MOVIE","description":"Фильм"}]""" }.single().label)
        assertEquals("Рейтинг",OnlineCatalog.options(AnimeField.SORT) { """[{"value":"RATING_DESC","label":"Рейтинг","description":"По оценке"}]""" }.single().label)
    }
}

class RutubeVideoSearchTest {
    private fun video(id: Int, channel: Int, seconds: Int, extra: String = "") =
        """{"id":"${id.toString().padStart(32,'0')}","title":"Видео $id","duration":$seconds,
            "author":{"id":$channel,"name":"Канал"}$extra}"""

    @Test fun encodesSearchAndKeepsChannelIdsAndDurations() {
        val page = OnlineCatalog.videoSearch("  A & Б  ", 2) { url ->
            assertEquals("https://rutube.ru/api/search/video/?query=A+%26+%D0%91&page=2&format=json",url)
            """{"current_page":2,"has_next":true,"next":"https://other.invalid",
                "results":[${video(1,1,2399)},${video(2,1,2400)},${video(3,2,5400)}]}"""
        }
        assertEquals("3",page.next)
        assertEquals(listOf(page.cards[1]),page.cards.filter(VideoFilter("1",40)::matches))
        assertEquals(Kind.VIDEO,page.cards.first().title().kind)
        assertEquals(page.cards,OnlineLibrary.decode(OnlineLibrary.encode(page.cards)))
    }

    @Test fun excludesUnavailableRecordsAndDuplicates() {
        val hidden = listOf("is_locked","is_deleted","is_on_air","is_paid","is_adult","is_private","is_blocked_by_geo")
            .mapIndexed { i,k -> video(i+1,1,5000,",\"" + k + "\":true") }
        val visible = video(99,1,2500,",\"category\":{\"name\":\"Фильмы\"}")
        val data = (hidden + visible + visible).joinToString(",")
        val page = OnlineCatalog.videoSearch("кино",1) { """{"results":[$data],"has_next":false}""" }
        assertEquals(Kind.MOVIE,page.cards.single().title().kind)
        assertNull(page.next)
    }

    @Test fun emptyQueryNeverIssuesRequest() {
        assertTrue(runCatching { OnlineCatalog.videoSearch("  ",1) { error("network") } }
            .exceptionOrNull() is IllegalArgumentException)
    }
}

class RutubeChannelTest {
    private fun video(n: Int, author: Int) =
        """{"id":"${n.toString().padStart(32,'0')}","title":"Видео","duration":3000,"owner":{"person_id":$author,"title":"Канал"}}"""

    @Test fun onlyRequestedAuthorAndSafePagination() {
        val page = OnlineCatalog.channelPage("42", 1) { url ->
            assertEquals("https://rutube.ru/api/video/person/42/?page=1&format=json",url)
            """{"page":1,"has_next":true,"next":"https://other.invalid","results":[
                ${video(1,42)},${video(2,43)},${video(1,42)},${video(3,42).replace("3000","3000,\"is_paid\":true")}]}"""
        }
        assertEquals("2",page.next)
        assertEquals("42",page.cards.single().channelId)
        assertEquals("Канал",page.cards.single().channel)
    }

    @Test fun malformedIdAndWrongPageAreRejected() {
        for (bad in listOf("0","-3","1/../../2","3?x=2","01")) {
            assertTrue(runCatching { OnlineCatalog.channelPage(bad,1) { error("network") } }
                .exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(runCatching { OnlineCatalog.channelPage("42",2) { """{"page":1,"results":[]}""" } }.isFailure)
    }

    @Test fun savedChannelsUseIdsAndSurviveReload() {
        val saved = mutableMapOf<String,Any>("42" to "Канал", "43" to "Канал", "0" to "bad", "44" to true)
        assertEquals(setOf("42","43"),RutubeChannel.saved(saved.toMap()).map { it.id }.toSet())
        saved.remove("42")
        assertEquals("43",RutubeChannel.saved(saved.toMap()).single().id)
    }
}
