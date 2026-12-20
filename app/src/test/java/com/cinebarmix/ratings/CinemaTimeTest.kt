package com.cinebarmix.ratings

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class CinemaTimeTest {
    @Test fun firstOkWakesAndTimelineOkReturnsToPlay() {
        val ok = KeyEvent.KEYCODE_DPAD_CENTER
        assertEquals(AnimeNavigation.WAKE, animeNavigation(ok, false, false, true))
        assertEquals(AnimeNavigation.WAKE, animeNavigation(ok, false, true, true))
        assertEquals(AnimeNavigation.FOCUS_PLAY, animeNavigation(ok, true, true, true))
        assertEquals(AnimeNavigation.ACTIVATE, animeNavigation(ok, true, false, true))
        assertEquals(AnimeNavigation.DEFAULT, animeNavigation(KeyEvent.KEYCODE_MEDIA_PAUSE, false, false, true))
    }

    @Test fun arrowsSeekOnlyOnHiddenPanelOrTimelineWhenReady() {
        for (key in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            assertEquals(AnimeNavigation.SEEK, animeNavigation(key, false, false, true))
            assertEquals(AnimeNavigation.SEEK, animeNavigation(key, true, true, true))
            assertEquals(AnimeNavigation.DEFAULT, animeNavigation(key, true, false, true))
            assertEquals(AnimeNavigation.WAKE, animeNavigation(key, false, false, false))
        }
    }

    @Test fun cinemaClockMatchesEpisodeAndMovieTimes() {
        assertEquals("0:00", CinemaTime.format(Long.MIN_VALUE + 1))
        assertEquals("0:05", CinemaTime.format(5999))
        assertEquals("23:42", CinemaTime.format(1422000))
        assertEquals("1:02:04", CinemaTime.format(3724000))
    }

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
