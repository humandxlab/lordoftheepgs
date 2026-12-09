package com.lordoftheepgs.core.ingest

import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.io.File
import java.net.URL
import java.util.zip.GZIPInputStream
import org.tukaani.xz.XZInputStream

/** A non-success HTTP answer. The message carries the status code only, never the URL. */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * [HttpFetcher] over HttpURLConnection. Asks for gzip and unwraps it (also for plain .gz files),
 * follows up to [MAX_REDIRECTS] redirects including http to https, and never puts a URL into an error.
 */
class UrlConnectionFetcher(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 60_000,
    private val userAgent: String = "Mozilla/5.0 (Linux; Android TV) LordOfTheEpgs",
) : HttpFetcher, HeaderHttpFetcher {

    override fun open(url: String): InputStream = open(url, emptyMap())

    /** Extra [headers] (a Stalker cookie, say) go to the first host only; a redirect to another host drops them. */
    override fun open(url: String, headers: Map<String, String>): InputStream {
        var target = url.trim()
        if (target.startsWith("file:", ignoreCase = true)) return openFile(target)
        var sendHeaders = headers
        var hops = 0
        while (true) {
            val conn = connect(target, sendHeaders)
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
            when (code) {
                in 200..299 -> return wrap(conn)
                301, 302, 303, 307, 308 -> {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location == null || ++hops > MAX_REDIRECTS) throw HttpStatusException(code)
                    val next = URI(target).resolve(location)
                    if (next.host != URI(target).host) sendHeaders = emptyMap()
                    target = next.toString()
                }
                else -> {
                    conn.disconnect()
                    throw HttpStatusException(code)
                }
            }
        }
    }

    /** A `file:` link: read the file itself, unwrapping .gz and .xz by content. Errors never carry the path. */
    private fun openFile(target: String): InputStream {
        val file = try {
            File(URI(target))
        } catch (e: Exception) {
            throw IOException("Malformed link")
        }
        val raw = try {
            BufferedInputStream(file.inputStream(), 64 * 1024)
        } catch (e: IOException) {
            throw IOException("Could not read the file")
        }
        return try {
            unwrapCompressed(raw)
        } catch (e: IOException) {
            raw.close()
            throw e
        }
    }

    private fun connect(target: String, headers: Map<String, String>): HttpURLConnection {
        val conn = try {
            URL(target).openConnection() as HttpURLConnection
        } catch (e: ClassCastException) {
            throw IOException("Only http and https links are supported")
        } catch (e: java.net.MalformedURLException) {
            throw IOException("Malformed link")
        }
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept-Encoding", "gzip")
        conn.setRequestProperty("Accept", "*/*")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        return conn
    }

    private fun wrap(conn: HttpURLConnection): InputStream {
        val raw = BufferedInputStream(conn.inputStream, 64 * 1024)
        val encoded = conn.contentEncoding?.equals("gzip", ignoreCase = true) == true
        val body = unwrapCompressed(raw, forceGzip = encoded)
        return object : FilterInputStream(body) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    private companion object {
        private val XZ_MAGIC = intArrayOf(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00)

        /** Unwraps gzip or xz by their magic bytes; anything else passes through. [raw] must support mark. */
        fun unwrapCompressed(raw: BufferedInputStream, forceGzip: Boolean = false): InputStream {
            raw.mark(8)
            val head = IntArray(XZ_MAGIC.size) { raw.read() }
            raw.reset()
            return when {
                forceGzip || (head[0] == 0x1f && head[1] == 0x8b) -> GZIPInputStream(raw, 64 * 1024)
                head.contentEquals(XZ_MAGIC) -> XZInputStream(raw)
                else -> raw
            }
        }

        const val MAX_REDIRECTS = 5
    }
}
