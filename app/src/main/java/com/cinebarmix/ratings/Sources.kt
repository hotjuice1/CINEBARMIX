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

private const val SUNFLOWER_CREDIT = "Big Buck Bunny © 2008 Blender Foundation · " +
    "Sunflower © 2013 Janus B. Kristensen · https://bbb3d.renderfarming.net/ · " +
    "CC BY 3.0 https://creativecommons.org/licenses/by/3.0/"

private val bunnyIds = mapOf(
    Source.IMDB to "tt1254207", Source.KINOPOISK to "420145", Source.TMDB to "10378"
)

private fun Title.isBigBuckBunny() = key == "Q282456" && kind == Kind.MOVIE && year == 2008 &&
    ids.all { (source, id) -> id.trim() == bunnyIds[source] }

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

private object KodiDemoFiles : ProviderAdapter {
    override fun supports(title: Title) = title.isBigBuckBunny()
    override suspend fun resolvePlayback(title: Title) = if (supports(title)) sunflower else emptyList()
}

class SmartSourceEngine(
    private val providers: List<ProviderAdapter> = listOf(KodiDemoFiles),
    private val maxHeight: Int = Int.MAX_VALUE
) {
    fun supports(title: Title): Boolean = title.isBigBuckBunny() &&
        sunflower.any { it.height <= maxHeight } && providers.any { it.supports(title) }

    /** Return approved alternatives in playback order. The player handles actual network failures. */
    suspend fun resolve(title: Title): List<VideoSource> = coroutineScope {
        if (!title.isBigBuckBunny()) return@coroutineScope emptyList()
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
            .filter { it in sunflower && it.height <= maxHeight }
            .distinctBy { it.url }
            .sortedByDescending { it.height }
    }
}
