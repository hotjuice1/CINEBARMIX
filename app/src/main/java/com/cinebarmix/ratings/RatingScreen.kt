package com.cinebarmix.ratings

import android.content.SharedPreferences
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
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
import java.text.NumberFormat
import java.util.Locale

private val Gold = Color(0xFFE5B85C)
private val Ink = Color(0xFF0B0C10)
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
private val Source.badge get() = if (this == Source.KINOPOISK) "КП" else label
private val Source.tint get() = when (this) {
    Source.KINOPOISK -> Color(0xFFFF580A)
    Source.IMDB -> Gold
    Source.TMDB -> Color(0xFFD0D5E0)
}
private fun Double.scoreText() = String.format(Locale.ROOT, "%.1f", this)
private fun Title.caption() = listOfNotNull(
    if (kind == Kind.MOVIE) "Фильм" else "Сериал",
    year.takeIf { it > 0 }
).joinToString("  ·  ")

@Composable
fun RatingScreen(items: List<RatedTitle>, orderedIds: List<String>, supports: (Title) -> Boolean, onPlay: (Title) -> Unit) {
    var section by rememberSaveable { mutableStateOf<Section>(Section.HOME) }
    var shelf by rememberSaveable { mutableStateOf<Shelf>(Shelf.CATALOG) }
    var query by rememberSaveable { mutableStateOf<String>("") }
    var filters by remember { mutableStateOf<Filters>(Filters()) }
    var years by remember { mutableStateOf<Years>(Years()) }
    var searching by remember { mutableStateOf<Boolean>(false) }
    var filtering by remember { mutableStateOf<Boolean>(false) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var splash by remember { mutableStateOf<Boolean>(coldStart.compareAndSet(true, false)) }
    val menu = remember { Section.values().associateWith { FocusRequester() } }
    val catalogTab = remember { FocusRequester() }
    val hero = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val bookmarks = playbackKeys()
    val hasTop = orderedIds.any { it.isNotBlank() }
    val active = if (!hasTop && shelf == Shelf.IMDB) Shelf.CATALOG else shelf
    val collection = remember(items, orderedIds, active) {
        when (active) {
            Shelf.CATALOG -> items
            Shelf.KINOPOISK -> bestKinopoisk(items)
            Shelf.IMDB -> imdbTop250(items, orderedIds)
        }
    }
    val results = remember(collection, section, query, filters, years, bookmarks) {
        val matches = collection.filter { (title) ->
            when (section) {
                Section.HOME -> true
                Section.MOVIES -> title.kind == Kind.MOVIE
                Section.SERIES -> title.kind == Kind.SERIES
                Section.SEARCH -> title.name.contains(query, true) || title.original?.contains(query, true) == true
                Section.HISTORY -> title.key in bookmarks
                else -> false
            } && (years.from?.let { title.year >= it } ?: true) &&
                (years.to?.let { title.year in 1..it } ?: true)
        }
        val ordered = selectTitles(matches, filters)
        if (years.latest) ordered.sortedByDescending { it.title.year } else ordered
    }
    val continued = if (section == Section.HOME) results.filter { it.title.key in bookmarks } else emptyList()
    var featuredKey by rememberSaveable { mutableStateOf<String?>(null) }
    val featured = results.find { it.title.key == featuredKey } ?: results.firstOrNull()
    LaunchedEffect(Unit) { menu.getValue(section).requestFocus() }
    LaunchedEffect(section, query, filters, years, active) { scroll.scrollTo(0) }

    MaterialTheme(colorScheme = Colors) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Ink).onPreviewKeyEvent {
            splash = false
            false
        }) {
            val rail = maxWidth * .16f
            val start = maxWidth * .198f
            val poster = (maxWidth - start - 65.dp) / 6
            val banner = maxHeight * .398f
            val menuTarget = menu.getValue(section)
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                if (featured != null) {
                    Hero(featured, supports(featured.title), start, banner, hero, menuTarget, catalogTab,
                        results.indexOf(featured), results.size,
                        { detailKey = featured.title.key }, { onPlay(featured.title) })
                } else {
                    Box(Modifier.fillMaxWidth().height(banner).padding(start = start),
                        contentAlignment = Alignment.CenterStart) {
                        Column {
                            Text(section.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 29.sp)
                            Text(section.empty ?: when {
                                items.isEmpty() -> "Каталог пуст"
                                section == Section.HISTORY && bookmarks.isEmpty() -> "Нет сохранённых позиций"
                                else -> "Ничего не найдено. Измените запрос или фильтры."
                            }, color = Muted)
                        }
                    }
                }
                Column(Modifier.padding(start = start, end = 12.dp)) {
                    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill("Каталог", active == Shelf.CATALOG, Modifier.focusRequester(catalogTab).focusProperties {
                            left = menuTarget
                            if (featured != null) up = hero
                        }) { shelf = Shelf.CATALOG }
                        Pill("Лучшее на Кинопоиске", active == Shelf.KINOPOISK) { shelf = Shelf.KINOPOISK }
                        if (hasTop) Pill("IMDb Top 250", active == Shelf.IMDB) { shelf = Shelf.IMDB }
                        Text(if (query.isBlank()) "Найдено ${results.size}" else "«$query» · ${results.size}",
                            Modifier.weight(1f), color = Muted, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Pill("Фильтры", filters != Filters() || years != Years()) { filtering = true }
                    }
                    key(section, query, filters, years, active) {
                        fun show(title: Title) { detailKey = title.key }
                        fun preview(title: Title) { featuredKey = title.key }
                        if (results.isNotEmpty()) ShelfRow(results, poster, menuTarget, catalogTab, ::preview, ::show)
                        if (continued.isNotEmpty()) {
                            Text("Продолжить просмотр", Modifier.padding(vertical = 8.dp), color = Color.White,
                                fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            ShelfRow(continued, poster, menuTarget, null, ::preview, ::show)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
            Sidebar(section, rail, menu, catalogTab) {
                if (it == Section.SEARCH) searching = true
                else {
                    query = ""
                    section = it
                    featuredKey = null
                    shelf = Shelf.CATALOG
                }
            }
            if (splash) Splash { splash = false }
        }
        if (searching) SearchDialog(query, { searching = false }) {
            query = it.trim()
            section = Section.SEARCH
            shelf = Shelf.CATALOG
            featuredKey = null
            searching = false
        }
        if (filtering) FiltersDialog(filters, years, { filtering = false }) { rating, period ->
            filters = rating
            years = period
            filtering = false
        }
        detailKey?.let { key ->
            items.firstOrNull { it.title.key == key }?.let { item ->
                Details(item, supports(item.title), { detailKey = null }) { onPlay(item.title) }
            }
        }
    }
}

private data class Years(val from: Int? = null, val to: Int? = null, val latest: Boolean = false)
private enum class Section(val label: String, val empty: String? = null) {
    HOME("Главная"), SEARCH("Поиск"), MOVIES("Фильмы"), SERIES("Сериалы"),
    NEW("Новинки", "Нет подтверждённых данных о премьерах"),
    POPULAR("Популярное", "Нет данных о популярности"),
    FAVORITES("Избранное", "Сохранение в избранное пока недоступно"),
    HISTORY("История"), SETTINGS("Настройки", "Дополнительных настроек пока нет")
}

@Composable
private fun playbackKeys(): Set<String> {
    val prefs = LocalContext.current.getSharedPreferences("playback", 0)
    fun currentKeys(): Set<String> = prefs.all.filterValues { it is Long && it > 0L }.keys.toSet()
    val saved by produceState(initialValue = emptySet<String>(), key1 = prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> value = currentKeys() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        value = currentKeys()
        awaitDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return saved
}

private val coldStart = AtomicBoolean(true)

@Composable
private fun Splash(done: () -> Unit) {
    val context = LocalContext.current
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(1250); done() }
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
        Brand(48, fade.value)
    }
}

@Composable
private fun Brand(size: Int, alpha: Float = 1f) {
    Text(buildAnnotatedString {
        append("CINE")
        withStyle(SpanStyle(color = Gold)) { append("BARM") }
        append("IX")
    }, color = Color.White.copy(alpha = alpha), fontSize = size.sp, letterSpacing = (-.6).sp,
        maxLines = 1, fontWeight = FontWeight.Black)
}

@Composable
private fun Sidebar(active: Section, width: androidx.compose.ui.unit.Dp, menu: Map<Section, FocusRequester>,
                    catalog: FocusRequester, select: (Section) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.padding(10.dp).width(width).fillMaxHeight().clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xB34D403D), Color(0xD02A292C), Color(0xBF46342A))))
        .border(1.dp, Color.White.copy(alpha = .24f), shape).padding(horizontal = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1.35f), contentAlignment = Alignment.Center) { Brand(19) }
        for (entry in Section.values()) {
            val current = entry == active
            var focused by remember { mutableStateOf<Boolean>(false) }
            Row(Modifier.weight(1f).fillMaxWidth().padding(vertical = 2.dp)
                .focusRequester(menu.getValue(entry)).focusProperties { right = catalog }
                .glass(focused, current).onFocusChanged { focused = it.isFocused }
                .semantics { selected = current }.clickable(role = Role.Button) { select(entry) }
                .padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(entry)
                Text(entry.label, Modifier.padding(start = 12.dp), color = Color.White,
                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(2.1f))
    }
}

