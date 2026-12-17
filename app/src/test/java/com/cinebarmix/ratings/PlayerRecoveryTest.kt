package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRecoveryTest {
    @Test fun emptyFallbackDoesNotClearResumePoint() {
        val sources = listOf("empty", "valid").map { VideoSource("https://media.example/$it.mp4", 1080, "CC BY") }
        val engine = PlayerEngine(sources, 12_000)
        engine.next()
        engine.remember(0, ended = true)
        assertEquals(sources[1], engine.next())
        assertEquals(12_000L, engine.positionMs)
        engine.observeFrame(1920, 1080, true)
        engine.remember(20_000, ended = true)
        assertEquals(0L, engine.positionMs)
    }

    @Test fun pauseAndSuppressionRestartFirstFrameDeadline() {
        val watch = PlaybackWatchdog()
        assertFalse(watch.firstFrameTimedOut(0, true))
        assertFalse(watch.firstFrameTimedOut(29_000, false))
        assertFalse(watch.firstFrameTimedOut(90_000, true))
        watch.failure(90_000, 0, false, null, null)
        assertFalse(watch.firstFrameTimedOut(119_999, true))
        assertTrue(watch.firstFrameTimedOut(120_000, true))
        watch.reset()
        assertFalse(watch.firstFrameTimedOut(120_001, true))
    }

    @Test fun strictModeWaitsForMeasuredUhdAndKeepsBookmarkOnMismatch() {
        val sources = listOf("first", "second").map { VideoSource("https://media.example/$it.mp4", 2160, "CC BY") }
        val engine = PlayerEngine(sources, 15000, only4k = true)
        engine.next()
        assertFalse(engine.observeFrame(3840, 2160, false))
        assertFalse(engine.observeFrame(0, 0, true))
        assertFalse(engine.rendered)
        assertFalse(engine.observeFrame(1920, 2160, false))
        assertTrue(engine.uhdMismatch)
        assertFalse(engine.observeFrame(3840, 2160, true))
        engine.remember(0, ended = true)
        assertEquals(15000L, engine.positionMs)
        engine.next()
        assertFalse(engine.uhdMismatch)
        assertFalse(engine.observeFrame(0, 0, true))
        assertTrue(engine.observeFrame(3840, 2160, false))
        assertTrue(engine.rendered)
        engine.remember(18000, ended = false)
        assertFalse(engine.observeFrame(4096, 1744, false))
        assertTrue(engine.uhdMismatch)
        assertFalse(engine.rendered)
        engine.remember(0, ended = true)
        assertEquals(18000L, engine.positionMs)
    }
}
