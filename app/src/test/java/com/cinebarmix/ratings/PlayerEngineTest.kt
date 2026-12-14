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
    private val watch = PlaybackWatchdog()
    private val token = Any()
    private fun sample(ms: Long, position: Long, frames: Int?, active: Boolean = true, decoder: Any = token) =
        watch.failure(ms, position, active, frames, decoder)

    @Test fun smallTicksCannotExtendDeadline() {
        for (i in 0L..19L) assertNull(sample(i * 1000, i * 10, i.toInt()))
        assertEquals("POSITION_STALLED", sample(20000, 200, 20))
    }

    @Test fun advancingAudioWithNoNewFramesFails() {
        assertNull(sample(0, 1000, 42))
        assertNull(sample(19999, 20999, 42))
        assertEquals("FRAMES_STALLED", sample(20000, 21000, 42))
    }

    @Test fun briefBufferingAndSparseFramesRecover() {
        assertNull(sample(0, 0, 1))
        assertNull(sample(5000, 0, 1))
        assertNull(sample(15000, 10000, 2))
        assertNull(sample(30000, 25000, 3))
    }

    @Test fun seekPauseSuppressionAndLifecycleDiscardDeadlines() {
        assertNull(sample(0, 500, 7))
        assertNull(sample(19999, 500, 7, false))
        assertNull(sample(70000, 500, 7))
        watch.reset()
        assertNull(sample(91000, 0, 7))
        assertNull(sample(110999, 0, 7))
        assertEquals("POSITION_STALLED", sample(111000, 0, 7))
    }

    @Test fun counterResetDecoderReplacementAndMissingSamplesAreNotFreezes() {
        assertNull(sample(0, 0, 10))
        assertNull(sample(19000, 19000, 1))
        assertNull(sample(38000, 38000, 1, decoder = Any()))
        assertNull(sample(57000, 57000, null))
        assertNull(sample(76000, 76000, 1))
        assertEquals("FRAMES_STALLED", sample(96000, 96000, 1))
    }

    @Test fun disconnectAndFailureBeforeFramePreservePosition() {
        val sources = listOf("a", "b", "c").map { VideoSource("https://media.example/$it.mp4", 1080, "test") }
        val queue = PlayerEngine(sources, 0)
        queue.next()
        queue.observeFrame(1920, 1080, true)
        queue.remember(12000, false)
        assertEquals(sources[1], queue.next())
        queue.remember(0, false)
        assertEquals(sources[2], queue.next())
        assertEquals(12000L, queue.positionMs)
        assertNull(queue.next())
    }
}
