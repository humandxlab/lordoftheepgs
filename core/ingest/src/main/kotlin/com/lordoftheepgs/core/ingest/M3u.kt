package com.lordoftheepgs.core.ingest

import java.io.BufferedReader
import java.io.Reader

/** The `#EXTM3U` header: guide URLs a playlist advertises (`url-tvg`, `x-tvg-url`). */
data class PlaylistHeader(val epgUrls: List<String> = emptyList())

/** How a playlist entry says catch-up works, from the `catchup*` attributes. */
data class M3uCatchup(val mode: String, val days: Int, val source: String?)

/** One playable entry from an M3U playlist, attributes kept as the provider wrote them. */
data class PlaylistEntry(
    val name: String,
    val url: String,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val logo: String? = null,
    val groups: List<String> = emptyList(),
    val channelNumber: String? = null,
    val catchup: M3uCatchup? = null,
    val attributes: Map<String, String> = emptyMap(),
)

data class Playlist(val header: PlaylistHeader, val entries: List<PlaylistEntry>)

/**
 * Line-based M3U / M3U8 parser. Tolerates missing headers, CRLF, blank lines, `#EXTGRP`
 * and `#EXTVLCOPT` lines, and commas inside quoted attribute values.
 */
object M3uParser {
    private val attribute = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")

    fun parse(reader: Reader): Playlist {
        val buffered = if (reader is BufferedReader) reader else BufferedReader(reader)
        return buffered.useLines { parse(it) }
    }

    fun parse(text: String): Playlist = parse(text.lineSequence())

    fun parse(lines: Sequence<String>): Playlist {
        var header = PlaylistHeader()
        val entries = mutableListOf<PlaylistEntry>()
        var pendingInfo: String? = null
        var pendingGroup: String? = null

        for (raw in lines) {
            val line = raw.trim().removePrefix("﻿")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U", ignoreCase = true) -> header = parseHeader(line)
                line.startsWith("#EXTINF", ignoreCase = true) -> { pendingInfo = line; pendingGroup = null }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> pendingGroup = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val info = pendingInfo
                    if (info != null) entries += entry(info, pendingGroup, line)
                    pendingInfo = null
                    pendingGroup = null
                }
            }
        }
        return Playlist(header, entries)
    }

    private fun parseHeader(line: String): PlaylistHeader {
        val attrs = attributes(line)
        val urls = listOfNotNull(attrs["url-tvg"], attrs["x-tvg-url"])
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return PlaylistHeader(urls)
    }

    private fun entry(info: String, extGroup: String?, url: String): PlaylistEntry {
        val attrs = attributes(info)
        val name = displayName(info).ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { url }
        val groups = (attrs["group-title"]?.split(';').orEmpty() + listOfNotNull(extGroup))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val catchupMode = attrs["catchup"] ?: attrs["catchup-type"]
        val catchupDays = (attrs["catchup-days"] ?: attrs["tvg-rec"] ?: attrs["timeshift"])?.trim()?.toIntOrNull()
        val catchup = if (catchupDays != null && catchupDays > 0) {
            M3uCatchup(catchupMode ?: "default", catchupDays, attrs["catchup-source"])
        } else {
            null
        }
        return PlaylistEntry(
            name = name.trim(),
            url = url,
            tvgId = attrs["tvg-id"]?.trim()?.ifEmpty { null },
            tvgName = attrs["tvg-name"]?.trim()?.ifEmpty { null },
            logo = attrs["tvg-logo"]?.trim()?.ifEmpty { null },
            groups = groups,
            channelNumber = (attrs["tvg-chno"] ?: attrs["channel-number"])?.trim()?.ifEmpty { null },
            catchup = catchup,
            attributes = attrs,
        )
    }

    private fun attributes(line: String): Map<String, String> =
        attribute.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    /** The title after the first comma that is outside quotes. */
    private fun displayName(info: String): String {
        var quoted = false
        for (i in info.indices) {
            when (info[i]) {
                '"' -> quoted = !quoted
                ',' -> if (!quoted) return info.substring(i + 1)
            }
        }
        return ""
    }
}
