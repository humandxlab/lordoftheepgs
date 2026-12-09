package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.HeaderHttpFetcher
import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.RuleCodec
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.SourceSync
import com.lordoftheepgs.core.ingest.SyncFailure
import com.lordoftheepgs.core.ingest.SyncPolicy
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/** The outcome for one source. Carries no URLs or provider text. */
data class SourceSyncResult(
    val sourceId: String,
    val name: String,
    /** Null when the lineup was refreshed. */
    val failure: SyncFailure?,
    val channelCount: Int,
    /** True when at least one guide could be read. False with no [failure] means the old guide was kept. */
    val guideUpdated: Boolean,
    /** True when the source was not due yet and nothing ran. */
    val skipped: Boolean = false,
) {
    val succeeded: Boolean get() = failure == null && !skipped
}

data class SyncSummary(val results: List<SourceSyncResult>) {
    val succeeded: Int get() = results.count { it.succeeded }
    val failed: Int get() = results.count { it.failure != null }
    val skipped: Int get() = results.count { it.skipped }
    val guideOutages: Int get() = results.count { it.succeeded && !it.guideUpdated }

    /** Failures that trying again later could fix. */
    val shouldRetry: Boolean get() = results.any { it.failure?.retryable == true }
}

/**
 * Refreshes sources: reads the source and its secret, runs [SourceSync] with the saved rules and EPG
 * overrides, writes the result through [GuideRepository], and records the outcome on the source.
 * Runs are serialised, so a manual refresh and the background one never overlap.
 */
class SyncRunner(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    private val guideRepository: GuideRepository,
    private val fetcher: HttpFetcher,
    private val policy: SyncPolicy = SyncPolicy(),
    private val now: () -> Instant = Instant::now,
    private val headerFetcher: HeaderHttpFetcher = defaultHeaderFetcher(),
) {
    private val lock = Mutex()

    suspend fun syncSource(id: String): SourceSyncResult = lock.withLock { runOne(id) }

    suspend fun syncAll(): SyncSummary = lock.withLock {
        SyncSummary(db.sources().all().map { runOne(it.id) })
    }

    /** Syncs only the sources the policy says are due, honouring each one's failure backoff. */
    suspend fun syncDue(interval: Duration = SyncPolicy.DEFAULT_INTERVAL, isAppStart: Boolean = false): SyncSummary = lock.withLock {
        val at = now()
        SyncSummary(
            db.sources().all().map { s ->
                val due = policy.nextRun(s.health().syncState(), at, interval, isAppStart = isAppStart) <= at
                if (due) runOne(s.id) else SourceSyncResult(s.id, s.name, null, 0, guideUpdated = false, skipped = true)
            },
        )
    }

    private suspend fun runOne(id: String): SourceSyncResult {
        val source = db.sources().get(id)
            ?: return SourceSyncResult(id, "", SyncFailure.Misconfigured, 0, guideUpdated = false)
        return try {
            val input = SourceSetup.buildInput(
                id = source.id,
                kind = source.kind,
                serverUrl = source.serverUrl,
                username = source.username,
                secret = vault.get(source.id),
                epgUrls = SourceSetup.decodeEpgUrls(source.epgUrls),
            )
            val rules = db.viewer().rules(source.id).mapNotNull { RuleCodec.decode(it.json) }
            val overrides = db.viewer().epgOverrides().mapNotNull { o ->
                runCatching { ChannelId(o.channelId) to o.epgChannelId }.getOrNull()
            }.toMap()

            val outcome = withContext(Dispatchers.IO) {
                SourceSync(fetcher, headerFetcher, now).sync(input, rules, overrides, previous = null, options = source.options())
            }
            // An empty answer over an existing lineup is a provider outage, not an empty lineup.
            if (outcome.channels.isEmpty() && db.sources().channelCount(source.id) > 0) {
                return fail(source, SyncFailure.EmptyLineup)
            }
            guideRepository.apply(outcome, positionOffset = source.position * POSITION_STRIDE)
            db.airings().deleteEndedBefore(now().epochSecond - KEEP_PAST.seconds)

            val guideOk = outcome.publish != null
            val fresh = db.sources().get(id) ?: return SourceSyncResult(id, source.name, null, outcome.channels.size, guideOk)
            db.sources().upsert(
                fresh.withHealth(fresh.health().afterSuccess(guideOk, now().epochSecond)).copy(
                    serverTimezone = fresh.serverTimezone ?: outcome.account?.serverTimezone?.id,
                ),
            )
            SourceSyncResult(id, source.name, null, outcome.channels.size, guideOk)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(source, SyncFailure.classify(e))
        } catch (e: OutOfMemoryError) {
            // A provider too big for this box: record a failed sync instead of closing the app.
            fail(source, SyncFailure.Other)
        }
    }

    private suspend fun fail(source: SourceEntity, failure: SyncFailure): SourceSyncResult {
        val fresh = db.sources().get(source.id) ?: source
        db.sources().upsert(fresh.withHealth(fresh.health().afterFailure(failure, now().epochSecond)))
        return SourceSyncResult(source.id, source.name, failure, db.sources().channelCount(source.id), guideUpdated = false)
    }

    private companion object {
        /** Room for each source's channel numbering, so sources keep their relative order. */
        const val POSITION_STRIDE = 100_000
        val KEEP_PAST: Duration = Duration.ofDays(14)
    }
}