@Composable
private fun Symbol(section: Section) {
    Canvas(Modifier.size(18.dp)) {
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
            Section.SERIES -> { line(2,7,22,7,22,21,2,21,2,7); line(7,2,12,7,17,2); ring(1,18,11) }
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

private fun Modifier.glass(focused: Boolean, active: Boolean, primary: Boolean = false): Modifier {
    val shape = RoundedCornerShape(50)
    val fill = when {
        primary -> listOf(Color(0xFFFFECC0), Color(0xFFFFC060))
        active || focused -> listOf(Color(0xCEBD751E), Color(0x924F381B))
        else -> listOf(Color(0x383B393D), Color(0x4DA89E9A))
    }
    return glow(focused, shape).clip(shape).background(Brush.linearGradient(fill))
        .border(if (focused) 2.dp else 1.dp,
            if (focused) Color.White else if (active) Gold else Color.White.copy(alpha = .25f), shape)
}

private fun Modifier.glow(focused: Boolean, shape: RoundedCornerShape) =
    if (focused) shadow(9.dp, shape, clip = false, ambientColor = Gold, spotColor = Gold) else this

@Composable
private fun Pill(label: String, active: Boolean, modifier: Modifier = Modifier,
                 primary: Boolean = false, click: () -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    Box(modifier.glass(focused, active, primary).onFocusChanged { focused = it.isFocused }
        .semantics { selected = active }.clickable(role = Role.Button, onClick = click)
        .padding(horizontal = if (primary) 18.dp else 11.dp, vertical = if (primary) 7.dp else 4.dp)) {
        Text(label, color = if (primary) Ink else Color.White, fontWeight = FontWeight.Bold,
            fontSize = if (primary) 15.sp else 13.sp, lineHeight = 19.sp, maxLines = 1)
    }
}

@Composable
private fun Hero(item: RatedTitle, playable: Boolean, start: androidx.compose.ui.unit.Dp,
                 height: androidx.compose.ui.unit.Dp, first: FocusRequester, menu: FocusRequester,
                 tab: FocusRequester, index: Int, count: Int, details: () -> Unit, play: () -> Unit) {
    val title = item.title
    Box(Modifier.fillMaxWidth().height(height)
        .background(Brush.horizontalGradient(listOf(Ink, Color(0xFF402925), Color(0xFFA3562A))))) {
        (title.backdropUrl ?: title.posterUrl)?.let {
            AsyncImage(it, null, modifier = Modifier.fillMaxHeight().fillMaxWidth(.7f).align(Alignment.CenterEnd),
                contentScale = ContentScale.Crop)
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Color(0xFF211918), .30f to Ink, .53f to Color(0xAC120F0D), .83f to Color.Transparent))
            .background(Brush.verticalGradient(0f to Color.Transparent, .68f to Color.Transparent, 1f to Ink)))
        Column(Modifier.padding(start = start + 5.dp).fillMaxHeight().fillMaxWidth(.56f),
            verticalArrangement = Arrangement.Center) {
            Text(title.name, color = Color.White, fontSize = 31.sp, lineHeight = 37.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title.caption(), color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
            Badges(item, false)
            Text(title.description.ifBlank { title.original.orEmpty() }, Modifier.padding(vertical = 6.dp),
                color = Color.White, fontSize = 14.sp, lineHeight = 16.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val lead = Modifier.focusRequester(first).focusProperties { left = menu; down = tab }
                if (playable) Pill("▶  Смотреть", true, lead, true, play)
                Pill("Подробнее", !playable, if (playable) Modifier else lead, !playable, details)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).offset(x = start / 2).padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(minOf(5, count)) {
                Box(Modifier.size(6.dp).background(Color.White.copy(alpha = if (index % 5 == it) 1f else .3f),
                    RoundedCornerShape(50)))
            }
        }
    }
}

@Composable
private fun Badges(item: RatedTitle, compact: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        for (source in listOf(Source.KINOPOISK, Source.IMDB)) {
            val value = item.ratings[source]?.score ?: continue
            Text(source.badge, Modifier.background(source.tint, RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
                color = if (source == Source.IMDB) Ink else Color.White, fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.sp else 13.sp, lineHeight = if (compact) 15.sp else 21.sp)
            Text(value.scoreText(), color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = if (compact) 11.sp else 16.sp, lineHeight = if (compact) 15.sp else 21.sp)
        }
    }
}

@Composable
private fun ShelfRow(entries: List<RatedTitle>, width: androidx.compose.ui.unit.Dp, menu: FocusRequester,
                     upTarget: FocusRequester?, preview: (Title) -> Unit, open: (Title) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 5.dp)) {
        itemsIndexed(entries, key = { _, item -> item.title.key }) { index, item ->
            CatalogCard(item, Modifier.width(width).focusProperties {
                if (index == 0) left = menu
                if (upTarget != null) up = upTarget
            }.onFocusChanged { if (it.isFocused) preview(item.title) }) { open(item.title) }
        }
    }
}

