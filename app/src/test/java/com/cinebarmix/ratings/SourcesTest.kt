package com.cinebarmix.ratings

import java.io.IOException
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    private val film = Title(
        "Q282456", "Большой Бак", "Big Buck Bunny", 2008, Kind.MOVIE,
        mapOf(Source.IMDB to "tt1254207", Source.KINOPOISK to "420145", Source.TMDB to "10378")
    )
    private val engine = SmartSourceEngine()

    private fun adapter(fetch: suspend () -> List<VideoSource>) = object : ProviderAdapter {
        override fun supports(title: Title) = true
        override suspend fun resolvePlayback(title: Title) = fetch()
    }

    @Test fun approvedSunflowerFilesAreOrderedAndCredited() = runBlocking {
        assertTrue(engine.supports(film))
        val sources = engine.resolve(film)
        assertEquals(listOf(2160, 1080, 1080), sources.map { it.height })
        assertEquals(2, sources.map { URI(it.url).host }.distinct().size)
        for (source in sources) {
            val uri = URI(source.url)
            assertEquals("https", uri.scheme)
            assertTrue(uri.userInfo == null && uri.query == null && uri.fragment == null)
            assertTrue(uri.path.endsWith("/bbb_sunflower_" + source.height + "p_30fps_normal.mp4"))
            assertTrue(source.attribution.contains("Blender Foundation"))
            assertTrue(source.attribution.contains("Janus B. Kristensen"))
            assertTrue(source.attribution.contains("https://creativecommons.org/licenses/by/3.0/"))
        }
    }

    @Test fun matchingNamesAloneAndConflictingIdentifiersCannotSelectThisFilm() = runBlocking {
        val unrelated = listOf(
            film.copy(key = "Q172241"), film.copy(year = 2009), film.copy(kind = Kind.SERIES),
            film.copy(ids = film.ids + (Source.IMDB to "tt0111161"))
        )
        for (title in unrelated) {
            assertFalse(engine.supports(title))
            assertTrue(engine.resolve(title).isEmpty())
        }
        assertTrue(engine.supports(film.copy(name = "Big Buck Bunny", ids = emptyMap())))
    }

    @Test fun resolutionLimitAlsoAppliesToTheCatalog() = runBlocking {
        val fullHd = SmartSourceEngine(maxHeight = 1080)
        assertTrue(fullHd.supports(film))
        assertEquals(1080, fullHd.resolve(film).first().height)
        val unsupported = SmartSourceEngine(maxHeight = 720)
        assertFalse(unsupported.supports(film))
        assertTrue(unsupported.resolve(film).isEmpty())
    }

    @Test fun unapprovedUrlsOrAlteredMetadataAreDroppedBeforeDeduplication() = runBlocking {
        val good = engine.resolve(film).first()
        val urls = listOf(
            good.url.replace("https:", "http:"), good.url.replace("ftp.fau.de", "ftp.fau.de.invalid"),
            good.url + "?tracker=1", good.url + ".zip", good.url.replace("normal", "stereo_abl")
        )
        val unsafe = urls.map { good.copy(url = it) } +
            listOf(good.copy(height = 4320), good.copy(attribution = ""))
        val mixed = SmartSourceEngine(listOf(adapter { unsafe + good + good }))
        assertEquals(listOf(good), mixed.resolve(film))
    }

    @Test fun providerFailureDoesNotHideOtherMatchesOrChangePriority() = runBlocking {
        val sources = engine.resolve(film)
        val mixed = SmartSourceEngine(listOf(
            adapter { listOf(sources[1]) }, adapter { throw IOException() }, adapter { sources }
        ))
        assertEquals(sources, mixed.resolve(film))
    }

    @Test fun cancellationIsPropagated() {
        val cancelled = SmartSourceEngine(listOf(adapter { throw CancellationException() }))
        assertThrows(CancellationException::class.java) { runBlocking { cancelled.resolve(film) } }
    }

    @Test fun qualityPolicyAndStrictFilter() = runBlocking {
        suspend fun heights(uhd: Boolean?, hd: Boolean?, strict: Boolean = false) =
            SmartSourceEngine(capabilities = AvcSupport(uhd, hd), only4k = strict)
                .resolve(film).map { it.height }
        assertEquals(listOf(2160, 1080, 1080), heights(true, true))
        assertEquals(listOf(1080, 1080), heights(false, true))
        assertEquals(listOf(1080, 1080), heights(null, null))
        assertEquals(listOf(2160), heights(true, true, true))
        assertTrue(heights(false, true, true).isEmpty())
        assertTrue(heights(null, true, true).isEmpty())
        assertTrue(heights(false, false).isEmpty())
    }

    @Test fun frozenStreamResumesOnApprovedMirrorsAndStops() = runBlocking {
        val queue = PlayerEngine(engine.resolve(film), 0)
        val heights = mutableListOf<Int>()
        while (true) {
            val source = queue.next() ?: break
            heights.add(source.height)
            assertTrue(queue.attempt <= 3)
            if (queue.attempt > 1) assertEquals(42000L, queue.positionMs)
            queue.observeFrame(1920, source.height, true)
            val watch = PlaybackWatchdog()
            assertEquals(null, watch.failure(0, 42000, queue.rendered, 1, queue))
            assertEquals("POSITION_STALLED", watch.failure(20000, 42000, queue.rendered, 1, queue))
            queue.remember(42000, false)
        }
        assertEquals(listOf(2160, 1080, 1080), heights)
    }
}
