@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.lordoftheepgs.feature.vod

import androidx.compose.ui.layout.layout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.lordoftheepgs.core.designsystem.EmptyState
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.ContinueItem
import com.lordoftheepgs.core.ingest.Series
import com.lordoftheepgs.core.ingest.VodBrowser
import com.lordoftheepgs.core.ingest.VodCategory
import com.lordoftheepgs.core.ingest.VodSort
import com.lordoftheepgs.core.ingest.VodStream

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val VODHOMESCREEN_RX0 = Regex("""\((19|20)\d\d\)""")

enum class VodTab(val label: String) { Movies("Movies"), Series("Series") }

private fun VodSort.label() = when (this) {
    VodSort.RecentlyAdded -> "Recently added"
    VodSort.AtoZ -> "A to Z"
    VodSort.Rating -> "Rating"
}

/** One poster in a rail. [key] is stable across tabs and sorts. */
private class RailItem(
    val key: String,
    val title: String,
    val art: String?,
    val progress: Float?,
    val open: () -> Unit,
    val rating: Double? = null,
    val meta: String = "",
    val plot: String? = null,
    /** Set for movies: their synopsis isn't in the list call, so it is fetched when the poster is focused. */
    val movie: VodStream? = null,
)

private val CategoryRowHeight = 40.dp

/** Scrolls a list by whole steps (rows), only as far as needed to show the focused one. */
private class WholeSteps(private val stepPx: Float) : androidx.compose.foundation.gestures.BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val d = when {
            offset < 0f -> offset
            offset + size > containerSize -> offset + size - containerSize
            else -> 0f
        }
        return when {
            d > 0.5f -> kotlin.math.ceil((d - 0.5f) / stepPx) * stepPx
            d < -0.5f -> kotlin.math.floor((d + 0.5f) / stepPx) * stepPx
            else -> 0f
        }
    }
}

private class Rail(val key: String, val title: String, val items: List<RailItem>)

/**
 * Movies and Series browser: a hero for what to watch next, then horizontal rails (Continue watching, one per
 * category). All data comes in; all actions go out.
 */
