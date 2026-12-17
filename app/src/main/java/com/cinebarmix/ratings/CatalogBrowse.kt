package com.cinebarmix.ratings

import java.text.Collator
import java.util.Locale

internal enum class CatalogOrder { DEFAULT, NEWEST, OLDEST, NAME, POPULAR, RATING }
internal enum class Format(val label: String) {
    ALL("Любой"), MOVIE("Фильмы"), SERIES("Сериалы"), CARTOON("Мультфильмы"), ANIME("Аниме")
}

internal data class CatalogOptions(
    val from: Int? = null, val to: Int? = null,
    val order: CatalogOrder = CatalogOrder.DEFAULT,
    val format: Format = Format.ALL, val genre: String? = null,
    val available: Boolean = false, val later: Boolean = false,
    val provider: String? = null, val minimum: Int? = null
) {
    fun normalized() = if (from != null && to != null && from > to) copy(from = to, to = from) else this

    fun caption(extra: Boolean): String {
        val n = listOf(from != null, to != null, order != CatalogOrder.DEFAULT, format != Format.ALL,
            available, later, provider != null, minimum != null, extra).count { it }
        return if (n == 0) genre ?: "Фильтры" else "Фильтры · " + (n + if (genre == null) 0 else 1)
    }

    fun matches(title: Title, saved: Set<String>, supports: (Title) -> Boolean): Boolean {
        if (from != null && title.year < from || to != null && title.year !in 1..to) return false
        if (available && !supports(title) || later && title.key !in saved) return false
        if (provider != null && title.sourceOptions(false).none { (_, label) ->
            when (provider) {
                "RUTUBE" -> label.contains("rutube", true)
                "AniLiberty" -> label.contains("aniliberty", true)
                else -> !label.contains("rutube", true) && !label.contains("aniliberty", true)
            }
        }) return false
        if (genre != null && genre !in title.genres()) return false
        return when (format) {
            Format.ALL -> true
            Format.MOVIE -> title.kind == Kind.MOVIE
            Format.SERIES -> title.kind == Kind.SERIES
            Format.ANIME -> "Аниме" in title.genres()
            Format.CARTOON -> "Анимация" in title.genres()
        }
    }
}

internal fun Title.genres() = when (key) {
    "Q282456" -> listOf("Анимация", "Комедия")
    "Q825197" -> listOf("Анимация", "Фантастика")
    "Q925587" -> listOf("Анимация", "Фэнтези")
    "Q1173161" -> listOf("Фантастика")
    "Q3500392" -> listOf("Приключения", "Фантастика")
    "Q172241" -> listOf("Драма", "Криминал")
    "Q25188" -> listOf("Фантастика", "Триллер")
    "Q163872" -> listOf("Боевик", "Криминал")
    "Q777739" -> listOf("Комедия", "Фантастика")
    "Q1999930" -> listOf("Комедия", "Приключения")
    else -> emptyList()
}

internal fun orderCatalog(items: List<RatedTitle>, order: CatalogOrder): List<RatedTitle> = when (order) {
    CatalogOrder.RATING -> items.sortedByDescending { it.catalogScore() }
    CatalogOrder.DEFAULT -> items
    CatalogOrder.NEWEST -> items.sortedByDescending { it.title.year }
    CatalogOrder.OLDEST -> items.sortedBy { it.title.year.takeIf { y -> y > 0 } ?: Int.MAX_VALUE }
    CatalogOrder.NAME -> {
        val ru = Collator.getInstance(Locale("ru"))
        items.sortedWith { a,b -> ru.compare(a.title.name, b.title.name) }
    }
    // Never sum votes across providers. Missing counts remain last.
    CatalogOrder.POPULAR -> items.sortedWith(compareByDescending<RatedTitle> { item ->
        item.ratings.values.mapNotNull { it.votes }.maxOrNull()
    }.thenByDescending { it.title.year })
}

internal fun relatedTitles(title: Title, pool: List<Title>): List<Title> {
    val genres = title.genres().toSet()
    return pool.filter { it.key != title.key }
        .map { it to it.genres().count(genres::contains) }
        .filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<Title, Int>> { it.second }
            .thenBy { kotlin.math.abs(it.first.year - title.year) })
        .take(5).map { it.first }
}


internal fun RatedTitle.catalogScore() = ratings.values.map { it.score }.takeIf { it.isNotEmpty() }?.average()
