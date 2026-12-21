package com.cinebarmix.ratings

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI

internal fun rutubeLink(id: String, thumbnail: Boolean = false): String? {
    if (id.length != 32 || !id.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return if (thumbnail) "https://rutube.ru/api/video/$id/thumbnail/?redirect=1"
        else "https://rutube.ru/video/$id/"
}

private fun rutubeImage(raw: String?): String? {
    if (raw.isNullOrBlank() || raw.length > 1024) return null
    val uri = runCatching { URI(if (raw.startsWith("//")) "https:$raw" else raw) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != host ||
        !(host == "rutube.ru" || host.endsWith(".rutube.ru") || host.endsWith(".rutubelist.ru"))) return null
    if (!uri.rawPath.startsWith("/video/") && !uri.rawPath.startsWith("/s/") &&
        !uri.rawPath.startsWith("/picture/") && !uri.rawPath.startsWith("/images/")) return null
    if (uri.normalize().rawPath != uri.rawPath || '%' in uri.rawPath) return null
    return "https://$host${uri.rawPath}"
}

private fun JsonObject.cover() = sequenceOf("thumbnail_url", "picture_url", "poster_url", "thumbnail", "picture")
    .mapNotNull { rutubeImage(str(it)) }.firstOrNull()

private fun JsonObject.promoted() = blocked("is_ad", "is_advert", "is_advertisement", "is_promo", "is_sponsored") ||
    obj("content_type")?.str("model")?.lowercase() in setOf("promogroup", "promofeed", "sdkadvert", "advert", "banner")

internal data class OnlineCard(val id: String, val name: String, val info: String, val description: String,
    val seriesUrl: String? = null, val slug: String, val year: Int = 0, val original: String? = null,
    val movie: Boolean = false, val genres: List<String> = emptyList(),
    val channelId: String? = null, val channel: String? = null, val seconds: Long = 0,
    val posterPath: String? = null, val updatedAt: Long = 0) {
    val posterUrl get() = if (anime) animeImageUrl(posterPath) else rutubeImage(posterPath)
    val thumbnailFallback get() = if (!anime && seriesUrl == null) rutubeLink(id, thumbnail = true) else null
    val anime get() = slug == aniFeed.slug
    val markKey get() = (if (anime) "ani:" else "rt:") + id
    val provider get() = if (anime) "AniLiberty" else "RUTUBE"
    val key get() = when {
        anime -> "ani:$id"
        seriesUrl != null -> "rt:show:$id"
        else -> "rt:video:$id"
    }

    fun title() = Title(key, name, original, year, when {
            movie -> Kind.MOVIE
            slug == rtSearch.slug && seriesUrl == null -> Kind.VIDEO
            else -> Kind.SERIES
        },
        description = description, catalogProvider = provider, posterUrl = posterUrl,
        categories = (when (slug) {
            "latest", "anime" -> listOf("Аниме")
            "kids" -> listOf("Анимация")
            else -> emptyList()
        } + genres).distinct())
}
internal data class Episode(val key: String, val label: String, val details: String,
                            val season: Int? = null, val number: Int? = null,
                            val previewPath: String? = null)

internal fun orderedEpisodes(entries: List<Episode>): List<Episode> =
    entries.distinctBy { it.key }.sortedWith(compareBy<Episode> { it.season ?: Int.MAX_VALUE }
        .thenBy { it.number ?: Int.MAX_VALUE })
internal data class EpisodePage(val entries: List<Episode>, val next: String? = null)
internal enum class AnimeField(val label: String, val reference: String, val param: String) {
    GENRE("Жанр", "genres", "f[genres][]"),
    TYPE("Тип", "types", "f[types][]"),
    SEASON("Сезон выхода", "seasons", "f[seasons][]"),
    FROM("Год от", "years", "f[years][from_year]"),
    TO("Год до", "years", "f[years][to_year]"),
    SORT("Сортировка", "sorting", "f[sorting]")
}
internal data class AnimeOption(val value: String, val label: String)
internal data class OnlineShelf(val name: String, val url: String,
                                val filters: Map<AnimeField, AnimeOption> = emptyMap(), val videoQuery: String? = null, val channelId: String? = null)

internal fun Map<AnimeField, AnimeOption>.orderedYears(): Map<AnimeField, AnimeOption> {
    val from = get(AnimeField.FROM) ?: return this
    val to = get(AnimeField.TO) ?: return this
    return if (from.value.toInt() <= to.value.toInt()) this
        else this + (AnimeField.FROM to to) + (AnimeField.TO to from)
}
internal data class CatalogPage(val cards: List<OnlineCard>, val next: String?, val total: Int? = null)
internal data class OnlineFeed(val label: String, val slug: String)
internal val aniFeed = OnlineFeed("Последние релизы", "latest")
internal data class RutubeChannel(val id: String, val name: String) {
    companion object {
        fun from(id: String?, name: String?): RutubeChannel? {
            val value = id?.toLongOrNull()?.takeIf { it > 0 }?.toString() ?: return null
            val label = name?.trim()?.take(100)?.takeIf { it.isNotBlank() } ?: return null
            return RutubeChannel(value, label)
        }

        fun saved(store: Map<String, *>) = store.mapNotNull { (id, name) -> from(id, name as? String) }
            .distinctBy { it.id }.sortedBy { it.name.lowercase() }
    }
}

internal val rtSearch = OnlineFeed("Видео", "rt-search")
internal data class VideoFilter(val channelId: String? = null, val minutes: Int = 0) {
    fun matches(card: OnlineCard) = (channelId == null || channelId == card.channelId) && card.seconds >= minutes * 60L
}
internal val rtFeeds = listOf(OnlineFeed("Фильмы", "movies"), OnlineFeed("Сериалы", "serials"),
    OnlineFeed("Мультфильмы", "kids"), OnlineFeed("Аниме", "anime"))

private fun JsonObject.str(k: String) = get(k)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
private fun JsonObject.obj(k: String) = get(k)?.takeIf { it.isJsonObject }?.asJsonObject
private fun JsonObject.blocked(vararg flags: String) = flags.any { str(it) in listOf("true", "1") }
private fun JsonElement?.rows() = this?.takeIf { it.isJsonArray }?.asJsonArray
    ?.filter { it.isJsonObject }?.map { it.asJsonObject }.orEmpty()
private fun JsonObject.restricted() = blocked("is_blocked_by_geo", "is_blocked_by_copyrights")

// Cache only public artwork paths. Revalidate old cached data before handing it to Coil.
private val artwork = Regex("/storage/releases/(?:posters|episodes/previews)/[0-9]+/(?:[A-Za-z0-9_.-]+/)?[A-Za-z0-9_-]+[.](?:webp|jpg|jpeg|png)")
internal fun animeImageUrl(path: String?): String? =
    path?.takeIf { it.length <= 512 && artwork.matches(it) && "/../" !in it && "/./" !in it }
        ?.let { "https://aniliberty.top$it" }

internal fun JsonObject.artPath(field: String): String? {
    val image = obj(field) ?: return null
    return sequenceOf(image.obj("optimized"), image).filterNotNull().flatMap { source ->
        sequenceOf("preview", "src", "thumbnail").map { source.str(it).removePrefix("https://aniliberty.top") }
    }.firstOrNull { animeImageUrl(it) != null }
}

internal object OnlineCatalog {
    private const val ani = "https://aniliberty.top/api/v1/anime/releases/"
    private const val rt = "https://rutube.ru"
    private val videoId = Regex("[a-fA-F0-9]{32}")
    private val preview = Regex("трейлер|тизер|фрагмент|анонс|обзор", RegexOption.IGNORE_CASE)

    fun releases(json: String) = parseReleases(JsonParser.parseString(json))
    private fun parseReleases(root: JsonElement) =
        root.rows().mapNotNull(::release).distinctBy { it.id }.take(30)

    private fun release(item: JsonObject): OnlineCard? {
        val id = item.str("id").toLongOrNull()?.takeIf { it > 0 } ?: return null
        val name = item.obj("name")?.str("main") ?: item.str("name")
        if (item.restricted() || name.isBlank()) return null
        val info = listOf(item.str("year"), item.obj("type")?.str("description").orEmpty(),
            item.str("episodes_total").takeIf { it.isNotBlank() }?.let { "Серий · $it" }.orEmpty())
        return OnlineCard(id.toString(), name, info.filter(String::isNotBlank).joinToString(" · "), item.str("description").take(1500),
            updatedAt = sequenceOf("updated_at", "created_at").mapNotNull { field ->
                item.str(field).takeIf { it.isNotBlank() }?.let {
                    runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
                }
            }.firstOrNull() ?: 0L,
            posterPath = item.artPath("poster"), slug = aniFeed.slug, year = item.str("year").toIntOrNull() ?: 0,
            original = item.obj("name")?.str("english")?.ifBlank { null },
            movie = item.obj("type")?.str("value") == "MOVIE",
            genres = item.get("genres").rows().map { it.str("name") }.filter { it.isNotBlank() })
    }

    fun franchise(id: String, fetch: (String) -> String = ::download): List<OnlineCard> {
        require(id.matches(Regex("[1-9][0-9]*")))
        val root = JsonParser.parseString(fetch("https://aniliberty.top/api/v1/anime/franchises/release/$id"))
        require(root.isJsonArray)
        return root.rows().flatMap { group ->
            val releases = group.get("franchise_releases").rows()
                .sortedBy { it.str("sort_order").toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { link ->
                    val item = link.obj("release") ?: return@mapNotNull null
                    if (item.str("id") != link.str("release_id")) return@mapNotNull null
                    if (link.str("franchise_id").isNotBlank() && link.str("franchise_id") != group.str("id"))
                        return@mapNotNull null
                    release(item)
                }
            if (releases.any { it.id == id }) releases else emptyList()
        }.distinctBy { it.id }
    }


    fun animeEpisodes(json: String, id: String): List<Pair<Double, JsonObject>> {
        val item = JsonParser.parseString(json).asJsonObject
        if (item.str("id") != id || item.restricted()) return emptyList()
        return item.get("episodes").rows().filterNot { it.restricted() }.mapNotNull { ep ->
            val number = ep.str("ordinal").toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
            if (ep.has("release_id") && ep.str("release_id") != id) return@mapNotNull null
            number to ep
        }.distinctBy { it.first }.sortedBy { it.first }
    }

    fun episodeTitle(number: Double, ep: JsonObject) =
        "Серия " + number.toString().removeSuffix(".0") +
            ep.str("name").takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

    fun episodes(json: String, id: String): List<Episode> =
        animeEpisodes(json, id).map { (number, ep) ->
            val title = episodeTitle(number, ep)
            val formats = listOf(480, 720, 1080).filter { ep.str("hls_$it").startsWith("https://") }
            val duration = ep.str("duration").toLongOrNull()?.takeIf { it > 0 }?.let { "${it / 60} мин" }
            val info = listOfNotNull(duration, formats.takeIf { it.isNotEmpty() }?.joinToString(" / ") { "${it}p" })
            Episode(number.toString(), title, info.joinToString(" · "), previewPath = ep.artPath("preview"))
        }

    private fun seriesPath(id: String) = "/api/metainfo/tv/$id/video/"

    private fun pageLink(raw: String, id: String): String? {
        val link = resource(raw) ?: return null
        if (!id.matches(Regex("[1-9][0-9]*")) || URI(link).path.trimEnd('/') != seriesPath(id).trimEnd('/')) return null
        val page = URI(link).rawQuery.split('&').firstOrNull { it.startsWith("page=") }
        val suffix = if (page == null) "" else {
            val n = page.substringAfter('=').toIntOrNull()?.takeIf { it > 0 } ?: return null
            "&page=$n"
        }
        return rt + seriesPath(id) + "?format=json" + suffix
    }

    private val russianNumber = Regex("""\b(\d{1,3})\s*сезон\s*[,.:–—-]?\s*(\d{1,4})\s*серия\b""", RegexOption.IGNORE_CASE)
    private val shortNumber = Regex("""(?i)\bS(\d{1,3})\s*E(\d{1,4})\b""")

    private fun JsonObject.positive(field: String) =
        (obj(field)?.str("number") ?: str(field)).toIntOrNull()?.takeIf { it > 0 }

    private fun JsonObject.show() = obj("tv_show") ?: obj("tvshow") ?: obj("tv")
    private fun JsonObject.showId() = (show()?.str("id")?.ifBlank { null } ?: str("tv_show_id"))
        .toLongOrNull()?.takeIf { it > 0 }?.toString()

    fun showPage(json: String, id: String): EpisodePage {
        val root = JsonParser.parseString(json).asJsonObject
        val entries = root.get("results").rows().mapNotNull { raw ->
            val item = raw.obj("object") ?: raw
            val showId = item.showId()
            if (showId != null && showId != id) return@mapNotNull null
            val video = parseVideo(raw, rtFeeds[1], groupShows = false) ?: return@mapNotNull null
            if (video.seriesUrl != null) return@mapNotNull null
            val match = russianNumber.find(video.name) ?: shortNumber.find(video.name)
            val season = item.positive("season") ?: match?.groupValues?.get(1)?.toInt()?.takeIf { it > 0 }
            val number = item.positive("episode") ?: item.positive("series")
                ?: match?.groupValues?.get(2)?.toInt()?.takeIf { it > 0 }
            val info = listOfNotNull(season?.let { "Сезон $it" }, number?.let { "Серия $it" },
                video.info.substringAfter(" · ")).joinToString(" · ")
            Episode(video.id, video.name, info, season, number)
        }
        val next = if (root.str("has_next") == "true") pageLink(root.str("next"), id) else null
        return EpisodePage(orderedEpisodes(entries), next)
    }

    fun resource(raw: String): String? {
        val uri = runCatching { URI(rt).resolve(raw) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.rawAuthority != "rutube.ru" ||
            !uri.rawPath.startsWith("/api/") || uri.rawPath.contains('%') || uri.normalize() != uri ||
            uri.rawFragment != null) return null
        val query = uri.rawQuery.orEmpty().split('&').filter { it.isNotBlank() && it.substringBefore('=') != "format" }
        return rt + uri.rawPath + "?" + (query + "format=json").joinToString("&")
    }

    fun shelves(json: String) = JsonParser.parseString(json).asJsonObject.get("tabs").rows()
        .flatMap { it.get("resources").rows() }.mapNotNull { raw ->
            if (raw.obj("content_type")?.str("model") in listOf("promogroup","promofeed","person","userchannel","sdkadvert")) return@mapNotNull null
            val item = raw.obj("object") ?: raw
            if (raw.promoted() || item.promoted()) return@mapNotNull null
            val url = resource(item.str("url").ifBlank { item.str("api_url") }) ?: return@mapNotNull null
            val label = raw.str("name").ifBlank { raw.str("title") }.ifBlank { item.str("name") }
            OnlineShelf(label.ifBlank { "Подборка RUTUBE" }, url)
        }.distinctBy { it.url }

    fun collections(feed: OnlineFeed, fetch: (String) -> String = ::download): List<OnlineShelf> {
        require(feed in rtFeeds)
        return shelves(fetch("$rt/api/feeds/${feed.slug}/?format=json"))
    }

    fun options(field: AnimeField, fetch: (String) -> String = ::download): List<AnimeOption> {
        val root = JsonParser.parseString(fetch("https://aniliberty.top/api/v1/anime/catalog/references/${field.reference}"))
        require(root.isJsonArray)
        if (field.reference == "years") return root.asJsonArray.mapNotNull {
            if (it.isJsonPrimitive) it.asString.toIntOrNull()?.takeIf { year -> year in 1900..2200 } else null
        }.distinct().sortedDescending().map { AnimeOption(it.toString(), it.toString()) }
        return root.rows().mapNotNull { item ->
            val value = item.str(if (field == AnimeField.GENRE) "id" else "value")
            val label = item.str("name").ifBlank { item.str("label") }.ifBlank { item.str("description") }
            if (value.isBlank() || label.isBlank()) null else AnimeOption(value, label)
        }.distinctBy { it.value }
    }

    fun catalogPage(query: String, page: Int, filters: Map<AnimeField, AnimeOption> = emptyMap(),
                    fetch: (String) -> String = ::download): CatalogPage {
        require(page > 0)
        fun encode(raw: String) = java.net.URLEncoder.encode(raw, "UTF-8")
        val search = query.trim().take(120)
        val filter = buildString {
            if (search.isNotEmpty()) append("&f%5Bsearch%5D=" + encode(search))
            for ((field, option) in filters.orderedYears()) append("&" + encode(field.param) + "=" + encode(option.value))
        }
        val root = JsonParser.parseString(fetch(
            "https://aniliberty.top/api/v1/anime/catalog/releases?page=$page&limit=30$filter"
        )).asJsonObject
        val pagination = requireNotNull(root.obj("meta")?.obj("pagination"))
        require(pagination.str("current_page").toInt() == page)
        val next = if (page < pagination.str("total_pages").toInt()) (page + 1).toString() else null
        return CatalogPage(parseReleases(root.getAsJsonArray("data")), next, pagination.str("total").toIntOrNull())
    }

    fun videoSearch(query: String, page: Int, fetch: (String) -> String = ::download): CatalogPage {
        require(query.isNotBlank() && page > 0)
        val text = java.net.URLEncoder.encode(query.trim().take(120), "UTF-8")
        val root = JsonParser.parseString(fetch("$rt/api/search/video/?query=$text&page=$page&format=json")).asJsonObject
        require(root.get("results")?.isJsonArray == true)
        val current = root.str("current_page").toIntOrNull() ?: page
        require(current == page)
        val next = if (root.str("has_next") == "true" && page < Int.MAX_VALUE) (page + 1).toString() else null
        return CatalogPage(parseVideos(root, rtSearch), next)
    }

    fun channelPage(id: String, page: Int, fetch: (String) -> String = ::download): CatalogPage {
        require(id.toLongOrNull()?.takeIf { it > 0 }?.toString() == id && page > 0)
        val root = JsonParser.parseString(fetch("$rt/api/video/person/$id/?page=$page&format=json")).asJsonObject
        require(root.str("page").toIntOrNull() == page && root.get("results")?.isJsonArray == true)
        val next = if (root.str("has_next") == "true" && page < Int.MAX_VALUE) (page + 1).toString() else null
        return CatalogPage(parseVideos(root, rtSearch).filter { it.channelId == id }, next)
    }

    fun shelfPage(feed: OnlineFeed, url: String, fetch: (String) -> String = ::download): CatalogPage {
        require(feed in rtFeeds)
        val current = requireNotNull(resource(url))
        val root = JsonParser.parseString(fetch(current))
        val next = if (root.isJsonObject && root.asJsonObject.str("has_next") != "false") {
            resource(root.asJsonObject.str("next"))?.takeIf {
                it != current && URI(it).path.trimEnd('/') == URI(current).path.trimEnd('/')
            }
        } else null
        return CatalogPage(parseVideos(root, feed), next)
    }

    fun videos(json: String, feed: OnlineFeed) = parseVideos(JsonParser.parseString(json), feed)

    private fun parseVideos(root: JsonElement, feed: OnlineFeed): List<OnlineCard> =
        (if (root.isJsonArray) root else root.asJsonObject.get("results")).rows()
            .mapNotNull { parseVideo(it, feed, groupShows = true) }.distinctBy { it.key }

    private fun parseVideo(raw: JsonObject, feed: OnlineFeed, groupShows: Boolean): OnlineCard? {
        val item = raw.obj("object") ?: raw
        if (raw.promoted() || item.promoted()) return null
        val cover = item.cover() ?: raw.cover()
        val id = item.str("id")
        val title = item.str("title").ifBlank { item.str("name") }
        if (item.blocked("is_locked", "is_deleted", "is_on_air") || item.restricted()) return null
        if (raw.obj("content_type")?.str("model") == "tv") {
            val url = pageLink(item.str("view_url"), id) ?: return null
            if (title.isBlank() || item.blocked("is_paid", "is_hidden", "is_private", "is_adult")) return null
            val count = item.str("video_count").toIntOrNull()?.takeIf { it > 0 } ?: return null
            return OnlineCard(id, title, "${feed.label} · Видео: $count", item.str("description").take(1500),
                url, feed.slug, item.str("year_start").toIntOrNull() ?: 0,
                item.str("original_title").ifBlank { null }, posterPath = cover)
        }
        val seconds = item.str("duration").toLongOrNull() ?: return null
        if (!videoId.matches(id) || title.isBlank() || preview.containsMatchIn(title) ||
            seconds <= 0 || (feed.slug == "movies" && seconds < 2400) ||
            item.blocked("is_paid","is_live","is_livestream","is_private","is_hidden","is_adult","is_audio") ||
            listOf("is_embed_allowed","is_embeddable").any { item.str(it) in listOf("false","0") }) return null
        if (groupShows && feed != rtSearch && feed.slug != "movies") {
            val show = item.show()
            val seriesId = item.showId()
            val name = show?.str("name")?.ifBlank { show.str("title") }.orEmpty()
            if (seriesId != null && show != null && name.isNotBlank()) {
                if (show.promoted() || show.blocked("is_paid", "is_hidden", "is_private", "is_adult")) return null
                return OnlineCard(seriesId, name, feed.label, show.str("description").take(1500),
                    rt + seriesPath(seriesId) + "?format=json", feed.slug,
                    show.str("year_start").toIntOrNull() ?: 0, posterPath = show.cover() ?: cover)
            }
        }
        val author = item.obj("author") ?: item.obj("owner")
        val channel = author?.str("name")?.ifBlank { author.str("title") }?.ifBlank { author.str("username") }
            ?.trim()?.take(100)?.ifBlank { null }
        val channelId = (author?.str("id")?.ifBlank { author.str("person_id") }?.ifBlank { author.str("channel_id") }
            ?.ifBlank { null } ?: item.str("channel_id")).toLongOrNull()?.takeIf { it > 0 }?.toString()
        if (feed == rtSearch) {
            val category = item.obj("category")?.str("name").orEmpty()
            val duration = if (seconds < 60) "$seconds с" else "${seconds / 60} мин"
            return OnlineCard(id, title, listOfNotNull(channel, duration).joinToString(" · "),
                item.str("description").take(1500), slug = feed.slug,
                movie = category == "Фильмы" && seconds >= 2400, channelId = channelId,
                channel = channel, seconds = seconds, posterPath = cover)
        }
        return OnlineCard(id, title, "${feed.label} · ${seconds / 60} мин", item.str("description").take(1500),
            slug = feed.slug, year = item.str("year").toIntOrNull() ?: 0, movie = feed.slug != "serials",
            channelId = channelId, channel = channel, seconds = seconds, posterPath = cover)
    }

    suspend fun load(feed: OnlineFeed, fetch: (String) -> String = ::download): List<OnlineCard> {
        if (feed == aniFeed) return releases(fetch(ani + "latest?limit=30")).also {
            if (it.isEmpty()) throw java.io.IOException("Empty AniLiberty feed")
        }
        require(feed in rtFeeds)
        val links = collections(feed, fetch)
        var failure: Exception? = null
        for (link in links.take(5)) {
            currentCoroutineContext().ensureActive()
            try {
                val cards = videos(fetch(link.url), feed)
                if (cards.isNotEmpty()) return cards
            } catch (e: java.io.IOException) { failure = e }
              catch (e: com.google.gson.JsonParseException) { failure = e }
        }
        failure?.let { throw it }
        return emptyList()
    }

    fun animeRelease(id: String): String {
        require(id.matches(Regex("[1-9][0-9]*")))
        return download(ani + id)
    }

    fun series(card: OnlineCard, page: String? = null): EpisodePage {
        val id = card.id
        require(id.matches(Regex("[1-9][0-9]*")))
        val url = card.seriesUrl ?: return EpisodePage(episodes(animeRelease(id), id))
        return showPage(download(requireNotNull(pageLink(page ?: url, id))), id)
    }

    private fun download(url: String): String {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != 200) throw java.io.IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > 4_194_304) throw java.io.IOException("Response too large")
                    out.write(buffer, 0, count)
                }
                out.toString("UTF-8")
            }
        } finally { connection.disconnect() }
    }
}
