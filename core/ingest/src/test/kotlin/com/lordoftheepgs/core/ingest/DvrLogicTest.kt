package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.DvrSettings
import com.lordoftheepgs.core.model.RecordingTiming
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DvrLogicTest {
    @Test fun defaultsAndClamping() {
        val d = DvrSettings()
        assertEquals(Duration.ofMinutes(1), d.startEarly)
        assertEquals(Duration.ofMinutes(3), d.stopLate)
        assertEquals(1, d.maxConcurrent)
        assertEquals(DvrSettings(30, 60, 8), DvrSettings(99, 99, 99).sanitised())
        assertEquals(1, DvrSettings(maxConcurrent = 0).sanitised().maxConcurrent)
    }

    @Test fun storageRootIsKeptOrNull() {
        assertEquals(null, DvrSettings().storageRoot)
        assertEquals("/storage/usb/rec", DvrSettings(storageRoot = " /storage/usb/rec ").sanitised().storageRoot)
        assertEquals(null, DvrSettings(storageRoot = "  ").sanitised().storageRoot)
    }

    @Test fun paddingMath() {
        val s = Instant.parse("2026-01-01T20:00:00Z")
        val e = Instant.parse("2026-01-01T21:00:00Z")
        assertEquals(Instant.parse("2026-01-01T19:59:00Z"), RecordingTiming.paddedStart(s, Duration.ofMinutes(1)))
        assertEquals(Instant.parse("2026-01-01T21:03:00Z"), RecordingTiming.paddedEnd(e, Duration.ofMinutes(3)))
        assertEquals(Duration.ofMinutes(30), RecordingTiming.remaining(Instant.parse("2026-01-01T20:30:00Z"), e))
        assertEquals(Duration.ZERO, RecordingTiming.remaining(Instant.parse("2026-01-01T22:00:00Z"), e))
        val now = Instant.parse("2026-01-01T20:10:00Z")
        assertEquals(now.plusSeconds(2), RecordingTiming.alarmAt(s, now))
        assertEquals(e, RecordingTiming.alarmAt(e, now))
    }

    @Test fun hlsMediaPlaylistRelativeResolution() {
        val text = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:100
            #EXTINF:5.5,
            seg100.ts
            #EXTINF:6.0,
            sub/seg101.ts?token=a b
            #EXTINF:6.0,
            /abs/seg102.ts
            #EXTINF:6.0,
            https://cdn.example.com/seg103.ts
        """.trimIndent()
        val p = HlsParser.parse(text, "http://host.example.com/live/chan/index.m3u8?x=1")
        assertFalse(p.isMaster)
        assertEquals(6, p.targetDurationSec)
        assertEquals(listOf(100L, 101L, 102L, 103L), p.segments.map { it.sequence })
        assertEquals("http://host.example.com/live/chan/seg100.ts", p.segments[0].uri)
        assertEquals("http://host.example.com/live/chan/sub/seg101.ts?token=a%20b", p.segments[1].uri)
        assertEquals("http://host.example.com/abs/seg102.ts", p.segments[2].uri)
        assertEquals("https://cdn.example.com/seg103.ts", p.segments[3].uri)
        assertEquals(5.5, p.segments[0].durationSec)
        assertFalse(p.ended)
        assertFalse(p.encrypted)
    }

    @Test fun hlsMasterPicksHighestBandwidth() {
        val text = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            low/index.m3u8
            #EXT-X-STREAM-INF:PROGRAM-ID=1,BANDWIDTH=2400000,CODECS="avc1.4d401f,mp4a.40.2"
            high/index.m3u8
        """.trimIndent()
        val p = HlsParser.parse(text, "http://h.example.com/a/master.m3u8")
        assertTrue(p.isMaster)
        assertEquals("http://h.example.com/a/high/index.m3u8", HlsParser.bestVariant(p)?.uri)
    }

    @Test fun hlsEndListMapAndKey() {
        val text = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXT-X-KEY:METHOD=AES-128,URI="k.key"
            #EXTINF:4,
            a.m4s
            #EXT-X-ENDLIST
        """.trimIndent()
        val p = HlsParser.parse(text, "http://h.example.com/v/p.m3u8")
        assertTrue(p.ended)
        assertTrue(p.encrypted)
        assertEquals("http://h.example.com/v/init.mp4", p.initUri)
        assertEquals(0L, p.segments.single().sequence)
        assertNull(HlsParser.bestVariant(p))
    }

    @Test fun isHlsUrl() {
        assertTrue(HlsParser.isHlsUrl("http://h/x/index.M3U8?token=1"))
        assertFalse(HlsParser.isHlsUrl("http://h/live/1.ts"))
    }

    @Test fun fileNames() {
        assertEquals("Recording", RecordingNames.sanitise("///"))
        assertEquals("ACDC Live", RecordingNames.sanitise("AC/DC: Live?"))
        assertEquals("Café Ünï", RecordingNames.sanitise("  Café  Ünï.. "))
        assertTrue(RecordingNames.sanitise("x".repeat(200)).length <= 60)
        val name = RecordingNames.fileName("News: 9/11", "BBC One", Instant.parse("2026-01-01T20:30:00Z"), ZoneId.of("UTC"))
        assertEquals("News 911 - BBC One - 20260101-2030.ts", name)
        assertFalse(name.contains('/'))
        assertEquals("a (2).ts", RecordingNames.unique("a.ts") { it == "a.ts" })
        assertEquals("a (3).ts", RecordingNames.unique("a.ts") { it == "a.ts" || it == "a (2).ts" })
    }
}

class DvrFormatTest {
    @Test fun bytes() {
        assertEquals("0 B", com.lordoftheepgs.core.model.DvrFormat.bytes(-5))
        assertEquals("2 KB", com.lordoftheepgs.core.model.DvrFormat.bytes(2048))
        assertEquals("812 MB", com.lordoftheepgs.core.model.DvrFormat.bytes(812L * 1024 * 1024))
        assertEquals("2.5 GB", com.lordoftheepgs.core.model.DvrFormat.bytes(2560L * 1024 * 1024))
    }
}
