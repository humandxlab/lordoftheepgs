package com.lordoftheepgs.core.data

import androidx.room.withTransaction
import com.lordoftheepgs.core.ingest.HeaderHttpFetcher
import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.LoginRejected
import com.lordoftheepgs.core.ingest.CatchupType
import com.lordoftheepgs.core.ingest.SourceHealth
import com.lordoftheepgs.core.ingest.SourceOptions
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.SourceStatus
import com.lordoftheepgs.core.ingest.StalkerAccount
import com.lordoftheepgs.core.ingest.StalkerClient
import com.lordoftheepgs.core.ingest.XtreamAccount
import com.lordoftheepgs.core.ingest.XtreamClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

/**
 * What the user typed for a source. [secret] is the Xtream password. On update, null or blank keeps the
 * stored one. An M3U link that carries a token or login is split: the plain part goes to Room, the full link to the vault.
 */
data class SourceDraft(
    val kind: String,
    val name: String,
    val serverUrl: String,
    val username: String? = null,
    val secret: String? = null,
    val epgUrls: List<String> = emptyList(),
    val serverTimezone: String? = null,
    /** Guide time shift in hours; null keeps the stored value on update, 0 on add. */
    val timeShiftHours: Int? = null,
    /** Catch-up archive offset in hours; null keeps the stored value. */
    val catchupOffsetHours: Int? = null,
    /** A [CatchupType] code; null keeps the stored value. */
    val catchupType: String? = null,
)

/** What the edit screen shows for a saved playlist. The password is never included. */
data class SourceDetails(
    val id: String,
    val kind: String,
    val name: String,
    val serverUrl: String,
    val username: String?,
    val epgUrls: List<String>,
    val options: SourceOptions,
)

/** One row of the sources list. Holds no secrets, and [host] has no path or query. */
data class SourceSummary(
    val id: String,
    val kind: String,
    val name: String,
    val host: String,
    val channelCount: Int,
    val lastSyncEpochSec: Long?,
    val status: SourceStatus,
    /** A [com.lordoftheepgs.core.ingest.SyncFailure] code from the last attempt, or null. */
    val lastError: String?,
)

/** What checking a new playlist's details found. Never carries the URL or the login. */
sealed interface VerifyResult {
    data object Ok : VerifyResult
    data object LoginRejected : VerifyResult
    /** The login works but the provider says the subscription ended (on [endedOn], when it says). */
    data class AccountExpired(val endedOn: Instant?) : VerifyResult
    /** The login works but the account is switched off (banned, disabled), per the provider's [status]. */
    data class AccountInactive(val status: String) : VerifyResult
    data object Invalid : VerifyResult
    /** The server answered, but not with what this kind of playlist sends (an HTML page, say). */
    data object Unexpected : VerifyResult
    /** The server answered with an HTTP error [code]. */
    data class HttpError(val code: Int) : VerifyResult
    /** No usable connection; [reason] says which step failed. */
    data class Unreachable(val reason: Reason) : VerifyResult

    enum class Reason { UnknownHost, Timeout, Refused, Secure, Blocked, Other }
}

