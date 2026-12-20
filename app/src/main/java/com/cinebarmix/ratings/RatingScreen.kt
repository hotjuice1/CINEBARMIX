package com.cinebarmix.ratings

import android.content.Intent
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.CircleShape
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.util.Locale

private val Gold = Color(0xFFFFC04A)
private val Ink = Color(0xFF101010)
private val Panel = Color(0xFF17191F)
private val Muted = Color(0xFFBBC0CD)
private val Tile = RoundedCornerShape(10.dp)
private val Colors = darkColorScheme(primary = Gold, background = Ink, surface = Panel)
private enum class Shelf { CATALOG, KINOPOISK, IMDB }

private val Source.label get() = when (this) {
    Source.KINOPOISK -> "Кинопоиск"
    Source.IMDB -> "IMDb"
    Source.TMDB -> "TMDB"
}
private val Source.tint get() = when (this) {
    Source.KINOPOISK -> Color(0xFFFF580A)
    Source.IMDB -> Gold
    Source.TMDB -> Color(0xFFD0D5E0)
}
private fun Double.scoreText() = String.format(Locale.ROOT, "%.1f", this)

@Composable
fun RatingScreen(items: List<RatedTitle>, orderedIds: List<String>, supports: (Title) -> Boolean, onReload: () -> Unit, onPlay: (Title, Boolean, Int) -> Unit) {
    var section by rememberSaveable { mutableStateOf<Section>(Section.HOME) }
    var shelf by rememberSaveable { mutableStateOf<Shelf>(Shelf.CATALOG) }
    var query by rememberSaveable { mutableStateOf<String>("") }
    var filters by remember { mutableStateOf<Filters>(Filters()) }
    var years by remember { mutableStateOf<CatalogOptions>(CatalogOptions()) }
    val prefs = LocalContext.current.getSharedPreferences("favorites", 0)
    var revision by remember { mutableIntStateOf(0) }
    val favorites = remember(revision) { prefs.all.keys.toSet() }
    val keyboard = LocalSoftwareKeyboardController.current
    var editing by remember { mutableStateOf<Boolean>(false) }
    val info = remember { FocusRequester() }
    val cardTargets = remember(section) { mutableMapOf<Pair<String, String>, FocusRequester>() }
    var anchor by remember { mutableStateOf<FocusAnchor?>(null) }
    var restoring by remember { mutableStateOf<Boolean>(false) }
    var lastControl by remember { mutableStateOf<FocusRequester?>(null) }
    val field = remember { FocusRequester() }
    var banner by rememberSaveable { mutableIntStateOf(0) }
    var filtering by remember { mutableStateOf<Boolean>(false) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var splash by remember { mutableStateOf<Boolean>(coldStart.compareAndSet(true, false)) }
    val menu = remember { Section.values().associateWith { FocusRequester() } }
    val catalogTab = remember { FocusRequester() }
    val hero = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val settings = remember(context) { context.getSharedPreferences("settings", 0) }
    var onlyUhd by remember(settings) { mutableStateOf<Boolean>(settings.getBoolean("only4k", false)) }
    val uhd = remember { SmartSourceEngine(only4k = true) }
    val playback = playbackValues()
    val history = remember(playback) { OnlineLibrary.history(playback) }
    val bookmarks = remember(playback) {
        playback.mapNotNull { (key, value) ->
            if (value is Long && value > 0 && !key.startsWith("seen/") && !key.startsWith("rutube/"))
                key to (playback["seen/$key"] as? Long ?: 0L)
            else null
        }.toMap()
    }
    val laterPrefs = remember(context) { context.getSharedPreferences("watch_later", 0) }
    var laterKeys by remember { mutableStateOf<Set<String>>(laterPrefs.all.keys.toSet()) }
    val channelPrefs = remember(context) { context.getSharedPreferences("rutube_channels", 0) }
    var channels by remember { mutableStateOf<List<RutubeChannel>>(RutubeChannel.saved(channelPrefs.all)) }
    var channel by remember { mutableStateOf<RutubeChannel?>(null) }
    var myChannels by remember { mutableStateOf<Boolean>(false) }
    val cache = remember(context) { context.getSharedPreferences("online_feeds_v1", 0) }
    var feeds by remember(cache) {
        mutableStateOf<Map<String, List<OnlineCard>>>(OnlineLibrary.feeds.associate { it.slug to OnlineLibrary.decode(cache.getString(it.slug, null)) })
    }
    val pinned = remember(revision, laterKeys) { OnlineLibrary.pinned(prefs.all, laterPrefs.all) }
    val marks = remember(context) { context.getSharedPreferences("episode_marks", 0) }
    val markedCards = remember(marks, detailKey) { OnlineLibrary.markedCards(marks.all) }
    var browsed by remember { mutableStateOf<List<OnlineCard>>(emptyList<OnlineCard>()) }
    val online = remember(feeds, pinned, markedCards, browsed, history) {
        OnlineLibrary.merge(feeds, history + pinned + markedCards) + browsed.associateBy { it.key }
    }
    fun storeFeed(feed: OnlineFeed, cards: List<OnlineCard>) {
        cache.edit().putString(feed.slug, OnlineLibrary.encode(cards)).apply {
            if (feed == aniFeed) putLong("animeUpdatedAt", System.currentTimeMillis())
        }.apply()
        if (feed == aniFeed && browsed.isNotEmpty()) {
            val fresh = cards.associateBy { it.key }
            browsed = browsed.map { fresh[it.key] ?: it }
        }
        feeds = feeds + (feed.slug to cards)
    }
    fun change(store: SharedPreferences, title: Title, card: OnlineCard?) {
        val id = title.key
        store.edit().apply {
            when {
                store.contains(id) -> remove(id)
                card != null -> putString(id, OnlineLibrary.encode(listOf(card)))
                else -> putBoolean(id, true)
            }
        }.apply()
    }
    fun toggle(title: Title) {
        change(prefs, title, online[title.key])
        revision++
    }
    fun toggleLater(title: Title, card: OnlineCard? = online[title.key]) {
        change(laterPrefs, title, card)
        laterKeys = laterPrefs.all.keys.toSet()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val refreshHome = section == Section.HOME && !onlyUhd && detailKey == null && !filtering && !restoring
    LaunchedEffect(lifecycle, refreshHome) {
        if (!refreshHome) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val wait = OnlineLibrary.animeRefreshDelay(cache.getLong("animeUpdatedAt", 0L),
                    System.currentTimeMillis(), !feeds[aniFeed.slug].isNullOrEmpty())
                if (wait > 0) {
                    delay(wait)
                    continue
                }
                try {
                    val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        OnlineCatalog.load(aniFeed)
                    }
                    storeFeed(aniFeed, fresh)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the last good feed and retry on the next tick or foreground entry.
                    delay(OnlineLibrary.ANIME_REFRESH_MS)
                }
            }
        }
    }
    var providerStatus by remember { mutableStateOf<String>("") }
    LaunchedEffect(years.provider, onlyUhd, section) {
        providerStatus = ""
        if (onlyUhd || section !in setOf(Section.HOME, Section.MOVIES, Section.SEARCH)) return@LaunchedEffect
        val requested = when (years.provider) {
            "AniLiberty" -> if (section == Section.HOME) return@LaunchedEffect else listOf(aniFeed)
            "RUTUBE" -> rtFeeds
            else -> return@LaunchedEffect
        }
        val missing = requested.filter { feeds[it.slug].isNullOrEmpty() }
        if (missing.isEmpty()) return@LaunchedEffect
        providerStatus = "Загружаем подборки…"
        var failed = false
        kotlinx.coroutines.coroutineScope {
            for (feed in missing) launch {
                try {
                    val cards = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OnlineCatalog.load(feed) }
                    storeFeed(feed, cards)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                  catch (_: Exception) { failed = true }
            }
        }
        providerStatus = if (failed) "Не все подборки загрузились. Повтори загрузку в разделе источника." else ""
    }
    val hasTop = orderedIds.any { it.isNotBlank() }
    val active = if (!hasTop && shelf == Shelf.IMDB) Shelf.CATALOG else shelf
    // Hold ranking changes while the keyboard or a modal owns focus.
    var snapshot by remember { mutableStateOf<List<RatedTitle>>(items) }
    LaunchedEffect(items, editing, detailKey, filtering) {
        if (!editing && detailKey == null && !filtering) snapshot = items
    }
    val collection = remember(snapshot, orderedIds, active, online) {
        when (active) {
            Shelf.CATALOG -> snapshot + online.values.map { RatedTitle(it.title(), emptyMap()) }
            Shelf.KINOPOISK -> bestKinopoisk(snapshot)
            Shelf.IMDB -> imdbTop250(snapshot, orderedIds)
        }
    }
    // Favorite and playback preference writes are frequent on TV. They only
    // affect filtering in their own sections; the home/search catalog should
    // not be filtered and sorted again just to repaint one badge or resume row.
    val resultFavorites = if (section == Section.FAVORITES) favorites else emptySet()
    val resultBookmarks = if (section == Section.HISTORY) bookmarks else emptyMap()
    val sectionItems = remember(collection, section,
        resultBookmarks, resultFavorites, onlyUhd, laterKeys, supports) {
        collection.filter { item ->
            val title = item.title
            (!onlyUhd || uhd.supports(title)) && when (section) {
                Section.HOME -> true
                Section.MOVIES -> title.kind == Kind.MOVIE
                Section.NEW -> title.year > 0 && supports(title)
                Section.POPULAR -> supports(title) && item.ratings.values.any { (it.votes ?: 0L) > 0L }
                Section.SEARCH -> true
                Section.FAVORITES -> title.key in resultFavorites
                Section.HISTORY -> title.key in resultBookmarks
                else -> false
            }
        }
    }
    val filteredResults = remember(sectionItems, years, filters, laterKeys, supports, section, resultBookmarks) {
        val matches = sectionItems.filter { item ->
            years.matches(item.title, laterKeys, supports) &&
                (years.minimum?.let { (item.catalogScore() ?: 0.0) >= it } ?: true)
        }
        val ordered = selectTitles(matches, filters)
        val order = when {
            filters.sortBy != null || years.order != CatalogOrder.DEFAULT -> years.order
            section == Section.NEW -> CatalogOrder.NEWEST
            section == Section.POPULAR -> CatalogOrder.POPULAR
            else -> CatalogOrder.DEFAULT
        }
        val sorted = orderCatalog(ordered, order)
        when {
            section == Section.HISTORY && years.order == CatalogOrder.DEFAULT && filters.sortBy == null ->
                recentTitles(sorted, resultBookmarks)
            else -> sorted
        }
    }
    // Typing only performs the small text match. Decoder, year and rating
    // filtering plus sorting stay cached until their own inputs change.
    val results = remember(filteredResults, section, query) {
        if (section == Section.SEARCH) searchTitles(filteredResults, query) else filteredResults
    }
    val home = section == Section.HOME
    val search = section == Section.SEARCH
    val featured = remember(home, results, supports) {
        if (home) results.filter { supports(it.title) }.sortedByDescending { it.title.year }.take(4) else emptyList()
    }
    val showWide = home && featured.isNotEmpty() && filters == Filters() && years == CatalogOptions() && active == Shelf.CATALOG
    val primary = if (showWide) featured else results
    val latest = feeds[aniFeed.slug].orEmpty()
    val animeRow = remember(showWide, latest) {
        if (showWide) OnlineLibrary.recentAnime(latest) else emptyList()
    }
    val remaining = remember(showWide, results, primary, animeRow) {
        if (showWide) results.filterNot { it in primary || it in animeRow } else emptyList()
    }
    val lead = if (home && featured.isNotEmpty()) hero else if (search) field else catalogTab
    val nav = menu.getValue(section)
    val continued = remember(home, results, bookmarks) {
        if (home) recentTitles(results, bookmarks) else emptyList()
    }
    val scrollKey = remember(section, filters, years, active) { Any() }
    // A changed sort must start at the first result. Reusing the previous lazy
    // state pins its first visible ID even when that film now ranks third.
    val mainRow = key(scrollKey) { rememberLazyListState() }
    val releaseRow = key(scrollKey) { rememberLazyListState() }
    val otherRow = key(scrollKey) { rememberLazyListState() }
    val resumeRow = key(scrollKey) { rememberLazyListState() }
    val focusScope = rememberCoroutineScope()
    var pendingResultFocus by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    DisposableEffect(scrollKey, query) {
        onDispose { pendingResultFocus?.cancel() }
    }
    fun focusFirstResult() {
        keyboard?.hide()
        pendingResultFocus?.cancel()
        val first = primary.firstOrNull()
        if (first == null) return catalogTab.requestFocus()
        val id = first.title.key
        val target = cardTargets.getOrPut("main" to id) { FocusRequester() }
        pendingResultFocus = focusScope.launch {
            mainRow.scrollToItem(0)
            val attached = kotlinx.coroutines.withTimeoutOrNull(1200L) {
                snapshotFlow { mainRow.layoutInfo.visibleItemsInfo.any { it.key == id } }.first { it }
            } == true
            if (attached) target.requestFocus() else catalogTab.requestFocus()
        }
    }
    fun open(title: Title) {
        if (detailKey == null && !restoring) detailKey = title.key
    }
    var detailTrail by rememberSaveable { mutableStateOf<ArrayList<String>>(arrayListOf<String>()) }
    fun closeDetails() {
        if (detailTrail.isNotEmpty()) {
            detailKey = detailTrail.last()
            detailTrail = ArrayList(detailTrail.dropLast(1))
            return
        }
        if (detailKey == null) return
        detailKey = null
        restoring = true
    }
    fun rememberCard(row: String, key: String, index: Int, state: LazyListState) {
        lastControl = null
        anchor = FocusAnchor(section.name, row, key, index, state.firstVisibleItemIndex,
            state.firstVisibleItemScrollOffset, scroll.value)
    }
    fun rememberButton(target: FocusRequester) {
        anchor = null
        lastControl = target
    }
    fun toggleFromShelf(title: Title) {
        // Removing the focused favorite disposes its node. Resolve the saved
        // anchor to the next surviving poster (or Filters when none remain).
        if (section == Section.FAVORITES && title.key in favorites) restoring = true
        toggle(title)
    }
    LaunchedEffect(scrollKey, query) {
        if (!restoring || anchor == null) {
            scroll.scrollTo(0)
            if (results.isNotEmpty()) mainRow.scrollToItem(0)
            if (animeRow.isNotEmpty()) releaseRow.scrollToItem(0)
            if (remaining.isNotEmpty()) otherRow.scrollToItem(0)
            if (continued.isNotEmpty()) resumeRow.scrollToItem(0)
        }
    }
    LaunchedEffect(restoring, section, results, continued, animeRow) {
        if (!restoring) return@LaunchedEffect
        val origin = anchor
        if (origin != null && origin.screen == section.name) {
            val (row, state) = when (origin.row) {
                "resume" -> continued to resumeRow
                "anime" -> animeRow to releaseRow
                "other" -> remaining to otherRow
                else -> primary to mainRow
            }
            val target = origin.resolve(row.map { it.title.key })
            if (target != null) {
                scroll.scrollTo(origin.verticalOffset)
                state.scrollToItem(origin.firstVisible.coerceAtMost(row.lastIndex), origin.horizontalOffset)
                if (state.layoutInfo.visibleItemsInfo.none { it.index == target }) state.scrollToItem(target)
                val id = row[target].title.key
                val visible = kotlinx.coroutines.withTimeoutOrNull(1200L) {
                    snapshotFlow { state.layoutInfo.visibleItemsInfo.any { it.key == id } }.first { it }
                } == true
                // A rapid section change or removal of the last favorite can dispose the poster.
                if (visible) (cardTargets[origin.row to id] ?: catalogTab).requestFocus()
                else catalogTab.requestFocus()
            } else catalogTab.requestFocus()
        } else {
            val previous = lastControl
            val detachedHero = featured.isEmpty() && (previous === hero || previous === info)
            // The destination is composed by the same state change that selected
            // the section. Wait for its focus target to attach before requesting it.
            withFrameNanos { }
            if (previous == null || detachedHero) lead.requestFocus() else previous.requestFocus()
        }
        restoring = false
    }
    LaunchedEffect(Unit) {
        if (splash) {
            val start = withFrameNanos { it }
            delay(900) // The 300 ms lead-in and 580 ms fade run concurrently with this deadline.
            splash = false
            val end = withFrameNanos { it }
            android.util.Log.i("CINEBARMIX", "SPLASH ms=" + (end - start) / 1_000_000)
        }
    }
    fun go(page: Section) {
        restoring = false
        anchor = null
        lastControl = null
        query = ""
        section = page
        filters = Filters()
        years = CatalogOptions()
        shelf = Shelf.CATALOG
        banner = 0
    }
    BackHandler(!home && detailKey == null && !filtering) {
        go(Section.HOME)
        menu.getValue(Section.HOME).requestFocus()
    }
    MaterialTheme(colorScheme = Colors) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Ink)) {
            val scale = constraints.maxWidth / 1920f
            val large = scale >= 2f
            // Use the reference viewport as logical units, independent of TV pixel density.
            CompositionLocalProvider(LocalDensity provides Density(scale, LocalDensity.current.fontScale)) {
                Box(Modifier.fillMaxSize().onPreviewKeyEvent {
                    if (splash) splash = false
                    if (editing && search && detailKey == null && !filtering &&
                        (it.key == Key.DirectionDown || it.key == Key.Enter)) {
                        if (it.type == KeyEventType.KeyDown) {
                            focusFirstResult()
                        }
                        true
                    } else false
                }) {
                    Box(Modifier.fillMaxSize().then(if (detailKey != null) Modifier.backdropBlur().clearAndSetSemantics { } else Modifier)) {
                        if (search) Box(Modifier.fillMaxSize().background(Brush.radialGradient(
                            listOf(Color(0xFF55301F), Ink), Offset(1560 * scale, 0f), 1050 * scale)))
                        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 372.dp, end = 31.dp)) {
                            if (home && featured.isNotEmpty()) {
                                val index = banner.coerceIn(featured.indices)
                                val film = featured[index].title
                                Hero(film, hero, info, nav, catalogTab, ::rememberButton, index, featured.size,
                                    { banner = it }, { open(film) }, { onPlay(film, false, -1) },
                                    film.key in favorites, { toggle(film) })
                            }
                            if (!home && section != Section.ANIME) {
                                Spacer(Modifier.height(if (large) 12.dp else 24.dp))
                                Txt(section.label, if (large) 30 else 46, FontWeight.Bold)
                                if (section == Section.NEW) Txt("Доступные фильмы по году выхода", 20, color = Muted)
                                if (section == Section.POPULAR) Txt("По наибольшему числу голосов на одной площадке", 20, color = Muted)
                                if (search) Txt("Найди то, что хочется посмотреть", if (large) 13 else 20, color = Muted)
                            }
                            if (section == Section.ANIME || section == Section.RUTUBE) {
                                key(section) { OnlinePanel(section == Section.ANIME, catalogTab, nav, onlyUhd,
                                    feeds, ::storeFeed, favorites, { toggle(it.title()) }, markedCards.keys.mapNotNull(online::get), { myChannels = true },
                                    { page -> browsed = (page + browsed).distinctBy { it.key }.take(500) }) { card ->
                                        detailKey = card.key
                                    } }
                                return@Column
                            }
                            if (section == Section.SETTINGS) {
                                val animeProgress = playbackValues("anime_progress")
                                SettingsPanel(onlyUhd, catalogTab, nav, playback.isNotEmpty() || animeProgress.isNotEmpty(), onReload = {
                                    // recreate() saves the current section. Only explicit reloads
                                    // should reset it, leaving ordinary recreation unchanged.
                                    go(Section.HOME)
                                    onReload()
                                }) { enabled ->
                                    onlyUhd = enabled
                                    settings.edit().putBoolean("only4k", enabled).apply()
                                }
                                return@Column
                            }
                            val heading = when {
                                home && (filters != Filters() || years != CatalogOptions()) -> "Результаты фильтра · " + results.size
                                showWide -> "Доступно для просмотра"
                                home -> "Остальная коллекция"
                                search && query.isNotBlank() -> "Результаты поиска · " + results.size
                                search -> "Рекомендуем посмотреть"
                                years.later -> "Посмотреть позже · " + results.size
                                else -> ""
                            }
                            Spacer(Modifier.height(if (large) (if (home) 6.dp else 25.dp) else if (home) 12.dp else 30.dp))
                            Row(Modifier.fillMaxWidth().height(if (large) (if (search) 42.dp else 59.dp) else if (search) 78.dp else 68.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (search) {
                                    SearchDialog(query, field, nav, catalogTab, ::focusFirstResult, {
                                        editing = it
                                        if (it) rememberButton(field)
                                    }) { query = it }
                                    Spacer(Modifier.width(20.dp))
                                } else {
                                    Txt(heading, if (large) 22 else 35, FontWeight.SemiBold)
                                    Spacer(Modifier.weight(1f))
                                }
                                GlassButton(years.caption(filters != Filters() || active != Shelf.CATALOG), Modifier.size(if (large) 212.dp else 276.dp, if (large) (if (search) 42.dp else 59.dp) else 68.dp).focusRequester(catalogTab)
                                    .onFocusChanged { if (it.isFocused) rememberButton(catalogTab) }
                                    .onPreviewKeyEvent {
                                        // The first poster may have left the LazyRow composition.
                                        if (it.key != Key.DirectionDown || primary.isEmpty()) false else {
                                            if (it.type == KeyEventType.KeyDown) focusFirstResult()
                                            true
                                        }
                                    }
                                    .focusProperties {
                                        left = if (search) field else nav
                                        if (home && featured.isNotEmpty()) up = hero
                                    }, icon = "☷") { filtering = true }
                            }
                            if (search) {
                                Spacer(Modifier.height(26.dp))
                                Txt(heading, if (large) 15 else 29, FontWeight.SemiBold)
                            }
                            if (providerStatus.isNotEmpty()) Txt(providerStatus, 21, color = Muted)
                            key(scrollKey) {
                                if (results.isEmpty() && providerStatus.isEmpty()) Txt(section.empty ?: if (query.isBlank()) "Пока здесь ничего нет."
                                    else "Ничего не найдено в загруженном каталоге. Попробуйте другое название или меньше слов.", 24)
                                if (results.isNotEmpty()) ShelfRow(primary, showWide || section == Section.HISTORY, nav,
                                    if (search) field else catalogTab, favorites, ::toggleFromShelf, supports,
                                    "main", mainRow, cardTargets, ::rememberCard, ::open)
                                if (home && continued.isNotEmpty()) {
                                    Txt("Продолжить просмотр", if (large) 22 else 35, FontWeight.SemiBold)
                                    ShelfRow(continued, true, nav, null, favorites, ::toggleFromShelf, supports,
                                        "resume", resumeRow, cardTargets, ::rememberCard, ::open)
                                }
                                if (animeRow.isNotEmpty()) {
                                    Txt("Аниме · актуальные релизы", if (large) 22 else 35, FontWeight.SemiBold)
                                    ShelfRow(animeRow, false, nav, null, favorites, ::toggleFromShelf, supports,
                                        "anime", releaseRow, cardTargets, ::rememberCard, ::open)
                                }
                                if (remaining.isNotEmpty()) {
                                    Txt("Остальная коллекция", if (large) 22 else 35, FontWeight.SemiBold)
                                    ShelfRow(remaining, false, nav, null, favorites, ::toggleFromShelf, supports,
                                        "other", otherRow, cardTargets, ::rememberCard, ::open)
                                }
                            }
                            Spacer(Modifier.height(60.dp))
                        }
                        // OK and Right can arrive before the next composition. Always resolve the
                        // target after the destination has attached, never through the previous hero.
                        Sidebar(section, menu, lead, { restoring = true }, ::go)
                    }
                    if (splash) Splash()
                    detailKey?.let { id ->
                        // Keep the open card alive even when removing its last saved copy.
                        val card = remember(id) { online[id] }
                        if (card != null) {
                            OnlineDetails(card, favorites, laterKeys, { channel = it }, { chosen ->
                                change(prefs, chosen.title(), chosen)
                                revision++
                            }, { chosen -> toggleLater(chosen.title(), chosen) }) {
                                if (section == Section.ANIME || section == Section.RUTUBE) detailKey = null
                                else closeDetails()
                            }
                        } else snapshot.firstOrNull { it.title.key == id }?.let { item ->
                            key(id) { Details(item, supports(item.title), item.title.key in favorites, onlyUhd,
                                { toggle(item.title) }, ::closeDetails, item.title.key in bookmarks,
                                relatedTitles(item.title, snapshot.map { it.title }.filter {
                                    it.key !in detailTrail && (!onlyUhd || uhd.supports(it))
                                }), { next ->
                                    detailTrail = ArrayList(detailTrail + id)
                                    detailKey = next.key
                                },
                                id in laterKeys, { toggleLater(item.title) }) {
                                restart, source -> onPlay(item.title, restart, source)
                            } }
                        }
                    }
                }
            }
        }
        if (myChannels) ChannelList(channels, { myChannels = false }) { channel = it }
        channel?.let { current ->
            val saved = channels.any { it.id == current.id }
            ChannelPanel(current, saved, favorites, laterKeys, {
                val edit = channelPrefs.edit()
                if (saved) edit.remove(current.id) else edit.putString(current.id, current.name)
                edit.apply()
                channels = RutubeChannel.saved(channelPrefs.all)
            }, { video ->
                change(prefs, video.title(), video)
                revision++
            }, { video -> toggleLater(video.title(), video) }) { channel = null }
        }
        if (filtering) FiltersDialog(filters, years, active, hasTop,
            if (search) searchTitles(sectionItems, query) else sectionItems, { filtering = false }) { rating, period, tab ->
            filters = rating
            years = period
            shelf = tab
            filtering = false
            restoring = true
        }
    }
}

