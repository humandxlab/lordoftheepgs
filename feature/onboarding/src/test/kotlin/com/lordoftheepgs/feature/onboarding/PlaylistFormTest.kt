package com.lordoftheepgs.feature.onboarding

import com.lordoftheepgs.core.ingest.SourceInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistFormTest {
    @Test fun validXtream() {
        assertNull(PlaylistForm.Xtream("Home", "http://host:8080", "u", "p").validate())
    }

    @Test fun xtreamBareHostAccepted() {
        // Adding the playlist tries https:// then http:// for an address typed without a scheme.
        assertNull(PlaylistForm.Xtream("Home", "host:8080", "u", "p").validate())
        assertNotNull(PlaylistForm.Xtream("Home", "ftp://host:8080", "u", "p").validate())
        assertNotNull(PlaylistForm.Xtream("Home", "host name", "u", "p").validate())
    }

    @Test fun epgUrlStillNeedsScheme() {
        assertNotNull(PlaylistForm.M3u("A", "https://host/list.m3u", "host/epg.xml").validate())
    }

    @Test fun xtreamNeedsCredentials() {
        assertNotNull(PlaylistForm.Xtream("Home", "https://host", "", "p").validate())
        assertNotNull(PlaylistForm.Xtream("Home", "https://host", "u", "").validate())
    }

    @Test fun nameRequired() {
        assertNotNull(PlaylistForm.M3u("  ", "https://host/list.m3u").validate())
    }

    @Test fun m3uEpgOptionalButChecked() {
        assertNull(PlaylistForm.M3u("A", "https://host/list.m3u").validate())
        assertNull(PlaylistForm.M3u("A", "https://host/list.m3u", "https://host/epg.xml").validate())
        assertNotNull(PlaylistForm.M3u("A", "https://host/list.m3u", "ftp://host/epg.xml").validate())
    }

    @Test fun stalkerMac() {
        assertNull(PlaylistForm.Stalker("S", "http://portal/c/", "00:1A:79:12:34:56").validate())
        assertNotNull(PlaylistForm.Stalker("S", "http://portal/c/", "00:1A:79:12:34").validate())
        assertNotNull(PlaylistForm.Stalker("S", "http://portal/c/", "00-1A-79-12-34-56").validate())
        assertNotNull(PlaylistForm.Stalker("S", "http://portal/c/", "ZZ:1A:79:12:34:56").validate())
    }

    @Test fun toStringHidesSecrets() {
        val text = PlaylistForm.Xtream("Home", "http://secret-host", "alice", "hunter2").toString()
        assertTrue("hunter2" !in text && "alice" !in text && "secret-host" !in text)
    }

    @Test fun mapsToSourceInput() {
        val m3u = PlaylistForm.M3u("A", " https://h/l.m3u ", "https://h/e.xml").toSourceInput("id1")
        assertEquals(SourceInput.M3u("id1", "https://h/l.m3u", listOf("https://h/e.xml")), m3u)
        assertNull(PlaylistForm.Stalker("S", "http://p", "00:1A:79:12:34:56").toSourceInput("id2"))
    }

    @Test fun localFileForm() {
        val f = PlaylistForm.LocalFile("Mine", "/data/user/0/app/files/playlists/a.m3u")
        assertNull(f.validate())
        assertNotNull(PlaylistForm.LocalFile("Mine", "").validate())
        assertEquals(SourceInput.M3u("id", "file:///data/user/0/app/files/playlists/a.m3u"), f.toSourceInput("id"))
        assertEquals(false, f.toString().contains("playlists"))
    }

    @Test fun suggestsNameFromHost() {
        kotlin.test.assertEquals("My Xtream playlist", PlaylistNames.suggest("Xtream", "https://iptv.humandx.ca:443/"))
        kotlin.test.assertEquals("My M3U playlist", PlaylistNames.suggest("M3U", "http://www.example.com/get.php?x=1"))
        kotlin.test.assertEquals("My Stalker playlist", PlaylistNames.suggest("Stalker", "not a url"))
    }
}
