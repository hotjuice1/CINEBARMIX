package com.cinebarmix.ratings

import org.junit.Assert.*
import org.junit.Test

class FocusAnchorTest {
    private val anchor = FocusAnchor("FAVORITES", "main", "B", 1, 0, 3, 42)

    @Test fun reorderKeepsIdentity() {
        assertEquals(2, anchor.resolve(listOf("C", "A", "B")))
        assertNotEquals(anchor, anchor.copy(row = "resume"))
    }

    @Test fun removedOrEmpty() {
        assertEquals(1, anchor.resolve(listOf("A", "C")))
        assertEquals(0, anchor.resolve(listOf("A")))
        assertNull(anchor.resolve(emptyList()))
    }
}
