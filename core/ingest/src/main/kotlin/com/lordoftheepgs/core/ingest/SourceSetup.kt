package com.lordoftheepgs.core.ingest

import java.io.IOException
import java.net.URI
import java.time.Instant

/** Pure helpers for turning stored source fields into a [SourceInput], and for keeping secrets out of storage. */
object SourceSetup {
    const val KIND_XTREAM = "xtream"
    const val KIND_M3U = "m3u"
    const val KIND_STALKER = "stalker"

    fun isSupportedKind(kind: String): Boolean = kind == KIND_XTREAM || kind == KIND_M3U || kind == KIND_STALKER

    fun encodeEpgUrls(urls: List<String>): String =
        urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

    fun decodeEpgUrls(stored: String): List<String> =
        stored.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

    /**
     * Builds the input for one sync. [secret] is the vault value: the password for Xtream, or for an M3U
     * link that carried credentials the full link. Throws [IllegalArgumentException] when a field is missing.
     */
    fun buildInput(
        id: String,
        kind: String,
        serverUrl: String,
        username: String?,
        secret: String?,
        epgUrls: List<String>,
    ): SourceInput = when (kind) {
        KIND_XTREAM -> {
            require(serverUrl.isNotBlank()) { "Server address is missing" }
            require(!username.isNullOrBlank()) { "Username is missing" }
            require(!secret.isNullOrBlank()) { "Password is missing" }
            SourceInput.Xtream(id, XtreamAccount(serverUrl, username, secret), epgUrls)
        }
        KIND_M3U -> {
            val link = secret?.takeIf { it.isNotBlank() } ?: serverUrl
            require(link.isNotBlank()) { "Playlist address is missing" }
            SourceInput.M3u(id, link.trim(), epgUrls)
        }
        KIND_STALKER -> {
            require(serverUrl.isNotBlank()) { "Portal address is missing" }
            require(!secret.isNullOrBlank()) { "MAC address is missing" }
            require(StalkerAccount.isValidMac(secret)) { "MAC address must look like 00:1A:79:XX:XX:XX" }
            SourceInput.Stalker(id, serverUrl.trim(), secret.trim(), epgUrls)
        }
        else -> throw IllegalArgumentException("Unsupported source type")
    }

    /** What goes into plain columns ([serverUrl]) and what must go to the vault ([secretLink], null when none). */
    data class StoredLocation(val serverUrl: String, val secretLink: String?)

    /** Splits a playlist or server address into its storable part and its secret part, by source kind. */
    fun storedLocation(kind: String, address: String): StoredLocation = when (kind) {
        KIND_XTREAM -> StoredLocation(redact(XtreamAccount(address, "", "").baseUrl), null)
        KIND_STALKER -> StoredLocation(redact(address.trim().let { if (it.contains("://")) it else "http://$it" }), null)
        else -> {
            val link = address.trim()
            if (carriesSecret(link)) StoredLocation(redact(link), link) else StoredLocation(link, null)
        }
    }

    /** True when a link carries credentials: user info or any query string (tokens, usernames, passwords). */
    fun carriesSecret(url: String): Boolean {
        val u = parse(url) ?: return url.contains('?') || url.contains('@')
        return u.rawUserInfo != null || u.rawQuery != null
    }

    /** The link with user info, query and fragment removed: safe to store in plain columns and show. */
    fun redact(url: String): String {
        val trimmed = url.trim()
        val u = parse(trimmed) ?: return trimmed.substringBefore('?').substringBefore('#')
        val host = u.host ?: return trimmed.substringBefore('?').substringBefore('#').substringAfter("@")
        return buildString {
            append(u.scheme).append("://").append(host)
            if (u.port != -1) append(':').append(u.port)
            append(u.rawPath.orEmpty())
        }
    }

    /** The host (and port) to show in lists. */
    fun displayHost(url: String): String {
        val u = parse(url.trim().let { if (it.contains("://")) it else "http://$it" })
        val host = u?.host ?: return ""
        return if (u.port != -1) "$host:${u.port}" else host
    }

    private fun parse(url: String): URI? = try {
        URI(url.trim()).takeIf { it.scheme != null }
    } catch (e: Exception) {
        null
    }
}

/** Why a sync failed, without any URL or body text. */
enum class SyncFailure(val code: String) {
    LoginRejected("login_rejected"),
    Network("network"),
    Misconfigured("misconfigured"),
    EmptyLineup("empty_lineup"),
    Other("other");

    /** Whether trying again later without the user changing something can help. */
    val retryable: Boolean get() = this == Network || this == Other || this == EmptyLineup

    companion object {
        fun fromCode(code: String?): SyncFailure? = entries.firstOrNull { it.code == code }

        fun classify(t: Throwable): SyncFailure = when (t) {
            is LoginRejected -> LoginRejected
            // Some Xtream panels answer a bad login with HTTP 401 and {"user_info":{"auth":0}}.
            is HttpStatusException -> if (t.code == 401) LoginRejected else Network
            is IllegalArgumentException -> Misconfigured
            is IOException -> Network
            else -> Other
        }
    }
}

enum class SourceStatus { Ok, LoginRejected, GuideStale, NeverSynced }

/** The sync bookkeeping kept per source. All times are epoch seconds. */
data class SourceHealth(
    val lastSyncEpochSec: Long? = null,
    val lastAttemptEpochSec: Long? = null,
    val lastGuideOkEpochSec: Long? = null,
    val lastError: String? = null,
    val consecutiveFailures: Int = 0,
) {
    /** A sync that replaced the lineup. [guideOk] says whether any guide could be read. */
    fun afterSuccess(guideOk: Boolean, nowSec: Long) = copy(
        lastSyncEpochSec = nowSec,
        lastAttemptEpochSec = nowSec,
        lastGuideOkEpochSec = if (guideOk) nowSec else lastGuideOkEpochSec,
        lastError = null,
        consecutiveFailures = 0,
    )

    /** A failed sync: the last good data and its times stay as they were. */
    fun afterFailure(failure: SyncFailure, nowSec: Long) = copy(
        lastAttemptEpochSec = nowSec,
        lastError = failure.code,
        consecutiveFailures = consecutiveFailures + 1,
    )

    fun status(now: Instant, policy: SyncPolicy = SyncPolicy()): SourceStatus = when {
        lastError == SyncFailure.LoginRejected.code -> SourceStatus.LoginRejected
        lastSyncEpochSec == null -> SourceStatus.NeverSynced
        policy.isStale(lastGuideOkEpochSec?.let(Instant::ofEpochSecond), now) -> SourceStatus.GuideStale
        else -> SourceStatus.Ok
    }

    fun syncState() = SyncState(
        lastSuccess = lastSyncEpochSec?.let(Instant::ofEpochSecond),
        lastAttempt = lastAttemptEpochSec?.let(Instant::ofEpochSecond),
        consecutiveFailures = consecutiveFailures,
    )
}
