package com.lordoftheepgs.core.ingest

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.io.File
import java.util.zip.GZIPOutputStream
import org.tukaani.xz.XZOutputStream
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

    private fun xz(s: String) = ByteArrayOutputStream().also { o -> XZOutputStream(o, org.tukaani.xz.LZMA2Options(1)).use { it.write(s.toByteArray()) } }.toByteArray()

    private fun tmp(name: String, bytes: ByteArray): File =
        File.createTempFile("fxtmp", name).also { it.writeBytes(bytes); it.deleteOnExit() }

    @Test
    fun readsLocalFilesPlainGzipAndXz() {
        assertEquals("local", UrlConnectionFetcher().open(tmp(".m3u", "local".toByteArray()).toURI().toString()).use { it.readBytes().toString(Charsets.UTF_8) })
        assertEquals("zipped", UrlConnectionFetcher().open(tmp(".xml.gz", gzip("zipped")).toURI().toString()).use { it.readBytes().toString(Charsets.UTF_8) })
        assertEquals("xzipped", UrlConnectionFetcher().open(tmp(".xml.xz", xz("xzipped")).toURI().toString()).use { it.readBytes().toString(Charsets.UTF_8) })
    }

    @Test
    fun readsXzOverHttp() {
        val b = xz("remote xz")
        server.createContext("/g.xz") { ex -> ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) } }
        assertEquals("remote xz", read("/g.xz"))
    }

    @Test
    fun missingLocalFileErrorHasNoPath() {
        val e = assertFailsWith<IOException> { UrlConnectionFetcher().open("file:///no/such/secret-dir/list.m3u") }
        assertFalse(e.message!!.contains("secret-dir"))
    }
}
