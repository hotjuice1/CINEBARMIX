package com.cinebarmix.ratings

internal object PreviewSources {
    private val blockedHosts = setOf("doubleclick.net", "googlesyndication.com", "adfox.ru",
        "an.yandex.ru", "imasdk.googleapis.com",
        "mc.yandex.ru", "mc.yandex.com", "googletagmanager.com", "google-analytics.com")

    fun isAnalyticsHost(host: String): Boolean {
        val domain = host.lowercase().trimEnd('.')
        return blockedHosts.any { domain == it || domain.endsWith(".$it") }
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
}
