package com.cinebarmix.ratings

import com.cinebarmix.ratings.Source.IMDB
import com.cinebarmix.ratings.Source.KINOPOISK
import com.cinebarmix.ratings.Source.TMDB
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.SAXException

class ProvidersTest {
    private val film = Title("film", "Moon", null, 2009, Kind.MOVIE, mapOf(IMDB to "tt1182345", TMDB to "17431"))
    private val local = Candidate(film, 7.8, 100L)
    private val entries = listOf(film to mapOf(IMDB to local))
    private val missing = film.copy(key = "other", name = "Arrival", year = 2016, ids = mapOf(IMDB to "tt2543164"))

    @Test fun sharedTmdbIdFindsLocalImdbRatingDespiteDifferentTitles() = runBlocking {
        val translated = film.copy(key = "translated", name = "Луна 2112", ids = mapOf(TMDB to "17431"))
        assertEquals(listOf(local), ImdbRatingProvider(entries).fetch(listOf(translated)))
    }

    @Test fun onlyMissesGoToBackendInOneBatchAndInvalidRowsAreDropped() = runBlocking {
        val third = missing.copy(key = "third", ids = mapOf(IMDB to "tt1234567"))
        val requests = mutableListOf<List<Title>>()
        val remote = Candidate(missing, 8.0, null)
        val provider = ImdbRatingProvider(entries) {
            requests.add(it)
            listOf(remote, Candidate(third, Double.NaN, null), Candidate(third, 8.0, -1))
        }
        val results = provider.fetch(listOf(missing, film, third))
        assertEquals(listOf(listOf(missing, third)), requests)
        assertEquals(setOf(local, remote), results.toSet())
    }

    @Test fun backendFailurePreservesLocalResults() = runBlocking {
        val provider = ImdbRatingProvider(entries) { throw IOException("offline") }
        assertEquals(listOf(local), provider.fetch(listOf(film, missing)))
    }

    @Test fun backendCancellationPropagates() {
        val provider = ImdbRatingProvider(entries) { throw CancellationException() }
        assertThrows(CancellationException::class.java) {
            runBlocking { provider.fetch(listOf(film, missing)) }
        }
    }

    @Test fun nfoRescalesEachServiceIndependentlyAndPreservesUnknownVotes() = runBlocking {
        val xml = """
            <tvshow><title>Луна &amp; звёзды</title><originaltitle>Moon</originaltitle><year>2021</year>
              <uniqueid type="imdb">tt1234567</uniqueid><uniqueid type="kinopoisk">123</uniqueid>
              <uniqueid type="tmdb">456</uniqueid>
              <ratings>
                <rating name="imdb"><value>7.5</value><votes>4000000000</votes></rating>
                <rating name="kinopoisk" max="5"><value>4</value></rating>
                <rating name="themoviedb" max="100"><value>90</value><votes>0</votes></rating>
              </ratings>
            </tvshow>
        """
        val entry = parseNfo(xml.byteInputStream(), "show")
        val show = Title("show", "Луна & звёзды", "Moon", 2021, Kind.SERIES,
            mapOf(IMDB to "tt1234567", KINOPOISK to "123", TMDB to "456"))
        assertEquals(show, entry.first)
        val providers = listOf(ImdbRatingProvider(listOf(entry)), KinopoiskRatingProvider(listOf(entry)),
            TmdbRatingProvider(listOf(entry)))
        val results = providers.associate { it.source to it.fetch(listOf(show)).single() }
        assertEquals(mapOf(
            IMDB to Candidate(show, 7.5, 4_000_000_000L),
            KINOPOISK to Candidate(show, 8.0, null),
            TMDB to Candidate(show, 9.0, 0L)
        ), results)
    }

    @Test fun nfoRequiresValidServiceIdsAndScores() {
        val xml = """
            <movie><title>Moon</title><year>2009</year>
              <uniqueid type="imdb">invalid</uniqueid><uniqueid type="tmdb">17431</uniqueid>
              <ratings>
                <rating name="imdb"><value>8.1</value></rating>
                <rating name="tmdb"><value>11</value></rating>
                <rating name="kinopoisk"><value>7.0</value></rating>
              </ratings>
            </movie>
        """
        val (title, ratings) = parseNfo(xml.byteInputStream(), "moon")
        assertEquals(Kind.MOVIE, title.kind)
        assertEquals(mapOf(TMDB to "17431"), title.ids)
        assertTrue(ratings.isEmpty())
    }

    @Test fun nfoRejectsDoctype() {
        val xml = "<!DOCTYPE movie><movie><title>Moon</title><year>2009</year></movie>"
        assertThrows(SAXException::class.java) { parseNfo(xml.byteInputStream(), "moon") }
    }

    @Test fun imdbGzipImportSkipsUnrequestedMalformedAndDuplicateRows() {
        val data = gzip(
            "tconst\taverageRating\tnumVotes",
            "tt9999999\t8.8\t555",
            "tt1182345\t11.0\t1",
            "tt1182345\t7.8\t100",
            "tt1182345\t7.9\t101",
            "tt2543164\t8.0\t-1",
            "tt2543164\t\\N\t10",
            "tt2543164\t8.0\t4000000000"
        )
        assertEquals(listOf(local, Candidate(missing, 8.0, 4_000_000_000L)),
            readImdbRatings(data, listOf(film, missing)))
    }

    @Test fun imdbImportRequiresExpectedHeader() {
        assertThrows(IllegalArgumentException::class.java) {
            readImdbRatings(gzip("id\tscore\tvotes", "tt1182345\t7.8\t100"), listOf(film))
        }
    }

    private fun gzip(vararg rows: String) = ByteArrayOutputStream().apply {
        GZIPOutputStream(this).bufferedWriter().use { it.write(rows.joinToString("\n")) }
    }.toByteArray().inputStream()
}
