package com.lordoftheepgs.core.pairing

import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RelayPairingTest {
    @Test fun qrCarriesCodeAndKeyOnly() {
        val s = RelaySession.create()
        assertTrue(Regex("^[2-9A-HJ-NP-Z]{8}$").matches(s.code))
        assertTrue(s.qrUrl.startsWith("https://matriarch.humandx.ca/pair?c=${s.code}#k="))
        assertTrue(!s.qrUrl.contains("192.168") && !s.qrUrl.contains("10.0."))
        assertEquals(s.code.take(4) + "-" + s.code.drop(4), s.displayCode)
    }

    @Test fun base64urlRoundTrips() {
        for (n in 0..40) {
            val bytes = ByteArray(n) { (it * 37 + 11).toByte() }
            val e = RelaySession.b64(bytes)
            assertEquals(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), e)
            assertTrue(bytes.contentEquals(RelaySession.unb64(e)))
        }
    }

    @Test fun hkdfMatchesRfc5869Case1() {
        fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val okm = RelaySession.hkdf(hex("0b".repeat(22)), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", okm.joinToString("") { "%02x".format(it) })
    }

    @Test fun payloadMapsEveryType() {
        val x = RelayPayload.parse("""{"type":"xtream","server":"https://iptv.example","username":"u","password":" p ","m3u":"","portal":"","mac":"","epg":""}""")
        assertEquals(PairingSource.Xtream("https://iptv.example", "u", " p "), x.source)
        assertEquals(null, x.epgUrl)
        val m = RelayPayload.parse("""{"type":"m3u","server":"","username":"","password":"","m3u":"https://h/l.m3u","portal":"","mac":"","epg":"https://h/e.xml"}""")
        assertEquals(PairingSource.M3u("https://h/l.m3u"), m.source)
        assertEquals("https://h/e.xml", m.epgUrl)
        val p = RelayPayload.parse("""{"type":"portal","server":"","username":"","password":"","m3u":"","portal":"http://p/c/","mac":"00:1A:79:12:34:56","epg":""}""")
        assertEquals(PairingSource.Stalker("http://p/c/", "00:1A:79:12:34:56"), p.source)
        assertFailsWith<IOException> { RelayPayload.parse("""{"type":"other"}""") }
    }

    /** Encrypts with Node's WebCrypto, the same API the phone page uses, and decrypts here. Skipped without Node. */
    @Test fun decryptsWhatWebCryptoSends() {
        val script = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "tools/pair-phone.mjs") }.firstOrNull { it.exists() } ?: return
        val node = listOf("node", "/opt/node22/bin/node").firstOrNull { runCatching { ProcessBuilder(it, "--version").start().waitFor() == 0 }.getOrDefault(false) } ?: return
        val s = RelaySession.create()
        val payload = """{"type":"xtream","server":"https://iptv.humandx.ca","username":"tester","password":"pa ss"}"""
        val proc = ProcessBuilder(node, script.path, s.qrUrl, payload).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText().trim()
        assertEquals(0, proc.waitFor(), out)
        assertEquals(PairingSource.Xtream("https://iptv.humandx.ca", "tester", "pa ss"), s.open(out).source)
        // Another session's key or code can't open it.
        assertFailsWith<IOException> { RelaySession.create().open(out) }
    }
}