class SourceRepository(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    private val fetcher: HttpFetcher,
    private val now: () -> Instant = Instant::now,
    private val headerFetcher: HeaderHttpFetcher = defaultHeaderFetcher(),
) {
    fun observeSources(): Flow<List<SourceSummary>> =
        combine(db.sources().observeAll(), db.sources().observeChannelCounts()) { sources, counts ->
            val byId = counts.associate { it.sourceId to it.count }
            val at = now()
            sources.map { s ->
                SourceSummary(
                    id = s.id,
                    kind = s.kind,
                    name = s.name,
                    host = SourceSetup.displayHost(s.serverUrl),
                    channelCount = byId[s.id] ?: 0,
                    lastSyncEpochSec = s.lastSyncEpochSec,
                    status = s.health().status(at),
                    lastError = s.lastError,
                )
            }
        }

    /** Saves a new source and returns its id. Throws [IllegalArgumentException] for incomplete input. */
    suspend fun add(draft: SourceDraft): String {
        validate(draft, requireSecret = true)
        val id = UUID.randomUUID().toString()
        val where = SourceSetup.storedLocation(draft.kind, draft.serverUrl)
        val secret = if (draft.kind == SourceSetup.KIND_XTREAM || draft.kind == SourceSetup.KIND_STALKER) draft.secret?.trim() else where.secretLink
        if (secret != null) vault.put(id, secret)
        try {
            db.sources().upsert(
                SourceEntity(
                    id = id,
                    kind = draft.kind,
                    name = draft.name.trim(),
                    serverUrl = where.serverUrl,
                    username = draft.username?.trim()?.takeIf { it.isNotEmpty() },
                    epgUrls = SourceSetup.encodeEpgUrls(draft.epgUrls),
                    serverTimezone = draft.serverTimezone,
                    position = db.sources().nextPosition(),
                    lastSyncEpochSec = null,
                    timeShiftHours = SourceOptions.clampHours(draft.timeShiftHours ?: 0),
                    catchupOffsetHours = SourceOptions.clampHours(draft.catchupOffsetHours ?: 0),
                    catchupType = CatchupType.fromCode(draft.catchupType).code,
                ),
            )
        } catch (e: Exception) {
            vault.remove(id)
            throw e
        }
        return id
    }

    /** Changes a source's fields. Sync bookkeeping is kept, except a login failure is cleared so the next sync retries. */
    suspend fun update(id: String, draft: SourceDraft) {
        val existing = db.sources().get(id) ?: throw IllegalArgumentException("Unknown source")
        require(draft.kind == existing.kind) { "A source's type can't be changed" }
        validate(draft, requireSecret = false)
        val where = SourceSetup.storedLocation(draft.kind, draft.serverUrl)
        if (draft.kind == SourceSetup.KIND_XTREAM || draft.kind == SourceSetup.KIND_STALKER) {
            draft.secret?.takeIf { it.isNotBlank() }?.let { vault.put(id, it) }
        } else if (where.secretLink != null) {
            vault.put(id, where.secretLink!!)
        } else if (where.serverUrl != existing.serverUrl) {
            vault.remove(id) // a different plain link: the old tokenised one no longer applies
        }
        val health = existing.health()
        db.sources().upsert(
            existing.copy(
                name = draft.name.trim(),
                serverUrl = where.serverUrl,
                username = draft.username?.trim()?.takeIf { it.isNotEmpty() },
                epgUrls = SourceSetup.encodeEpgUrls(draft.epgUrls),
                serverTimezone = draft.serverTimezone ?: existing.serverTimezone,
                lastError = if (health.lastError == "login_rejected") null else existing.lastError,
                timeShiftHours = draft.timeShiftHours?.let { SourceOptions.clampHours(it) } ?: existing.timeShiftHours,
                catchupOffsetHours = draft.catchupOffsetHours?.let { SourceOptions.clampHours(it) } ?: existing.catchupOffsetHours,
                catchupType = draft.catchupType?.let { CatchupType.fromCode(it).code } ?: existing.catchupType,
            ),
        )
    }

    /** The saved fields of one playlist for the edit screen, or null if it is gone. */
    suspend fun details(id: String): SourceDetails? = db.sources().get(id)?.let { s ->
        SourceDetails(s.id, s.kind, s.name, s.serverUrl, s.username, SourceSetup.decodeEpgUrls(s.epgUrls), s.options())
    }

    /** Deletes the source, its lineup, guide data, rules and credentials. */
    suspend fun remove(id: String) {
        db.withTransaction { db.sources().purge(id) }
        vault.remove(id)
    }

    /** Checks a draft against the provider without saving anything. */
    suspend fun verify(draft: SourceDraft): VerifyResult = withContext(Dispatchers.IO) {
        try {
            validate(draft, requireSecret = true)
        } catch (e: IllegalArgumentException) {
            return@withContext VerifyResult.Invalid
        }
        try {
            if (draft.kind == SourceSetup.KIND_XTREAM) {
                val account = XtreamAccount(draft.serverUrl, draft.username.orEmpty().trim(), draft.secret.orEmpty())
                val info = XtreamClient(account, fetcher).login()
                xtreamAccountState(info.authenticated, info.status, info.expiresAt, now())
            } else if (draft.kind == SourceSetup.KIND_STALKER) {
                val client = StalkerClient(StalkerAccount(draft.serverUrl, draft.secret.orEmpty()), headerFetcher)
                client.handshake()
                if (client.getProfile().registered) VerifyResult.Ok else VerifyResult.LoginRejected
            } else {
                val head = fetcher.open(draft.serverUrl.trim()).use { s ->
                    val buf = ByteArray(4096)
                    String(buf, 0, maxOf(0, s.read(buf)), Charsets.UTF_8)
                }
                if (head.contains("#EXT")) VerifyResult.Ok else VerifyResult.Invalid
            }
        } catch (e: LoginRejected) {
            VerifyResult.LoginRejected
        } catch (e: Exception) {
            classifyVerify(e)
        }
    }

    private fun validate(draft: SourceDraft, requireSecret: Boolean) {
        require(SourceSetup.isSupportedKind(draft.kind)) { "Unsupported source type" }
        require(draft.name.isNotBlank()) { "Name is missing" }
        require(draft.serverUrl.isNotBlank()) { "Address is missing" }
        if (draft.kind == SourceSetup.KIND_XTREAM) {
            require(!draft.username.isNullOrBlank()) { "Username is missing" }
            if (requireSecret) require(!draft.secret.isNullOrBlank()) { "Password is missing" }
        }
        if (draft.kind == SourceSetup.KIND_STALKER) {
            val mac = draft.secret?.takeIf { it.isNotBlank() }
            if (mac != null || requireSecret) require(mac != null && StalkerAccount.isValidMac(mac)) { "MAC address is missing or invalid" }
        }
    }
}

