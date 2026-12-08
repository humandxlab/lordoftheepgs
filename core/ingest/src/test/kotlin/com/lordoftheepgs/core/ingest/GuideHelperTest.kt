package com.lordoftheepgs.core.ingest

import java.net.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuideHelperTest {
    private val cands = listOf(HelperCandidate("bbc1.uk", "BBC One"), HelperCandidate("bbc2.uk", "BBC Two"))

    private fun reply(content: String): String {
        val esc = content.replace("\\", "\\\\").replace("\"", "\\\"")
        return """{"choices":[{"message":{"content":"$esc"}}]}"""
    }

    private class Recorder(val answer: () -> HelperResponse) : PostFetcher {
        var last: HelperRequest? = null
        override fun post(request: HelperRequest): HelperResponse { last = request; return answer() }
    }

    @Test fun happyPath() {
        val rec = Recorder { HelperResponse(200, reply("""{"suggestions":[{"id":"bbc2.uk","confidence":0.4},{"id":"bbc1.uk","confidence":0.9}]}""")) }
        val r = GuideHelper(GuideHelperConfig(), rec).matchChannel("UK: BBC 1 HD", cands)
        val s = assertIs<HelperResult.Suggested>(r).suggestions
        assertEquals(listOf("bbc1.uk", "bbc2.uk"), s.map { it.id })
        assertEquals(Confidence.High, s[0].level)
        assertTrue(s[0].label.startsWith("Suggested"))
    }

    @Test fun invalidIdDiscarded() {
        val rec = Recorder { HelperResponse(200, reply("""{"suggestions":[{"id":"made.up","confidence":0.99},{"id":"bbc1.uk","confidence":0.6}]}""")) }
        val s = assertIs<HelperResult.Suggested>(GuideHelper(GuideHelperConfig(), rec).matchChannel("x", cands)).suggestions
        assertEquals(listOf("bbc1.uk"), s.map { it.id })
    }

    @Test fun onlyInvalidGivesEmpty() {
        val rec = Recorder { HelperResponse(200, reply("""{"suggestions":[{"id":"nope","confidence":1}]}""")) }
        assertEquals(emptyList(), assertIs<HelperResult.Suggested>(GuideHelper(GuideHelperConfig(), rec).matchChannel("x", cands)).suggestions)
    }

    @Test fun timeoutIsUnavailable() {
        val rec = Recorder { throw SocketTimeoutException("slow") }
        assertIs<HelperResult.Unavailable>(GuideHelper(GuideHelperConfig(), rec).matchChannel("x", cands))
    }

    @Test fun badStatusAndMalformedAreUnavailable() {
        assertIs<HelperResult.Unavailable>(GuideHelper(GuideHelperConfig(), Recorder { HelperResponse(500, "") }).matchChannel("x", cands))
        assertIs<HelperResult.Unavailable>(GuideHelper(GuideHelperConfig(), Recorder { HelperResponse(200, "not json") }).matchChannel("x", cands))
        assertIs<HelperResult.Unavailable>(GuideHelper(GuideHelperConfig(), Recorder { HelperResponse(200, reply("sure, bbc1")) }).matchChannel("x", cands))
    }

    @Test fun keyHeaderOnlyWhenSet() {
        val ok = { HelperResponse(200, reply("""{"suggestions":[]}""")) }
        val none = Recorder(ok)
        GuideHelper(GuideHelperConfig(), none).matchChannel("x", cands)
        assertFalse(none.last!!.headers.keys.any { it.equals("Authorization", true) })
        val with = Recorder(ok)
        GuideHelper(GuideHelperConfig(apiKey = "k-123"), with).matchChannel("x", cands)
        assertEquals("Bearer k-123", with.last!!.headers["Authorization"])
        assertFalse(with.last!!.toString().contains("k-123"))
    }

    @Test fun keyNeverSentOverPlainHttp() {
        val rec = Recorder { HelperResponse(200, "") }
        val r = GuideHelper(GuideHelperConfig("http://example.test/x", "k-123"), rec).matchChannel("x", cands)
        assertIs<HelperResult.Unavailable>(r)
        assertNull(rec.last)
    }

    @Test fun keyNeverInToString() {
        assertFalse(GuideHelperConfig(apiKey = "secret-key").toString().contains("secret-key"))
    }

    @Test fun registry() {
        val c = GuideHelperConfig.fromRegistry("""{"helper":{"endpoint":"https://h.example/v1","model":"m1"}}""", "k")
        assertEquals("https://h.example/v1", c.endpoint)
        assertEquals("m1", c.model)
        assertEquals("k", c.apiKey)
        assertEquals(GuideHelperConfig.DEFAULT_ENDPOINT, GuideHelperConfig.fromRegistry("garbage").endpoint)
    }

    @Test fun groupSuggestionRestrictedToGroups() {
        val rec = Recorder { HelperResponse(200, reply("""{"suggestions":[{"id":"Sports","confidence":0.7},{"id":"Other","confidence":0.9}]}""")) }
        val s = assertIs<HelperResult.Suggested>(GuideHelper(GuideHelperConfig(), rec).suggestGroup(listOf("A"), listOf("Sports", "News"))).suggestions
        assertEquals(listOf("Sports"), s.map { it.id })
    }
}
