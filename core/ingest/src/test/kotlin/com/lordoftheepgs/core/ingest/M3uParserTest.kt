package com.lordoftheepgs.core.ingest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class M3uParserTest {
    private val sample = """
        #EXTM3U url-tvg="http://guide.example/a.xml.gz,http://guide.example/b.xml" x-tvg-url="http://guide.example/b.xml"
        #EXTINF:-1 tvg-id="harbour.news" tvg-name="CA | Harbour News HD" tvg-logo="http://logo.example/7.png" group-title="CA | News;Local" tvg-chno="7" catchup="xc" catchup-days="3",CA | Harbour News HD
        http://provider.example/live/u/p/1007.ts
        #EXTINF:-1 tvg-id="" group-title="Sports, Hockey",Northline Sports East
        #EXTVLCOPT:http-user-agent=Test
        http://provider.example/live/u/p/1024.ts

        #EXTINF:-1,City Culture
        #EXTGRP:Entertainment
        http://provider.example/live/u/p/1042.m3u8
    """.trimIndent()

    @Test fun readsHeaderGuideUrlsWithoutDuplicates() {
        val p = M3uParser.parse(sample)
        assertEquals(listOf("http://guide.example/a.xml.gz", "http://guide.example/b.xml"), p.header.epgUrls)
    }

    @Test fun readsAttributesNameAndCatchup() {
        val e = M3uParser.parse(sample).entries[0]
        assertEquals("CA | Harbour News HD", e.name)
        assertEquals("harbour.news", e.tvgId)
        assertEquals(listOf("CA | News", "Local"), e.groups)
        assertEquals("7", e.channelNumber)
        assertEquals(M3uCatchup("xc", 3, null), e.catchup)
    }

    @Test fun keepsCommasInsideQuotedGroupsAndSkipsVlcOptions() {
        val e = M3uParser.parse(sample).entries[1]
        assertEquals("Northline Sports East", e.name)
        assertEquals(listOf("Sports, Hockey"), e.groups)
        assertNull(e.tvgId)
        assertEquals("http://provider.example/live/u/p/1024.ts", e.url)
    }

    @Test fun readsExtGrp() {
        val e = M3uParser.parse(sample).entries[2]
        assertEquals(listOf("Entertainment"), e.groups)
        assertEquals(3, M3uParser.parse(sample).entries.size)
    }

    @Test fun toleratesMissingHeaderAndCrlf() {
        val p = M3uParser.parse("#EXTINF:-1,One\r\nhttp://x/1.ts\r\n")
        assertEquals("One", p.entries.single().name)
    }
}
