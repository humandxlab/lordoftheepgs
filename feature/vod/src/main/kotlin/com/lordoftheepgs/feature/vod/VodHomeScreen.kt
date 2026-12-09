@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.vod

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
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

enum class VodTab(val label: String) { Movies("Movies"), Series("Series") }

private fun VodSort.label() = when (this) {
    VodSort.RecentlyAdded -> "Recently added"
    VodSort.AtoZ -> "A to Z"
    VodSort.Rating -> "Rating"
}

/** One poster in a rail. [key] is stable across tabs and sorts. */
private class RailItem(val key: String, val title: String, val art: String?, val progress: Float?, val open: () -> Unit)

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
) {
    if (movies.isEmpty() && series.isEmpty()) {
        EmptyState(
            title = "No movies or series yet",
            body = "Movies and Series load from your Xtream Codes playlist. Add one in Settings.",
            modifier = modifier,
        )
        return
    }

    var tab by remember { mutableStateOf(initialTab) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(VodSort.RecentlyAdded) }

    val rails = remember(tab, movies, series, movieCategories, seriesCategories, query, sort, continueWatching) {
        buildRails(tab, movies, series, movieCategories, seriesCategories, query, sort, continueWatching, onMovie, onSeries, onContinue)
    }
    val hero = remember(tab, query, continueWatching, movies, series, sort) {
        if (query.isNotEmpty()) null
        else buildHero(tab, movies, series, continueWatching, sort, onMovie, onSeries, onContinue)
    }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.s), verticalAlignment = Alignment.CenterVertically) {
            VodTab.entries.forEach { t ->
                TextPill(t.label, selected = t == tab, onClick = { tab = t })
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
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(LotSpace.xl), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
) {
                if (hero != null) item(key = "hero") { Hero(hero) }
                items(rails, key = { it.key }) { rail -> RailRow(rail) }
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
                RailItem("c:" + continueKey(c), title, art, c.point.positionMs.toFloat() / c.point.durationMs.coerceAtLeast(1L)) { onContinue(c) }
            },
        )
    }
    if (tab == VodTab.Movies) {
        val shown = VodBrowser.sortMovies(VodBrowser.searchMovies(query, movies), sort)
        fun item(m: VodStream) = RailItem("m:${m.streamId}", m.name, m.icon, null) { onMovie(m) }
        if (query.isNotEmpty()) {
            if (shown.isNotEmpty()) out += Rail("results", "Results", shown.map(::item))
        } else {
            val cats = VodBrowser.categoriesWithTitles(movieCategories, VodBrowser.movieCategoryIds(movies))
            cats.forEach { c ->
                val inCat = VodBrowser.moviesIn(shown, c.id)
                if (inCat.isNotEmpty()) out += Rail("cat:${c.id}", c.name.ifEmpty { c.id }, inCat.map(::item))
            }
            val catIds = cats.mapTo(HashSet()) { it.id }
            val rest = shown.filter { m -> m.categoryIds.none { it in catIds } }
            if (rest.isNotEmpty()) out += Rail("all", if (cats.isEmpty()) "All movies" else "More movies", rest.map(::item))
        }
    } else {
        val shown = VodBrowser.sortSeries(VodBrowser.searchSeries(query, series), sort)
        fun item(s: Series) = RailItem("s:${s.seriesId}", s.name, s.cover, null) { onSeries(s) }
        if (query.isNotEmpty()) {
            if (shown.isNotEmpty()) out += Rail("results", "Results", shown.map(::item))
        } else {
            val cats = VodBrowser.categoriesWithTitles(seriesCategories, VodBrowser.seriesCategoryIds(series))
            cats.forEach { c ->
                val inCat = VodBrowser.seriesIn(shown, c.id)
                if (inCat.isNotEmpty()) out += Rail("cat:${c.id}", c.name.ifEmpty { c.id }, inCat.map(::item))
            }
            val catIds = cats.mapTo(HashSet()) { it.id }
            val rest = shown.filter { s -> s.categoryIds.none { it in catIds } }
            if (rest.isNotEmpty()) out += Rail("all", if (cats.isEmpty()) "All series" else "More series", rest.map(::item))
        }
    }
    return out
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
