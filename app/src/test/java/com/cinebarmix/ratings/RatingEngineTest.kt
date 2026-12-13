package com.cinebarmix.ratings

import com.cinebarmix.ratings.Source.IMDB
import com.cinebarmix.ratings.Source.TMDB
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingEngineTest {
    private val day = 86_400_000L
    private val film = Title("local", "Луна 2112", "Moon", 2009, Kind.MOVIE, mapOf(TMDB to "17431"))
    private val remote = film.copy(key = "foreign", ids = mapOf(IMDB to "tt1182345"))
    private val result = Candidate(remote, 7.8, 100L)
    private val expected = Rating(film.key, IMDB, "tt1182345", 7.8, 100L, day)
    private val store = MemoryStore()

    private class MemoryStore : RatingStore {
        val rows = ConcurrentHashMap<Pair<String, Source>, Rating>()
        override suspend fun read(keys: List<String>) = rows.values.filter { it.key in keys }
        override suspend fun save(ratings: List<Rating>) {
            ratings.forEach { rows[it.key to it.source] = it }
        }
    }

    private fun provider(service: Source = IMDB, load: suspend (List<Title>) -> List<Candidate>) =
        object : RatingProvider {
            override val source = service
            override suspend fun fetch(titles: List<Title>) = load(titles)
        }

    private suspend fun match(vararg candidates: Candidate, title: Title = film): Map<Source, Rating> {
        val engine = RatingEngine(store, listOf(provider { candidates.toList() })) { day }
        return engine.observe(listOf(title)).last().single().ratings
    }

    @Test fun sharedIdBeatsNameMatchEvenWhenTitleAndYearChanged() = runBlocking {
        val exact = remote.copy(name = "Different", original = null, year = 2010, ids = remote.ids + film.ids)
        val fallback = remote.copy(ids = mapOf(IMDB to "tt9999999"))
        val ratings = match(Candidate(fallback, 9.0, 20L), result.copy(title = exact))
        assertEquals(mapOf(IMDB to expected), ratings)
    }

    @Test fun fallbackNormalizesOriginalAndLocalizedNames() = runBlocking {
        for (name in listOf("  MOON! ", "ЛУНА—2112")) {
            store.rows.clear()
            assertEquals(mapOf(IMDB to expected), match(result.copy(title = remote.copy(name = name, original = null))))
        }
    }

    @Test fun fallbackRejectsWrongYearOrKindAndConflictingIds() = runBlocking {
        val wrong = listOf(remote.copy(year = 2010), remote.copy(kind = Kind.SERIES),
            remote.copy(ids = remote.ids + (TMDB to "9")), remote.copy(ids = film.ids))
        wrong.forEach { assertTrue(match(result.copy(title = it)).isEmpty()) }
        val conflicting = remote.copy(ids = remote.ids + (TMDB to "9"))
        assertTrue(match(result.copy(title = conflicting), title = film.copy(ids = film.ids + remote.ids)).isEmpty())
        assertTrue(store.rows.isEmpty())
    }

    @Test fun ambiguousFallbackIsRejectedInBothDirections() = runBlocking {
        val duplicate = remote.copy(ids = mapOf(IMDB to "tt9999999"))
        assertTrue(match(result, result.copy(title = duplicate)).isEmpty())
        val engine = RatingEngine(store, listOf(provider { listOf(result) }))
        val titles = listOf(film, film.copy(key = "copy"))
        assertTrue(engine.observe(titles).last().all { it.ratings.isEmpty() })
    }

    @Test fun invalidRatingsNeverReachCatalogOrStore() = runBlocking {
        listOf(result.copy(score = -0.1), result.copy(score = 10.1), result.copy(score = Double.NaN),
            result.copy(votes = -1)).forEach { assertTrue(match(it).isEmpty()) }
        assertTrue(store.rows.isEmpty())
    }

    @Test fun cacheRefreshesAtExactly24HoursAndEmitsCachedValuesFirst() = runBlocking {
        val old = expected.copy(score = 7.0, updatedAt = 0)
        store.save(listOf(old))
        var now = day - 1
        var calls = 0
        val engine = RatingEngine(store, listOf(provider { calls++; listOf(result) })) { now }
        suspend fun snapshots() = engine.observe(listOf(film)).toList().map { it.single().ratings[IMDB] }
        assertEquals(listOf(old), snapshots())
        assertEquals(0, calls)
        now = day
        assertEquals(listOf(old, expected), snapshots())
        assertEquals(listOf(expected), snapshots())
        assertEquals(1, calls)
    }

    @Test fun outageKeepsStaleWhileAnotherProviderRefreshes() = runBlocking {
        val old = expected.copy(updatedAt = 0)
        store.save(listOf(old))
        val providers = listOf(provider { throw IOException("offline") }, provider(TMDB) { listOf(Candidate(film, 8.1, null)) })
        val final = RatingEngine(store, providers) { day }.observe(listOf(film)).last().single()
        assertEquals(mapOf(IMDB to old, TMDB to Rating(film.key, TMDB, "17431", 8.1, null, day)), final.ratings)
        assertEquals(old, store.rows[film.key to IMDB])
    }

    @Test fun emptyResponseDoesNotCacheZeroOrBlockRetry() = runBlocking {
        var calls = 0
        val engine = RatingEngine(store, listOf(provider { if (++calls == 1) emptyList() else listOf(result) })) { day }
        assertTrue(engine.observe(listOf(film)).last().single().ratings.isEmpty())
        assertTrue(store.rows.isEmpty())
        assertEquals(expected, engine.observe(listOf(film)).last().single().ratings[IMDB])
    }

    @Test fun oneBatchPerSourceSkipsFreshKeysAndPreservesCatalogOrder() = runBlocking {
        val second = remote.copy(key = "second", ids = mapOf(IMDB to "tt1000000"))
        val third = remote.copy(key = "third", ids = mapOf(IMDB to "tt2000000"))
        store.save(listOf(expected))
        val batches = mutableListOf<List<Title>>()
        val service = provider { titles ->
            batches.add(titles)
            titles.map { Candidate(it, 8.0, null) }
        }
        val titles = listOf(second, film, third, second)
        val final = RatingEngine(store, listOf(service)) { day }.observe(titles).last()
        assertEquals(listOf(listOf(second, third)), batches)
        assertEquals(titles, final.map { it.title })
        assertEquals(listOf("tt1000000", "tt1182345", "tt2000000", "tt1000000"),
            final.map { it.ratings[IMDB]?.externalId })
    }

    @Test fun overlappingCollectorsShareWorkEvenWhenFirstIsCancelled() = runBlocking {
        withTimeout(5_000) {
            val started = CompletableDeferred<Unit>()
            val joined = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val second = remote.copy(key = "second", ids = mapOf(IMDB to "tt1000000"))
            val batches = CopyOnWriteArrayList<List<Title>>()
            val service = provider { titles ->
                batches.add(titles)
                if (second in titles) joined.complete(Unit) else started.complete(Unit)
                release.await()
                titles.map { Candidate(it, 8.0, null) }
            }
            val engine = RatingEngine(store, listOf(service))
            val first = async { engine.observe(listOf(remote)).last() }
            started.await()
            val both = async { engine.observe(listOf(remote, second)).last() }
            joined.await()
            first.cancelAndJoin()
            release.complete(Unit)
            assertEquals(listOf("tt1182345", "tt1000000"), both.await().map { it.ratings[IMDB]?.externalId })
            assertEquals(listOf(listOf(remote), listOf(second)), batches)
        }
    }
}
