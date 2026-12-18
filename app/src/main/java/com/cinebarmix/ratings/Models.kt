package com.cinebarmix.ratings

enum class Source { KINOPOISK, IMDB, TMDB }
enum class Kind { MOVIE, SERIES, VIDEO }

data class Title(
    val key: String,
    val name: String,
    val original: String?,
    val year: Int,
    val kind: Kind,
    val ids: Map<Source, String> = emptyMap(),
    val posterUrl: String? = null,
    val description: String = "",
    val backdropUrl: String? = null,
    val credit: String = "",
    val catalogProvider: String? = null,
    val categories: List<String> = emptyList()
)

data class Candidate(val title: Title, val score: Double, val votes: Long?, val asOf: String? = null)
data class Rating(
    val key: String, val source: Source, val externalId: String,
    val score: Double, val votes: Long?, val updatedAt: Long, val asOf: String? = null
)

interface RatingProvider {
    val source: Source
    suspend fun fetch(titles: List<Title>): List<Candidate>
}

data class RatedTitle(val title: Title, val ratings: Map<Source, Rating>)
data class Filters(
    val minimums: Map<Source, Double> = emptyMap(),
    val sortBy: Source? = null,
    val byVotes: Boolean = false
)

interface RatingStore {
    suspend fun read(keys: List<String>): List<Rating>
    suspend fun save(ratings: List<Rating>)
}