@Composable
private fun SettingsPanel(onlyUhd: Boolean, catalogTab: FocusRequester, nav: FocusRequester,
                          hasHistory: Boolean, onReload: () -> Unit, changeUhd: (Boolean) -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<Boolean>(false) }
    val cancel = remember { FocusRequester() }
    val reload = remember { FocusRequester() }
    Spacer(Modifier.height(48.dp))
    GlassButton(if (onlyUhd) "Только 4K · Вкл" else "Только 4K · Выкл",
        Modifier.size(340.dp, 72.dp).focusRequester(catalogTab)
            .focusProperties { left = nav }, primary = onlyUhd) {
        changeUhd(!onlyUhd)
    }
    Spacer(Modifier.height(20.dp))
    Txt("В каталоге останутся фильмы с подтверждённой версией 4K.", 24)
    Txt("Если декодер телевизора не поддерживает 4K, запуск будет заблокирован.", 22, color = Muted)
    Spacer(Modifier.height(42.dp))
    GlassButton("Перезагрузить приложение", Modifier.size(430.dp, 72.dp).focusRequester(reload)
        .focusProperties { left = nav; up = catalogTab }) {
        // Clearing the whole task while TalkBack/UIAutomator owns accessibility
        // focus crashes Android TV's ViewRootImpl on API 35. Recreating the
        // single activity reloads the app state without tearing down the task.
        onReload()
    }
    Spacer(Modifier.height(22.dp))
    if (hasHistory) {
        GlassButton("Очистить историю", Modifier.size(340.dp, 72.dp)
            .focusProperties { left = nav; up = reload }) { confirm = true }
    } else Txt("История просмотра пуста", 22, color = Muted)
    if (confirm) {
        Modal({ confirm = false }) {
            Text("Очистить историю?", fontWeight = FontWeight.Bold)
            Text("Сохранённые позиции просмотра будут удалены. Избранное останется.")
            Options {
                Choice("Отмена", modifier = Modifier.focusRequester(cancel)) { confirm = false }
                Choice("Очистить") {
                    confirm = false
                    reload.requestFocus()
                    // Explicit removals notify listeners on Android 8–10 as well.
                    for (name in listOf("playback", "anime_progress")) {
                        val store = context.getSharedPreferences(name, 0)
                        val edit = store.edit()
                        store.all.keys.forEach { edit.remove(it) }
                        edit.apply()
                    }
                }
            }
            LaunchedEffect(Unit) { cancel.requestFocus() }
        }
    }
}


