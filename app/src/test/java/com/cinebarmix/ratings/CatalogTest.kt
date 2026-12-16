package com.cinebarmix.ratings

import java.net.URI
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private val engine = SmartSourceEngine()
    private val available = setOf("Q282456", "Q1173161", "Q825197", "Q925587")

    @Test fun onlyLicensedShortsCanStartPlayback() = runBlocking {
        assertEquals(catalog.size, catalog.distinctBy { it.key }.size)
        assertEquals(available, catalog.filter(engine::supports).map { it.key }.toSet())
        for (title in catalog) {
            assertTrue(title.description.isNotBlank())
            val files = engine.resolve(title)
            assertEquals(title.key in available, files.isNotEmpty())
            if (files.isEmpty()) continue
            assertEquals(files.first(), PlayerEngine(files, 0).next())
            assertTrue(files.all { title.credit.contains(it.attribution) })
            for (url in listOf(title.posterUrl, title.backdropUrl)) {
                val uri = URI(requireNotNull(url))
                assertEquals("file", uri.scheme)
                assertTrue(uri.path.startsWith("/android_asset/catalog/"))
                assertTrue(java.io.File("src/main/assets/catalog", uri.path.substringAfterLast('/')).isFile)
            }
        }
    }

    @Test fun filenamesDoNotDetermineQuality() = runBlocking {
        val hd = SmartSourceEngine(maxHeight = 720, capabilities = AvcSupport(false, false))
        val strict = SmartSourceEngine(only4k = true)
        for ((key, height) in mapOf("Q1173161" to 534, "Q825197" to 576)) {
            val title = catalog.single { it.key == key }
            val file = hd.resolve(title).single()
            assertEquals(height, file.height)
            assertEquals("download.blender.org", URI(file.url).host)
            assertFalse(SmartSourceEngine(maxHeight = height - 1).supports(title))
            assertFalse(strict.supports(title))
            assertTrue(strict.resolve(title).isEmpty())
        }
    }

    @Test fun webmUsesIndependentCapabilitiesAndNeverGetsAnUhdBadge() = runBlocking {
        val sintel = catalog.single { it.key == "Q925587" }
        val steel = catalog.single { it.key == "Q1173161" }
        val avc = AvcSupport(true, true)
        val auto = SmartSourceEngine(capabilities = avc, webm = WebmSupport(false, true, true))
        assertEquals(listOf(818), auto.resolve(sintel).map { it.height })
        assertEquals(listOf(800, 534), auto.resolve(steel).map { it.height })
        assertEquals(listOf(1744, 818), engine.resolve(sintel).map { it.height })
        assertFalse(SmartSourceEngine(only4k = true).supports(sintel))
        assertFalse(SmartSourceEngine(capabilities = avc).supports(sintel))
        assertEquals(listOf(534), SmartSourceEngine(capabilities = avc).resolve(steel).map { it.height })
    }

    @Test fun providersCannotSwapFilmsOrOverrideIdentity() = runBlocking {
        val films = catalog.filter(engine::supports)
        val allFiles = films.flatMap { engine.resolve(it) }
        val mixed = SmartSourceEngine(listOf(object : ProviderAdapter {
            override fun supports(title: Title) = true
            override suspend fun resolvePlayback(title: Title) = allFiles
        }))
        for (film in films) {
            assertEquals(engine.resolve(film), mixed.resolve(film))
            assertFalse(mixed.supports(film.copy(year = film.year + 1)))
            assertFalse(mixed.supports(film.copy(kind = Kind.SERIES)))
            for (source in Source.entries) {
                val conflict = film.copy(ids = film.ids + (source to "0"))
                assertFalse(mixed.supports(conflict))
                assertTrue(mixed.resolve(conflict).isEmpty())
            }
        }
    }
}
