package com.lordoftheepgs.core.ingest

import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

class LocalFileSyncTest {
    @Test
    fun localM3uWithXzGuideSyncs() {
        val dir = File.createTempFile("lfdir", "").also { it.delete(); it.mkdirs(); it.deleteOnExit() }
        val xml = """<?xml version="1.0"?><tv><channel id="one.example"><display-name>One</display-name></channel>
            <programme start="20300101000000 +0000" stop="20300101010000 +0000" channel="one.example"><title>Show</title></programme></tv>"""
        val guide = File(dir, "guide.xml.xz").also { f ->
            f.writeBytes(ByteArrayOutputStream().also { o -> XZOutputStream(o, LZMA2Options(1)).use { it.write(xml.toByteArray()) } }.toByteArray())
        }
        val list = File(dir, "list.m3u").also {
            it.writeText("#EXTM3U\n#EXTINF:-1 tvg-id=\"one.example\" group-title=\"News\",One\nhttp://stream.example/one.ts\n")
        }
        val outcome = SourceSync(UrlConnectionFetcher(), now = { Instant.parse("2029-12-31T12:00:00Z") }).sync(
            SourceInput.M3u("src", list.toURI().toString(), listOf(guide.toURI().toString())),
            rules = emptyList(),
            epgOverrides = emptyMap(),
            previous = null,
        )
        assertEquals(1, outcome.channels.size)
        assertNull(outcome.guides.single().error)
        assertNotNull(outcome.guides.single().stats)
    }

    @Test
    fun localLinkIsNotTreatedAsSecret() {
        val link = "file:///data/user/0/app/files/playlists/abc.m3u"
        assertEquals(false, SourceSetup.carriesSecret(link))
        assertEquals(link, SourceSetup.storedLocation(SourceSetup.KIND_M3U, link).serverUrl)
    }
}
