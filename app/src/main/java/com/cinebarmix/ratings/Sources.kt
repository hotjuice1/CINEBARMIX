package com.cinebarmix.ratings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class VideoSource(val url: String, val height: Int, val attribution: String)

interface ProviderAdapter {
    /** A local catalog check. Opening the details screen must not start a stream. */
    fun supports(title: Title): Boolean
    suspend fun resolvePlayback(title: Title): List<VideoSource>
}

internal const val SUNFLOWER_CREDIT = "Big Buck Bunny © 2008 Blender Foundation | www.bigbuckbunny.org · " +
    "Sunflower © 2013 Janus B. Kristensen · https://bbb3d.renderfarming.net/ · " +
    "CC BY 3.0 https://creativecommons.org/licenses/by/3.0/"

internal const val MANGO_CREDIT = "Tears of Steel (CC) Blender Foundation | mango.blender.org · " +
    "CC BY 3.0 https://creativecommons.org/licenses/by/3.0/"
internal const val ORANGE_CREDIT = "Elephants Dream © 2006 Blender Foundation / " +
    "Netherlands Media Art Institute / www.elephantsdream.org · CC BY 2.5 https://creativecommons.org/licenses/by/2.5/"

// Approval is specific to the film, exact URL, edition, resolution and credit.
private val sunflower = listOf(
    VideoSource(
        "https://ftp.fau.de/xbmc/demo-files/BBB/bbb_sunflower_2160p_30fps_normal.mp4",
        2160, SUNFLOWER_CREDIT
    ),
    VideoSource(
        "https://ftp.fau.de/xbmc/demo-files/BBB/bbb_sunflower_1080p_30fps_normal.mp4",
        1080, SUNFLOWER_CREDIT
    ),
    VideoSource(
        "https://mirrors.xmission.com/kodi/demo-files/BBB/bbb_sunflower_1080p_30fps_normal.mp4",
        1080, SUNFLOWER_CREDIT
    )
)

internal const val DURIAN_CREDIT = "© copyright Blender Foundation | durian.blender.org | www.sintel.org · " +
    "CC BY 3.0 https://creativecommons.org/licenses/by/3.0/ · Wikimedia Commons · VP9 и фон WebP — перекодированные копии"
private const val COMMONS = "https://upload.wikimedia.org/wikipedia/commons/"
private val sintel = listOf(
    VideoSource(COMMONS + "f/f1/Sintel_movie_4K.webm", 1744, DURIAN_CREDIT),
    VideoSource(COMMONS + "transcoded/f/f1/Sintel_movie_4K.webm/Sintel_movie_4K.webm.1080p.vp9.webm",
        818, DURIAN_CREDIT)
)

private val tears = listOf(
    VideoSource(COMMONS + "c/cb/Tears_of_Steel_1080p.webm", 800, MANGO_CREDIT),
    VideoSource(
        "https://download.blender.org/demo/movies/ToS/tears_of_steel_720p.mov", 534, MANGO_CREDIT
))
private val elephants = listOf(VideoSource(
    "https://download.blender.org/ED/elephantsdream-1024-h264-st-aac.mov", 576, ORANGE_CREDIT
))

// Keep the identity check independent of the display catalog, including missing external IDs.
private fun Title.approvedSources(): List<VideoSource> {
    if (kind != Kind.MOVIE) return emptyList()
    fun matches(expectedYear: Int, imdb: String, kinopoisk: String, tmdb: String) =
        year == expectedYear && ids.all { (source, id) ->
            id.trim() == when (source) {
                Source.IMDB -> imdb
                Source.KINOPOISK -> kinopoisk
                Source.TMDB -> tmdb
            }
        }
    return when {
        key == "Q282456" && matches(2008, "tt1254207", "420145", "10378") -> sunflower
        key == "Q1173161" && matches(2012, "tt2285752", "694072", "133701") -> tears
        key == "Q925587" && matches(2010, "tt1727587", "566766", "45745") -> sintel
        key == "Q825197" && matches(2006, "tt0807840", "313444", "9761") -> elephants
        else -> emptyList()
    }
}

private object BlenderOpenFilms : ProviderAdapter {
    override fun supports(title: Title) = title.approvedSources().isNotEmpty()
    override suspend fun resolvePlayback(title: Title) = title.approvedSources()
}

data class WebmSupport(val wideVp8: Boolean, val hdVp9: Boolean, val hdVp8: Boolean)

data class AvcSupport(val hardwareUhd: Boolean?, val fullHd: Boolean?)

class SmartSourceEngine(
    private val providers: List<ProviderAdapter> = listOf(BlenderOpenFilms),
    private val maxHeight: Int = Int.MAX_VALUE,
    private val capabilities: AvcSupport? = null,
    private val only4k: Boolean = false,
    private val webm: WebmSupport? = null
) {
    // Catalog queries without a decoder probe describe availability only.
    private fun eligible(source: VideoSource): Boolean {
        if (source.height > maxHeight || (only4k && source.height != 2160)) return false
        // The large VP8 stream is wider than UHD. AVC probe results cannot qualify it.
        if (source in sintel || source == tears.first()) {
            val video = webm ?: return capabilities == null
            return when (source) {
                sintel.first() -> video.wideVp8
                sintel.last() -> video.hdVp9
                else -> video.hdVp8
            }
        }
        val support = capabilities ?: return true
        return when (source.height) {
            2160 -> support.hardwareUhd == true
            1080 -> support.fullHd != false
            else -> true // A failed 1080p High probe does not rule out smaller AVC Main streams.
        }
    }

    fun supports(title: Title): Boolean =
        title.approvedSources().any(::eligible) && providers.any { it.supports(title) }

    /** Return approved alternatives in playback order. The player handles actual network failures. */
    suspend fun resolve(title: Title): List<VideoSource> = coroutineScope {
        val approved = title.approvedSources()
        if (approved.isEmpty()) return@coroutineScope emptyList()
        providers.map { provider ->
            async {
                try {
                    if (provider.supports(title)) provider.resolvePlayback(title) else emptyList()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    emptyList()
                }
            }
        }.awaitAll().flatten()
            .filter { it in approved && eligible(it) }
            .distinctBy { it.url }
            .sortedByDescending { it.height }
    }
}


// The UI passes only the index in this title's local allowlist. Resolve again
// with actual decoder capabilities before applying the preference.
internal fun Title.sourceLabels(): List<String> = approvedSources().map {
    when (it) {
        sintel.first() -> "4096×1744 · VP8"
        sintel.last() -> "1920×818 · VP9"
        tears.first() -> "1920×800 · VP8"
        tears.last() -> "1280×534 · AVC"
        else -> "${it.height}p · ${java.net.URI(it.url).host}"
    }
}

// Keep the original allowlist indices when filtering the source picker.
internal fun Title.sourceOptions(only4k: Boolean): List<IndexedValue<String>> {
    val approved = approvedSources()
    return sourceLabels().withIndex().filter { !only4k || approved[it.index].height == 2160 }
}

internal fun Title.prioritize(eligible: List<VideoSource>, choice: Int): List<VideoSource> {
    val approved = approvedSources()
    val safe = eligible.filter { it in approved }.distinctBy { it.url }
    val preferred = approved.getOrNull(choice)?.takeIf { it in safe } ?: return safe
    return listOf(preferred) + safe.filterNot { it == preferred }
}
