package com.lordoftheepgs.core.pairing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Phone setup through the humandx.ca relay, never the home network. The TV makes a one-time code and a
 * P-256 key pair; the QR carries the code and the public key (the key in the #fragment, which browsers
 * never send to a server). The phone encrypts the login to that key, the relay holds only ciphertext,
 * and the TV picks it up and decrypts it here. ECDH, then HKDF-SHA256 (salt = code, info
 * "matriarch-pair-v1"), then AES-256-GCM with the code as additional data.
 */
class RelaySession private constructor(val code: String, private val keys: KeyPair, base: String) {
    /** What the QR encodes. */
    val qrUrl: String = "$base/pair?c=$code#k=${b64(keys.public.encoded)}"

    /** How the code is shown on screen and on the phone: ABCD-EFGH. */
    val displayCode: String get() = code.take(4) + "-" + code.drop(4)

    /** Decrypts the relay's {"v":1,"epk","iv","ct"} body. Throws [IOException] if it isn't for this session. */
    fun open(body: String): PairingSubmission {
        val o = runCatching { Json.parseToJsonElement(body) as JsonObject }.getOrNull() ?: throw IOException("Unreadable pairing message")
        fun field(k: String) = (o[k] as? JsonPrimitive)?.content ?: throw IOException("Pairing message is missing $k")
        if (field("v") != "1") throw IOException("Unknown pairing message version")
        val epk: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(field("epk"))))
        val shared = KeyAgreement.getInstance("ECDH").run { init(keys.private); doPhase(epk, true); generateSecret() }
        val aesKey = hkdf(shared, code.toByteArray(Charsets.UTF_8), INFO, 32)
        val plain = try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, unb64(field("iv"))))
                updateAAD(code.toByteArray(Charsets.UTF_8))
                doFinal(unb64(field("ct")))
            }
        } catch (e: java.security.GeneralSecurityException) {
            throw IOException("Pairing message failed its check")
        }
        return RelayPayload.parse(String(plain, Charsets.UTF_8))
    }

    companion object {
        const val BASE = "https://matriarch.humandx.ca"
        const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        private val INFO = "matriarch-pair-v1".toByteArray(Charsets.UTF_8)

        fun create(random: SecureRandom = SecureRandom(), base: String = BASE): RelaySession {
            val code = String(CharArray(8) { ALPHABET[random.nextInt(ALPHABET.length)] })
            val gen = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }
            return RelaySession(code, gen.generateKeyPair(), base)
        }

        // java.util.Base64 needs Android 8; older Fire TV sticks run Android 6, so base64url is done by hand.
        private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        internal fun b64(bytes: ByteArray): String {
            val sb = StringBuilder((bytes.size * 4 + 2) / 3)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
                val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else -1
                sb.append(B64[b0 ushr 2])
                sb.append(B64[((b0 and 3) shl 4) or (if (b1 < 0) 0 else b1 ushr 4)])
                if (b1 >= 0) sb.append(B64[((b1 and 15) shl 2) or (if (b2 < 0) 0 else b2 ushr 6)])
                if (b2 >= 0) sb.append(B64[b2 and 63])
                i += 3
            }
            return sb.toString()
        }

        internal fun unb64(text: String): ByteArray {
            val clean = text.trim().replace('+', '-').replace('/', '_').trimEnd('=')
            val out = java.io.ByteArrayOutputStream(clean.length * 3 / 4)
            var buffer = 0
            var bits = 0
            for (ch in clean) {
                val v = B64.indexOf(ch)
                if (v < 0) throw IOException("Bad base64")
                buffer = (buffer shl 6) or v
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    out.write((buffer shr bits) and 0xFF)
                }
            }
            return out.toByteArray()
        }

        /** RFC 5869 HKDF with HMAC-SHA256. */
        internal fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
            val prk = mac.doFinal(ikm)
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            val out = java.io.ByteArrayOutputStream()
            var t = ByteArray(0)
            var i = 1
            while (out.size() < length) {
                mac.update(t); mac.update(info); mac.update(i.toByte())
                t = mac.doFinal()
                out.write(t)
                i++
            }
            return out.toByteArray().copyOf(length)
        }
    }
}

/** The decrypted JSON: {type, server, username, password, m3u, portal, mac, epg}, "" where not used. */
object RelayPayload {
    fun parse(text: String): PairingSubmission {
        val o = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: throw IOException("Unreadable login")
        fun s(k: String) = (o[k] as? JsonPrimitive)?.content?.trim().orEmpty()
        val source = when (s("type").lowercase()) {
            "xtream" -> PairingSource.Xtream(s("server"), s("username"), (o["password"] as? JsonPrimitive)?.content.orEmpty())
            "m3u" -> PairingSource.M3u(s("m3u"))
            "portal", "stalker" -> PairingSource.Stalker(s("portal"), s("mac"))
            else -> throw IOException("Unknown playlist type")
        }
        return PairingSubmission(source, s("epg").ifEmpty { null })
    }
}

/** Talks to the relay over HTTPS. One instance per pairing screen. */
class RelayClient(private val base: String = RelaySession.BASE, private val userAgent: String = "MatriArchTV") {
    sealed interface Poll {
        data object Waiting : Poll
        data class Ready(val body: String) : Poll
        data object Expired : Poll
        data class Failed(val code: Int) : Poll
    }

    /** Opens the code for five minutes. True when the relay accepted it. */
    fun open(code: String): Boolean = request("POST", "$base/pair/api/$code/open", "{}").first == 201

    fun poll(code: String): Poll {
        val (status, body) = request("GET", "$base/pair/api/$code", null)
        return when (status) {
            204 -> Poll.Waiting
            200 -> Poll.Ready(body)
            404, 410 -> Poll.Expired
            else -> Poll.Failed(status)
        }
    }

    private fun request(method: String, url: String, body: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.useCaches = false
            c.setRequestProperty("User-Agent", userAgent)
            c.setRequestProperty("Accept", "application/json")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = c.responseCode
            val stream = if (status >= 400) c.errorStream else c.inputStream
            val text = stream?.use { s -> String(s.readNBytesCompat(MAX_BODY), Charsets.UTF_8) }.orEmpty()
            return status to text
        } finally {
            c.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private companion object { const val MAX_BODY = 32 * 1024 }
}
