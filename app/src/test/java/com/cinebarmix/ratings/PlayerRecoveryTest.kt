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
}
