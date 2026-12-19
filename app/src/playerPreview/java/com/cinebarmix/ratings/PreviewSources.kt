package com.cinebarmix.ratings

import com.google.gson.JsonObject
import java.net.URI

internal data class Stream(val height: Int, val url: String)

internal data class PlayableEpisode(val key: String, val title: String, val streams: List<Stream>) {
    fun qualityIndex(height: Int) = streams.indexOfFirst { it.height <= height }.takeIf { it >= 0 } ?: streams.lastIndex
}

internal object PreviewSources {
    private val analytics = setOf("mc.yandex.ru", "mc.yandex.com", "googletagmanager.com", "google-analytics.com")

    fun isAnalyticsHost(host: String): Boolean {
        val domain = host.lowercase().trimEnd('.')
        return analytics.any { domain == it || domain.endsWith(".$it") }
    }

    fun embed(id: String): String? =
        if (id.matches(Regex("[a-fA-F0-9]{32}")))
            "https://rutube.ru/play/embed/$id/?autoplay=1&getPlayOptions=duration"
        else null

    fun videos(ids: List<String>, labels: List<String>, current: String): List<Pair<String, String>> {
        if (ids.size != labels.size) return emptyList()
        return ids.zip(labels).filter { (id, label) -> embed(id) != null && label.isNotBlank() }
            .distinctBy { it.first }.takeIf { list -> list.any { it.first == current } }.orEmpty()
    }

    fun playlist(json: String, release: String): List<PlayableEpisode> =
        OnlineCatalog.animeEpisodes(json, release).mapNotNull { (number, item) ->
            val streams = streams(item)
            if (streams.isEmpty()) null else PlayableEpisode(
                number.toString(), OnlineCatalog.episodeTitle(number, item), streams)
        }

    private fun streams(item: JsonObject): List<Stream> {
        return listOf(1080, 720, 480).mapNotNull { height ->
            val url = item.get("hls_$height")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
            val uri = runCatching { URI(url) }.getOrNull() ?: return@mapNotNull null
            val host = uri.host ?: return@mapNotNull null
            if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
                uri.fragment != null || !uri.path.endsWith(".m3u8") ||
                listOf("libria.fun", "aniliberty.top").none { host == it || host.endsWith(".$it") }
            ) return@mapNotNull null
            Stream(height, url)
        }
    }
}
