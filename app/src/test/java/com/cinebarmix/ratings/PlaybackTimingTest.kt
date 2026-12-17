package com.cinebarmix.ratings

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackTimingTest {
    @Test fun pausedSeekAndSuppressionAreCountedOnce() {
        val timer = PlaybackTiming(100)
        timer.sample(110, false, Player.STATE_BUFFERING, false)
        timer.sample(610, true, Player.STATE_BUFFERING, false)
        timer.sample(710, true, Player.STATE_READY, true)
        timer.sample(740, true, Player.STATE_READY, false)
        timer.sample(750, true, Player.STATE_READY, false)
        timer.sample(1740, false, Player.STATE_READY, false)
        assertEquals("readyMs=1000 bufferingMs=100 pausedMs=500 suppressedMs=30 otherMs=10", timer.fields())
    }

    @Test fun freshSourceStartsWithZeroCounters() {
        val timer = PlaybackTiming(200)
        timer.sample(200, true, Player.STATE_READY, false)
        assertEquals("readyMs=0 bufferingMs=0 pausedMs=0 suppressedMs=0 otherMs=0", timer.fields())
    }
}
