package com.cinebarmix.ratings

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePreferenceTest {
    private val bunny = catalog.single { it.key == "Q282456" }
    private val tears = catalog.single { it.key == "Q1173161" }

    @Test fun preferenceIsRestrictedToTheFilmAndDecoder() = runBlocking {
        val all = SmartSourceEngine().resolve(bunny)
        val hd = SmartSourceEngine(capabilities = AvcSupport(false, true)).resolve(bunny)
        val other = SmartSourceEngine().resolve(tears)
        assertEquals(3, bunny.sourceLabels().size)
        assertEquals(all, bunny.prioritize(all, -1))
        assertEquals(all, bunny.prioritize(all, Int.MAX_VALUE))
        assertEquals(hd, bunny.prioritize(hd, 0))
        assertEquals(hd.reversed(), bunny.prioritize(hd + other + hd, 2))
        assertEquals(emptyList<VideoSource>(), bunny.prioritize(other, 0))
        assertEquals(listOf(all[2], all[0], all[1]), bunny.prioritize(all, 2))
    }

    @Test fun strictPickerExcludesHdWithoutRenumberingTheAllowlist() {
        assertEquals(bunny.sourceLabels().withIndex().toList(), bunny.sourceOptions(false))
        assertEquals(listOf(IndexedValue(0, "2160p · ftp.fau.de")), bunny.sourceOptions(true))
        assertEquals(emptyList<IndexedValue<String>>(), tears.sourceOptions(true))
    }
}
