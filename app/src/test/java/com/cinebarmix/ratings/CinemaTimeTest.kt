package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Test

class CinemaTimeTest {
    @Test fun remoteUsesTenSecondsThenThirtyPerRepeat() {
        val first = CinemaTime.remoteTarget(4000L, 60000L, forward = true, repeated = false)
        assertEquals(14000L, first)
        assertEquals(44000L, CinemaTime.remoteTarget(first!!, 60000L, true, true))
        assertEquals(14000L, CinemaTime.remoteTarget(44000L, 60000L, false, true))
        assertEquals(4000L, CinemaTime.remoteTarget(14000L, 60000L, false, false))
    }

    @Test fun remoteStopsAtTheEdgesAndIgnoresUnknownDuration() {
        assertEquals(null, CinemaTime.remoteTarget(0, -1, true, true))
        assertEquals(0L, CinemaTime.remoteTarget(9000, 60000, false, true))
        assertEquals(60000L, CinemaTime.remoteTarget(59000, 60000, true, true))
        assertEquals(Long.MAX_VALUE, CinemaTime.remoteTarget(Long.MAX_VALUE - 1, Long.MAX_VALUE, true, false))
    }

    @Test fun unknownDurationDoesNotAllowSeeking() {
        for (duration in listOf(0L, -1L, Long.MIN_VALUE + 1)) {
            assertEquals(0, CinemaTime.progress(30000, duration))
            assertEquals(0L, CinemaTime.seek(600, duration))
        }
    }

    @Test fun progressAndDragStayWithinMovie() {
        val duration = 7_200_000L
        assertEquals(0, CinemaTime.progress(-1, duration))
        assertEquals(1000, CinemaTime.progress(duration + 1, duration))
        assertEquals(250, CinemaTime.progress(1_800_000L, duration))
        assertEquals(1_800_000L, CinemaTime.seek(250, duration))
        assertEquals(0L, CinemaTime.seek(-1, duration))
        assertEquals(duration, CinemaTime.seek(1001, duration))
    }
}
