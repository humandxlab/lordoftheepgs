package com.lordoftheepgs.feature.vod

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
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

/**
 * Movies and Series browser: tabs, category rail, search box, sort, "Continue watching" row
 * and a lazily composed poster grid. All data comes in; all actions go out.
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
    var tab by remember { mutableStateOf(initialTab) }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(VodSort.RecentlyAdded) }
    val colors = LocalGuideColors.current

    val categories = remember(tab, movies, series, movieCategories, seriesCategories) {
        if (tab == VodTab.Movies) VodBrowser.categoriesWithTitles(movieCategories, VodBrowser.movieCategoryIds(movies))
        else VodBrowser.categoriesWithTitles(seriesCategories, VodBrowser.seriesCategoryIds(series))
    }
    val shownMovies = remember(movies, categoryId, query, sort) {
        VodBrowser.sortMovies(VodBrowser.searchMovies(query, VodBrowser.moviesIn(movies, categoryId)), sort)
    }
    val shownSeries = remember(series, categoryId, query, sort) {
        VodBrowser.sortSeries(VodBrowser.searchSeries(query, VodBrowser.seriesIn(series, categoryId)), sort)
    }
    val showContinue = query.isEmpty() && categoryId == null && continueWatching.isNotEmpty()

    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        LazyColumn(
            Modifier.width(220.dp).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { RailEntry("All", categoryId == null) { categoryId = null } }
            items(categories, key = { it.id }) { c ->
                RailEntry(c.name.ifEmpty { c.id }, categoryId == c.id) { categoryId = c.id }
            }
        }

        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                VodTab.values().forEach { t ->
                    ActionButton(
                        label = t.label,
                        primary = t == tab,
                        onClick = { tab = t; categoryId = null },
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp),
                    cursorBrush = SolidColor(colors.nowLine),
                    modifier = Modifier
                        .weight(1f)
                        .background(colors.cell, RoundedCornerShape(8.dp))
                        .border(2.dp, colors.gapOutline, RoundedCornerShape(8.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("Search ${tab.label}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
                        }
                        inner()
                    },
                )
                ActionButton(
                    label = sort.label(),
                    onClick = { sort = VodSort.values()[(sort.ordinal + 1) % VodSort.values().size] },
                )
            }

            val empty = if (tab == VodTab.Movies) shownMovies.isEmpty() else shownSeries.isEmpty()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showContinue) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "continue") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Continue watching", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(continueWatching, key = { continueKey(it) }) { c ->
                                    val (title, art) = continueTitle(c)
                                    PosterCard(
                                        title = title,
                                        imageUrl = art,
                                        progress = c.point.positionMs.toFloat() / c.point.durationMs.coerceAtLeast(1L),
                                        onClick = { onContinue(c) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (empty) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        Text(
                            if (query.isEmpty()) "Nothing here yet" else "No matches",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 18.sp,
                        )
                    }
                } else if (tab == VodTab.Movies) {
                    items(shownMovies, key = { it.streamId }) { m ->
                        PosterCard(m.name, m.icon, onClick = { onMovie(m) })
                    }
                } else {
                    items(shownSeries, key = { it.seriesId }) { s ->
                        PosterCard(s.name, s.cover, onClick = { onSeries(s) })
                    }
                }
            }
        }
    }
}

private fun continueKey(c: ContinueItem): String = c.point.contentId

private fun continueTitle(c: ContinueItem): Pair<String, String?> = when (c) {
    is ContinueItem.MovieItem -> c.movie.name to c.movie.icon
    is ContinueItem.EpisodeItem ->
        "${c.ref.series.name} Season ${c.ref.episode.season} Episode ${c.ref.episode.number}" to
            (c.ref.episode.image ?: c.ref.series.cover)
}

@Composable
private fun RailEntry(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalGuideColors.current
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) colors.focusedCell else colors.channelColumn,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = colors.focusedCell,
            focusedContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, colors.focusRing), shape = RoundedCornerShape(8.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
