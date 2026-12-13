package com.cinebarmix.ratings

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val TTL_MS = 24 * 60 * 60 * 1000L
private data class Slot(val key: String, val source: Source)

class RatingEngine(
    private val store: RatingStore,
    providers: List<RatingProvider>,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val providers = providers.distinctBy { it.source }
    private val writes = AtomicLong()
    private val requests = mutableMapOf<Slot, Batch>()
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // A shared batch lives only while at least one collector needs its result.
    private class Batch(val slots: Set<Slot>, val result: Deferred<List<Rating>>) {
        var collectors = 0
    }

    fun observe(titles: List<Title>): Flow<List<RatedTitle>> = flow {
        val unique = titles.distinctBy { it.key }
        val version = writes.get()
        val cached = read(unique).associateBy { Slot(it.key, it.source) }.toMutableMap()
        fun snapshot() = titles.map { title ->
            val ratings = Source.values().mapNotNull { cached[Slot(title.key, it)] }
            RatedTitle(title, ratings.associateBy { it.source })
        }

        emit(snapshot())
        val time = now()
        val changes = coroutineScope {
            providers.mapNotNull { provider ->
                val stale = unique.filter {
                    cached[Slot(it.key, provider.source)]?.fresh(time) != true
                }
                if (stale.isEmpty()) null else async { refresh(provider, stale, version) }
            }.awaitAll().flatten()
        }
        if (changes.isNotEmpty()) {
            changes.forEach { cached[Slot(it.key, it.source)] = it }
            emit(snapshot())
        }
    }

    private suspend fun read(titles: List<Title>): List<Rating> {
        if (titles.isEmpty()) return emptyList()
        val catalog = titles.associateBy { it.key }
        val rows = attempt { store.read(catalog.keys.toList()) }.orEmpty()
        return rows.filter { row ->
            val title = catalog[row.key] ?: return@filter false
            val expected = title.ids[row.source]?.trim().orEmpty()
            row.externalId.isNotBlank() && (expected.isEmpty() || expected == row.externalId) &&
                valid(row.score, row.votes)
        }
    }

    private suspend fun refresh(
        provider: RatingProvider,
        stale: List<Title>,
        version: Long
    ): List<Rating> {
        val needed = stale.associateBy { Slot(it.key, provider.source) }
        val batches = synchronized(requests) {
            val shared = needed.keys.mapNotNullTo(mutableSetOf()) { requests[it] }
            val missing = needed.filterKeys { it !in requests }
            if (missing.isNotEmpty()) {
                val batch = Batch(missing.keys, workers.async(start = CoroutineStart.LAZY) {
                    fetch(provider, missing.values.toList(), version)
                })
                for (slot in batch.slots) requests[slot] = batch
                shared.add(batch)
            }
            shared.onEach { it.collectors++ }
        }
        try {
            return batches.map { it.result }.awaitAll().flatten().filter {
                Slot(it.key, it.source) in needed
            }
        } finally {
            synchronized(requests) {
                for (batch in batches) {
                    if (--batch.collectors == 0) {
                        for (slot in batch.slots) requests.remove(slot)
                        batch.result.cancel()
                    }
                }
            }
        }
    }

    private suspend fun fetch(
        provider: RatingProvider,
        titles: List<Title>,
        version: Long
    ): List<Rating> {
        // A different collector may have finished while our cached emission was suspended.
        val recent = if (version == writes.get()) emptyMap() else {
            val time = now()
            read(titles).filter { it.source == provider.source && it.fresh(time) }.associateBy { it.key }
        }
        val remaining = titles.filterNot { it.key in recent }
        if (remaining.isEmpty()) return recent.values.toList()
        val candidates = attempt { provider.fetch(remaining) }.orEmpty()
        currentCoroutineContext().ensureActive()
        val ratings = match(remaining, candidates, provider.source, now())
        if (ratings.isNotEmpty()) {
            attempt {
                store.save(ratings)
                writes.incrementAndGet()
            }
        }
        return recent.values + ratings
    }
}

private suspend inline fun <T> attempt(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    currentCoroutineContext().ensureActive()
    null
}

private fun Rating.fresh(time: Long) = time - updatedAt in 0L until TTL_MS

private fun valid(score: Double, votes: Long?) =
    score in 0.0..10.0 && (votes == null || votes >= 0)

private val separators = Regex("""[^\p{L}\p{M}\p{N}]+""")
internal fun normalizedTitle(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(separators, " ").trim()

private data class Alias(val name: String, val year: Int, val kind: Kind)

private fun Title.aliases() = listOfNotNull(name, original)
    .map(::normalizedTitle).filter { it.isNotEmpty() }.map { Alias(it, year, kind) }

private fun Title.identifiers() = ids.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }

private fun match(
    titles: List<Title>,
    candidates: List<Candidate>,
    source: Source,
    time: Long
): List<Rating> {
    if (candidates.isEmpty()) return emptyList()
    val byId = mutableMapOf<Pair<Source, String>, MutableSet<Title>>()
    val byName = mutableMapOf<Alias, MutableSet<Title>>()
    for (title in titles) {
        for (id in title.identifiers().toList()) byId.getOrPut(id) { mutableSetOf() }.add(title)
        for (alias in title.aliases()) byName.getOrPut(alias) { mutableSetOf() }.add(title)
    }

    val exact = mutableMapOf<String, MutableList<Rating>>()
    val fallback = mutableMapOf<String, MutableList<Rating>>()
    for (candidate in candidates) {
        if (!valid(candidate.score, candidate.votes)) continue
        val ids = candidate.title.identifiers()
        val externalId = ids[source] ?: continue
        val direct = ids.toList().flatMapTo(mutableSetOf()) { byId[it].orEmpty() }
        val matches = if (direct.isNotEmpty()) direct else {
            candidate.title.aliases().flatMapTo(mutableSetOf()) { byName[it].orEmpty() }
        }
        val title = matches.singleOrNull { title ->
            title.kind == candidate.title.kind &&
                title.identifiers().none { (src, id) -> src in ids && ids[src] != id }
        } ?: continue
        val rating = Rating(title.key, source, externalId, candidate.score, candidate.votes, time, candidate.asOf)
        val target = if (direct.isEmpty()) fallback else exact
        target.getOrPut(title.key) { mutableListOf() }.add(rating)
    }
    return titles.mapNotNull { (exact[it.key] ?: fallback[it.key])?.singleOrNull() }
}

fun selectTitles(items: List<RatedTitle>, filters: Filters): List<RatedTitle> {
    val selected = items.filter { item ->
        filters.minimums.all { (source, minimum) ->
            item.ratings[source]?.let { it.score >= minimum } == true
        }
    }
    val source = filters.sortBy ?: return selected
    return if (filters.byVotes) selected.sortedByDescending { it.ratings[source]?.votes }
    else selected.sortedByDescending { it.ratings[source]?.score }
}

fun bestKinopoisk(items: List<RatedTitle>): List<RatedTitle> =
    items.filter { it.title.kind == Kind.MOVIE && Source.KINOPOISK in it.ratings }
        .sortedByDescending { it.ratings[Source.KINOPOISK]?.score }

fun imdbTop250(items: List<RatedTitle>, orderedIds: List<String>): List<RatedTitle> {
    val movies = items.filter { it.title.kind == Kind.MOVIE }.groupBy {
        it.title.ids[Source.IMDB] ?: it.ratings[Source.IMDB]?.externalId
    }
    return orderedIds.take(250).distinct().filter { it.isNotBlank() }
        .mapNotNull { movies[it]?.firstOrNull() }
}