private enum class Section(val label: String, val empty: String? = null) {
    HOME("Главная"), SEARCH("Поиск"), MOVIES("Фильмы"),
    POPULAR("Популярное", "Нет данных о популярности"), NEW("Новинки", "Нет подтверждённых данных о премьерах"),
    FAVORITES("Избранное"), RUTUBE("RUTUBE", "Нет подтверждённых источников для просмотра"),
    ANIME("AniLiberty", "Нет подтверждённых источников для просмотра"),
    HISTORY("История"), SETTINGS("Настройки")
}

@Composable
private fun playbackValues(name: String = "playback"): Map<String, *> {
    val prefs = LocalContext.current.getSharedPreferences(name, 0)
    var revision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, revision) { prefs.all }
}

private val coldStart = AtomicBoolean(true)

@Composable
private fun Splash() {
    val context = LocalContext.current
    val fade = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        delay(300)
        fade.animateTo(1f, tween(580))
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio != null && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
            !audio.isStreamMute(AudioManager.STREAM_SYSTEM) &&
            Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 0) == 1
        ) audio.playSoundEffect(AudioManager.FX_KEY_CLICK, .15f)
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { alpha = fade.value }) { Brand(72) }
    }
}

@Composable
private fun Brand(size: Int) {
    Text(buildAnnotatedString {
        append("CINE")
        withStyle(SpanStyle(color = Gold)) { append("BARM") }
        append("IX")
    }, color = Color.White, fontSize = size.sp, letterSpacing = (-.6).sp,
        maxLines = 1, fontWeight = FontWeight.Black)
}

@Composable
private fun Txt(label: String, size: Int, weight: FontWeight = FontWeight.Normal,
                color: Color = Color(0xFFF5F5F7), lines: Int = 1) {
    Text(label, color = color, fontSize = size.sp, fontWeight = weight,
        lineHeight = (size * 1.25f).sp, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Sidebar(active: Section, menu: Map<Section, FocusRequester>, lead: FocusRequester, enter: () -> Unit, select: (Section) -> Unit) {
    // BoxWithConstraints subcomposes this rail during layout. Request initial
    // focus only after its targets attach, once per rail, never on tab changes.
    LaunchedEffect(Unit) { menu.getValue(active).requestFocus() }
    val rail = RoundedCornerShape(39.dp)
    val d = LocalDensity.current.density
    Column(Modifier.padding(start = 21.dp, top = 13.dp, bottom = 13.dp).width(311.dp).fillMaxHeight()
        .clip(rail).background(Brush.linearGradient(listOf(Color(0xFF49382F), Color(0xFF252526),Color(0xFF352C27))))
        .background(Brush.radialGradient(listOf(Color(0xCCD38B47),Color(0x664D3021),Color.Transparent),
            Offset(122*d,980*d), 141*d)).border(1.dp,Color(0x33FFFFFF),rail).padding(horizontal = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(41.dp))
        Text(buildAnnotatedString {
            append("CINE")
            withStyle(SpanStyle(color = Gold)) { append("BAR") }
            append("MIX")
        },color = Color.White,fontWeight = FontWeight.ExtraBold,fontSize = 38.sp,
            lineHeight = 46.sp,maxLines = 1)
        Spacer(Modifier.height(49.dp))
        Box(Modifier.fillMaxWidth()) {
            SelectionLens(active)
            Column {
                for (entry in Section.values()) {
                    if (entry == Section.RUTUBE || entry == Section.HISTORY) Spacer(Modifier.height(10.dp))
                    SidebarItem(entry, entry == active, menu.getValue(entry), lead, enter, select)
                    Spacer(Modifier.height(5.dp))
                }
            }
        }
    }
}

// Keep each remote focus state in its own restart scope. An arrow press should
// not rebuild the gradients, logo and every vector icon in the navigation rail.
@Composable
private fun SidebarItem(entry: Section, current: Boolean, target: FocusRequester,
                        lead: FocusRequester, enter: () -> Unit, select: (Section) -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    val intensity = focusIntensity(focused)
    Row(Modifier.fillMaxWidth().height(76.dp).focusRequester(target)
        .onPreviewKeyEvent {
            if (it.key != Key.DirectionRight) false else {
                if (it.type == KeyEventType.KeyDown) enter()
                true
            }
        }.focusProperties { right = lead }.clip(CircleShape)
        .glassFocus(intensity, tint = !current).onFocusChanged { focused = it.isFocused }
        .semantics { selected = current }.clickable(role = Role.Button) { select(entry) }
        .padding(start = 31.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(entry)
        Spacer(Modifier.width(28.dp))
        Txt(entry.label,25,if (current || entry == Section.RUTUBE || entry == Section.ANIME) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun Symbol(section: Section) {
    Canvas(Modifier.size(32.dp)) {
        val u = size.width / 24f
        val pen = Stroke(1.65f * u)
        fun p(x: Int, y: Int) = Offset(x * u, y * u)
        fun ring(radius: Int, x: Int = 12, y: Int = 12) =
            drawCircle(Color.White, radius * u, p(x,y), style = pen)
        fun line(vararg points: Int) {
            val path = Path()
            path.moveTo(points[0]*u, points[1]*u)
            for (i in 2 until points.size step 2) path.lineTo(points[i]*u, points[i+1]*u)
            drawPath(path, Color.White, style = pen)
        }
        when (section) {
            Section.HOME -> { line(1,11,12,2,23,11); line(4,9,4,21,10,21,10,14,14,14,14,21,20,21,20,9) }
            Section.SEARCH -> { ring(7,10,10); line(15,15,22,22) }
            Section.MOVIES -> {
                line(2,2,22,2,22,22,2,22,2,2); line(6,2,6,22); line(18,2,18,22)
                for (i in 7..17 step 5) { line(2,i,6,i); line(18,i,22,i) }
                line(6,12,18,12)
            }
            Section.RUTUBE -> line(4,2,21,12,4,22,4,2)
            Section.ANIME -> { line(4,20,12,4,20,20); line(8,13,16,13); line(17,4,17,10); line(14,7,20,7) }
            Section.NEW -> line(12,1,15,9,23,12,15,15,12,23,9,15,1,12,9,9,12,1)
            Section.POPULAR -> line(12,1,17,12,20,8,21,15,18,20,12,22,6,20,3,15,5,8,8,12,12,1)
            Section.FAVORITES -> line(12,21,2,11,2,7,5,4,9,4,12,7,15,4,19,4,22,7,22,11,12,21)
            Section.HISTORY -> { ring(10); line(12,5,12,12,17,15) }
            Section.SETTINGS -> {
                ring(8); ring(3)
                for (i in 0..7) {
                    val angle = i * Math.PI / 4
                    val v = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
                    drawLine(Color.White, center + v * (8*u), center + v * (11*u), 3*u)
                }
            }
        }
    }
}

@Composable
private fun GlassButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false,
                        icon: String = "", compact: Boolean = false, click: () -> Unit) {
    var focus by remember { mutableStateOf<Boolean>(false) }
    val intensity = focusIntensity(focus)
    Box(modifier.onFocusChanged { focus = it.isFocused }
        .glassFocus(intensity, primary = primary).clip(CircleShape)
        .background(if (primary) PlayGlass else ClearGlass)
        .border(1.dp, if (primary) Color(0xFFFFF0C7) else Color(0x57F6D5BD), CircleShape)
        .semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = click), contentAlignment = Alignment.Center) {
        Txt(if (compact) icon else if (icon.isBlank()) label else "$icon  $label",
            if (LocalDensity.current.density >= 2f) (if (compact) 27 else 15) else if (compact) 35 else 22, if (primary) FontWeight.ExtraBold else FontWeight.Medium,
            if (primary) Color(0xFF171009) else Color.White)
    }
}

private val PlayGlass = Brush.linearGradient(
    0f to Color(0xFFFFF5DC), .76f to Color(0xFFFFCB77), 1f to Color(0xFFFFD68A)
)
private val ClearGlass = Brush.linearGradient(
    0f to Color(0x32FFFFFF), .46f to Color(0x0EFFFFFF), 1f to Color(0x23D9AA80)
)
private val GlassEase = CubicBezierEasing(.22f, .8f, .25f, 1f)

// The selected section stays visible while D-pad focus moves independently.
@Composable
private fun SelectionLens(active: Section) {
    val offset = with(LocalDensity.current) {
        // Round each spacer separately, as Column does on 720p panels.
        val gaps = listOf(Section.RUTUBE, Section.HISTORY).count { it.ordinal <= active.ordinal }
        active.ordinal * (76.dp.roundToPx() + 5.dp.roundToPx()) + gaps * 10.dp.roundToPx()
    }
    val y = animateFloatAsState(offset.toFloat(), tween(320, easing = GlassEase), label = "section")
    Box(Modifier.fillMaxWidth().height(76.dp).graphicsLayer { translationY = y.value }
        .shadow(10.dp, CircleShape, ambientColor = Gold, spotColor = Gold)
        .drawWithCache {
            val left = Brush.radialGradient(
                0f to Color(0xE3FF9708), .49f to Color(0x4AEF910F), 1f to Color.Transparent,
                center = Offset(size.width * .02f, size.height * .54f), radius = size.width * .73f)
            val right = Brush.radialGradient(listOf(Color(0x70FFA916), Color.Transparent),
                Offset(size.width * .85f, size.height * 1.15f), size.width * .65f)
            val sheen = Brush.linearGradient(
                0f to Color(0x35FFD58F), .23f to Color.Transparent, .46f to Color(0x2BFFEBB6),
                .68f to Color.Transparent, 1f to Color(0x2ED98D25))
            onDrawBehind {
                drawRect(right)
                drawRect(left)
                drawRect(sheen)
            }
        }.border(1.dp, Color(0x7AFFC763), CircleShape))
}

@Composable
private fun focusIntensity(focused: Boolean) = animateFloatAsState(
    if (focused) 1f else 0f, tween(if (focused) 180 else 120, easing = GlassEase), label = "focus"
)

// Read animation values in the draw phase. Keep focus bounds fixed and avoid
// recomposing the poster, its image request or the navigation tree on each frame.
private fun Modifier.glassFocus(intensity: State<Float>, poster: Boolean = false,
                               primary: Boolean = false, tint: Boolean = false) = drawWithCache {
    val radius = if (poster) 26.dp.toPx() else size.minDimension / 2f
    val rim = Stroke(3.dp.toPx())
    val inset = rim.width / 2f
    val inner = Size(size.width - rim.width, size.height - rim.width)
    val corner = CornerRadius(radius - inset)
    val light = Brush.verticalGradient(listOf(Color(0xFFFFF3CC), Gold, Color(0xFFFFE5A0)))
    val halo = Stroke(12.dp.toPx())
    val reflection = Stroke(6.dp.toPx())
    onDrawWithContent {
        val amount = intensity.value
        if (amount > 0f || primary) {
            drawRoundRect(Gold, cornerRadius = CornerRadius(radius),
                alpha = .12f * amount + if (primary) .08f else 0f, style = halo)
            if (tint) drawRoundRect(ClearGlass, cornerRadius = CornerRadius(radius), alpha = amount)
        }
        drawContent()
        if (amount > 0f) {
            drawRoundRect(Gold, cornerRadius = CornerRadius(radius), alpha = .32f * amount, style = reflection)
            drawRoundRect(light, Offset(inset, inset), inner, corner, alpha = amount, style = rim)
        }
    }
}

private fun Title.quality() = when (key) {
    "Q282456" -> "4K*"
    "Q1173161" -> "до 1920×800"
    "Q925587" -> "до 4096×1744"
    "Q825197" -> "1024×576"
    else -> ""
}

@Composable
private fun BoxScope.Art(title: Title, detail: Boolean = false) {
    AsyncImage(title.backdropUrl ?: title.posterUrl, null, contentScale = ContentScale.Crop,
        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(if (detail) 1f else .72f))
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
        0f to Ink, (if (detail) .15f else .28f) to Ink, .46f to Ink.copy(alpha = .7f), .73f to Color.Transparent))
        .background(Brush.verticalGradient(0f to Color.Transparent, .54f to Color.Transparent,
            1f to if (detail) Ink.copy(alpha = .93f) else Ink)))
}

@Composable
private fun Hero(title: Title, first: FocusRequester, info: FocusRequester, nav: FocusRequester, filters: FocusRequester,
                 rememberButton: (FocusRequester) -> Unit,
                 index: Int, count: Int, choose: (Int) -> Unit, details: () -> Unit, play: () -> Unit,
                 favorite: Boolean, toggle: () -> Unit) {
    val uhd = LocalDensity.current.density >= 2f
    Box(Modifier.fillMaxWidth().height(497.dp)) {
        Art(title)
        Column(Modifier.padding(top = if (uhd) 108.dp else 67.dp).width(if (uhd) 910.dp else 641.dp)) {
            Txt(title.name,if (uhd) 50 else 57,FontWeight.SemiBold)
            Txt("${title.year}  •  ${title.genre()}",if (uhd) 15 else 22,color = Color(0xFFD8CCBD))
            Spacer(Modifier.height(if (uhd) 10.dp else 16.dp))
            Box(Modifier.clip(Tile).background(Color(0x13FFFFFF)).border(1.dp,Color(0x44FFFFFF),Tile)
                .padding(horizontal = 13.dp, vertical = 6.dp)) {
                Txt(title.quality()+"  •  OPEN",if (uhd) 15 else 22,FontWeight.SemiBold,Color(0xFFFFD18B))
            }
            Spacer(Modifier.height(if (uhd) 5.dp else 9.dp))
            Box(Modifier.width(if (uhd) 401.dp else 641.dp)) { Txt(title.description,if (uhd) 15 else 24,lines = 2) }
        }
        Row(Modifier.offset(y = if (uhd) 289.5.dp else 322.dp),horizontalArrangement = Arrangement.spacedBy(if (uhd) 18.dp else 22.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Смотреть", Modifier.size(if (uhd) 171.dp else 227.dp,if (uhd) 70.dp else 79.dp).focusRequester(first).onFocusChanged { if (it.isFocused) rememberButton(first) }
                .focusProperties { left = nav; down = filters }, true,"▶",click = play)
            GlassButton("Подробнее", Modifier.size(if (uhd) 66.dp else 77.dp).focusRequester(info).onFocusChanged { if (it.isFocused) rememberButton(info) }, icon = "ⓘ", compact = true, click = details)
            GlassButton("Избранное", Modifier.size(if (uhd) 66.dp else 77.dp), icon = if (favorite) "♥\uFE0E" else "♡", compact = true, click = toggle)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp)) {
            repeat(count) { i ->
                var focus by remember { mutableStateOf<Boolean>(false) }
                Box(Modifier.size(32.dp,38.dp).onFocusChanged { focus = it.isFocused }
                    .semantics { contentDescription = "Баннер " + (i+1) }.clickable { choose(i) },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(14.dp).background(if (focus) Gold else if (index == i) Color.White else
                        Color.White.copy(alpha = .4f),CircleShape))
                }
            }
        }
    }
}

