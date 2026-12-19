package com.cinebarmix.ratings

import org.junit.Assert.assertEquals
import org.junit.Test

class CinemaTimeTest {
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
