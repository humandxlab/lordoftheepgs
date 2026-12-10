package com.lordoftheepgs.core.model

import java.text.Normalizer

// Compiled once: each Regex holds native ICU memory that only a GC finaliser frees, and these run per channel.
private val QUALITYVARIANTS_RE0 = Regex("[^\\p{L}\\p{N}+]+")


/** Picture quality read from a channel name. [rank] orders variants; an unmarked name sits between SD and HD. */
enum class Quality(val rank: Int, val label: String) {
    Sd(1, "SD"),
    Unknown(2, "Standard"),
    Hd(3, "HD"),
    Fhd(4, "FHD"),
    Uhd(5, "4K"),
}

data class ChannelVariant(val channel: Channel, val quality: Quality) {
    /** "7 · FHD" style label for a quality picker. */
    val label: String get() = quality.label
}

/**
 * One guide row standing for one or more channels. [primary] is the best-quality variant and the one to tune.
 * [row] is [primary] with the row's number applied: the lowest number among all variants, so numbers stay stable
 * however variants are ordered. [variants] are best first and always include [primary]; no channel is dropped.
 */
data class CollapsedChannel(
    val primary: Channel,
    val variants: List<ChannelVariant>,
    val number: String?,
) {
    val row: Channel get() = if (primary.displayNumber == number) primary else primary.copy(displayNumber = number)
    val hasVariants: Boolean get() = variants.size > 1
    fun contains(id: ChannelId): Boolean = variants.any { it.channel.id == id }
    fun containsNumber(n: String): Boolean = variants.any { it.channel.displayNumber == n }
}

/**
 * Collapses SD/HD/FHD/4K duplicates.
 *
 * App usage: `rows = QualityVariants.visible(channels, settings.collapseQualityVariants)`; pass `rows.map { it.row }` to
 * the guide (row.id is the primary id, so Select tunes the best quality); resolve typed numbers with
 * [QualityVariants.byNumber]; map the playing channel id to its row with [QualityVariants.rowFor] before highlighting;
 * on Select-and-hold or Options show `row.variants` as a picker and tune `variant.channel`.
 */
object QualityVariants {
    private val smallCaps = mapOf(
        'ᴀ' to 'a', 'ʙ' to 'b', 'ᴄ' to 'c', 'ᴅ' to 'd', 'ᴇ' to 'e', 'ꜰ' to 'f', 'ɢ' to 'g', 'ʜ' to 'h', 'ɪ' to 'i',
        'ᴊ' to 'j', 'ᴋ' to 'k', 'ʟ' to 'l', 'ᴍ' to 'm', 'ɴ' to 'n', 'ᴏ' to 'o', 'ᴘ' to 'p', 'ʀ' to 'r', 'ꜱ' to 's',
        'ᴛ' to 't', 'ᴜ' to 'u', 'ᴠ' to 'v', 'ᴡ' to 'w', 'ʏ' to 'y', 'ᴢ' to 'z',
    )

    private val uhd = setOf("uhd", "4k", "2160p", "2160", "uhdtv")
    private val fhd = setOf("fhd", "1080p", "1080i", "1080")
    private val hd = setOf("hd", "720p", "720", "hdtv")
    private val sd = setOf("sd", "576p", "576i", "480p", "480i")
    private val codec = setOf("hevc", "h265", "h264", "x265", "x264", "avc", "hq", "lq", "8k", "50fps", "60fps", "25fps", "30fps")

    private fun fold(name: String): String {
        val mapped = name.map { smallCaps[it] ?: it }.joinToString("")
        return Normalizer.normalize(mapped, Normalizer.Form.NFKC).lowercase()
            .replace("h.265", "h265").replace("h.264", "h264").replace("x.265", "x265")
    }

    private fun tokens(name: String): List<String> =
        Normalizer.normalize(fold(name), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .split(QUALITYVARIANTS_RE0)
            .filter { it.isNotEmpty() }

    private fun isQualityToken(t: String) = t in uhd || t in fhd || t in hd || t in sd || t in codec

    /** Name with quality tokens, brackets and pipes removed; empty when nothing else is left. */
    fun baseKey(name: String): String = tokens(name).filterNot(::isQualityToken).joinToString(" ")

    fun qualityOf(name: String): Quality {
        val t = tokens(name).toSet()
        return when {
            t.any { it in uhd } -> Quality.Uhd
            t.any { it in fhd } -> Quality.Fhd
            t.any { it in hd } -> Quality.Hd
            t.any { it in sd } -> Quality.Sd
            else -> Quality.Unknown
        }
    }

    /** Numbers compare by dotted integer parts ("5.1" after "5"); non-numbers and nulls sort last. */
    private fun numberKey(n: String?): List<Int>? {
        if (n.isNullOrBlank()) return null
        val parts = n.trim().split('.').map { it.toIntOrNull() ?: return null }
        return parts
    }

    private val numberOrder = Comparator<String?> { a, b ->
        val ka = numberKey(a)
        val kb = numberKey(b)
        when {
            ka == null && kb == null -> 0
            ka == null -> 1
            kb == null -> -1
            else -> {
                var r = 0
                for (i in 0 until maxOf(ka.size, kb.size)) {
                    r = (ka.getOrElse(i) { -1 }).compareTo(kb.getOrElse(i) { -1 })
                    if (r != 0) break
                }
                r
            }
        }
    }

    /**
     * Groups channels with the same base name, best quality first (ties keep input order). Rows follow the input
     * position of each group's first member. A name that is only quality tokens never merges with others.
     */
    fun collapse(channels: List<Channel>): List<CollapsedChannel> {
        val groups = LinkedHashMap<String, MutableList<Channel>>()
        channels.forEachIndexed { i, c ->
            val base = baseKey(c.name)
            val key = if (base.isEmpty()) "\u0000$i" else base
            groups.getOrPut(key) { mutableListOf() }.add(c)
        }
        return groups.values.map { members ->
            val variants = members.map { ChannelVariant(it, qualityOf(it.name)) }
                .sortedByDescending { it.quality.rank } // stable: ties keep input order
            val number = members.map { it.displayNumber }.minWithOrNull(numberOrder) ?: members.first().displayNumber
            CollapsedChannel(variants.first().channel, variants, number)
        }
    }

    /** One row per channel when [collapse] is false, so callers handle one shape. */
    fun visible(channels: List<Channel>, collapse: Boolean): List<CollapsedChannel> =
        if (collapse) collapse(channels) else channels.map { CollapsedChannel(it, listOf(ChannelVariant(it, qualityOf(it.name))), it.displayNumber) }

    /** The row that holds [id], or null. */
    fun rowFor(rows: List<CollapsedChannel>, id: ChannelId?): CollapsedChannel? =
        if (id == null) null else rows.firstOrNull { it.contains(id) }

    /** Row whose own number or any variant number equals [typed] exactly (number entry). */
    fun byNumber(rows: List<CollapsedChannel>, typed: String): CollapsedChannel? =
        rows.firstOrNull { it.number == typed } ?: rows.firstOrNull { it.containsNumber(typed) }
}