/** How a new Xtream login's account looks: TiviMate-style, an ended or switched-off account is not added silently. */
internal fun xtreamAccountState(authenticated: Boolean, status: String?, expiresAt: Instant?, now: Instant): VerifyResult {
    if (!authenticated) return VerifyResult.LoginRejected
    val st = status?.trim().orEmpty()
    // exp_date of 0 or null means no end date on most panels.
    val ended = expiresAt != null && expiresAt.epochSecond > 0 && expiresAt.isBefore(now)
    return when {
        st.equals("Expired", ignoreCase = true) || ended -> VerifyResult.AccountExpired(expiresAt?.takeIf { it.epochSecond > 0 })
        st.isEmpty() || st.equals("Active", ignoreCase = true) -> VerifyResult.Ok
        st.equals("Banned", true) || st.equals("Disabled", true) -> VerifyResult.AccountInactive(st)
        else -> VerifyResult.Ok // unknown words (Trial and so on) still play
    }
}

internal fun SourceEntity.health() = SourceHealth(
    lastSyncEpochSec = lastSyncEpochSec,
    lastAttemptEpochSec = lastAttemptEpochSec,
    lastGuideOkEpochSec = lastGuideOkEpochSec,
    lastError = lastError,
    consecutiveFailures = consecutiveFailures,
)

internal fun SourceEntity.withHealth(h: SourceHealth) = copy(
    lastSyncEpochSec = h.lastSyncEpochSec,
    lastAttemptEpochSec = h.lastAttemptEpochSec,
    lastGuideOkEpochSec = h.lastGuideOkEpochSec,
    lastError = h.lastError,
    consecutiveFailures = h.consecutiveFailures,
)

internal fun SourceEntity.options() = SourceOptions(
    timeShiftHours = SourceOptions.clampHours(timeShiftHours),
    catchupOffsetHours = SourceOptions.clampHours(catchupOffsetHours),
    catchupType = CatchupType.fromCode(catchupType),
)

/** Turns a failed check into something the Add playlist screen can explain. Public for tests. */
internal fun classifyVerify(e: Throwable): VerifyResult {
    var t: Throwable? = e
    while (t != null) {
        when (t) {
            is com.lordoftheepgs.core.ingest.HttpStatusException -> return VerifyResult.HttpError(t.code)
            is java.net.UnknownHostException -> return VerifyResult.Unreachable(VerifyResult.Reason.UnknownHost)
            is java.net.SocketTimeoutException -> return VerifyResult.Unreachable(VerifyResult.Reason.Timeout)
            is java.net.ConnectException, is java.net.NoRouteToHostException -> return VerifyResult.Unreachable(VerifyResult.Reason.Refused)
            is javax.net.ssl.SSLException -> return VerifyResult.Unreachable(VerifyResult.Reason.Secure)
            is java.security.cert.CertificateException -> return VerifyResult.Unreachable(VerifyResult.Reason.Secure)
            is kotlinx.serialization.SerializationException -> return VerifyResult.Unexpected
        }
        if (t.message?.contains("Cleartext", ignoreCase = true) == true) return VerifyResult.Unreachable(VerifyResult.Reason.Blocked)
        if (t.message == "Unexpected login response") return VerifyResult.Unexpected
        t = t.cause
    }
    return if (e is java.io.IOException) VerifyResult.Unreachable(VerifyResult.Reason.Other) else VerifyResult.Invalid
}
