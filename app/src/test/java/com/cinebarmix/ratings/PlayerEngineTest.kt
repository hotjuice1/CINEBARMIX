package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEngineTest {
    private fun direct(file: String, height: Int = 1080) =
        VideoSource("https://media.example/$file", height, "CC BY")

    @Test fun onlyDirectHttpsSourcesAreTriedOnceInResolverOrder() {
        val allowed = listOf(direct("a.MP4?lang=en"), direct("b.webm"), direct("c.mov"))
        val rejected = listOf(
            direct("redirect?file=movie.mp4"), direct("movie.m3u8"), direct("bad path.mp4"),
            VideoSource("http://media.example/a.mp4", 1080, "CC BY"),
            VideoSource("file:///a.mp4", 1080, "CC BY")
        )
        val engine = PlayerEngine(rejected + allowed + allowed, 0)
        assertEquals(allowed, generateSequence { engine.next() }.toList())
        assertEquals(3, engine.attempt)
    }

    @Test fun fallbackForgetsPriorDimensionsAndNeverInfersThemFromSource() {
        val engine = PlayerEngine(listOf(direct("a.mp4", 2160), direct("b.mov")), 0)
        engine.next()
        assertFalse(engine.observeFrame(3840, 2160, firstFrame = false))
        assertNull(engine.dimensions)
        assertTrue(engine.observeFrame(1920, 1080, firstFrame = true))
        assertEquals(1920 to 1080, engine.dimensions)
        assertFalse(engine.observeFrame(1920, 1080, firstFrame = true))
        engine.next()
        assertNull(engine.dimensions)
        assertFalse(engine.observeFrame(0, 0, firstFrame = true))
        assertTrue(engine.observeFrame(1280, 720, firstFrame = false))
        assertEquals(1280 to 720, engine.dimensions)
    }

    @Test fun failedPreparationRetainsBookmarkAndCompletionClearsIt() {
        val engine = PlayerEngine(listOf(direct("a.mp4", 2160), direct("b.mp4")), 5_000)
        engine.next()
        engine.remember(0, ended = false)
        assertEquals(5_000L, engine.positionMs)
        engine.observeFrame(3840, 2160, firstFrame = true)
        engine.remember(45_000, ended = false)
        assertEquals(direct("b.mp4"), engine.next())
        engine.remember(0, ended = false)
        assertEquals(45_000L, engine.positionMs)
        engine.observeFrame(1920, 1080, firstFrame = true)
        engine.remember(50_000, ended = true)
        assertEquals(0L, engine.positionMs)
        assertNull(engine.next())
    }
}

class WatchdogTest {
    @Test fun progressSeekAndInactivePeriodsResetDeadline() {
        val watch = PlaybackWatchdog(100)
        assertFalse(watch.stalled(0, 5, true))
        assertFalse(watch.stalled(99, 6, true))
        assertFalse(watch.stalled(150, 6, true))
        assertFalse(watch.stalled(200, 6, false))
        assertFalse(watch.stalled(2000, 6, true))
        watch.reset()
        assertFalse(watch.stalled(2200, 6, true))
        assertFalse(watch.stalled(2299, 6, true))
        assertTrue(watch.stalled(2300, 6, true))
    }
}
