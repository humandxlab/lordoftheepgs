package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A provider of DS's size (about 33,000 channels in a few hundred groups). Building the guide's views and rows
 * must stay fast enough to run on every lineup change, and never grow with favourites times channels.
 * The limits are generous for a CI runner; on a box this work runs off the main thread.
 */
class BigLineupPerfTest {
    private val groups = (1..400).map { "Group $it" }
    private val lineup = (1..33_000).map { i ->
        Channel(
            id = ChannelId("src:$i"),
            name = listOf("US", "UK", "CA").random(kotlin.random.Random(i)) + ": Channel $i" + listOf("", " HD", " FHD", " 4K")[i % 4],
            displayNumber = "$i",
            groups = listOf(groups[i % groups.size]),
        )
    }
    private val favorites = (1..500).map { ChannelId("src:${it * 60}") }
    private val recents = (1..50).map { ChannelId("src:${it * 600}") }

    private fun ms(block: () -> Unit): Long { val t = System.nanoTime(); block(); return (System.nanoTime() - t) / 1_000_000 }

    @Test fun viewsAndRowsForThirtyThreeThousandChannels() {
        repeat(2) { Browse.filters(lineup); QualityVariants.visible(lineup, true) } // warm up the JIT
        var filters: List<ChannelFilter> = emptyList()
        val tFilters = ms { filters = Browse.filters(lineup, favorites = favorites) }
        assertEquals(1 + 1 + groups.size, filters.size)
        var favs: List<Channel> = emptyList()
        val tFav = ms { favs = Browse.apply(ChannelFilter.Favorites, lineup, favorites, recents) }
        assertEquals(500, favs.size)
        val tGroup = ms { Browse.apply(ChannelFilter.Group("Group 7"), lineup, favorites, recents) }
        var rows: List<CollapsedChannel> = emptyList()
        val tFold = ms { rows = QualityVariants.visible(lineup, true) }
        assertTrue(rows.isNotEmpty() && rows.size <= lineup.size)
        println("33k lineup: filters ${tFilters} ms, favourites ${tFav} ms, group ${tGroup} ms, fold ${tFold} ms")
        assertTrue(tFilters < 1_500, "filters took $tFilters ms")
        assertTrue(tFav < 500, "favourites took $tFav ms")
        assertTrue(tGroup < 500, "group took $tGroup ms")
        assertTrue(tFold < 3_000, "variant folding took $tFold ms")
    }
}
