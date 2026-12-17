package com.cinebarmix.ratings

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.platform.LocalDensity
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
    fun toggle(title: Title) {
        val key = title.key
        if (key in favorites) prefs.edit().remove(key).apply() else prefs.edit().putBoolean(key, true).apply()
        revision++
    }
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
    var onlyUhd by remember(settings) { mutableStateOf(settings.getBoolean("only4k", false)) }
    val uhd = remember { SmartSourceEngine(only4k = true) }
    val bookmarks = playbackKeys()
    val laterPrefs = remember(context) { context.getSharedPreferences("watch_later", 0) }
    var laterKeys by remember { mutableStateOf(laterPrefs.all.keys.toSet()) }
    val hasTop = orderedIds.any { it.isNotBlank() }
    val active = if (!hasTop && shelf == Shelf.IMDB) Shelf.CATALOG else shelf
    // Hold ranking changes while the keyboard or a modal owns focus.
    var snapshot by remember { mutableStateOf<List<RatedTitle>>(items) }
    LaunchedEffect(items, editing, detailKey, filtering) {
        if (!editing && detailKey == null && !filtering) snapshot = items
    }
    val collection = remember(snapshot, orderedIds, active) {
        when (active) {
            Shelf.CATALOG -> snapshot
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
    val remaining = remember(showWide, results, primary) {
        if (showWide) results.filterNot { it in primary } else emptyList()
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
    var detailTrail by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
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
            if (remaining.isNotEmpty()) otherRow.scrollToItem(0)
            if (continued.isNotEmpty()) resumeRow.scrollToItem(0)
        }
    }
    LaunchedEffect(restoring, section, results, continued) {
        if (!restoring) return@LaunchedEffect
        val origin = anchor
        if (origin != null && origin.screen == section.name) {
            val (row, state) = when (origin.row) {
                "resume" -> continued to resumeRow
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
                            if (!home) {
                                Spacer(Modifier.height(if (large) 12.dp else 24.dp))
                                Txt(section.label, if (large) 30 else 46, FontWeight.Bold)
                                if (section == Section.NEW) Txt("Доступные фильмы по году выхода", 20, color = Muted)
                                if (section == Section.POPULAR) Txt("По наибольшему числу голосов на одной площадке", 20, color = Muted)
                                if (search) Txt("Найди то, что хочется посмотреть", if (large) 13 else 20, color = Muted)
                            }
                            if (section == Section.SETTINGS) {
                                SettingsPanel(onlyUhd, catalogTab, nav, bookmarks.isNotEmpty(), onReload = {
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
                            key(scrollKey) {
                                if (results.isEmpty()) Txt(section.empty ?: if (query.isBlank()) "Пока здесь ничего нет."
                                    else "Ничего не найдено в загруженном каталоге. Попробуйте другое название или меньше слов.", 24)
                                else ShelfRow(primary, showWide || section == Section.HISTORY, nav,
                                    if (search) field else catalogTab, favorites, ::toggleFromShelf, supports,
                                    "main", mainRow, cardTargets, ::rememberCard, ::open)
                                if (home && continued.isNotEmpty()) {
                                    Txt("Продолжить просмотр", if (large) 22 else 35, FontWeight.SemiBold)
                                    ShelfRow(continued, true, nav, null, favorites, ::toggleFromShelf, supports,
                                        "resume", resumeRow, cardTargets, ::rememberCard, ::open)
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
                        snapshot.firstOrNull { it.title.key == id }?.let { item ->
                            key(id) { Details(item, supports(item.title), item.title.key in favorites, onlyUhd,
                                { toggle(item.title) }, ::closeDetails, item.title.key in bookmarks,
                                relatedTitles(item.title, snapshot.map { it.title }.filter {
                                    it.key !in detailTrail && (!onlyUhd || uhd.supports(it))
                                }), { next ->
                                    detailTrail = ArrayList(detailTrail + id)
                                    detailKey = next.key
                                },
                                id in laterKeys, {
                                    if (id in laterKeys) laterPrefs.edit().remove(id).apply()
                                    else laterPrefs.edit().putBoolean(id, true).apply()
                                    laterKeys = laterPrefs.all.keys.toSet()
                                }) {
                                restart, source -> onPlay(item.title, restart, source)
                            } }
                        }
                    }
                }
            }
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
    var confirm by remember { mutableStateOf(false) }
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
                    val playback = context.getSharedPreferences("playback", 0)
                    // Explicit removals notify listeners on Android 8–10 as well.
                    val edit = playback.edit()
                    playback.all.keys.forEach { edit.remove(it) }
                    edit.apply()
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
private fun playbackKeys(): Map<String, Long> {
    val prefs = LocalContext.current.getSharedPreferences("playback", 0)
    var revision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, revision) {
        val values = prefs.all
        values.mapNotNull { (key, value) ->
            if (value is Long && value > 0 && !key.startsWith("seen/"))
                key to (values["seen/$key"] as? Long ?: 0L)
            else null
        }.toMap()
    }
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
        AsyncImage(if (wide) title.backdropUrl else title.posterUrl, null, Modifier.matchParentSize().graphicsLayer {
            scaleX = 1f + .025f * intensity.value
            scaleY = scaleX
        },
            contentScale = if (!wide && title.key == "Q925587") ContentScale.Fit else ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,
            .4f to Color.Transparent, 1f to Color(0xF5101010))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val compact = LocalDensity.current.density >= 2f
            Txt(title.name, if (compact) 18 else 24, FontWeight.SemiBold, lines = 2)
            Txt(title.year.toString(), if (compact) 13 else 17)
            if (!wide) Box(Modifier.background(Color(0x18FFFFFF),CircleShape).border(1.dp,Color(0x33FFE0A3),CircleShape)
                .padding(horizontal = 8.dp,vertical = 3.dp)) {
                Txt(if (available) "OPEN" else "КАТАЛОГ",15,FontWeight.Bold,Color(0xFFFFE0B0))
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
    var draft by remember { mutableStateOf(options) }
    var ratings by remember { mutableStateOf(current) }
    var shelf by remember { mutableStateOf(activeShelf) }
    var page by remember { mutableStateOf("quick") }
    var returnTo by remember { mutableStateOf("") }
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
                var entered by remember { mutableStateOf(false) }
                val target = remember { FocusRequester() }
                LazyColumn(Modifier.padding(horizontal = 24.dp).width(if (quick) 310.dp else 620.dp)
                    .heightIn(max = height.coerceAtMost(if (quick) 490.dp else 780.dp))
                    .clip(shape).background(Brush.linearGradient(listOf(Color(0xFA544034), Color(0xFC161413))))
                    .border(1.dp, Color(0x55FFE6CC), shape),
                    state = list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    itemsIndexed(rows) { index, row ->
                        var focused by remember { mutableStateOf(false) }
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
    var picker by remember(title.key) { mutableStateOf(false) }
    var selectedSource by rememberSaveable(title.key) { mutableIntStateOf(-1) }
    val saveTarget = if (playable) favoriteTarget else first
    var suggestions by remember { mutableStateOf(false) }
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
