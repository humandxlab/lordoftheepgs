package com.lordoftheepgs.core.pairing

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.Socket
import java.net.URLEncoder
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PairingServerTest {
    private var now = 1_000_000L
    private val received = mutableListOf<PairingSubmission>()
    private var server: PairingServer? = null

    private class Resp(val status: Int, val body: String)

    private fun start(readTimeout: Int = 5000): PairingServer {
        val s = PairingServer(
            InetAddress.getLoopbackAddress(), 0, { received.add(it) }, { now }, readTimeoutMillis = readTimeout,
        )
        s.start()
        server = s
        return s
    }

    @AfterTest
    fun tearDown() { server?.stop() }

    private fun raw(port: Int, request: String): Resp = Socket(InetAddress.getLoopbackAddress(), port).use { sock ->
        sock.soTimeout = 5000
        sock.getOutputStream().write(request.toByteArray())
        sock.getOutputStream().flush()
        readResp(sock)
    }

    private fun readResp(sock: Socket): Resp {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = try { sock.getInputStream().read(buf) } catch (_: java.net.SocketException) { -1 }
            if (n < 0) break
            out.write(buf, 0, n)
        }
        val text = out.toString(Charsets.UTF_8)
        return Resp(text.substring(9, 12).toInt(), text.substringAfter("\r\n\r\n"))
    }

    private fun get(port: Int, path: String) = raw(port, "GET $path HTTP/1.1\r\nHost: x\r\n\r\n")

    private fun post(port: Int, path: String, form: Map<String, String>): Resp {
        val body = form.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        return raw(
            port,
            "POST $path HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\n" +
                "Content-Length: ${body.toByteArray().size}\r\n\r\n$body",
        )
    }

    private val xtream = mapOf(
        "type" to "xtream", "server" to "http://tv.example.com:8080", "username" to "bob", "password" to "p&ss w0rd",
    )

    @Test
    fun codeIsRandomAndLongEnough() {
        val s = start()
        assertTrue(s.code.length >= 6)
        assertTrue(s.urlFor("192.168.1.2").matches(Regex("http://192\\.168\\.1\\.2:\\d+/s/${s.code}")))
        assertTrue(PairingServer.newCode() != PairingServer.newCode())
    }

    @Test
    fun getServesForm() {
        val s = start()
        val r = get(s.boundPort, "/s/${s.code}")
        assertEquals(200, r.status)
        for (name in listOf("server", "username", "password", "m3u", "portal", "mac", "epg")) {
            assertTrue(r.body.contains("name=\"$name\""), name)
        }
        assertTrue(r.body.contains("This goes straight to your TV on your home network."))
        for (c in listOf("#0E0A16", "#1C1529", "#A78BFA", "#7C3AED", "#F1EDF7")) assertTrue(r.body.contains(c), c)
    }

    @Test
    fun postDeliversSubmissionOnceThenCodeIs404() {
        val s = start()
        val r = post(s.boundPort, "/s/${s.code}", xtream + ("epg" to "http://tv.example.com/guide.xml"))
        assertEquals(200, r.status)
        assertTrue(r.body.contains("Sent to your TV"))
        assertEquals(1, received.size)
        assertEquals(
            PairingSubmission(
                PairingSource.Xtream("http://tv.example.com:8080", "bob", "p&ss w0rd"),
                "http://tv.example.com/guide.xml",
            ),
            received[0],
        )
        assertEquals(404, post(s.boundPort, "/s/${s.code}", xtream).status)
        assertEquals(404, get(s.boundPort, "/s/${s.code}").status)
        assertEquals(1, received.size)
    }

    @Test
    fun rulesFieldComesThrough() {
        val s = start()
        val rules = """{"format":"lordoftheepgs-rules","version":1,"rules":[]}"""
        assertEquals(200, post(s.boundPort, "/s/${s.code}", xtream + ("rules" to rules)).status)
        assertEquals(rules, received.single().rulesJson)
    }

    @Test
    fun badRulesFieldIsRejectedAndCodeSurvives() {
        val s = start()
        assertEquals(400, post(s.boundPort, "/s/${s.code}", xtream + ("rules" to "not json")).status)
        assertTrue(received.isEmpty())
        assertEquals(200, post(s.boundPort, "/s/${s.code}", xtream).status)
        assertEquals(null, received.single().rulesJson)
    }

    @Test
    fun submissionToStringHidesSecrets() {
        val text = PairingSubmission(PairingSource.Xtream("http://h", "bob", "hunter2"), null).toString()
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("bob"))
    }

    @Test
    fun m3uAndStalkerAccepted() {
        val s = start()
        val r = post(s.boundPort, "/s/${s.code}", mapOf("type" to "m3u", "m3u" to "https://a.example/list.m3u"))
        assertEquals(200, r.status)
        assertEquals(PairingSource.M3u("https://a.example/list.m3u"), received.single().source)
        val s2 = start2()
        val r2 = post(s2.boundPort, "/s/${s2.code}", mapOf("type" to "stalker", "portal" to "http://p.example/c/", "mac" to "00:1a:79:00:00:01"))
        assertEquals(200, r2.status)
        assertEquals(PairingSource.Stalker("http://p.example/c/", "00:1A:79:00:00:01"), received.last().source)
    }

    private fun start2(): PairingServer {
        server?.stop()
        return start()
    }

    @Test
    fun invalidInputKeepsCodeAndShowsEscapedError() {
        val s = start()
        val bad = post(s.boundPort, "/s/${s.code}", mapOf("type" to "<script>", "server" to "<b>"))
        assertEquals(400, bad.status)
        assertFalse(bad.body.contains("<script>alert"))
        assertTrue(received.isEmpty())
        val badMac = post(s.boundPort, "/s/${s.code}", mapOf("type" to "stalker", "portal" to "http://p.example/", "mac" to "nope"))
        assertEquals(400, badMac.status)
        assertEquals(200, post(s.boundPort, "/s/${s.code}", xtream).status)
    }

    @Test
    fun wrongCodeAndOtherPathsAre404() {
        val s = start()
        assertEquals(404, get(s.boundPort, "/s/wrongcode").status)
        assertEquals(404, get(s.boundPort, "/").status)
        assertEquals(404, post(s.boundPort, "/s/wrongcode", xtream).status)
        assertTrue(received.isEmpty())
        assertEquals(200, get(s.boundPort, "/s/${s.code}").status)
    }

    @Test
    fun codeExpiresAfterTenMinutes() {
        val s = start()
        now += 9 * 60_000
        assertEquals(200, get(s.boundPort, "/s/${s.code}").status)
        now += 61_000
        assertEquals(404, get(s.boundPort, "/s/${s.code}").status)
        assertEquals(404, post(s.boundPort, "/s/${s.code}", xtream).status)
        assertTrue(received.isEmpty())
    }

    @Test
    fun oversizedBodyRejected() {
        val s = start()
        val r = raw(
            s.boundPort,
            "POST /s/${s.code} HTTP/1.1\r\nHost: x\r\nContent-Type: application/x-www-form-urlencoded\r\n" +
                "Content-Length: ${PairingServer.MAX_BODY + 1}\r\n\r\n",
        )
        assertEquals(413, r.status)
        assertTrue(received.isEmpty())
        // code still usable afterwards
        assertEquals(200, post(s.boundPort, "/s/${s.code}", xtream).status)
    }

    @Test
    fun bodyAtLimitIsRead() {
        val s = start()
        val r = post(s.boundPort, "/s/${s.code}", xtream + ("pad" to "a".repeat(PairingServer.MAX_BODY - 200)))
        assertEquals(200, r.status)
    }

    @Test
    fun slowClientTimesOut() {
        val s = start(readTimeout = 300)
        Socket(InetAddress.getLoopbackAddress(), s.boundPort).use { sock ->
            sock.soTimeout = 3000
            sock.getOutputStream().write("GET /s/".toByteArray())
            val t0 = System.nanoTime()
            val r = readResp(sock)
            assertEquals(408, r.status)
            assertTrue((System.nanoTime() - t0) / 1_000_000 < 2500)
        }
    }

    @Test
    fun methodsAndTypesChecked() {
        val s = start()
        assertEquals(405, raw(s.boundPort, "DELETE /s/${s.code} HTTP/1.1\r\n\r\n").status)
        assertEquals(
            415,
            raw(s.boundPort, "POST /s/${s.code} HTTP/1.1\r\nContent-Type: text/plain\r\nContent-Length: 1\r\n\r\nx").status,
        )
    }

    @Test
    fun stopClosesPort() {
        val s = start()
        val port = s.boundPort
        s.stop()
        val refused = try { Socket(InetAddress.getLoopbackAddress(), port).close(); false } catch (_: java.io.IOException) { true }
        assertTrue(refused)
    }
}