@Composable
private fun CatalogCard(item: RatedTitle, modifier: Modifier, open: () -> Unit) {
    var focused by remember { mutableStateOf<Boolean>(false) }
    Box(modifier.aspectRatio(2f / 3).glow(focused, Tile).clip(Tile)
        .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Color.White.copy(alpha = .27f), Tile)
        .onFocusChanged { focused = it.isFocused }.clickable(role = Role.Button, onClick = open)) {
        Poster(item.title)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = .85f), Ink)))
            .padding(start = 7.dp, end = 7.dp, top = 28.dp, bottom = 8.dp)) {
            Text(item.title.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.title.year > 0) Text(item.title.year.toString(), color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
            Badges(item, true)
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
private fun BoxScope.Poster(title: Title) {
    val palette = listOf(Color(0xFF705044), Color(0xFF425772), Color(0xFF514969), Color(0xFF386058))
    val shade = palette[title.key.hashCode() and 3]
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(shade, Panel))),
        contentAlignment = Alignment.TopCenter) {
        Text(title.name.take(1), Modifier.padding(top = 14.dp), color = Color.White.copy(alpha = .26f),
            fontSize = 58.sp, lineHeight = 68.sp, fontWeight = FontWeight.Black)
    }
    (title.posterUrl ?: title.backdropUrl)?.let { url ->
        var loading by remember(url) { mutableStateOf<Boolean>(true) }
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(), onSuccess = { loading = false }, onError = { loading = false })
        if (loading) Text("•••", Modifier.align(Alignment.TopCenter), color = Gold, fontSize = 12.sp)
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

