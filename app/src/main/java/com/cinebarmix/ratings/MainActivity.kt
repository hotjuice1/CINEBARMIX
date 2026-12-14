package com.cinebarmix.ratings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

// Verified mappings, not ratings. Use the series namespace for TMDB TV IDs.
internal val catalog = listOf(
    Title("Q282456", "Большой Бак", "Big Buck Bunny", 2008, Kind.MOVIE,
        mapOf(Source.IMDB to "tt1254207", Source.KINOPOISK to "420145", Source.TMDB to "10378"),
        "https://commons.wikimedia.org/wiki/Special:FilePath/Big_buck_bunny_poster_big.jpg?width=400"),
    Title("Q3500392", "Приключения Электроника", "The Adventures of the Elektronic", 1979, Kind.SERIES,
        mapOf(Source.IMDB to "tt0078673", Source.KINOPOISK to "77284", Source.TMDB to "65518")),
    Title("Q172241", "Побег из Шоушенка", "The Shawshank Redemption", 1994, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0111161")),
    Title("Q25188", "Начало", "Inception", 2010, Kind.MOVIE, mapOf(Source.IMDB to "tt1375666")),
    Title("Q163872", "Тёмный рыцарь", "The Dark Knight", 2008, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0468569")),
    Title("Q777739", "Иван Васильевич меняет профессию", null, 1973, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0070233", Source.KINOPOISK to "42664", Source.TMDB to "20803")),
    Title("Q1999930", "Бриллиантовая рука", null, 1968, Kind.MOVIE,
        mapOf(Source.IMDB to "tt0062759", Source.KINOPOISK to "46225", Source.TMDB to "20873"))
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fallback for missing catalog ratings. Playback does not depend on this feed.
        val data = Wikidata()
        val sources = SmartSourceEngine()
        val engine = RatingEngine(RoomStore.create(this), listOf(
            KinopoiskRatingProvider(backend = data.backend(Source.KINOPOISK)),
            ImdbRatingProvider(backend = data.backend(Source.IMDB)),
            TmdbRatingProvider(backend = data.backend(Source.TMDB))
        ))
        val updates = flow {
            while (true) {
                emitAll(engine.observe(catalog))
                delay(60 * 60 * 1000L)
            }
        }
        val initial = catalog.map { RatedTitle(it, emptyMap()) }
        setContent {
            val items by updates.collectAsStateWithLifecycle(initialValue = initial)
            RatingScreen(items, orderedIds = emptyList(), supports = sources::supports) { title ->
                if (sources.supports(title)) {
                    startActivity(Intent(this, PlayerActivity::class.java).putExtra("titleKey", title.key))
                }
            }
        }
    }
}