@Composable
private fun ShelfRow(entries: List<RatedTitle>, wide: Boolean, menu: FocusRequester, upTarget: FocusRequester?,
                     favorites: Set<String>, toggle: (Title) -> Unit, supports: (Title) -> Boolean, row: String, state: LazyListState,
                     targets: MutableMap<Pair<String, String>, FocusRequester>,
                     onCard: (String, String, Int, LazyListState) -> Unit, open: (Title) -> Unit) {
    val large = LocalDensity.current.density >= 2f
    val scope = rememberCoroutineScope()
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(if (large) 14.dp else 27.dp), contentPadding = PaddingValues(
        horizontal = if (wide) 0.dp else if (large) 14.dp else 24.dp, vertical = if (large) 14.dp else 24.dp)) {
        itemsIndexed(entries, key = { _, item -> item.title.key }) { index, item ->
            CatalogCard(item.title, wide, supports(item.title), item.title.key in favorites,
                Modifier.width(if (large) (if (wide) 495.dp else 285.dp) else if (wide) 487.dp else 272.dp)
                    .focusRequester(targets.getOrPut(row to item.title.key) { FocusRequester() })
                    .onFocusChanged {
                        if (it.isFocused) {
                            onCard(row, item.title.key, index, state)
                            // Reveal the outer gutter too, so the scaled focus ring stays inside the row.
                            if (index == entries.lastIndex && index > 0) scope.launch {
                                state.scrollToItem(index)
                            }
                        }
                    }
                    .onPreviewKeyEvent {
                        // Consume repeats at the right boundary before spatial focus search.
                        index == entries.lastIndex && it.key == Key.DirectionRight
                    }
                    .focusProperties {
                        if (index == 0) left = menu
                        if (upTarget != null) up = upTarget
                    }, { toggle(item.title) }) {
                    // D-pad scrolling can finish after focus was assigned.
                    onCard(row, item.title.key, index, state)
                    open(item.title)
                }
        }
    }
}

@Composable
private fun CatalogCard(title: Title, wide: Boolean, available: Boolean, favorite: Boolean,
                        modifier: Modifier, toggle: () -> Unit, open: () -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    val shape = RoundedCornerShape(26.dp)
    val intensity = focusIntensity(focused)
    Box(modifier.aspectRatio(if (wide) 16f / 9 else 2f / 3).glassFocus(intensity, poster = true).clip(shape)
        .onFocusChanged { focused = it.hasFocus }.background(Brush.linearGradient(listOf(Panel, Ink)))
        .border(1.dp, Color(0x48FFFFFF), shape)
        .onPreviewKeyEvent {
            if (it.key != Key.Menu) false else {
                if (it.type == KeyEventType.KeyUp) toggle()
                true
            }
        }.semantics { contentDescription = title.name }.clickable(role = Role.Button, onClick = open)) {
        AsyncImage(if (wide) title.backdropUrl ?: title.posterUrl else title.posterUrl, null, Modifier.matchParentSize().graphicsLayer {
            scaleX = 1f + .025f * intensity.value
            scaleY = scaleX
        },
            contentScale = if (!wide && title.key == "Q925587") ContentScale.Fit else ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,
            .4f to Color.Transparent, 1f to Color(0xF5101010))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val compact = LocalDensity.current.density >= 2f
            val animePoster = !wide && title.catalogProvider == "AniLiberty"
            Txt(title.name, if (compact && !animePoster) 18 else 24, FontWeight.SemiBold,
                lines = if (animePoster) 3 else 2)
            if (title.year > 0) Txt(title.year.toString(), if (compact && !animePoster) 13 else 17)
            if (!wide) Box(Modifier.background(Color(0x18FFFFFF),CircleShape).border(1.dp,Color(0x33FFE0A3),CircleShape)
                .padding(horizontal = 8.dp,vertical = 3.dp)) {
                Txt(title.catalogProvider ?: if (available) "OPEN" else "КАТАЛОГ",15,FontWeight.Bold,Color(0xFFFFE0B0))
            }
        }
        if (available && title.quality() == "4K*") Box(Modifier.align(Alignment.TopEnd).padding(9.dp)
            .background(Color(0xBB000000),CircleShape).padding(horizontal = 9.dp,vertical = 4.dp)) {
            Txt("4K*",16,FontWeight.ExtraBold,Gold)
        }
        if (favorite || focused) Box(Modifier.padding(10.dp).size(52.dp).background(Color(0x88000000),CircleShape),
            contentAlignment = Alignment.Center) { Txt(if (favorite) "♥\uFE0E" else "♡",32) }
    }
}

@Composable
private fun RowScope.SearchDialog(query: String, field: FocusRequester, nav: FocusRequester,
                                  filters: FocusRequester, submit: () -> Unit,
                                  editing: (Boolean) -> Unit, change: (String) -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    val clear = remember { FocusRequester() }
    Row(Modifier.weight(1f).fillMaxHeight().glassFocus(focusIntensity(focused))
        .background(ClearGlass, CircleShape).border(1.dp, Color(0x44FFFFFF), CircleShape)
        .padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(Section.SEARCH)
        Spacer(Modifier.width(14.dp))
        BasicTextField(query, { change(it.take(160)) },
            Modifier.weight(1f).focusRequester(field).focusProperties {
                left = nav; right = if (query.isBlank()) filters else clear; down = filters
            }
                .onFocusChanged { focused = it.hasFocus; editing(it.hasFocus) }.semantics { contentDescription = "Поиск по названию" },
            singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White,fontSize = 24.sp),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
            cursorBrush = SolidColor(Gold),keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { input ->
                Box { if (query.isEmpty()) Txt("Фильм, сериал или аниме",24,color = Muted); input() }
            })
        if (query.isNotBlank()) GlassButton("Очистить поиск", Modifier.size(54.dp).focusRequester(clear)
            .focusProperties { left = field; right = filters }, icon = "×", compact = true) {
            field.requestFocus()
            change("")
        }
    }
}

@Composable
private fun Options(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun Choice(label: String, active: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    val background = when {
        focused -> Gold
        active -> Color(0xFF463921)
        else -> Color(0xFF242730)
    }
    Box(
        modifier.clip(Tile).background(background)
            .onFocusChanged { focused = it.isFocused }
            .semantics { selected = active }
            .clickable(role = Role.Button, onClick = click)
            .heightIn(min = 40.dp).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (focused) Ink else if (active) Gold else Color.White,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Modal(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 700.dp).fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF352C27), Panel)))
                .border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

private data class FilterRow(val label: String, val value: String = "", val checked: Boolean = false,
                             val action: () -> Unit)

@Composable
private fun FiltersDialog(current: Filters, options: CatalogOptions, activeShelf: Shelf, hasTop: Boolean,
                          pool: List<RatedTitle>, close: () -> Unit, apply: (Filters, CatalogOptions, Shelf) -> Unit) {
    var draft by remember { mutableStateOf<CatalogOptions>(options) }
    var ratings by remember { mutableStateOf<Filters>(current) }
    var shelf by remember { mutableStateOf<Shelf>(activeShelf) }
    var page by remember { mutableStateOf<String>("quick") }
    var returnTo by remember { mutableStateOf<String>("") }
    val genres = remember(pool, options.genre) {
        listOf("Все жанры") + (pool.flatMap { it.title.genres() } + listOfNotNull(options.genre)).distinct().sorted()
    }
    val years = remember { listOf("Любой") + (java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) downTo 1900).map { it.toString() } }
    val sorts = linkedMapOf(CatalogOrder.DEFAULT to "По умолчанию", CatalogOrder.POPULAR to "Популярные",
        CatalogOrder.NEWEST to "Сначала новые", CatalogOrder.OLDEST to "Сначала старые",
        CatalogOrder.RATING to "По рейтингу", CatalogOrder.NAME to "По названию")
    val rows = mutableListOf<FilterRow>()
    var initial = 0
    fun back() {
        when (page) {
            "quick" -> close()
            "advanced" -> { page = "quick"; draft = options; ratings = current; shelf = activeShelf }
            else -> { returnTo = page; page = "advanced" }
        }
    }
    fun field(label: String, choices: List<String>, index: Int, change: (Int) -> Unit) {
        val selected = index.coerceAtLeast(0)
        if (page == "advanced") {
            if (label == returnTo) initial = rows.size
            rows += FilterRow(label, choices[selected] + "  ›") { page = label }
        } else if (page == label) {
            rows += FilterRow("‹  $label") { back() }
            initial = selected + 1
            choices.forEachIndexed { i, text ->
                rows += FilterRow(text, checked = selected == i) { change(i); back() }
            }
        }
    }
    if (page == "quick") {
        rows += FilterRow("Расширенный фильтр  ›") { returnTo = ""; page = "advanced" }
        genres.forEachIndexed { index, label ->
            val genre = label.takeUnless { index == 0 }
            if (options.genre == genre) initial = rows.size
            rows += FilterRow(label, checked = options.genre == genre) { apply(current, options.copy(genre = genre), activeShelf) }
        }
    } else {
        if (page == "advanced") rows += FilterRow("‹  Расширенный фильтр") { back() }
        field("Жанр", genres, genres.indexOf(draft.genre)) { draft = draft.copy(genre = genres[it].takeIf { _ -> it > 0 }) }
        field("Тип контента", Format.values().map { it.label }, draft.format.ordinal) { draft = draft.copy(format = Format.values()[it]) }
        val providers = listOf("Все источники", "RUTUBE", "AniLiberty", "Открытые источники")
        field("Источник", providers, providers.indexOf(draft.provider)) { i -> draft = draft.copy(provider = providers[i].takeIf { i > 0 }) }
        field("Год от", years, years.indexOf(draft.from.toString())) { draft = draft.copy(from = years[it].toIntOrNull()) }
        field("Год до", years, years.indexOf(draft.to.toString())) { draft = draft.copy(to = years[it].toIntOrNull()) }
        field("Рейтинг от", listOf("Любой") + (5..9).map { "$it / 10" }, (draft.minimum ?: 4) - 4) { i ->
            draft = draft.copy(minimum = (i + 4).takeIf { i > 0 })
        }
        field("Сортировка", sorts.values.toList(), sorts.keys.indexOf(draft.order)) {
            draft = draft.copy(order = sorts.keys.elementAt(it))
            ratings = ratings.copy(sortBy = null, byVotes = false)
        }
        if (page == "advanced") {
            rows += FilterRow("Сбросить всё") { draft = CatalogOptions(); ratings = Filters(); shelf = Shelf.CATALOG }
            rows += FilterRow("Применить") { apply(ratings, draft.normalized(), shelf) }
            rows += FilterRow("Только доступные", checked = draft.available) { draft = draft.copy(available = !draft.available) }
            rows += FilterRow("Посмотреть позже", checked = draft.later) { draft = draft.copy(later = !draft.later) }
        }
        val shelves = listOf("Каталог", "Лучшее на Кинопоиске") + if (hasTop) listOf("IMDb Top 250") else emptyList()
        field("Подборка", shelves, shelf.ordinal) { shelf = Shelf.values()[it] }
        val limits = listOf(0.0, 6.0, 7.0, 7.5, 8.0, 8.5, 9.0)
        for (src in Source.values()) {
            field(src.label, limits.map { if (it == 0.0) "Любой" else it.scoreText() + "+" },
                limits.indexOf(ratings.minimums[src])) { i ->
                ratings = ratings.copy(minimums = if (i == 0) ratings.minimums - src else ratings.minimums + (src to limits[i]))
            }
        }
        val orders = Source.values().flatMap { listOf(it to false, it to true) }
        field("Порядок по площадке", listOf("Не задан") + orders.map { (src, votes) ->
            src.label + if (votes) " · голоса" else " · рейтинг"
        }, orders.indexOfFirst { it.first == ratings.sortBy && it.second == ratings.byVotes } + 1) { i ->
            val order = orders.getOrNull(i - 1)
            ratings = ratings.copy(sortBy = order?.first, byVotes = order?.second ?: false)
            if (order != null) draft = draft.copy(order = CatalogOrder.DEFAULT)
        }
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val quick = page == "quick"
        val shape = RoundedCornerShape(if (quick) 20.dp else 28.dp)
        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(page) { detectTapGestures { back() } },
            contentAlignment = if (quick) Alignment.CenterEnd else Alignment.Center) {
            val height = maxHeight * if (quick) .72f else .85f
            key(page) {
                val list = rememberLazyListState((initial - 1).coerceAtLeast(0))
                var entered by remember { mutableStateOf<Boolean>(false) }
                val target = remember { FocusRequester() }
                LazyColumn(Modifier.padding(horizontal = 24.dp).width(if (quick) 310.dp else 620.dp)
                    .heightIn(max = height.coerceAtMost(if (quick) 490.dp else 780.dp))
                    .clip(shape).background(Brush.linearGradient(listOf(Color(0xFA544034), Color(0xFC161413))))
                    .border(1.dp, Color(0x55FFE6CC), shape),
                    state = list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    itemsIndexed(rows) { index, row ->
                        var focused by remember { mutableStateOf<Boolean>(false) }
                        val primary = row.label == "Применить"
                        val tile = RoundedCornerShape(14.dp)
                        Row(Modifier.fillMaxWidth().height(if (quick) 46.dp else 54.dp)
                            .then(if (index == initial) Modifier.focusRequester(target) else Modifier)
                            .onFocusChanged { focused = it.isFocused }.clip(tile)
                            .background(when { primary -> Gold; focused -> Color(0x33FFFFFF); else -> Color(0x08FFFFFF) })
                            .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFFFFE0A6) else Color(0x13FFFFFF), tile)
                            .semantics { selected = row.checked }.clickable(role = Role.Button, onClick = row.action)
                            .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (primary) Arrangement.Center else Arrangement.SpaceBetween) {
                            Text(row.label, color = if (primary) Ink else if (index == 0 || row.checked) Gold else Color.White,
                                fontSize = if (quick) 17.sp else 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (!primary) Text(if (row.checked) "✓" else row.value, color = Color(0xFFFFE0A6), fontSize = 17.sp, maxLines = 1)
                        }
                        if (index == initial && !entered) LaunchedEffect(Unit) { target.requestFocus(); entered = true }
                    }
                }
            }
        }
    }
}


