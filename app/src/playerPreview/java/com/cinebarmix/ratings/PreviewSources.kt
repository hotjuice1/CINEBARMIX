package com.cinebarmix.ratings

import java.net.URI

internal data class Stream(val height: Int, val url: String)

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

    fun streams(json: String, release: String, episode: String): List<Stream> {
        val item = OnlineCatalog.animeEpisodes(json, release)
            .firstOrNull { it.first.toString() == episode }?.second ?: return emptyList()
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