@Composable
private fun SearchDialog(query: String, close: () -> Unit, apply: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf<String>(query) }
    val input = remember { FocusRequester() }
    Modal(close) {
        OutlinedTextField(
            value = value, onValueChange = { value = it },
            modifier = Modifier.fillMaxWidth().focusRequester(input).onPreviewKeyEvent {
                if (it.key != Key.Enter) false else {
                    if (it.type == KeyEventType.KeyUp) apply(value)
                    true
                }
            },
            label = { Text("Русское или оригинальное название") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { apply(value) })
        )
        Options {
            Choice("Найти", active = true) { apply(value) }
            Choice("Очистить") { apply("") }
            Choice("Отмена", click = close)
        }
        LaunchedEffect(Unit) { input.requestFocus() }
    }
}

@Composable
private fun FiltersDialog(current: Filters, years: Years, close: () -> Unit, apply: (Filters, Years) -> Unit) {
    var from by remember { mutableStateOf<String>(years.from?.toString().orEmpty()) }
    var to by remember { mutableStateOf<String>(years.to?.toString().orEmpty()) }
    var latest by remember { mutableStateOf<Boolean>(years.latest) }
    var draft by remember { mutableStateOf<Filters>(current) }
    val first = remember { FocusRequester() }
    Modal(close) {
        Text("Минимальный рейтинг", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Должны выполняться все выбранные условия.", fontSize = 16.sp, color = Muted)
        for (source in Source.values()) {
            Options {
                Text(source.label, Modifier.width(110.dp), color = source.tint, fontWeight = FontWeight.Bold)
                val threshold = draft.minimums[source]
                Choice("Любой", threshold == null,
                    if (source == Source.KINOPOISK) Modifier.focusRequester(first) else Modifier) {
                    draft = draft.copy(minimums = draft.minimums - source)
                }
                for (score in listOf(6.0, 7.0, 7.5, 8.0, 8.5, 9.0)) {
                    Choice("${score.scoreText()}+", threshold == score) {
                        draft = draft.copy(minimums = draft.minimums + (source to score))
                    }
                }
            }
        }
        Options {
            Text("Порядок", Modifier.width(110.dp), color = Muted)
            Choice("Исходный", draft.sortBy == null && !latest) {
                latest = false
                draft = draft.copy(sortBy = null, byVotes = false)
            }
            Choice("По году", latest) { latest = true; draft = draft.copy(sortBy = null, byVotes = false) }
            for (source in Source.values()) {
                Choice(source.label, draft.sortBy == source) { latest = false; draft = draft.copy(sortBy = source) }
            }
        }
        if (draft.sortBy != null) {
            Options {
                Text("Сначала", Modifier.width(110.dp), color = Muted)
                Choice("Выше рейтинг", !draft.byVotes) { draft = draft.copy(byVotes = false) }
                Choice("Больше голосов", draft.byVotes) { draft = draft.copy(byVotes = true) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(from, { from = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f),
                singleLine = true, label = { Text("Год от") })
            OutlinedTextField(to, { to = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f),
                singleLine = true, label = { Text("Год до") })
        }
        val period = Years(from.toIntOrNull(), to.toIntOrNull(), latest)
        val valid = (period.from ?: 1) <= (period.to ?: 9999)
        if (!valid) Text("Проверьте диапазон годов", color = Gold)
        Options {
            if (valid) Choice("Применить", active = true) { apply(draft, period) }
            Choice("Сбросить") { apply(Filters(), Years()) }
            Choice("Отмена", click = close)
        }
        LaunchedEffect(Unit) { first.requestFocus() }
    }
}

@Composable
private fun Details(item: RatedTitle, playable: Boolean, close: () -> Unit, play: () -> Unit) {
    val title = item.title

    val first = remember { FocusRequester() }
    val numbers = remember { NumberFormat.getIntegerInstance(Locale("ru")) }
    Modal(close) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.width(170.dp).aspectRatio(2f / 3).clip(Tile)) { Poster(title) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title.caption(), color = Gold, fontSize = 16.sp)
                Text(title.name, color = Color.White, fontSize = 26.sp, lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold)
                title.original?.takeIf { it.isNotBlank() && it != title.name }?.let {
                    Text(it, color = Muted, fontSize = 16.sp)
                }
                Spacer(Modifier.height(4.dp))
                for (source in Source.values()) {
                    val rating = item.ratings[source]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(source.label, Modifier.width(110.dp), color = source.tint,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(rating?.score?.scoreText() ?: "—", Modifier.width(58.dp),
                            fontSize = 20.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Column {
                            Text("Голосов  " + (rating?.votes?.let { numbers.format(it) } ?: "—"),
                                fontSize = 15.sp, lineHeight = 18.sp, color = Muted)
                            rating?.asOf?.let {
                                Text("На $it", fontSize = 14.sp, lineHeight = 18.sp, color = Muted)
                            }
                        }
                    }
                }
                Text("Данные Wikidata · CC0", fontSize = 14.sp, color = Muted)
            }
        }
        if (!playable) Text("Нет подтверждённых источников для просмотра", color = Muted)
        if (title.description.isNotBlank()) Text(title.description, fontSize = 15.sp, color = Color.White)
        if (title.credit.isNotBlank()) Text(title.credit, fontSize = 14.sp, color = Muted)
        else if (title.key == "Q282456") Text("Big Buck Bunny © 2008 Blender Foundation · Sunflower © 2013 Janus B. Kristensen · CC BY 3.0", fontSize = 14.sp, color = Muted)
        Options {
            if (playable) Choice("Смотреть", true, Modifier.focusRequester(first), play)
            Choice("Назад", modifier = if (playable) Modifier else Modifier.focusRequester(first), click = close)
        }
        LaunchedEffect(Unit) { first.requestFocus() }
    }
}