// Keep full-size measurements and focus coordinates. Only the background under the
// modal passes through a smaller texture. At 1080p the blur samples 1/16 of the pixels.
private fun Modifier.backdropBlur(): Modifier = layout { measurable, bounds ->
    val w = bounds.maxWidth
    val h = bounds.maxHeight
    val smallW = (w + 3) / 4
    val smallH = (h + 3) / 4
    val layer = measurable.measure(Constraints.fixed(smallW, smallH))
    layout(w,h) {
        layer.placeWithLayer(0,0) {
            transformOrigin = TransformOrigin(0f,0f)
            scaleX = w.toFloat() / smallW
            scaleY = h.toFloat() / smallH
        }
    }
}.blur(2.5.dp).layout { measurable, bounds ->
    val w = bounds.maxWidth
    val h = bounds.maxHeight
    val content = measurable.measure(Constraints.fixed(w * 4,h * 4))
    layout(w,h) {
        content.placeWithLayer(0,0) {
            transformOrigin = TransformOrigin(0f,0f)
            scaleX = .25f
            scaleY = .25f
        }
    }
}

@Composable
private fun Details(item: RatedTitle, playable: Boolean, favorite: Boolean, onlyUhd: Boolean, toggle: () -> Unit,
                    close: () -> Unit, canRestart: Boolean, related: List<Title>, showRelated: (Title) -> Unit,
                    saved: Boolean, toggleLater: () -> Unit, play: (Boolean, Int) -> Unit) {
    val density = LocalDensity.current
    val detailHeight = (756f * density.density.coerceAtLeast(1f)).coerceAtMost(880f)
    val title = item.title
    val first = remember { FocusRequester() }
    val closeTarget = remember { FocusRequester() }
    val laterTarget = remember { FocusRequester() }
    val favoriteTarget = remember { FocusRequester() }
    val restartTarget = remember { FocusRequester() }
    val chooseSource = remember { FocusRequester() }
    val versions = remember(title, onlyUhd) { title.sourceOptions(onlyUhd) }
    val showSources = playable && versions.size > 1
    var picker by remember(title.key) { mutableStateOf<Boolean>(false) }
    var selectedSource by rememberSaveable(title.key) { mutableIntStateOf(-1) }
    val saveTarget = if (playable) favoriteTarget else first
    var suggestions by remember { mutableStateOf<Boolean>(false) }
    BackHandler(enabled = !picker && !suggestions, onBack = close)
    if (suggestions) {
        val top = remember { FocusRequester() }
        Modal({ suggestions = false }) {
            Text("Похожие фильмы", fontWeight = FontWeight.Bold)
            related.forEachIndexed { index, candidate ->
                Choice("${candidate.name} · ${candidate.year}", modifier =
                    if (index == 0) Modifier.focusRequester(top) else Modifier) {
                    suggestions = false
                    showRelated(candidate)
                }
            }
            LaunchedEffect(Unit) { top.requestFocus() }
        }
    }
    if (picker) {
        val current = remember { FocusRequester() }
        Modal({ picker = false }) {
            Text("Источник видео", fontWeight = FontWeight.Bold)
            Text("При недоступности выбранной версии плеер попробует другие совместимые источники.")
            for ((index, label) in listOf(IndexedValue(-1, "Авто · лучшее доступное качество")) + versions) {
                val selected = selectedSource == index
                Choice(label, selected,
                    if (selected) Modifier.focusRequester(current) else Modifier) {
                    selectedSource = index
                    picker = false
                    first.requestFocus()
                }
            }
            LaunchedEffect(Unit) { current.requestFocus() }
        }
    }
    // The prototype caps the dialog at 1800px including its border, even on UHD.
    CompositionLocalProvider(LocalDensity provides Density(density.density.coerceAtMost(1f), density.fontScale)) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }
            .background(Color(0x66000000)), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(30.dp)
            Box(Modifier.size(1798.dp,detailHeight.dp).clip(shape).background(Ink).border(1.dp,Color(0x44FFFFFF),shape)) {
                Art(title,true)
                GlassButton("Закрыть",Modifier.align(Alignment.TopEnd).padding(22.dp).size(54.dp)
                    .focusRequester(closeTarget).focusProperties {
                        left = first; down = first; right = closeTarget; up = closeTarget
                    },icon = "×",compact = true,click = close)
                Column(Modifier.align(Alignment.BottomStart).padding(start = 95.dp,bottom = 94.dp)
                    .width(if (showSources) 904.dp else 820.dp),
                    verticalArrangement = Arrangement.spacedBy(17.dp)) {
                    Txt(title.name,72,FontWeight.Bold)
                    Txt(listOfNotNull(title.year.toString(), title.original?.takeIf { it != title.name },
                        title.genres().joinToString(" · ").ifBlank { title.genre() }).joinToString("  ·  "),23,color = Color(0xFFE0CEBB))
                    if (title.description.isNotBlank()) Txt(title.description,26,lines = 3)
                    if (!playable) Txt("Нет подтверждённых источников для просмотра",23)
                    if (item.ratings.isNotEmpty()) Txt(item.ratings.values.joinToString("    ") {
                        it.source.label + " " + it.score.scoreText() + (it.votes?.let { n -> " ($n)" } ?: "") +
                            (it.asOf?.let { date -> " · $date" } ?: "")
                    } + " · Wikidata CC0",20,lines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (playable) GlassButton(if (canRestart) "Продолжить" else "Смотреть",
                            Modifier.size(if (canRestart) 220.dp else 200.dp, 77.dp).focusRequester(first)
                            .focusProperties {
                                left = first; right = favoriteTarget
                                up = closeTarget; down = laterTarget
                            },true,"▶") { play(false, selectedSource) }
                        GlassButton(if (favorite) "В избранном" else "В избранное", Modifier.size(236.dp,77.dp)
                            .focusRequester(saveTarget)
                            .focusProperties {
                                left = if (playable) first else saveTarget
                                right = when {
                                    playable && canRestart -> restartTarget
                                    showSources -> chooseSource
                                    else -> saveTarget
                                }
                                up = closeTarget; down = laterTarget
                            },
                            icon = if (favorite) "♥\uFE0E" else "♡",click = toggle)
                        if (playable && canRestart) {
                            GlassButton("С начала", Modifier.size(190.dp, 77.dp).focusRequester(restartTarget)
                                .focusProperties {
                                    left = saveTarget
                                    right = if (showSources) chooseSource else restartTarget
                                    up = closeTarget
                                    down = laterTarget
                                }) { play(true, selectedSource) }
                        }
                        if (showSources) {
                            GlassButton(if (selectedSource < 0) "Источник" else "Источник ${selectedSource + 1}",
                                Modifier.size(208.dp, 77.dp).focusRequester(chooseSource).focusProperties {
                                    left = if (canRestart) restartTarget else saveTarget
                                    right = chooseSource
                                    up = closeTarget
                                    down = laterTarget
                                }) { picker = true }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GlassButton(if (saved) "Убрать из «Позже»" else "Посмотреть позже",
                        Modifier.size(340.dp, 62.dp).focusRequester(laterTarget)
                            .focusProperties { up = first; down = laterTarget },
                            primary = saved, click = toggleLater)
                        if (related.isNotEmpty()) GlassButton("Похожие фильмы",
                            Modifier.size(270.dp, 62.dp).focusProperties { up = saveTarget }) { suggestions = true }
                    }
                }
                if (title.credit.isNotBlank()) Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 95.dp,vertical = 14.dp)) {
                    Txt(title.credit,17,color = Muted,lines = 3)
                }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        android.util.Log.i("CINEBARMIX", "DETAIL_OPEN")
        onDispose { android.util.Log.i("CINEBARMIX", "DETAIL_CLOSE") }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}

private enum class AnimeAction { SEARCH, FILTER, REFRESH }

