package com.cinebarmix.ratings

import com.google.gson.Gson

// Store normalized metadata only. Never persist a stream URL, token or full API response.
internal object OnlineLibrary {
    private val gson = Gson()
    val feeds = listOf(aniFeed) + rtFeeds

    fun encode(cards: List<OnlineCard>): String = gson.toJson(cards)

    fun decode(value: String?): List<OnlineCard> {
        if (value.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson(value, Array<OnlineCard>::class.java).filter { card ->
                (card.slug == rtSearch.slug || feeds.any { it.slug == card.slug }) && card.name.isNotBlank() && card.genres.none { it.isBlank() } &&
                    if (card.anime || card.seriesUrl != null) card.id.toLongOrNull()?.let { it > 0 } == true
                    else card.id.matches(Regex("[a-fA-F0-9]{32}"))
            }
        } catch (_: RuntimeException) { emptyList() }
    }

    fun saveEpisodes(entries: List<Episode>): String = gson.toJson(entries)

    // A cached list belongs only to its active bookmark. No playback locations are stored.
    fun markedEpisodes(value: String?, bookmark: String?): List<Episode> {
        if (bookmark == null || value.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson(value, Array<Episode>::class.java).filter {
                it.key.isNotBlank() && it.label.isNotBlank() && it.details.length <= 256
            }.distinctBy { it.key }.takeIf { list -> list.any { it.key == bookmark } }.orEmpty()
        } catch (_: RuntimeException) { emptyList() }
    }

    fun markedCards(store: Map<String, *>): Map<String, OnlineCard> = buildMap {
        for ((key, value) in store) {
            if (!key.startsWith("card/") || value !is String) continue
            val mark = key.removePrefix("card/")
            if (store[mark] !is String) continue
            val card = decode(value).singleOrNull() ?: continue
            if (mark == card.markKey) put(card.key, card)
        }
    }

    // Favorites and Later retain their own copy when a release leaves the latest feed.
    fun pinned(vararg stores: Map<String, *>): Map<String, OnlineCard> = buildMap {
        for (store in stores) for ((key, value) in store) {
            if (value !is String) continue
            val card = decode(value).singleOrNull() ?: continue
            if (card.key == key) put(key, card)
        }
    }

    fun merge(cached: Map<String, List<OnlineCard>>, pinned: Map<String, OnlineCard>): Map<String, OnlineCard> =
        buildMap {
            for (feed in feeds) for (card in cached[feed.slug].orEmpty()) putIfAbsent(card.key, card)
            for ((key, card) in pinned) putIfAbsent(key, card)
        }
}
