package com.lordoftheepgs.core.ingest

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class UrlConnectionFetcherTest {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val base get() = "http://127.0.0.1:${server.address.port}"

    private fun gzip(s: String) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(s.toByteArray()) } }.toByteArray()

    init {
        server.createContext("/plain") { ex -> ex.sendResponseHeaders(200, 0); ex.responseBody.use { it.write("hello".toByteArray()) } }
        server.createContext("/enc") { ex ->
            val b = gzip("encoded")
            ex.responseHeaders.add("Content-Encoding", "gzip")
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/file.gz") { ex ->
            val b = gzip("magic")
            ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        server.createContext("/redir") { ex -> ex.responseHeaders.add("Location", "/plain"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/loop") { ex -> ex.responseHeaders.add("Location", "/loop"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/gone") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
        server.start()
    }

    @AfterTest
    fun stop() = server.stop(0)

    private fun read(path: String) = UrlConnectionFetcher().open("$base$path").use { it.readBytes().toString(Charsets.UTF_8) }

    @Test
    fun readsPlainEncodedAndMagicGzip() {
        assertEquals("hello", read("/plain"))
        assertEquals("encoded", read("/enc"))
        assertEquals("magic", read("/file.gz"))
    }

    @Test
    fun followsRedirectsButNotForever() {
        assertEquals("hello", read("/redir"))
        assertFailsWith<HttpStatusException> { read("/loop") }
    }

    @Test
    fun errorNeverCarriesTheUrl() {
        val e = assertFailsWith<HttpStatusException> { read("/gone?password=secret") }
        assertEquals(404, e.code)
        assertFalse(e.message!!.contains("secret"))
        assertFailsWith<IOException> { UrlConnectionFetcher().open("ftp://x/y?password=secret") }
    }
}
