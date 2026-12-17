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
        val supports: (Title) -> Boolean = sources::supports
        setContent {
            val items by updates.collectAsStateWithLifecycle(initialValue = initial)
            RatingScreen(items, orderedIds = emptyList(), supports = supports, onReload = ::recreate) { title, restart, source ->
                if (sources.supports(title)) {
                    startActivity(Intent(this, PlayerActivity::class.java).putExtra("titleKey", title.key)
                        .putExtra("startOver", restart).putExtra("sourceIndex", source)
                        .putExtra("only4k", getSharedPreferences("settings", 0)
                            .getBoolean("only4k", false)))
                }
            }
        }
    }
}
