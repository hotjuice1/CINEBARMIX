package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class PreviewSourcesTest {
    private val id = "495d066ddad79728924c601b6dadad9d"
    private val json = """{"id":10297,"episodes":[
        {"ordinal":1,"release_id":10297,"hls_480":"https://cache.libria.fun/a.m3u8?x=1",
        "hls_720":"https://cache.libria.fun/b.m3u8","hls_1080":"https://cache.libria.fun/c.m3u8"},
        {"ordinal":1.5,"hls_480":"https://cache.libria.fun/d.m3u8"}]}"""

    private fun streams(json: String, release: String, episode: String) =
        PreviewSources.playlist(json, release).firstOrNull { it.key == episode }?.streams.orEmpty()

    @Test fun playlistKeepsFractionalEpisodesAndSkipsInvalidSources() {
        val extra = """{"ordinal":2,"hls_480":"https://cache.libria.fun/z.m3u8"},
            {"ordinal":1.2,"hls_720":"https://bad.example/x.m3u8"},
            {"ordinal":1.3,"is_blocked_by_geo":true,"hls_480":"https://cache.libria.fun/x.m3u8"},"""
        val data = json.replaceFirst("[", "[$extra")
        val list = PreviewSources.playlist(data, "10297")
        assertEquals(listOf("1.0", "1.5", "2.0"), list.map { it.key })
        assertEquals("Серия 1.5", list[1].title)
        assertEquals(1, list.first().qualityIndex(720))
        assertEquals(0, list[1].qualityIndex(720))
    }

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

    @Test fun episodeKeyMatchesCatalogAndOrdersAvailableQualities() {
        val episodes = OnlineCatalog.episodes(json, "10297")
        val sources = streams(json, "10297", episodes.first().key)
        assertEquals(listOf(1080, 720, 480), sources.map { it.height })
        assertTrue(sources.last().url.endsWith("a.m3u8?x=1"))
        assertTrue(streams(json, "10297", episodes.last().key).single().url.endsWith("d.m3u8"))
    }

    @Test fun wrongReleaseOrEpisodeIsRejected() {
        assertTrue(streams(json, "1", "1.0").isEmpty())
        assertTrue(streams(json, "10297", "2.0").isEmpty())
        assertTrue(streams(json.replace("release_id\":10297", "release_id\":2"), "10297", "1.0").isEmpty())
    }

    @Test fun respectsRestrictionsOnBothLevels() {
        for (flag in listOf("is_blocked_by_geo", "is_blocked_by_copyrights")) {
            for (marker in listOf("\"episodes\"", "\"ordinal\"")) {
                val blocked = json.replace(marker, "\"$flag\":true,$marker")
                assertTrue(streams(blocked, "10297", "1.0").isEmpty())
            }
        }
    }

    @Test fun rejectsUntrustedPlaylists() {
        for (bad in listOf("http://cache.libria.fun", "https://libria.fun.invalid",
            "https://badlibria.fun", "https://user@cache.libria.fun", "https://cache.libria.fun:8000")) {
            assertTrue(streams(json.replace("https://cache.libria.fun", bad), "10297", "1.0").isEmpty())
        }
        assertTrue(streams(json.replace(".m3u8", ".html"), "10297", "1.0").isEmpty())
    }
}
