package com.lordoftheepgs.core.ingest

import java.io.InputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A provider-sized guide: 2,000 channels, 7 days of half-hour programmes (672,000 programmes,
 * about 120 MB of XML). Generated on the fly so the test proves the parser streams.
 */
class LargeGuideImportTest {
    private val channels = 2_000
    private val slots = 7 * 48
    private val start = Instant.parse("2026-12-09T00:00:00Z")
    private val fmt = DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC)

    @Test fun importsAProviderSizedGuideWithinBudget() {
        var programmes = 0
        val sink = object : XmltvSink {
            override fun channel(channel: XmltvChannel) = Unit
            override fun programme(programme: XmltvProgramme) { programmes++ }
        }
        val runtime = Runtime.getRuntime()
        System.gc()
        val began = System.nanoTime()
        val stats = XmltvParser.parse(lazyGuide(), sink)
        val seconds = (System.nanoTime() - began) / 1e9
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        println("Large guide: ${stats.programmes} programmes in ${"%.1f".format(seconds)} s, heap in use ${usedMb} MB")
        assertEquals(channels * slots, programmes)
        assertEquals(0, stats.skipped)
        // Budget for a CI runner; the floor-device budget is measured separately on hardware (P-series checks).
        assertTrue(seconds < 60, "took $seconds s")
        assertTrue(usedMb < 256, "heap $usedMb MB suggests the guide was buffered")
    }

    /** Generates the XML chunk by chunk as the parser reads, never holding the whole file. */
    private fun lazyGuide(): InputStream = object : InputStream() {
        private var c = -1 // -1 header, 0..channels-1 channel defs, then programmes per channel
        private var phase = 0
        private var buf: ByteArray = ByteArray(0)
        private var pos = 0

        private fun refill(): Boolean {
            val text = when (phase) {
                0 -> { phase = 1; c = 0; "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<tv>\n" }
                1 -> if (c < channels) "<channel id=\"ch$c.example\"><display-name>Channel $c</display-name></channel>\n".also { c++ } else { phase = 2; c = 0; return refill() }
                2 -> if (c < channels) programmesFor(c).also { c++ } else { phase = 3; "</tv>\n" }
                else -> return false
            }
            buf = text.toByteArray(); pos = 0
            return true
        }

        override fun read(): Int {
            while (pos >= buf.size) if (!refill()) return -1
            return buf[pos++].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            while (pos >= buf.size) if (!refill()) return -1
            val n = minOf(len, buf.size - pos)
            System.arraycopy(buf, pos, b, off, n); pos += n
            return n
        }
    }

    private fun programmesFor(c: Int): String {
        val sb = StringBuilder()
        for (s in 0 until slots) {
            val a = start.plusSeconds(s * 1800L)
            sb.append("<programme start=\"").append(fmt.format(a)).append(" +0000\" stop=\"").append(fmt.format(a.plusSeconds(1800)))
                .append(" +0000\" channel=\"ch").append(c).append(".example\"><title>Show ").append(s)
                .append("</title><desc>A synthetic programme description for testing.</desc></programme>\n")
        }
        return sb.toString()
    }
}
