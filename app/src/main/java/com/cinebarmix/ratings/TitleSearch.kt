package com.cinebarmix.ratings

import java.text.Normalizer

private val marks = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
private const val EN = "`qwertyuiop[]asdfghjkl;'zxcvbnm,."
private const val RU = "ёйцукенгшщзхъфывапролджэячсмитьбю"
private val swap = (EN.zip(RU) + RU.zip(EN)).toMap()
private val latin = ('а'..'я').zip(
    "a b v g d e zh z i y k l m n o p r s t u f kh ts ch sh sch - y - e yu ya".split(' ')
).toMap() + mapOf('ъ' to "", 'ь' to "")

private fun variants(raw: String): List<String> {
    // NFKD splits й into и + breve. Preserve it for transliteration, but keep
    // accepting и and the older Latin spelling for keyboards without й.
    val text = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFKD)
        .replace("и\u0306", "й").replace(marks, "").replace(separators, " ").trim()
    if (text.isEmpty()) return emptyList()
    if (text.none { it in 'а'..'я' }) return listOf(text)
    return buildSet<String> {
        fun addSpelling(value: String) {
            add(value)
            val transliteration = buildString {
                for (c in value) {
                    val letters = latin[c]
                    if (letters == null) append(c) else append(letters)
                }
            }.replace(separators, " ").trim()
            if (transliteration.isNotEmpty()) add(transliteration)
        }
        addSpelling(text)
        if ('й' in text) addSpelling(text.replace('й', 'и'))
    }.toList()
}

internal fun Title.genre() = when (key) {
    "Q1173161" -> "Фантастика"
    "Q825197", "Q282456", "Q925587" -> "Анимация"
    else -> when (kind) { Kind.MOVIE -> "Фильм"; Kind.SERIES -> "Сериал"; Kind.VIDEO -> "Видео" }
}

// Operate only on the already filtered collection. Equal scores retain its sort order.
internal fun searchTitles(items: List<RatedTitle>, query: String): List<RatedTitle> {
    if (query.isBlank()) return items
    val raw = query.take(160).lowercase()
    val direct = variants(raw)
    if (direct.isEmpty()) return emptyList()
    val switched = buildString { for (c in raw) append(swap[c] ?: c) }
    val queries = (direct + variants(switched)).distinct().associateWith { it.split(' ') }
    val labels = mutableMapOf<String, List<String>>()
    return items.mapNotNull { item ->
        val title = item.title
        val names = listOfNotNull(title.name, title.original).flatMap(::variants).distinct()
        val year = title.year.takeIf { it > 0 }?.toString()
        val best = names.maxOfOrNull { name ->
            val tokens = name.split(' ') + listOfNotNull(year)
            queries.maxOf { (q, words) -> score(name, tokens, q, words) }
        } ?: 0.0
        if (best > 0) return@mapNotNull item to best
        // Prototype smartScore fallback. Numeric tokens must still match in full.
        val type = when (title.kind) { Kind.MOVIE -> "Фильмы"; Kind.SERIES -> "Сериалы"; Kind.VIDEO -> "Видео" }
        val label = "${title.genre()} $type " + title.genres().joinToString(" ")
        val meta = labels.getOrPut(label) { variants(label) }
        val matches = queries.values.any { words ->
            // Match type and genre with either title, keeping aliases separate.
            names.any { name ->
                words.all { word ->
                    if (word.any(Char::isDigit)) word == year || word in name.split(' ')
                    else word in name || meta.any { word in it }
                }
            }
        }
        if (matches) item to 120.0 else null
    }.sortedByDescending { it.second }.map { it.first }
}

private fun score(name: String, tokens: List<String>, query: String, words: List<String>): Double {
    if (name == query) return 1000.0
    if (query.none(Char::isDigit)) {
        if (name.startsWith(query)) return 850.0
        if (query in name) return 700.0
    }
    var total = 0
    for (word in words) {
        val numeric = word.any(Char::isDigit)
        total += when {
            word in tokens -> 100
            numeric -> return 0.0
            tokens.any { it.startsWith(word) } -> 80
            word.length in 4..40 && tokens.any { closeWord(word, it) } -> 45
            else -> return 0.0
        }
    }
    return 350.0 + total.toDouble() / words.size
}

// Bounded optimal string alignment distance, including adjacent transpositions.
private fun closeWord(word: String, token: String): Boolean {
    val limit = if (word.length >= 7) 2 else 1
    if (token.length < 3 || kotlin.math.abs(word.length - token.length) > limit) return false
    val rows = Array(3) { IntArray(token.length + 1) { it } }
    for (i in 1..word.length) {
        val row = rows[i % 3]
        val prev = rows[(i + 2) % 3]
        row[0] = i
        for (j in 1..token.length) {
            val cost = if (word[i - 1] == token[j - 1]) 0 else 1
            row[j] = minOf(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + cost)
            if (i > 1 && j > 1 && word[i - 1] == token[j - 2] && word[i - 2] == token[j - 1]) {
                row[j] = minOf(row[j], rows[(i + 1) % 3][j - 2] + 1)
            }
        }
    }
    return rows[word.length % 3][token.length] <= limit
}
