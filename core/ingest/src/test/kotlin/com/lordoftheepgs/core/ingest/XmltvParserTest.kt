package com.lordoftheepgs.core.ingest

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class XmltvParserTest {
    private val xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="harbour.news"><display-name>Harbour News</display-name><display-name>7</display-name><icon src="http://logo.example/7.png"/></channel>
          <channel id="northline.east"><display-name>Northline Sports East HD</display-name></channel>
          <programme start="20261208200000 -0500" stop="20261208210000 -0500" channel="harbour.news">
            <title lang="en">Harbour Tonight</title><desc>Local news &amp; weather.</desc>
            <category>News</category><episode-num system="onscreen">S1E5</episode-num>
          </programme>
          <programme start="20261209020000 +0000" channel="harbour.news"><title>Weather Desk</title></programme>
          <programme start="bad" stop="20261209020000 +0000" channel="harbour.news"><title>Broken</title></programme>
          <programme start="20261209010000 +0000" stop="20261209013000 +0000" channel="northline.east"><title></title></programme>
        </tv>
    """.trimIndent()

    private class Collect : XmltvSink {
        val channels = mutableListOf<XmltvChannel>()
        val programmes = mutableListOf<XmltvProgramme>()
        override fun channel(channel: XmltvChannel) { channels += channel }
        override fun programme(programme: XmltvProgramme) { programmes += programme }
    }

    @Test fun streamsChannelsAndProgrammesAndCountsSkips() {
        val sink = Collect()
        val stats = XmltvParser.parse(xml.byteInputStream(), sink)
        assertEquals(XmltvStats(channels = 2, programmes = 2, skipped = 2), stats)
        assertEquals(listOf("Harbour News", "7"), sink.channels[0].displayNames)
        assertEquals("http://logo.example/7.png", sink.channels[0].iconUrl)
        val p = sink.programmes[0]
        assertEquals(Instant.parse("2026-12-09T01:00:00Z"), p.start)
        assertEquals(Instant.parse("2026-12-09T02:00:00Z"), p.stop)
        assertEquals("Local news & weather.", p.description)
        assertEquals(listOf("News"), p.categories)
        assertEquals("S1E5", p.episode)
        assertNull(sink.programmes[1].stop)
    }

    @Test fun readsGzippedInput() {
        val bytes = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(xml.toByteArray()) } }.toByteArray()
        assertEquals(2, XmltvParser.parse(bytes.inputStream(), Collect()).programmes)
    }

    @Test fun parsesTimeVariants() {
        assertEquals(Instant.parse("2026-12-09T01:10:00Z"), XmltvParser.parseTime("20261209011000 +0000"))
        assertEquals(Instant.parse("2026-12-09T01:10:00Z"), XmltvParser.parseTime("20261209011000"))
        assertEquals(Instant.parse("2026-12-09T01:10:00Z"), XmltvParser.parseTime("202612090110"))
        assertEquals(Instant.parse("2026-12-09T01:10:00Z"), XmltvParser.parseTime("20261208201000 -05:00"))
        assertNull(XmltvParser.parseTime("2026-12-09"))
    }
}
