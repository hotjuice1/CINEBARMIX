package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class TrackMenuTest {
    @Test fun noTracksMeansNoChoices() {
        assertTrue(trackMenu(emptyList()).isEmpty())
    }

    @Test fun sameLabelKeepsDifferentGroupsAndIndices() {
        val first = TrackChoice(TrackKind.AUDIO, "Русский", 2, 1, true)
        val second = first.copy(group = 4, index = 0, selected = false)
        val menu = trackMenu(listOf(first, second))
        assertEquals(listOf("Звук · Авто", "Звук · Русский №1  ✓", "Звук · Русский №2"), menu.map { it.label })
        assertEquals(listOf(null, first, second), menu.map { it.choice })
    }

    @Test fun subtitlesCanBeDisabledIndependently() {
        val menu = trackMenu(listOf(TrackChoice(TrackKind.TEXT, "English", 3, 0, false),
            TrackChoice(TrackKind.VIDEO, "1080p", 0, 0, true)))
        assertEquals(listOf("Качество · Авто", "Субтитры · Выкл."), menu.filter { it.choice == null }.map { it.label })
        assertFalse(menu.any { it.kind == TrackKind.AUDIO })
    }
}
