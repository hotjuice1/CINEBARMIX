package com.cinebarmix.ratings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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

private val Gold = Color(0xFFFFD278)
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
    Source.KINOPOISK -> Color(0xFFFF994D)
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
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) }
    var shelf by rememberSaveable { mutableStateOf(Shelf.CATALOG) }
    var query by rememberSaveable { mutableStateOf("") }
    var filters by remember { mutableStateOf(Filters()) }
    var searching by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }

    val catalogTab = remember { FocusRequester() }
    val firstCard = remember { FocusRequester() }
    val hasTop = orderedIds.any { it.isNotBlank() }
    val active = if (!hasTop && shelf == Shelf.IMDB) Shelf.CATALOG else shelf
    // Build the curated list before narrowing it, preserving its order until a sort is chosen.
    val collection = remember(items, orderedIds, active) {
        when (active) {
            Shelf.CATALOG -> items
            Shelf.KINOPOISK -> bestKinopoisk(items)
            Shelf.IMDB -> imdbTop250(items, orderedIds)
        }
    }
    val results = remember(collection, kind, query, filters) {
        selectTitles(collection.filter { (title) ->
            (kind == null || kind == title.kind) &&
                (title.name.contains(query, ignoreCase = true) ||
                    title.original?.contains(query, ignoreCase = true) == true)
        }, filters)
    }

    MaterialTheme(colorScheme = Colors) {
        Column(
            Modifier.fillMaxSize().background(Ink).padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CINEBARMIX", Modifier.padding(end = 20.dp), color = Gold, fontSize = 22.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Choice("Все", kind == null, Modifier.focusRequester(first).focusProperties { down = catalogTab }) { kind = null }
                Choice("Фильмы", kind == Kind.MOVIE) { kind = Kind.MOVIE }
                Choice("Сериалы", kind == Kind.SERIES) { kind = Kind.SERIES }
                Choice("Поиск", query.isNotEmpty()) { searching = true }
                Choice("Фильтры и сортировка", filters != Filters()) { filtering = true }
            }
            Options {
                Choice("Каталог", active == Shelf.CATALOG, Modifier.focusRequester(catalogTab).focusProperties {
                    up = first
                    if (results.isNotEmpty()) down = firstCard
                }) { shelf = Shelf.CATALOG }
                Choice("Лучшее на Кинопоиске", active == Shelf.KINOPOISK) { shelf = Shelf.KINOPOISK }
                if (hasTop) {
                    Choice("IMDb Top 250", active == Shelf.IMDB) { shelf = Shelf.IMDB }
                }
            }
            val summary = buildList {
                add("Найдено ${results.size}")
                if (query.isNotEmpty()) add("«$query»")
                for ((source, minimum) in filters.minimums) add("${source.badge} ${minimum.scoreText()}+")
                filters.sortBy?.let { add(it.badge + if (filters.byVotes) " по голосам ↓" else " по рейтингу ↓") }
            }
            Text(summary.joinToString("    ·    "), color = Muted, fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (items.isEmpty()) "Каталог пуст" else "Ничего не найдено. Измените запрос или фильтры.",
                        color = Muted, fontSize = 19.sp)
                }
            } else {
                key(active, kind, query, filters) {
                    LazyVerticalGrid(
                        GridCells.Adaptive(146.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(results, key = { it.title.key }) { item ->
                            CatalogCard(item, if (item == results.first()) Modifier.focusRequester(firstCard) else Modifier) {
                                detailKey = item.title.key
                            }
                        }
                    }
                }
            }
        }
        if (searching) SearchDialog(query, { searching = false }) {
            query = it.trim()
            searching = false
        }
        if (filtering) FiltersDialog(filters, { filtering = false }) {
            filters = it
            filtering = false
        }
        detailKey?.let { key ->
            items.firstOrNull { it.title.key == key }?.let { item ->
                Details(item, supports(item.title), { detailKey = null }) { onPlay(item.title) }
            }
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
    var focused by remember { mutableStateOf(false) }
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
private fun CatalogCard(item: RatedTitle, modifier: Modifier, open: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier.clip(Tile).onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = open)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3).clip(Tile)) {
            Poster(item.title)
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Ink, Ink)))
                    .padding(start = 6.dp, end = 6.dp, top = 24.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (source in Source.values()) {
                    val score = item.ratings[source]?.score
                    Column(
                        Modifier.weight(1f).background(if (score == null) Panel else source.tint,
                            RoundedCornerShape(5.dp)).padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(source.badge, color = if (score == null) source.tint else Ink,
                            fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
                        Text(score?.scoreText() ?: "—", color = if (score == null) Muted else Ink,
                            fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (focused) Box(Modifier.matchParentSize().border(3.dp, Gold, Tile))
        }
        Text(item.title.name, Modifier.padding(top = 6.dp), color = if (focused) Gold else Color.White,
            fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.title.caption(), color = Muted, fontSize = 14.sp)
    }
}

@Composable
private fun BoxScope.Poster(title: Title) {
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0xFF394052), Panel))),
        contentAlignment = Alignment.Center) {
        Text(title.name, Modifier.padding(16.dp), color = Color.White, fontSize = 19.sp,
            fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    title.posterUrl?.let {
        AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize())
    }
}

@Composable
private fun Modal(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 700.dp).fillMaxWidth()
                .background(Panel, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun SearchDialog(query: String, close: () -> Unit, apply: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(query) }
    val input = remember { FocusRequester() }
    Modal(close) {
        OutlinedTextField(
            value = value, onValueChange = { value = it },
            modifier = Modifier.fillMaxWidth().focusRequester(input),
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
private fun FiltersDialog(current: Filters, close: () -> Unit, apply: (Filters) -> Unit) {
    var draft by remember { mutableStateOf(current) }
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
            Choice("Исходный", draft.sortBy == null) {
                draft = draft.copy(sortBy = null, byVotes = false)
            }
            for (source in Source.values()) {
                Choice(source.label, draft.sortBy == source) { draft = draft.copy(sortBy = source) }
            }
        }
        if (draft.sortBy != null) {
            Options {
                Text("Сначала", Modifier.width(110.dp), color = Muted)
                Choice("Выше рейтинг", !draft.byVotes) { draft = draft.copy(byVotes = false) }
                Choice("Больше голосов", draft.byVotes) { draft = draft.copy(byVotes = true) }
            }
        }
        Options {
            Choice("Применить", active = true) { apply(draft) }
            Choice("Сбросить") { apply(Filters()) }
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
        if (playable) {
            Text("Big Buck Bunny © 2008 Blender Foundation · Sunflower © 2013 Janus B. Kristensen · CC BY 3.0", fontSize = 14.sp, color = Muted)
        }
        Options {
            if (playable) Choice("Смотреть", true, Modifier.focusRequester(first), play)
            Choice("Назад", modifier = if (playable) Modifier else Modifier.focusRequester(first), click = close)
        }
        LaunchedEffect(Unit) { first.requestFocus() }
    }
}
