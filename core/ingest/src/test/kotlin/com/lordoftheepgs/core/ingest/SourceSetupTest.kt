package com.lordoftheepgs.core.ingest

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceSetupTest {
    private val now = Instant.parse("2026-03-10T12:00:00Z")
    private val nowSec = now.epochSecond

    @Test
    fun buildsXtreamInput() {
        val input = SourceSetup.buildInput("s1", "xtream", "host.example:8080/", "bob", "pw", listOf("http://g/x.xml"))
        assertIs<SourceInput.Xtream>(input)
        assertEquals("http://host.example:8080", input.account.baseUrl)
        assertEquals("pw", input.account.password)
        assertEquals(listOf("http://g/x.xml"), input.extraEpgUrls)
    }

    @Test
    fun xtreamNeedsUsernameAndPassword() {
        assertFailsWith<IllegalArgumentException> { SourceSetup.buildInput("s", "xtream", "h", null, "pw", emptyList()) }
        assertFailsWith<IllegalArgumentException> { SourceSetup.buildInput("s", "xtream", "h", "u", "", emptyList()) }
        assertFailsWith<IllegalArgumentException> { SourceSetup.buildInput("s", "stalker", "h", "u", "p", emptyList()) }
    }

    @Test
    fun m3uPrefersVaultLinkOverRedactedColumn() {
        val withSecret = SourceSetup.buildInput("s", "m3u", "http://h/list.m3u", null, "http://h/list.m3u?token=abc", emptyList())
        assertEquals("http://h/list.m3u?token=abc", (withSecret as SourceInput.M3u).playlistUrl)
        val plain = SourceSetup.buildInput("s", "m3u", "http://h/list.m3u", null, null, emptyList())
        assertEquals("http://h/list.m3u", (plain as SourceInput.M3u).playlistUrl)
    }

    @Test
    fun redactsCredentialsFromLinks() {
        assertEquals("http://h:8080/get/list.m3u", SourceSetup.redact("http://u:p@h:8080/get/list.m3u?username=u&password=p#x"))
        assertTrue(SourceSetup.carriesSecret("http://h/list.m3u?token=1"))
        assertTrue(SourceSetup.carriesSecret("http://u:p@h/list.m3u"))
        assertFalse(SourceSetup.carriesSecret("http://h/list.m3u"))
        assertEquals("h:8080", SourceSetup.displayHost("http://u:p@h:8080/x?y=1"))
        assertEquals("h", SourceSetup.displayHost("h/path"))
    }

    @Test
    fun splitsStoredLocationBySecret() {
        val m3u = SourceSetup.storedLocation("m3u", " http://h/l.m3u?token=abc ")
        assertEquals("http://h/l.m3u", m3u.serverUrl)
        assertEquals("http://h/l.m3u?token=abc", m3u.secretLink)
        val plain = SourceSetup.storedLocation("m3u", "http://h/l.m3u")
        assertNull(plain.secretLink)
        val x = SourceSetup.storedLocation("xtream", "http://u:p@h:80/get.php?username=u&password=p")
        assertEquals("http://h:80", x.serverUrl)
        assertNull(x.secretLink)
    }

    @Test
    fun epgUrlsRoundTrip() {
        val stored = SourceSetup.encodeEpgUrls(listOf(" http://a ", "", "http://a", "http://b"))
        assertEquals("http://a\nhttp://b", stored)
        assertEquals(listOf("http://a", "http://b"), SourceSetup.decodeEpgUrls(stored))
        assertEquals(emptyList(), SourceSetup.decodeEpgUrls(""))
    }

    @Test
    fun classifiesFailures() {
        assertEquals(SyncFailure.LoginRejected, SyncFailure.classify(LoginRejected("x")))
        assertEquals(SyncFailure.Network, SyncFailure.classify(java.io.IOException("x")))
        assertEquals(SyncFailure.Misconfigured, SyncFailure.classify(IllegalArgumentException("x")))
        assertEquals(SyncFailure.Other, SyncFailure.classify(IllegalStateException("x")))
        assertFalse(SyncFailure.LoginRejected.retryable)
        assertTrue(SyncFailure.Network.retryable)
        assertEquals(SyncFailure.Network, SyncFailure.fromCode("network"))
        assertNull(SyncFailure.fromCode(null))
    }

    @Test
    fun statusFollowsHealth() {
        assertEquals(SourceStatus.NeverSynced, SourceHealth().status(now))
        val ok = SourceHealth().afterSuccess(guideOk = true, nowSec = nowSec)
        assertEquals(SourceStatus.Ok, ok.status(now))
        assertEquals(SourceStatus.GuideStale, ok.status(now.plusSeconds(37 * 3600)))
        val noGuide = SourceHealth().afterSuccess(guideOk = false, nowSec = nowSec)
        assertEquals(SourceStatus.GuideStale, noGuide.status(now))
        val rejected = ok.afterFailure(SyncFailure.LoginRejected, nowSec + 60)
        assertEquals(SourceStatus.LoginRejected, rejected.status(now))
        assertEquals(SourceStatus.LoginRejected, SourceHealth().afterFailure(SyncFailure.LoginRejected, nowSec).status(now))
    }

    @Test
    fun failureKeepsLastGoodTimesAndSuccessResets() {
        val ok = SourceHealth().afterSuccess(true, nowSec)
        val failed = ok.afterFailure(SyncFailure.Network, nowSec + 100).afterFailure(SyncFailure.Network, nowSec + 200)
        assertEquals(nowSec, failed.lastSyncEpochSec)
        assertEquals(nowSec, failed.lastGuideOkEpochSec)
        assertEquals(nowSec + 200, failed.lastAttemptEpochSec)
        assertEquals(2, failed.consecutiveFailures)
        assertEquals(SourceStatus.Ok, failed.status(now.plusSeconds(300)))
        val healed = failed.afterSuccess(guideOk = false, nowSec = nowSec + 400)
        assertEquals(0, healed.consecutiveFailures)
        assertNull(healed.lastError)
        assertEquals(nowSec, healed.lastGuideOkEpochSec) // guide outage keeps the last good guide time
    }

    @Test
    fun syncStateBacksOffAfterFailure() {
        val failed = SourceHealth().afterSuccess(true, nowSec).afterFailure(SyncFailure.Network, nowSec + 10)
        val state = failed.syncState()
        assertEquals(1, state.consecutiveFailures)
        assertEquals(Instant.ofEpochSecond(nowSec), state.lastSuccess)
    }
}
