package com.lordoftheepgs.core.pairing

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tiny one-shot HTTP/1.1 server. The TV shows a QR code for [url]; the phone opens the form
 * served here and posts it back over the local network. Nothing leaves the LAN and submitted
 * values are never logged.
 */
class PairingServer(
    private val bindAddress: InetAddress? = null,
    private val port: Int = 0,
    private val onSubmission: (PairingSubmission) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ttlMillis: Long = TTL_MILLIS,
    private val readTimeoutMillis: Int = READ_TIMEOUT_MILLIS,
) {
    private val lock = Any()
    private var server: ServerSocket? = null
    private var createdAt = 0L
    private var used = false
    private val running = AtomicBoolean(false)
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "pairing").apply { isDaemon = true } }

    @Volatile
    var code: String = ""
        private set

    /** Actual bound port, valid after [start]. */
    val boundPort: Int get() = server?.localPort ?: -1

    fun urlFor(host: String): String = "http://$host:$boundPort/s/$code"

    /** Starts listening with a fresh one-time code and returns it. */
    fun start(): String {
        synchronized(lock) {
            check(!running.get()) { "already started" }
            code = newCode()
            createdAt = clock()
            used = false
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(bindAddress, port), 16)
            server = ss
            running.set(true)
            Thread({ acceptLoop(ss) }, "pairing-accept").apply { isDaemon = true }.start()
        }
        return code
    }

    fun stop() {
        running.set(false)
        synchronized(lock) {
            try { server?.close() } catch (_: Exception) {}
            server = null
        }
        pool.shutdownNow()
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get()) {
            val s = try { ss.accept() } catch (_: Exception) { break }
            try {
                pool.execute { handle(s) }
            } catch (_: Exception) {
                closeQuietly(s)
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = readTimeoutMillis
                val deadline = System.nanoTime() + readTimeoutMillis * 1_000_000L
                serve(s, deadline)
            } catch (_: SocketTimeoutException) {
                runCatching { respond(s, 408, "Request Timeout", "text/plain; charset=utf-8", "Request timed out") }
            } catch (_: Exception) {
                // malformed or dropped connection: nothing to say, nothing to log
            } catch (_: LinkageError) {
                // a platform method missing on an older box must never take the app down
            } catch (_: OutOfMemoryError) {
                // same: drop this request, keep the app
            }
        }
    }

    private fun serve(s: Socket, deadline: Long) {
        val input = s.getInputStream()
        val head = readHead(input, deadline) ?: return respond(s, 431, "Request Header Fields Too Large", TEXT, "Headers too large")
        val lines = head.split("\r\n")
        val parts = lines[0].split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return respond(s, 400, "Bad Request", TEXT, "Bad request")
        val method = parts[0]
        val path = parts[1].substringBefore('?')
        val headers = HashMap<String, String>()
        for (l in lines.drop(1)) {
            val i = l.indexOf(':')
            if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }

        val given = path.removePrefix("/s/").takeIf { path.startsWith("/s/") }
        if (given == null) return notFound(s)

        when (method) {
            "GET" -> if (valid(given)) page(s, 200, PairingPages.form(code)) else notFound(s)
            "POST" -> {
                if (headers["transfer-encoding"] != null) return respond(s, 411, "Length Required", TEXT, "Length required")
                val len = headers["content-length"]?.toIntOrNull()
                    ?: return respond(s, 411, "Length Required", TEXT, "Length required")
                if (len < 0) return respond(s, 400, "Bad Request", TEXT, "Bad request")
                if (len > MAX_BODY) return respond(s, 413, "Payload Too Large", TEXT, "Body too large")
                val type = headers["content-type"].orEmpty().lowercase()
                if (!type.startsWith("application/x-www-form-urlencoded")) {
                    return respond(s, 415, "Unsupported Media Type", TEXT, "Unsupported content type")
                }
                if (!valid(given)) return notFound(s)
                val body = readBody(input, len, deadline)
                val fields = parseForm(String(body, Charsets.UTF_8))
                val result = validate(fields)
                val submission = result.first
                if (submission == null) {
                    return page(s, 400, PairingPages.form(code, result.second))
                }
                // Consume the code atomically so a double post cannot deliver twice.
                val ok = synchronized(lock) {
                    if (valid(given)) { used = true; true } else false
                }
                if (!ok) return notFound(s)
                onSubmission(submission)
                page(s, 200, PairingPages.sent())
            }
            else -> respond(s, 405, "Method Not Allowed", TEXT, "Method not allowed", "Allow: GET, POST\r\n")
        }
    }

    private fun valid(given: String): Boolean = synchronized(lock) {
        if (!running.get() || used || clock() - createdAt >= ttlMillis) return false
        MessageDigest.isEqual(given.toByteArray(Charsets.UTF_8), code.toByteArray(Charsets.UTF_8))
    }

    private fun readHead(input: InputStream, deadline: Long): String? {
        val buf = ByteArrayOutputStream()
        var matched = 0
        val tail = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (true) {
            checkDeadline(deadline)
            val b = input.read()
            if (b < 0) throw java.io.EOFException()
            buf.write(b)
            if (buf.size() > MAX_HEAD) return null
            matched = if (b.toByte() == tail[matched]) matched + 1 else if (b.toByte() == tail[0]) 1 else 0
            if (matched == 4) return String(buf.toByteArray(), Charsets.ISO_8859_1).dropLast(4)
        }
    }

    private fun readBody(input: InputStream, len: Int, deadline: Long): ByteArray {
        val out = ByteArray(len)
        var off = 0
        while (off < len) {
            checkDeadline(deadline)
            val n = input.read(out, off, len - off)
            if (n < 0) throw java.io.EOFException()
            off += n
        }
        return out
    }

    private fun checkDeadline(deadline: Long) {
        if (System.nanoTime() > deadline) throw SocketTimeoutException()
    }

    private fun parseForm(body: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (pair in body.split('&')) {
            if (pair.isEmpty()) continue
            val i = pair.indexOf('=')
            val k = if (i < 0) pair else pair.substring(0, i)
            val v = if (i < 0) "" else pair.substring(i + 1)
            try {
                // The String overload: decode(String, Charset) only exists on Android 13 and up.
                map[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8").trim()
            } catch (_: IllegalArgumentException) {
                // skip undecodable pair
            }
        }
        return map
    }

    private fun validate(f: Map<String, String>): Pair<PairingSubmission?, String> {
        fun field(name: String) = f[name].orEmpty()
        fun httpUrl(v: String) = v.length <= MAX_FIELD && (v.startsWith("http://") || v.startsWith("https://")) &&
            v.length > 8 && v.none { it.isWhitespace() || it.isISOControl() }

        val epg = field("epg")
        if (epg.isNotEmpty() && !httpUrl(epg)) return null to "The EPG address must start with http:// or https://."
        val epgOrNull = epg.ifEmpty { null }
        val rules = field("rules")
        if (rules.length > MAX_RULES) return null to "The rules file is too large."
        if (rules.isNotEmpty() && !rules.startsWith("{")) return null to "The rules should be the JSON from the EPG tool."
        val rulesOrNull = rules.ifEmpty { null }

        val source: PairingSource = when (field("type")) {
            "xtream" -> {
                val server = field("server")
                val user = field("username")
                val pass = field("password")
                if (!httpUrl(server)) return null to "Enter the server address, starting with http:// or https://."
                if (user.isEmpty() || user.length > MAX_FIELD) return null to "Enter your username."
                if (pass.isEmpty() || pass.length > MAX_FIELD) return null to "Enter your password."
                PairingSource.Xtream(server, user, pass)
            }
            "m3u" -> {
                val url = field("m3u")
                if (!httpUrl(url)) return null to "Enter the M3U address, starting with http:// or https://."
                PairingSource.M3u(url)
            }
            "stalker" -> {
                val portal = field("portal")
                val mac = field("mac").uppercase().replace('-', ':')
                if (!httpUrl(portal)) return null to "Enter the portal address, starting with http:// or https://."
                if (!MAC.matches(mac)) return null to "Enter the MAC address like 00:1A:79:00:00:00."
                PairingSource.Stalker(portal, mac)
            }
            else -> return null to "Choose a playlist type."
        }
        return PairingSubmission(source, epgOrNull, rulesOrNull) to ""
    }

    private fun notFound(s: Socket) = page(s, 404, PairingPages.notFound())

    private fun page(s: Socket, status: Int, html: String) =
        respond(s, status, REASONS[status] ?: "OK", "text/html; charset=utf-8", html)

    private fun respond(s: Socket, status: Int, reason: String, type: String, body: String, extra: String = "") {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: $type\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n" +
            "Cache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Referrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; form-action 'self'\r\n" +
            extra + "\r\n"
        val out = s.getOutputStream()
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(bytes)
        out.flush()
    }

    private fun closeQuietly(s: Socket) { try { s.close() } catch (_: Exception) {} }

    companion object {
        const val TTL_MILLIS = 10 * 60 * 1000L
        const val MAX_BODY = 128 * 1024
        const val MAX_RULES = 64 * 1024
        const val READ_TIMEOUT_MILLIS = 5_000
        private const val MAX_HEAD = 8 * 1024
        private const val MAX_FIELD = 2048
        private const val TEXT = "text/plain; charset=utf-8"
        private val MAC = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")
        private val REASONS = mapOf(200 to "OK", 400 to "Bad Request", 404 to "Not Found")
        private const val ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val CODE_LENGTH = 8
        private val random = SecureRandom()

        internal fun newCode(): String = buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
    }
}