@Composable
private fun AnimeControl(label: String, modifier: Modifier = Modifier, active: Boolean = false,
                         action: AnimeAction? = null, click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val color = when {
        focused -> Ink
        active || action != null -> Color.White
        else -> Muted
    }
    val fill = when {
        focused -> Color.White
        active -> Color(0xFF494951)
        action != null -> Color(0xFF252529)
        else -> Color.Transparent
    }
    Row(modifier.height(60.dp).onFocusChanged { focused = it.isFocused }
        .clip(CircleShape).background(fill)
        .semantics {
            contentDescription = label
            if (action == null) selected = active
        }.clickable(role = Role.Button, onClick = click),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (action != null) {
            Canvas(Modifier.size(28.dp)) {
                val u = size.width / 24f
                val stroke = Stroke(2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                fun line(x: Int, y: Int, ex: Int, ey: Int) = drawLine(color,
                    Offset(x*u, y*u), Offset(ex*u, ey*u), stroke.width, stroke.cap)
                when (action) {
                    AnimeAction.SEARCH -> {
                        drawCircle(color, 7*u, Offset(10*u, 10*u), style = stroke)
                        line(15, 15, 21, 21)
                    }
                    AnimeAction.FILTER -> {
                        line(3, 7, 6, 7)
                        line(11, 7, 21, 7)
                        line(3, 17, 13, 17)
                        line(18, 17, 21, 17)
                        drawCircle(color, 2.5f*u, Offset(8.5f*u, 7*u), style = stroke)
                        drawCircle(color, 2.5f*u, Offset(15.5f*u, 17*u), style = stroke)
                    }
                    AnimeAction.REFRESH -> {
                        drawArc(color, 0f, 317f, false, Offset(4*u, 4*u), Size(16*u, 16*u), style = stroke)
                        line(18, 2, 18, 7)
                        line(13, 7, 18, 7)
                    }
                }
            }
            if (action != AnimeAction.REFRESH) Spacer(Modifier.width(10.dp))
        }
        if (action != AnimeAction.REFRESH) Txt(label, 23, FontWeight.SemiBold, color)
    }
}

@Composable
private fun OnlinePanel(anime: Boolean, lead: FocusRequester, nav: FocusRequester, onlyUhd: Boolean,
                        cache: Map<String, List<OnlineCard>>, store: (OnlineFeed, List<OnlineCard>) -> Unit,
                        favorites: Set<String>, toggle: (OnlineCard) -> Unit, marked: List<OnlineCard>, showChannels: () -> Unit, addPage: (List<OnlineCard>) -> Unit, open: (OnlineCard) -> Unit) {
    val feeds = if (anime) listOf(aniFeed) else rtFeeds
    var feed by remember { mutableStateOf<OnlineFeed>(feeds.first()) }
    var marksOnly by remember { mutableStateOf<Boolean>(false) }
    var selection by remember { mutableStateOf<OnlineShelf?>(null) }
    var choosing by remember { mutableStateOf<Boolean>(false) }
    var videoSearch by remember { mutableStateOf<Boolean>(false) }
    var filterOpen by remember { mutableStateOf<Boolean>(false) }
    val references = remember { mutableMapOf<String, List<AnimeOption>>() }
    val browse = remember { FocusRequester() }
    val marksButton = remember { FocusRequester() }
    var refresh by remember { mutableIntStateOf(0) }

    if (anime) {
        Row(Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Txt("AniLiberty", 44, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Row(Modifier.background(Color(0xFF252529), CircleShape).padding(5.dp)) {
                AnimeControl("Релизы", Modifier.width(164.dp).focusRequester(lead)
                    .focusProperties { left = nav }, selection == null && !marksOnly) {
                    selection = null
                    marksOnly = false
                    refresh = 0
                }
                if (!onlyUhd) {
                    AnimeControl("Каталог", Modifier.width(170.dp).focusRequester(browse), selection != null) {
                        marksOnly = false
                        selection = OnlineShelf("Все релизы", "")
                    }
                    AnimeControl("Закладки", Modifier.width(184.dp).focusRequester(marksButton), marksOnly) {
                        selection = null
                        marksOnly = true
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (!onlyUhd) {
                AnimeControl("Поиск", Modifier.width(162.dp), action = AnimeAction.SEARCH) { choosing = true }
                val count = selection?.filters?.size ?: 0
                AnimeControl(if (count > 0) "Фильтры · $count" else "Фильтры",
                    Modifier.width(if (count > 0) 228.dp else 190.dp), action = AnimeAction.FILTER) { filterOpen = true }
                if (!marksOnly) AnimeControl("Обновить", Modifier.width(60.dp), action = AnimeAction.REFRESH) {
                    refresh++
                }
            }
        }
        if (onlyUhd) {
            Txt("Чтобы смотреть аниме, отключи «Только 4K» в настройках.", 24, color = Muted)
            return
        }
    } else {
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            feeds.forEachIndexed { index, option ->
                GlassButton(option.label, Modifier.size(244.dp, 66.dp)
                    .then(if (index == 0) Modifier.focusRequester(lead).focusProperties { left = nav } else Modifier),
                    primary = selection == null && !marksOnly && option == feed) {
                    selection = null; marksOnly = false; feed = option; refresh = 0
                }
            }
            GlassButton("Закладки", Modifier.size(200.dp, 66.dp).focusRequester(marksButton),
                primary = marksOnly) { selection = null; marksOnly = true }
            GlassButton("Обновить", Modifier.size(200.dp, 66.dp)) { marksOnly = false; refresh++ }
        }
        Spacer(Modifier.height(16.dp))
        if (onlyUhd) {
            Txt("Для этой ленты качество 4K не подтверждено. Отключи «Только 4K» в настройках.", 22)
            return
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassButton("Подборки · ${feed.label}",
                Modifier.size(345.dp, 62.dp).focusRequester(browse), primary = selection != null) {
                choosing = true
            }
            GlassButton("Мои каналы", Modifier.size(240.dp, 62.dp), click = showChannels)
            GlassButton("Искать в RUTUBE", Modifier.size(300.dp, 62.dp),
                primary = selection?.videoQuery != null) { videoSearch = true }
        }
    }
    if (filterOpen) AnimeFilters(selection?.filters.orEmpty(), references, { filterOpen = false }) { draft ->
        marksOnly = false
        selection = (selection ?: OnlineShelf("Все релизы", "")).copy(filters = draft)
        filterOpen = false
    }
    if (!anime) Spacer(Modifier.height(12.dp))
    if (choosing || videoSearch) CatalogPicker(feed, selection, videoSearch, {
        choosing = false
        videoSearch = false
    }) {
        videoSearch = false
        marksOnly = false
        selection = it
        choosing = false
    }
    val shelf = selection
    if (shelf != null) {
        BackHandler(!choosing && !filterOpen && !videoSearch) { selection = null; browse.requestFocus() }
        key(feed, shelf, refresh) { BrowsePages(feed, shelf, nav, favorites, addPage, open, toggle) {
            selection = null
            browse.requestFocus()
        } }
        return
    }
    key(feed, refresh, marksOnly) {
        val cards = if (marksOnly) marked.filter { it.anime == anime } else cache[feed.slug].orEmpty()
        var status by remember { mutableStateOf<String>("Загрузка…") }
        LaunchedEffect(Unit) {
            if (marksOnly) return@LaunchedEffect
            if (refresh == 0 && cards.isNotEmpty() && (!anime || cards.any { it.posterUrl != null })) {
                status = if (anime) "" else "Сохранённая подборка · ${cards.size}     Обновить — загрузить новые данные"
                return@LaunchedEffect
            }
            try {
                val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OnlineCatalog.load(feed) }
                if (fresh.isNotEmpty() || cards.isEmpty()) store(feed, fresh)
                status = if (fresh.isEmpty()) "Нет подходящих записей" else if (anime) "" else "Карточек · ${fresh.size}     OK · Подробнее"
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
              catch (_: Exception) { status = "Не удалось загрузить каталог. Проверь сеть и нажми «Обновить»." }
        }
        if (marksOnly) {
            LaunchedEffect(cards.size) { if (cards.isEmpty()) marksButton.requestFocus() }
            if (!anime || cards.isEmpty()) Txt(if (cards.isEmpty() && anime) "Нажми «Закладка» рядом с серией, чтобы она появилась здесь"
                else if (cards.isEmpty()) "Выбери серию и нажми OK, чтобы добавить закладку" else "С закладками · ${cards.size}",
                22, color = Muted)
        } else if (status.isNotEmpty()) Txt(status, 22, color = Muted)
        if (!anime) Spacer(Modifier.height(16.dp))
        if (anime) AnimeGrid(cards, nav, favorites, toggle, open)
        else OnlineRows(cards, nav, favorites, open)
    }
}

@Composable
private fun AnimeArt(url: String?, modifier: Modifier) {
    // The episode dialog is scrollable but not lazy. Load only visible images.
    var visible by remember { mutableStateOf(false) }
    Box(modifier.clip(Tile).background(Color(0x33171619)).onGloballyPositioned {
        visible = !it.boundsInWindow().isEmpty
    }, contentAlignment = Alignment.Center) {
        Txt("▶", 18, color = Color.White.copy(alpha = .55f))
        if (visible && url != null) AsyncImage(url, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun AnimeGrid(cards: List<OnlineCard>, nav: FocusRequester, favorites: Set<String>,
                      toggle: (OnlineCard) -> Unit, open: (OnlineCard) -> Unit, height: Int = 976) {
    // Fit two rows of five on the 1920 × 1080 reference canvas, including focus scaling.
    val columns = 5
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxWidth().height(height.dp),
        contentPadding = PaddingValues(horizontal = 30.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        gridItemsIndexed(cards, key = { _, card -> card.key }) { index, card ->
            var focused by remember { mutableStateOf(false) }
            val intensity = focusIntensity(focused)
            val shape = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent {
                    when (it.key) {
                        Key.DirectionRight -> index % columns == columns - 1 || index == cards.lastIndex
                        Key.Menu -> {
                            if (it.type == KeyEventType.KeyUp) toggle(card)
                            true
                        }
                        else -> false
                    }
                }
                .focusProperties { if (index % columns == 0) left = nav }
                .semantics { contentDescription = listOf(card.name, card.info).joinToString(", ") }
                .clickable(role = Role.Button) { open(card) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3).graphicsLayer {
                    scaleX = 1f + .035f * intensity.value
                    scaleY = scaleX
                }.clip(shape).background(Panel).border(if (focused) 4.dp else 1.dp,
                    if (focused) Color.White else Color(0x24FFFFFF), shape)) {
                    AsyncImage(card.posterUrl, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    if (card.key in favorites) Box(Modifier.align(Alignment.TopEnd).padding(12.dp)
                        .size(44.dp).background(Color(0xB0101010), CircleShape), contentAlignment = Alignment.Center) {
                        Txt("♥︎", 27, color = Color.White)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(54.dp)) {
                    Txt(card.name, 21, if (focused) FontWeight.Bold else FontWeight.Medium,
                        if (focused) Color.White else Color(0xFFE5E5EA), lines = 2)
                }
            }
        }
    }
}

@Composable
private fun OnlineRows(cards: List<OnlineCard>, nav: FocusRequester, favorites: Set<String>, open: (OnlineCard) -> Unit) {
    LazyColumn(Modifier.width(1410.dp).height(600.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(cards, key = { _, card -> card.key }) { _, card ->
            GlassButton((if (card.key in favorites) "♥  " else "") + card.name + "   ·   " + card.info,
                Modifier.fillMaxWidth().height(78.dp).focusProperties { left = nav }) { open(card) }
        }
    }
}

@Composable
private fun AnimeSheet(close: () -> Unit, width: Int = 680, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(32.dp)
        Column(Modifier.padding(28.dp).widthIn(max = width.dp).fillMaxWidth()
            .clip(shape).background(Color(0xFF19191D)).border(1.dp, Color(0x26FFFFFF), shape)
            .verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun AnimeButton(label: String, modifier: Modifier = Modifier, active: Boolean = false,
                        click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(modifier.height(58.dp).onFocusChanged { focused = it.isFocused }.clip(CircleShape)
        .background(if (focused) Color.White else if (active) Color(0xFF494951) else Color(0xFF303035))
        .clickable(role = Role.Button, onClick = click).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center) {
        Txt(label, 21, FontWeight.SemiBold, if (focused) Ink else Color.White)
    }
}

@Composable
private fun AnimeLine(label: String, modifier: Modifier = Modifier, value: String? = null,
                      checked: Boolean = false, art: String? = null, portrait: Boolean = false,
                      note: String = "", click: () -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val ink = if (focus) Ink else Color.White
    Row(modifier.fillMaxWidth().onFocusChanged { focus = it.isFocused }
        .clip(RoundedCornerShape(18.dp)).background(if (focus) Color.White else Color(0xFF27272C))
        .semantics { selected = checked }.clickable(role = Role.Button, onClick = click)
        .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (portrait) AnimeArt(art, Modifier.size(82.dp, 123.dp))
        else if (art != null) AnimeArt(art, Modifier.size(144.dp, 81.dp))
        Column(Modifier.weight(1f)) {
            Txt(label, 22, FontWeight.SemiBold, ink, lines = 2)
            if (note.isNotBlank()) Txt(note, 18, color = if (focus) Color.DarkGray else Muted, lines = 2)
        }
        if (value != null) {
            Box(Modifier.widthIn(max = 300.dp)) {
                Txt(value, 20, color = if (focus) Color.DarkGray else Muted, lines = 2)
            }
            Txt("›", 28, color = ink)
        } else if (checked) Txt("✓", 24, FontWeight.Bold, ink)
    }
}

@Composable
private fun AnimeFilters(current: Map<AnimeField, AnimeOption>, cache: MutableMap<String, List<AnimeOption>>,
                         close: () -> Unit, apply: (Map<AnimeField, AnimeOption>) -> Unit) {
    var draft by remember { mutableStateOf<Map<AnimeField, AnimeOption>>(current) }
    var page by remember { mutableStateOf<AnimeField?>(null) }
    var previous by remember { mutableStateOf<AnimeField>(AnimeField.GENRE) }
    fun back() {
        if (page == null) close() else page = null
    }
    key(page) {
        val target = remember { FocusRequester() }
        AnimeSheet(::back) {
            val field = page
            if (field == null) {
                Txt("Фильтры", 32, FontWeight.Bold)
                for (entry in AnimeField.values()) {
                    val value = draft[entry]
                    AnimeLine(entry.label, if (entry == previous) Modifier.focusRequester(target) else Modifier,
                        value = value?.label ?: "Любой вариант") {
                        previous = entry
                        page = entry
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnimeButton("Сбросить", Modifier.weight(1f)) { draft = emptyMap() }
                    AnimeButton("Применить", Modifier.weight(1f), active = true) { apply(draft.orderedYears()) }
                }
            } else {
                var options by remember { mutableStateOf<List<AnimeOption>?>(cache[field.reference]) }
                var failed by remember { mutableStateOf<Boolean>(false) }
                var attempt by remember { mutableIntStateOf(0) }
                LaunchedEffect(attempt) {
                    if (options != null) return@LaunchedEffect
                    failed = false
                    try {
                        val values = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            OnlineCatalog.options(field)
                        }
                        if (values.isEmpty()) failed = true else {
                            cache[field.reference] = values
                            options = values
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                      catch (_: Exception) { failed = true }
                }
                Txt(field.label, 32, FontWeight.Bold)
                AnimeLine("Без ограничений", Modifier.focusRequester(target), checked = draft[field] == null) {
                    draft = draft - field
                    page = null
                }
                if (failed) AnimeButton("Повторить загрузку", Modifier.fillMaxWidth()) {
                    target.requestFocus()
                    attempt++
                } else if (options == null) Txt("Загрузка…", 18, color = Muted)
                for (option in options.orEmpty()) {
                    AnimeLine(option.label, checked = option.value == draft[field]?.value) {
                        draft = draft + (field to option)
                        page = null
                    }
                }
            }
            LaunchedEffect(Unit) { target.requestFocus() }
        }
    }
}

@Composable
private fun CatalogPicker(feed: OnlineFeed, selected: OnlineShelf?, videoSearch: Boolean, close: () -> Unit, choose: (OnlineShelf) -> Unit) {
    val first = remember { FocusRequester() }
    if (feed == aniFeed || videoSearch) {
        var query by remember { mutableStateOf<String>(if (videoSearch) selected?.videoQuery.orEmpty() else selected?.url.orEmpty()) }
        fun submit() {
            val text = query.trim()
            if (videoSearch) {
                if (text.isNotBlank()) choose(OnlineShelf(text, "", videoQuery = text))
                return
            }
            choose(OnlineShelf(text.ifBlank { "Все релизы" }, text, selected?.filters.orEmpty()))
        }
        if (feed == aniFeed) {
            AnimeSheet(close, 780) {
                Txt("Поиск аниме", 32, FontWeight.Bold)
                var focused by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(18.dp)
                BasicTextField(query, { query = it.take(120) },
                    Modifier.fillMaxWidth().focusRequester(first).onFocusChanged { focused = it.isFocused }
                        .background(Color(0xFF29292E), shape)
                        .border(2.dp, if (focused) Color.White else Color.Transparent, shape).padding(20.dp)
                        .semantics { contentDescription = "Название аниме" },
                    singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 24.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
                    cursorBrush = SolidColor(Color.White), decorationBox = { input ->
                        Box {
                            if (query.isEmpty()) Txt("Название аниме", 24, color = Muted)
                            input()
                        }
                    })
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnimeButton("Отмена", Modifier.weight(1f), click = close)
                    AnimeButton(if (query.isBlank()) "Весь каталог" else "Найти", Modifier.weight(1f),
                        active = true, click = ::submit)
                }
                LaunchedEffect(Unit) { first.requestFocus() }
            }
            return
        }
        Modal(close) {
            Txt("Поиск видео на RUTUBE", 22, FontWeight.Bold)
            BasicTextField(query, { query = it.take(120) },
                Modifier.fillMaxWidth().focusRequester(first).background(Panel, Tile).padding(16.dp)
                    .semantics { contentDescription = "Название видео или канала" },
                singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 21.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
                cursorBrush = SolidColor(Gold))
            if (query.isBlank()) Txt("Введи название видео или канала", 18, color = Muted)
            else Choice("Найти", modifier = Modifier.fillMaxWidth()) { submit() }
            LaunchedEffect(Unit) { first.requestFocus() }
        }
        return
    }
    var options by remember { mutableStateOf<List<OnlineShelf>>(emptyList<OnlineShelf>()) }
    var status by remember { mutableStateOf<String>("Загрузка подборок…") }
    LaunchedEffect(feed) {
        try {
            options = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OnlineCatalog.collections(feed) }
            status = "Нет доступных подборок"
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { status = "Подборки не загрузились. Проверь сеть." }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(620.dp).fillMaxHeight(.82f).background(Panel, Tile).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Txt("Подборки · ${feed.label}", 23, FontWeight.Bold)
            if (options.isEmpty()) Txt(status, 18)
            else {
                var entered by remember { mutableStateOf<Boolean>(false) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(options, key = { _, option -> option.url }) { i, option ->
                        Choice(option.name, selected == option, Modifier.fillMaxWidth()
                            .then(if (i == 0) Modifier.focusRequester(first) else Modifier)) { choose(option) }
                        if (i == 0 && !entered) LaunchedEffect(Unit) { first.requestFocus(); entered = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowsePages(feed: OnlineFeed, shelf: OnlineShelf, nav: FocusRequester, favorites: Set<String>,
                        addPage: (List<OnlineCard>) -> Unit, open: (OnlineCard) -> Unit,
                        toggle: (OnlineCard) -> Unit, leave: () -> Unit) {
    val anime = feed == aniFeed
    var path by remember { mutableStateOf<List<String>>(listOf(if (anime || shelf.videoQuery != null || shelf.channelId != null) "1" else shelf.url)) }
    var requested by remember { mutableStateOf<List<String>?>(path) }
    var page by remember { mutableStateOf<CatalogPage?>(null) }
    var failed by remember { mutableStateOf<Boolean>(false) }
    LaunchedEffect(requested) {
        val target = requested ?: return@LaunchedEffect
        failed = false
        try {
            val data = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (anime) OnlineCatalog.catalogPage(shelf.url, target.last().toInt(), shelf.filters)
                else if (shelf.channelId != null) OnlineCatalog.channelPage(shelf.channelId, target.last().toInt())
                else if (shelf.videoQuery != null) OnlineCatalog.videoSearch(shelf.videoQuery, target.last().toInt())
                else OnlineCatalog.shelfPage(feed, target.last())
            }
            addPage(data.cards)
            path = target
            page = data
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { failed = true }
        requested = null
    }
    val next = page?.next?.takeUnless { it in path }
    if (anime) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                Txt(when {
                    failed -> "Не удалось загрузить каталог"
                    requested != null -> "Загрузка…"
                    page?.cards.isNullOrEmpty() -> "Ничего не найдено"
                    else -> "${shelf.name}  ·  Страница ${path.size}"
                }, 22, color = Muted)
            }
            AnimeButton(if (path.size == 1) "К релизам" else "Назад", Modifier.width(178.dp)) {
                if (path.size == 1) leave() else if (requested == null) requested = path.dropLast(1)
            }
            if (failed || next != null || path.size > 1) {
                AnimeButton(if (failed) "Повторить" else if (next != null) "Далее" else "В начало",
                    Modifier.width(178.dp)) {
                    if (requested == null) requested = if (next != null) path + next else path.take(1)
                }
            }
        }
        key(path) { AnimeGrid(page?.cards.orEmpty(), nav, favorites, toggle, open, height = 918) }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassButton(if (path.size > 1) "← Назад" else if (shelf.channelId != null) "Закрыть" else "К разделу", Modifier.size(175.dp, 56.dp)) {
            if (path.size == 1) leave() else if (requested == null) requested = path.dropLast(1)
        }
        GlassButton(when {
            requested != null -> "Загрузка…"
            next != null -> "Далее →"
            path.size > 1 -> "В начало"
            else -> "Обновить"
        }, Modifier.size(175.dp, 56.dp), primary = next != null) {
            if (requested == null) requested = if (next != null) path + next else path.take(1)
        }
        Txt(when {
            failed -> "Ошибка загрузки. Повтори переход или нажми «Обновить»."
            requested != null -> "Загрузка…"
            else -> "${shelf.name} · Стр. ${path.size} · " +
                if (page?.cards.isNullOrEmpty()) "Ничего не найдено" else "Записей: ${page?.total ?: page?.cards?.size}"
        }, 19, color = Muted)
    }
    Spacer(Modifier.height(12.dp))
    key(path) {
        val cards = page?.cards.orEmpty()
        if (shelf.videoQuery != null && cards.isNotEmpty()) VideoResults(cards, nav, favorites, open)
        else OnlineRows(cards, nav, favorites, open)
    }
}

@Composable
private fun VideoResults(cards: List<OnlineCard>, nav: FocusRequester, favorites: Set<String>, open: (OnlineCard) -> Unit) {
    var filter by remember(cards) { mutableStateOf<VideoFilter>(VideoFilter()) }
    var selecting by remember { mutableStateOf<Boolean>(false) }
    val channels = remember(cards) {
        cards.filter { it.channelId != null && it.channel != null }.groupBy { it.channelId }
            .values.sortedByDescending { it.size }
    }
    val results = remember(cards, filter) { cards.filter(filter::matches) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (channels.isNotEmpty()) {
            val channel = channels.firstOrNull { it.first().channelId == filter.channelId }?.first()?.channel
            GlassButton(channel?.take(28) ?: "Все каналы", Modifier.size(410.dp, 56.dp),
                primary = channel != null) { selecting = true }
        }
        listOf(0, 20, 40, 90).forEach { minutes ->
            Choice(if (minutes == 0) "Любая длина" else "От $minutes мин", filter.minutes == minutes) {
                filter = filter.copy(minutes = minutes)
            }
        }
        Txt("На странице · ${results.size}", 18, color = Muted)
    }
    if (selecting) Modal({ selecting = false }) {
        val first = remember { FocusRequester() }
        Txt("Каналы на этой странице", 20, FontWeight.Bold)
        Choice("Все каналы", filter.channelId == null, Modifier.fillMaxWidth().focusRequester(first)) {
            filter = filter.copy(channelId = null)
            selecting = false
        }
        LaunchedEffect(Unit) { first.requestFocus() }
        for (group in channels) {
            val card = group.first()
            Choice("${card.channel} · ${group.size}", card.channelId == filter.channelId, Modifier.fillMaxWidth()) {
                filter = filter.copy(channelId = card.channelId)
                selecting = false
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    if (results.isEmpty()) Txt("Сними ограничение по длительности или выбери другой канал.", 18)
    else key(filter) { OnlineRows(results, nav, favorites, open) }
}

@Composable
private fun ChannelList(channels: List<RutubeChannel>, close: () -> Unit, select: (RutubeChannel) -> Unit) {
    Modal(close) {
        val first = remember { FocusRequester() }
        Txt("Мои каналы · RUTUBE", 24, FontWeight.Bold)
        GlassButton("Назад", Modifier.size(170.dp, 54.dp).focusRequester(first), click = close)
        LaunchedEffect(channels.size) { first.requestFocus() }
        if (channels.isEmpty()) Text("Открой видео на RUTUBE, выбери канал и нажми «Сохранить канал».",
            color = Color.White, fontSize = 18.sp)
        for (entry in channels) key(entry.id) {
            Choice(entry.name, modifier = Modifier.fillMaxWidth()) { select(entry) }
        }
    }
}

@Composable
private fun ChannelPanel(channel: RutubeChannel, saved: Boolean, favorites: Set<String>, later: Set<String>,
                         save: () -> Unit, favorite: (OnlineCard) -> Unit, watchLater: (OnlineCard) -> Unit,
                         close: () -> Unit) {
    var selected by remember(channel.id) { mutableStateOf<OnlineCard?>(null) }
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Ink).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassButton(if (saved) "Убрать из моих" else "Сохранить канал",
                    Modifier.size(245.dp, 56.dp).focusRequester(first), primary = saved, click = save)
                Txt(channel.name, 24, FontWeight.Bold, lines = 2)
            }
            LaunchedEffect(Unit) { first.requestFocus() }
            BrowsePages(rtSearch, OnlineShelf("Видео", "", channelId = channel.id), first, favorites,
                {}, { selected = it }, favorite, close)
        }
    }
    selected?.let { video ->
        val dismiss = { selected = null }
        ReleaseDetails(video, video.key in favorites, video.key in later, { favorite(video) },
            { watchLater(video) }, {}, dismiss, dismiss)
    }
}

@Composable
private fun OnlineDetails(origin: OnlineCard, favorites: Set<String>, saved: Set<String>, openChannel: (RutubeChannel) -> Unit,
                          toggle: (OnlineCard) -> Unit, toggleLater: (OnlineCard) -> Unit, close: () -> Unit) {
    var current by remember(origin.key) { mutableStateOf<OnlineCard>(origin) }
    var choosing by remember(origin.key) { mutableStateOf<Boolean>(false) }
    var related by remember(origin.key) { mutableStateOf<List<OnlineCard>?>(null) }
    val card = current
    val favorite = card.key in favorites
    val later = card.key in saved
    fun back() {
        if (card.key == origin.key) close() else current = origin
    }
    key(card.key) {
        ReleaseDetails(card, favorite, later, { toggle(card) }, { toggleLater(card) },
            { choosing = true }, ::back, close, openChannel)
    }
    if (choosing) {
        FranchiseDialog(origin.id, card.key, related, { related = it }, { choosing = false }) { chosen ->
            if (chosen.key != card.key) current = if (chosen.key == origin.key) origin else chosen
            choosing = false
        }
    }
}

@Composable
private fun FranchiseDialog(id: String, selected: String, cached: List<OnlineCard>?,
                            loaded: (List<OnlineCard>) -> Unit, close: () -> Unit, choose: (OnlineCard) -> Unit) {
    var failed by remember { mutableStateOf<Boolean>(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, attempt) {
        if (cached != null) return@LaunchedEffect
        failed = false
        try {
            loaded(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { OnlineCatalog.franchise(id) })
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { failed = true }
    }
    AnimeSheet(close, 850) {
        val first = remember { FocusRequester() }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Txt("Сезоны и связанные релизы", 28, FontWeight.Bold) }
            AnimeButton("Назад", Modifier.width(144.dp).focusRequester(first), click = close)
        }
        LaunchedEffect(Unit) { first.requestFocus() }
        when {
            failed -> AnimeButton("Повторить загрузку", Modifier.fillMaxWidth()) { first.requestFocus(); attempt++ }
            cached == null -> Txt("Загрузка…", 20, color = Muted)
            cached.size < 2 -> Txt("Других доступных релизов нет", 20, color = Muted)
            else -> cached.forEach { entry ->
                AnimeLine(entry.name, checked = entry.key == selected, art = entry.posterUrl,
                    portrait = true, note = entry.info) { choose(entry) }
            }
        }
    }
}

@Composable
private fun AnimeRelease(card: OnlineCard, favorite: Boolean, later: Boolean, toggle: () -> Unit,
                         toggleLater: () -> Unit, choose: () -> Unit, back: () -> Unit, close: () -> Unit,
                         play: ((Episode?, List<Episode>) -> Unit)?) {
    AnimeSheet(back, 1120) {
        val watch = remember { FocusRequester() }
        val save = remember { FocusRequester() }
        val values = playbackValues()
        val resume = OnlineLibrary.resumeEpisode(card, values)
        val position = values[card.key] as? Long ?: 0L
        var expanded by remember { mutableStateOf(false) }
        EpisodeList(card, play) { episodes ->
            val start = resume?.takeIf { position > 0 } ?: episodes.firstOrNull()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                AnimeArt(card.posterUrl, Modifier.size(224.dp, 336.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Txt(card.name, 36, FontWeight.Bold, lines = 3)
                    if (card.info.isNotBlank()) Txt(card.info.replace("Серий · ", "Серий "), 21, color = Muted)
                    if (play != null && start != null) {
                        val label = if (position > 0 && resume != null)
                            "Продолжить · ${resume.label.substringBefore(" · ")} · ${CinemaTime.format(position)}"
                        else "Смотреть · ${start.label.substringBefore(" · ")}"
                        AnimeButton("▶  $label", Modifier.fillMaxWidth().focusRequester(watch), active = true) { play(start, episodes) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AnimeButton(if (favorite) "✓  В избранном" else "В избранное",
                            Modifier.weight(1f).focusRequester(save), active = favorite, click = toggle)
                        AnimeButton(if (later) "✓  Посмотреть позже" else "Посмотреть позже",
                            Modifier.weight(1f), active = later, click = toggleLater)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AnimeButton("Сезоны и связанные релизы", Modifier.weight(1f), click = choose)
                        AnimeButton("Закрыть", Modifier.width(160.dp), click = close)
                    }
                }
            }
            // Only choose initial focus once. A late response must not interrupt D-pad navigation.
            LaunchedEffect(Unit) {
                if (play != null && start != null) watch.requestFocus() else save.requestFocus()
            }
            if (card.description.isNotBlank()) {
                var focused by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                    .clip(Tile).background(if (focused) Color(0xFF39393E) else Color.Transparent)
                    .clickable(role = Role.Button) { expanded = !expanded }.padding(12.dp)) {
                    Txt(card.description, 21, color = if (focused) Color.White else Muted,
                        lines = if (expanded) Int.MAX_VALUE else 3)
                    if (card.description.length > 150 || focused) Txt(if (expanded) "Свернуть" else "Подробнее",
                        18, FontWeight.SemiBold)
                }
            }
            if (play == null) Txt("Для просмотра отключи «Только 4K» в настройках.", 20, color = Muted)
            Txt("Серии", 28, FontWeight.Bold)
        }
    }
}

@Composable
private fun ReleaseDetails(card: OnlineCard, favorite: Boolean, later: Boolean, toggle: () -> Unit,
                           toggleLater: () -> Unit, choose: () -> Unit, back: () -> Unit, close: () -> Unit,
                           openChannel: ((RutubeChannel) -> Unit)? = null) {
    val context = LocalContext.current
    val only4k = context.getSharedPreferences("settings", 0).getBoolean("only4k", false)
    val player = when {
        only4k -> null
        card.anime -> AnimePlayerActivity::class.java
        else -> onlinePlayer
    }
    val play = player?.let { activity ->
        { episode: Episode?, episodes: List<Episode> ->
            context.startActivity(Intent(context, activity)
                .putExtra("historyCard", OnlineLibrary.encode(listOf(card)))
                .putExtra("title", card.name.take(200))
                .putExtra("subtitle", listOfNotNull(card.provider, episode?.label?.take(160)).joinToString(" · "))
                .putExtra("id", if (card.anime) card.id else episode?.key ?: card.id)
                .putExtra("episode", episode?.key).apply {
                    if (!card.anime && episode != null && episodes.size > 1) {
                        // Bound the Binder payload even for long, paginated shows.
                        val start = (episodes.indexOfFirst { it.key == episode.key } - 100).coerceIn(0, (episodes.size - 200).coerceAtLeast(0))
                        val window = episodes.drop(start).take(200)
                        putStringArrayListExtra("videoIds", ArrayList(window.map { it.key }))
                        putStringArrayListExtra("videoLabels", ArrayList(window.map { it.label.take(160) }))
                    }
                })
        }
    }
    if (card.anime) {
        AnimeRelease(card, favorite, later, toggle, toggleLater, choose, back, close, play)
        return
    }
    Modal(back) {
        val first = remember { FocusRequester() }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt(card.name, 24, FontWeight.Bold, lines = 2)
                Txt(listOf(card.provider, card.info).filter { it.isNotBlank() }.joinToString(" · "), 18, color = Muted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(if (favorite) "В избранном" else "В избранное",
                Modifier.size(190.dp, 56.dp).focusRequester(first), primary = favorite, click = toggle)
            GlassButton(if (later) "Убрать из «Позже»" else "Посмотреть позже",
                Modifier.size(240.dp, 56.dp), primary = later, click = toggleLater)
            GlassButton("Закрыть", Modifier.size(135.dp, 56.dp), click = close)
        }
        LaunchedEffect(Unit) { first.requestFocus() }
        if (play != null) {
            val values = playbackValues()
            val resume = OnlineLibrary.resumeEpisode(card, values)
            val position = values[card.key] as? Long ?: 0L
            val single = card.seriesUrl == null
            Txt("Тестовый плеер RUTUBE · возможна реклама", 17, color = Gold)
            if (position > 0 && (single || resume != null)) {
                val time = android.text.format.DateUtils.formatElapsedTime(position / 1000)
                val label = listOfNotNull("Продолжить", resume?.label?.take(36), time).joinToString(" · ")
                GlassButton(label, Modifier.fillMaxWidth().height(56.dp), primary = true) {
                    val queue = OnlineLibrary.markedEpisodes(values["queue/${card.key}"] as? String, resume?.key)
                    play(resume, queue)
                }
            } else if (single) {
                GlassButton("Смотреть", Modifier.size(220.dp, 56.dp), primary = true) { play(null, emptyList()) }
            }
        }
        if (openChannel != null) RutubeChannel.from(card.channelId, card.channel)?.let { author ->
            GlassButton("Канал · " + author.name.take(36), Modifier.fillMaxWidth().height(56.dp)) { openChannel(author) }
        }
        if (card.description.isNotBlank()) Text(card.description.take(500), color = Color.White, fontSize = 17.sp)
        if (play == null) Txt(if (only4k) "Для просмотра отключи «Только 4K» в настройках."
            else "Просмотр RUTUBE доступен в Player Preview", 17, color = Gold)
        if (card.seriesUrl != null) EpisodeList(card, play)
    }
}

@Composable
private fun EpisodeList(card: OnlineCard, play: ((Episode?, List<Episode>) -> Unit)?,
                        header: (@Composable (List<Episode>) -> Unit)? = null) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("episode_marks", 0) }
    val key = card.markKey
    var bookmark by remember(key) { mutableStateOf<String?>(prefs.getString(key, null)) }
    var season by remember(key) { mutableStateOf<Int?>(null) }
    val savedList = remember(key) { OnlineLibrary.markedEpisodes(prefs.getString("list/$key", null), bookmark) }
    var entries by remember(key) { mutableStateOf<List<Episode>>(savedList) }
    var cached by remember(key) { mutableStateOf<Boolean>(savedList.isNotEmpty()) }
    var next by remember(key) { mutableStateOf<String?>(if (cached) prefs.getString("next/$key", null) else null) }
    var pending by remember(key) { mutableStateOf<Boolean>(!cached) }
    var error by remember { mutableStateOf<Boolean>(false) }
    val visited = remember { mutableSetOf<String?>() }
    var focusAfter by remember { mutableStateOf<String?>(null) }
    fun saveMark() {
        prefs.edit().apply {
            putString(key, bookmark)
            if (bookmark == null) {
                remove("card/$key")
                remove("list/$key")
                remove("next/$key")
            } else if (entries.any { it.key == bookmark }) {
                putString("card/$key", OnlineLibrary.encode(listOf(card)))
                putString("list/$key", OnlineLibrary.saveEpisodes(entries))
                putString("next/$key", next)
            }
        }.apply()
    }
    var refresh by remember { mutableStateOf<Boolean>(false) }
    LaunchedEffect(pending) {
        if (!pending) return@LaunchedEffect
        val url = if (refresh) null else next
        try {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                OnlineCatalog.series(card, url)
            }
            if (refresh) {
                visited.clear()
                entries = emptyList()
                cached = false
            }
            visited.add(url)
            val added = result.entries.filter { episode -> entries.none { it.key == episode.key } }
            if (url != null || refresh || error) focusAfter = added.firstOrNull()?.key
            if (refresh || added.isNotEmpty()) season = null
            entries = orderedEpisodes(entries + added)
            next = result.next?.takeUnless { it in visited }
            if (bookmark != null) saveMark()
            error = false
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { error = true }
        pending = false
    }
    header?.invoke(entries)
    if (card.anime) {
        // Let Android finish handing focus to the dialog before laying out every episode.
        val window = LocalWindowInfo.current
        var showEpisodes by remember(window) { mutableStateOf(false) }
        LaunchedEffect(window) {
            snapshotFlow { window.isWindowFocused }.first { it }
            showEpisodes = true
        }
        if (!showEpisodes) return
        if (cached || entries.any { it.key == bookmark }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (entries.any { it.key == bookmark }) {
                    AnimeButton("К закладке", Modifier.width(200.dp)) { focusAfter = bookmark }
                }
                if (cached) AnimeButton(if (pending) "Загрузка…" else "Обновить серии", Modifier.width(240.dp)) {
                    if (!pending) {
                        refresh = true
                        pending = true
                    }
                }
            }
        }
        entries.forEach { episode ->
            key(episode.key) {
                val target = remember { FocusRequester() }
                val marked = bookmark == episode.key
                fun mark() {
                    bookmark = if (marked) null else episode.key
                    saveMark()
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AnimeLine(if (play == null) episode.label else "▶  ${episode.label}",
                        Modifier.weight(1f).focusRequester(target), art = animeImageUrl(episode.previewPath),
                        note = episode.details, checked = marked && play == null) {
                        if (play != null) play(episode, entries) else mark()
                    }
                    if (play != null) AnimeButton(if (marked) "✓  В закладках" else "Закладка",
                        Modifier.width(208.dp), active = marked, click = ::mark)
                }
                if (focusAfter == episode.key) LaunchedEffect(Unit) {
                    target.requestFocus()
                    focusAfter = null
                }
            }
        }
        when {
            error -> AnimeButton("Повторить загрузку серий", Modifier.fillMaxWidth()) { pending = true }
            pending && !cached -> Txt("Загрузка серий…", 20, color = Muted)
            entries.isEmpty() -> Txt("Нет доступных серий", 20, color = Muted)
        }
        return
    }
    if (cached) Txt("Сохранённый список серий", 16, color = Muted)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (entries.any { it.key == bookmark }) {
            GlassButton("К закладке", Modifier.size(190.dp, 52.dp)) {
                season = entries.firstOrNull { it.key == bookmark }?.season
                focusAfter = bookmark
            }
        }
        if (cached) GlassButton(if (refresh && pending) "Загрузка…" else "Обновить серии",
            Modifier.size(230.dp, 52.dp)) {
            if (!pending) {
                refresh = true
                pending = true
            }
        }
    }
    if (entries.isNotEmpty()) Txt(if (play == null) "OK · Поставить или снять закладку"
        else "OK · Закладка     → · Смотреть", 16, color = Muted)
    val seasons = remember(entries) { entries.mapNotNull { it.season }.distinct().sorted() }
    if (seasons.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Все", season == null) { season = null }
            for (value in seasons) key(value) {
                Choice("Сезон $value", season == value) { season = value }
            }
        }
    }
    entries.filter { season == null || it.season == season }.forEach { episode ->
        key(episode.key) {
            val target = remember { FocusRequester() }
            val marked = bookmark == episode.key
            var focus by remember { mutableStateOf<Boolean>(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).focusRequester(target).onFocusChanged { focus = it.isFocused }
                    .background(if (focus) Color(0x33FFFFFF) else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) {
                        bookmark = if (marked) null else episode.key
                        saveMark()
                    }.padding(12.dp)) {
                    Text((if (marked) "★  " else "") + episode.label, color = if (focus || marked) Gold else Color.White, fontSize = 18.sp)
                    if (episode.details.isNotBlank()) Txt(episode.details, 16, color = Muted)
                }
                if (play != null) GlassButton("Смотреть", Modifier.size(160.dp, 52.dp)) { play(episode, entries) }
            }
            if (focusAfter == episode.key) LaunchedEffect(Unit) {
                target.requestFocus()
                focusAfter = null
            }
        }
    }
    if (error) Txt("Не удалось загрузить список серий", 16, color = Muted)
    if (next != null || error || pending) {
        GlassButton(when {
            pending -> "Загрузка…"
            error -> "Повторить"
            else -> "Ещё серии"
        }, Modifier.size(230.dp, 56.dp)) {
            if (!pending) {
                if (!error) refresh = false
                pending = true
            }
        }
    } else if (entries.isEmpty()) Txt("Нет доступных серий", 17)
}
