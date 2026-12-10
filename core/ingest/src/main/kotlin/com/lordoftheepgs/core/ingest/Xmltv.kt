package com.lordoftheepgs.core.ingest

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val XMLTV_RX0 = Regex("\\s+")
private val XMLTV_RX1 = Regex("^([+-])(\\d{2}):?(\\d{2})$")

data class XmltvChannel(val id: String, val displayNames: List<String>, val iconUrl: String?)

data class XmltvProgramme(
    val channelId: String,
    val start: Instant,
    /** XMLTV allows a missing stop; the importer then ends it at the next start on the channel. */
    val stop: Instant?,
    val title: String,
    val subTitle: String? = null,
    val description: String? = null,
    val categories: List<String> = emptyList(),
    val iconUrl: String? = null,
    val episode: String? = null,
)

/** Receives guide data as it streams, so a large file never sits in memory. */
interface XmltvSink {
    fun channel(channel: XmltvChannel)
    fun programme(programme: XmltvProgramme)
}

/** What a parse saw, for import reports and the EPG Wizard's gap step. */
data class XmltvStats(val channels: Int, val programmes: Int, val skipped: Int)

/**
 * Streaming XMLTV parser over XmlPullParser (built into Android). Accepts plain or gzipped input.
 * Programmes with unreadable times or no title are skipped and counted, never fatal.
 */
object XmltvParser {
    private val timeFormat = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    fun parse(input: InputStream, sink: XmltvSink): XmltvStats {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(Decompress.maybeGzip(input), null)
        var channels = 0
        var programmes = 0
        var skipped = 0

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> readChannel(parser)?.let { sink.channel(it); channels++ }
                    "programme" -> {
                        val p = readProgramme(parser)
                        if (p != null) { sink.programme(p); programmes++ } else skipped++
                    }
                }
            }
            event = parser.next()
        }
        return XmltvStats(channels, programmes, skipped)
    }

    /** Reads an XMLTV time: `20261209011000 +0000`, `20261209011000`, or `202612090110`. No offset means UTC. */
    fun parseTime(raw: String?): Instant? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(XMLTV_RX0)
        val digits = parts[0].takeWhile { it.isDigit() }
        val padded = when (digits.length) {
            14 -> digits
            12 -> digits + "00"
            else -> return null
        }
        val local = runCatching { LocalDateTime.parse(padded, timeFormat) }.getOrNull() ?: return null
        val offsetText = parts.getOrNull(1) ?: parts[0].drop(digits.length).trim().ifEmpty { null }
        val offset = offsetText?.let { parseOffset(it) ?: return null } ?: ZoneOffset.UTC
        return local.toInstant(offset)
    }

    private fun parseOffset(text: String): ZoneOffset? {
        val m = XMLTV_RX1.find(text) ?: return null
        val sign = if (m.groupValues[1] == "-") -1 else 1
        return runCatching {
            ZoneOffset.ofHoursMinutes(sign * m.groupValues[2].toInt(), sign * m.groupValues[3].toInt())
        }.getOrNull()
    }

    private fun readChannel(p: XmlPullParser): XmltvChannel? {
        val id = p.getAttributeValue(null, "id")?.trim()
        val names = mutableListOf<String>()
        var icon: String? = null
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType == XmlPullParser.END_DOCUMENT) break
            if (p.eventType != XmlPullParser.START_TAG) continue
            when (p.name) {
                "display-name" -> p.nextText().trim().takeIf { it.isNotEmpty() }?.let(names::add)
                "icon" -> icon = icon ?: p.getAttributeValue(null, "src")
            }
        }
        return if (id.isNullOrEmpty()) null else XmltvChannel(id, names, icon)
    }

    private fun readProgramme(p: XmlPullParser): XmltvProgramme? {
        val channel = p.getAttributeValue(null, "channel")?.trim()
        val start = parseTime(p.getAttributeValue(null, "start"))
        val stop = parseTime(p.getAttributeValue(null, "stop"))
        var title: String? = null
        var sub: String? = null
        var desc: String? = null
        var icon: String? = null
        var episode: String? = null
        val categories = mutableListOf<String>()
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType == XmlPullParser.END_DOCUMENT) break
            if (p.eventType != XmlPullParser.START_TAG) continue
            when (p.name) {
                "title" -> title = title ?: p.nextText().trim()
                "sub-title" -> sub = sub ?: p.nextText().trim()
                "desc" -> desc = desc ?: p.nextText().trim()
                "category" -> p.nextText().trim().takeIf { it.isNotEmpty() }?.let(categories::add)
                "icon" -> icon = icon ?: p.getAttributeValue(null, "src")
                "episode-num" -> {
                    val system = p.getAttributeValue(null, "system")
                    val text = p.nextText().trim()
                    if (episode == null || system == "onscreen") episode = text
                }
            }
        }
        if (channel.isNullOrEmpty() || start == null || title.isNullOrEmpty()) return null
        if (stop != null && !stop.isAfter(start)) return null
        return XmltvProgramme(channel, start, stop, title, sub?.ifEmpty { null }, desc?.ifEmpty { null }, categories, icon, episode)
    }
}

object Decompress {
    /** Wraps [input] in a gzip reader when it starts with the gzip magic bytes. */
    fun maybeGzip(input: InputStream): InputStream {
        val buffered = if (input.markSupported()) input else BufferedInputStream(input)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        return if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(buffered) else buffered
    }
}