@Composable
fun VodHomeScreen(
    movies: List<VodStream>,
    series: List<Series>,
    movieCategories: List<VodCategory>,
    seriesCategories: List<VodCategory>,
    continueWatching: List<ContinueItem>,
    onMovie: (VodStream) -> Unit,
    onSeries: (Series) -> Unit,
    onContinue: (ContinueItem) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: VodTab = VodTab.Movies,
    /** A movie's synopsis (Xtream get_vod_info); the list call carries none. */
    moviePlot: suspend (VodStream) -> String? = { null },
) {
    if (movies.isEmpty() && series.isEmpty()) {
        EmptyState(
            title = "No movies or series yet",
            body = "Movies and Series load from your Xtream Codes playlist. Add one in Settings.",
            modifier = modifier,
        )
        return
    }

    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    val plots = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(VodSort.RecentlyAdded) }

    // Sorting, searching and grouping tens of thousands of titles takes seconds on a TV box, so it runs off the
    // main thread (it froze the remote long enough for an ANR on a 28k-movie playlist). The previous result
    // stays on screen while a new one is built; a quick search pause keeps typing from rebuilding per letter.
    val latestOnMovie by androidx.compose.runtime.rememberUpdatedState(onMovie)
    val latestOnSeries by androidx.compose.runtime.rememberUpdatedState(onSeries)
    val latestOnContinue by androidx.compose.runtime.rememberUpdatedState(onContinue)
    val built by androidx.compose.runtime.produceState<List<Rail>?>(null, tab, movies, series, movieCategories, seriesCategories, query, sort, continueWatching) {
        if (query.isNotEmpty()) kotlinx.coroutines.delay(250)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buildRails(tab, movies, series, movieCategories, seriesCategories, query, sort, continueWatching,
                { latestOnMovie(it) }, { latestOnSeries(it) }, { latestOnContinue(it) })
        }
    }
    val rails = built ?: run {
        Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Loading ${tab.label.lowercase()}…", style = LotType.Body, color = LotSurface.TextSecondary)
        }
        return
    }

    // Explicit links so the remote always lands somewhere sensible: Right from a category goes into that
    // category's posters (not up to the search bar), Up from the first category goes to the current tab.
    val tabFocus = remember { FocusRequester() }
    val gridFocus = remember { FocusRequester() }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.s), verticalAlignment = Alignment.CenterVertically) {
            VodTab.entries.forEach { t ->
                TextPill(
                    t.label, selected = t == tab, onClick = { tab = t },
                    modifier = if (t == tab) Modifier.focusRequester(tabFocus) else Modifier,
                )
            }
            SearchField(query, { query = it }, "Search ${tab.label}", Modifier.weight(1f).padding(horizontal = LotSpace.m))
            TextPill(
                sort.label(), selected = false,
                onClick = { sort = VodSort.entries[(sort.ordinal + 1) % VodSort.entries.size] },
            )
        }

        if (rails.isEmpty()) {
            EmptyState(
                title = if (query.isEmpty()) "No ${tab.label.lowercase()} yet" else "No matches",
                body = if (query.isEmpty()) "This playlist has no ${tab.label.lowercase()}." else "Nothing matches \"$query\". Try a shorter search.",
                modifier = Modifier.weight(1f),
            )
        } else {
            // TiviMate's layout (DS's photos 1538, 1539, 1541): categories down the left, details of the focused
            // title across the top with its art, and that category's posters below.
            var selected by remember(tab, query) { mutableStateOf(0) }
            var focusedItem by remember(tab, query) { mutableStateOf<RailItem?>(null) }
            val rail = rails.getOrElse(selected) { rails.first() }
            val catFocus = remember { FocusRequester() }
            LaunchedEffect(tab) { catFocus.requestWhenReady() }
            // Categories: fixed-height rows, a list exactly a whole number of rows tall that scrolls a row at a
            // time, so the last visible category is never cut in half at the bottom.
            val catStepPx = with(androidx.compose.ui.platform.LocalDensity.current) { (CategoryRowHeight + LotSpace.xs).toPx() }
            val wholeRows = remember(catStepPx) { WholeSteps(catStepPx) }
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LotSpace.l)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides wholeRows) {
                LazyColumn(
                    Modifier.width(300.dp).fillMaxHeight()
                        .layout { m, c ->
                            val gapPx = catStepPx - CategoryRowHeight.toPx()
                            val n = if (c.hasBoundedHeight) kotlin.math.floor((c.maxHeight + gapPx) / catStepPx).toInt().coerceAtLeast(1) else 0
                            val h = if (c.hasBoundedHeight) (n * catStepPx - gapPx).toInt().coerceIn(0, c.maxHeight) else c.maxHeight
                            val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                            layout(p.width, p.height) { p.place(0, 0) }
                        },
                    verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
                ) {
                    items(rails.size, key = { rails[it].key }) { i ->
                        TextPill(
                            "${rails[i].title}  ${rails[i].items.size}",
                            selected = i == selected,
                            onClick = { selected = i },
                            modifier = Modifier.fillMaxWidth().height(CategoryRowHeight)
                                .then(if (i == selected) Modifier.focusRequester(catFocus) else Modifier)
                                .focusProperties {
                                    right = gridFocus
                                    if (i == 0) up = tabFocus
                                }
                                .onFocusChanged { if (it.isFocused) { selected = i; focusedItem = null } },
                        )
                    }
                }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                    val shownItem = focusedItem ?: rail.items.firstOrNull()
                    // Fetch the focused movie's synopsis after a short pause (not for every poster passed over),
                    // and keep it for the visit.
                    LaunchedEffect(shownItem?.key) {
                        val item = shownItem ?: return@LaunchedEffect
                        val m = item.movie ?: return@LaunchedEffect
                        if (item.plot != null || plots.containsKey(m.streamId)) return@LaunchedEffect
                        kotlinx.coroutines.delay(350)
                        plots[m.streamId] = runCatching { moviePlot(m) }.getOrNull()?.takeIf { it.isNotBlank() }.orEmpty()
                    }
                    DetailsHeader(shownItem, rail.title, shownItem?.plot ?: shownItem?.movie?.let { plots[it.streamId] }?.takeIf { it.isNotEmpty() })
                    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                    LaunchedEffect(selected, tab, query) { gridState.scrollToItem(0) }
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        state = gridState,
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(130.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth().focusRequester(gridFocus).focusRestorer(),
                        contentPadding = PaddingValues(LotSpace.m),
                        horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
                        verticalArrangement = Arrangement.spacedBy(LotSpace.m),
                    ) {
                        items(rail.items.size, key = { rail.items[it].key }) { i ->
                            val it = rail.items[i]
                            Box(
                                Modifier
                                    // Left from the first column goes back to the category being shown, not to
                                    // whichever category happens to sit level with the poster.
                                    .focusProperties {
                                        val col = gridState.layoutInfo.visibleItemsInfo.firstOrNull { v -> v.index == i }?.column
                                        if (col == 0) left = catFocus
                                    }
                                    .onFocusChanged { f -> if (f.hasFocus) focusedItem = it },
                            ) {
                                PosterCard(it.title, it.art, onClick = it.open, progress = it.progress)
                                it.rating?.let { r ->
                                    Text(
                                        "%.1f".format(r),
                                        Modifier.padding(LotSpace.s).background(androidx.compose.ui.graphics.Color(0xFFB04BD8), LotShape.Pill)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = LotType.Caption, color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class HeroModel(val label: String?, val title: String, val meta: String, val art: String?, val action: String, val onClick: () -> Unit)

private fun buildHero(
    tab: VodTab,
    movies: List<VodStream>,
    series: List<Series>,
    cont: List<ContinueItem>,
    sort: VodSort,
    onMovie: (VodStream) -> Unit,
    onSeries: (Series) -> Unit,
    onContinue: (ContinueItem) -> Unit,
): HeroModel? {
    val first = cont.firstOrNull { (it is ContinueItem.MovieItem) == (tab == VodTab.Movies) }
    if (first != null) {
        val (title, art) = continueTitle(first)
        val left = (100 - percent(first)).coerceIn(0, 100)
        return HeroModel(
            label = "Continue watching", title = title,
            meta = listOf(if (first is ContinueItem.MovieItem) "Movie" else "Series", "$left% left").joinToString(" · "),
            art = art, action = "Resume", onClick = { onContinue(first) },
        )
    }
    return if (tab == VodTab.Movies) {
        VodBrowser.sortMovies(movies, sort).firstOrNull()?.let { m ->
            HeroModel(
                label = null, title = m.name,
                meta = listOfNotNull("Movie", m.rating?.takeIf { it > 0 }?.let { "Rating %.1f".format(it) }).joinToString(" · "),
                art = m.icon, action = "Play", onClick = { onMovie(m) },
            )
        }
    } else {
        VodBrowser.sortSeries(series, sort).firstOrNull()?.let { s ->
            HeroModel(
                label = null, title = s.name,
                meta = listOfNotNull("Series", s.genre?.takeIf { it.isNotBlank() }, s.rating?.takeIf { it > 0 }?.let { "Rating %.1f".format(it) }).joinToString(" · "),
                art = s.cover, action = "Play", onClick = { onSeries(s) },
            )
        }
    }
}

private fun percent(c: ContinueItem): Int = (c.point.positionMs * 100 / c.point.durationMs.coerceAtLeast(1L)).toInt()

private fun buildRails(
    tab: VodTab,
    movies: List<VodStream>,
    series: List<Series>,
    movieCategories: List<VodCategory>,
    seriesCategories: List<VodCategory>,
    query: String,
    sort: VodSort,
    cont: List<ContinueItem>,
    onMovie: (VodStream) -> Unit,
    onSeries: (Series) -> Unit,
    onContinue: (ContinueItem) -> Unit,
): List<Rail> {
    val out = mutableListOf<Rail>()
    val contForTab = cont.filter { (it is ContinueItem.MovieItem) == (tab == VodTab.Movies) }
    if (query.isEmpty() && contForTab.isNotEmpty()) {
        out += Rail(
            "continue", "Continue watching",
            contForTab.map { c ->
                val (title, art) = continueTitle(c)
                RailItem("c:" + continueKey(c), title, art, c.point.positionMs.toFloat() / c.point.durationMs.coerceAtLeast(1L), open = { onContinue(c) })
            },
        )
    }
    if (tab == VodTab.Movies) {
        val shown = VodBrowser.sortMovies(VodBrowser.searchMovies(query, movies), sort)
        fun item(m: VodStream) = RailItem(
            "m:${m.streamId}", m.name, m.icon, null, { onMovie(m) }, rating = m.rating?.takeIf { it > 0 },
            meta = listOfNotNull("Movie", VODHOMESCREEN_RX0.find(m.name)?.value?.trim('(', ')')).joinToString(" · "),
            movie = m,
        )
        if (query.isNotEmpty()) {
            if (shown.isNotEmpty()) out += Rail("results", "Results", shown.map(::item))
        } else {
            val cats = VodBrowser.categoriesWithTitles(movieCategories, VodBrowser.movieCategoryIds(movies)).distinctBy { it.id }
            // One pass groups every title by category (filtering the whole list once per category was
            // categories x titles work).
            val byCat = HashMap<String, MutableList<VodStream>>()
            shown.forEach { m -> m.categoryIds.forEach { id -> byCat.getOrPut(id) { mutableListOf() }.add(m) } }
            cats.forEach { c ->
                val inCat = byCat[c.id].orEmpty().distinctBy { it.streamId }
                if (inCat.isNotEmpty()) out += Rail("cat:${c.id}", c.name.ifEmpty { c.id }, inCat.map(::item))
            }
            val catIds = cats.mapTo(HashSet()) { it.id }
            val rest = shown.filter { m -> m.categoryIds.none { it in catIds } }
            if (rest.isNotEmpty()) out += Rail("all", if (cats.isEmpty()) "All movies" else "More movies", rest.map(::item))
        }
    } else {
        val shown = VodBrowser.sortSeries(VodBrowser.searchSeries(query, series), sort)
        fun item(s: Series) = RailItem(
            "s:${s.seriesId}", s.name, s.cover, null, { onSeries(s) }, rating = s.rating?.takeIf { it > 0 },
            meta = listOfNotNull("Series", s.genre?.takeIf { it.isNotBlank() }).joinToString(" · "), plot = s.plot?.takeIf { it.isNotBlank() },
        )
        if (query.isNotEmpty()) {
            if (shown.isNotEmpty()) out += Rail("results", "Results", shown.map(::item))
        } else {
            val cats = VodBrowser.categoriesWithTitles(seriesCategories, VodBrowser.seriesCategoryIds(series)).distinctBy { it.id }
            val byCat = HashMap<String, MutableList<Series>>()
            shown.forEach { x -> x.categoryIds.forEach { id -> byCat.getOrPut(id) { mutableListOf() }.add(x) } }
            cats.forEach { c ->
                val inCat = byCat[c.id].orEmpty().distinctBy { it.seriesId }
                if (inCat.isNotEmpty()) out += Rail("cat:${c.id}", c.name.ifEmpty { c.id }, inCat.map(::item))
            }
            val catIds = cats.mapTo(HashSet()) { it.id }
            val rest = shown.filter { s -> s.categoryIds.none { it in catIds } }
            if (rest.isNotEmpty()) out += Rail("all", if (cats.isEmpty()) "All series" else "More series", rest.map(::item))
        }
    }
    // Providers repeat categories and titles; lazy lists need unique keys or they crash.
    return out.distinctBy { it.key }.map { r -> Rail(r.key, r.title, r.items.distinctBy { it.key }) }
}

@Composable
private fun DetailsHeader(item: RailItem?, category: String, plot: String? = item?.plot) {
    // Short enough that a full row of posters fits below it on a 540 dp TV screen.
    Box(Modifier.fillMaxWidth().height(150.dp)) {
        if (item?.art != null) {
            AsyncImage(
                model = item.art, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(360.dp),
            )
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(360.dp).background(
                Brush.horizontalGradient(0f to LotSurface.Background, 0.6f to LotSurface.Background.copy(alpha = 0.3f), 1f to Color.Transparent),
            ))
        }
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth(0.68f), verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
            Text(item?.title ?: category, style = LotType.Title, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.s), verticalAlignment = Alignment.CenterVertically) {
                item?.rating?.let { r ->
                    Text("%.1f".format(r), Modifier.background(LotSurface.Raised, LotShape.Pill).padding(horizontal = 6.dp, vertical = 1.dp),
                        style = LotType.Caption, color = LotSurface.TextPrimary)
                }
                if (!item?.meta.isNullOrEmpty()) Text(item!!.meta, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1)
            }
            plot?.let { Text(it, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            Text(category, style = LotType.Label, color = LotFocus.Border, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RailRow(rail: Rail) {
    Column(verticalArrangement = Arrangement.spacedBy(LotSpace.s)) {
        Text(rail.title, style = LotType.Headline, color = LotSurface.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
            contentPadding = PaddingValues(horizontal = LotSpace.m, vertical = LotSpace.m),
        ) {
            items(rail.items, key = { it.key }) { it ->
                PosterCard(it.title, it.art, onClick = it.open, progress = it.progress)
            }
        }
    }
}

@Composable
private fun Hero(hero: HeroModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestWhenReady() }
    Box(Modifier.fillMaxWidth().height(260.dp).background(LotSurface.Surface, LotShape.Panel)) {
        if (!hero.art.isNullOrBlank()) {
            AsyncImage(
                model = hero.art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(520.dp),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0.35f to LotSurface.Surface, 0.8f to LotSurface.Surface.copy(alpha = 0.55f), 1f to Color.Transparent),
                LotShape.Panel,
            ),
        )
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = LotSpace.xxl).width(560.dp),
            verticalArrangement = Arrangement.spacedBy(LotSpace.s),
        ) {
            if (hero.label != null) Text(hero.label, style = LotType.Label, color = LotFocus.Border)
            Text(hero.title, style = LotType.Display, color = LotSurface.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(hero.meta, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 1)
            LotButton(hero.action, hero.onClick, Modifier.padding(top = LotSpace.s).focusRequester(focus), primary = true)
        }
    }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    // TV norm: landing on the search box doesn't open the keyboard (it would trap the D-pad); OK does.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var wantKeyboard by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (!focused) { wantKeyboard = false; return@LaunchedEffect }
        repeat(3) { kotlinx.coroutines.delay(80); if (!wantKeyboard) keyboard?.hide() }
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        interactionSource = source,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSearch = { focusManager.moveFocus(FocusDirection.Down) }),
        textStyle = LotType.Body.copy(color = LotSurface.TextPrimary),
        cursorBrush = SolidColor(LotFocus.Border),
        modifier = modifier
            .onPreviewKeyEvent { e ->
                val ok = e.key == androidx.compose.ui.input.key.Key.DirectionCenter || e.key == androidx.compose.ui.input.key.Key.Enter
                if (ok && !wantKeyboard) {
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) { wantKeyboard = true; keyboard?.show() }
                    return@onPreviewKeyEvent true
                }
                if (!wantKeyboard && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) when (e.key) {
                    androidx.compose.ui.input.key.Key.DirectionLeft -> return@onPreviewKeyEvent focusManager.moveFocus(FocusDirection.Left)
                    androidx.compose.ui.input.key.Key.DirectionRight -> return@onPreviewKeyEvent focusManager.moveFocus(FocusDirection.Right)
                    androidx.compose.ui.input.key.Key.DirectionDown -> return@onPreviewKeyEvent focusManager.moveFocus(FocusDirection.Down)
                    else -> {}
                }
                false
            }
            .background(if (focused) LotSurface.Raised else LotSurface.Ink.copy(alpha = 0.06f), LotShape.Pill)
            .let { if (focused) it.border(LotFocus.BorderWidth, LotFocus.Border, LotShape.Pill) else it }
            .padding(horizontal = LotSpace.xl, vertical = LotSpace.s + 2.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = LotType.Body, color = LotSurface.TextTertiary)
                inner()
            }
        },
    )
}

private fun continueKey(c: ContinueItem): String = c.point.contentId

private fun continueTitle(c: ContinueItem): Pair<String, String?> = when (c) {
    is ContinueItem.MovieItem -> c.movie.name to c.movie.icon
    is ContinueItem.EpisodeItem ->
        "${c.ref.series.name} Season ${c.ref.episode.season} Episode ${c.ref.episode.number}" to
            (c.ref.episode.image ?: c.ref.series.cover)
}
