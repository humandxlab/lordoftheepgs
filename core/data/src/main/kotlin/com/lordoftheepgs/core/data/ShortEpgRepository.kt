package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.ShortEpg
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.XtreamAccount
import com.lordoftheepgs.core.ingest.XtreamClient
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.ChannelId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Listings for one channel at a time from an Xtream panel's `get_short_epg`, for sources whose xmltv.php guide
 * failed on the last refresh. At most two requests run at once (single-connection accounts), and each channel's
 * answer is reused for 15 minutes. Never logs the URL or the login.
 */
class ShortEpgRepository(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    private val fetcher: HttpFetcher,
    private val now: () -> Instant = Instant::now,
) {
    private val gate = Semaphore(2)
    private val cache = ConcurrentHashMap<ChannelId, Pair<Instant, List<Airing>>>()
    private var failedSources: Pair<Instant, Set<String>>? = null

    /** Xtream sources whose last refresh couldn't read a full guide (checked at most once a minute). */
    private suspend fun fallbackSources(): Set<String> {
        val at = now()
        failedSources?.let { (when_, set) -> if (at.epochSecond - when_.epochSecond < 60) return set }
        val set = db.sources().all().filter { s ->
            s.kind == SourceSetup.KIND_XTREAM && s.lastSyncEpochSec != null &&
                (s.lastGuideOkEpochSec == null || s.lastGuideOkEpochSec < s.lastSyncEpochSec)
        }.map { it.id }.toSet()
        failedSources = at to set
        return set
    }

    /** Cached listings for [channel], or null when none have been fetched. */
    fun cached(channel: ChannelId): List<Airing>? = cache[channel]?.second

    /**
     * Listings for [channel] when its source needs the fallback; null when it doesn't or the request failed.
     * A failure is cached too (as empty) so a busy account isn't asked again for 15 minutes.
     */
    suspend fun listings(channel: ChannelId): List<Airing>? {
        cache[channel]?.let { (at, list) -> if (ShortEpg.isFresh(at, now())) return list }
        val sourceId = ShortEpg.sourceId(channel)
        val streamId = ShortEpg.streamId(channel) ?: return null
        if (sourceId !in fallbackSources()) return null
        return gate.withPermit {
            cache[channel]?.let { (at, list) -> if (ShortEpg.isFresh(at, now())) return@withPermit list }
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    val source = db.sources().get(sourceId) ?: return@runCatching emptyList<Airing>()
                    val password = vault.get(sourceId)
                    if (source.username.isNullOrBlank() || password.isNullOrBlank()) return@runCatching emptyList<Airing>()
                    val client = XtreamClient(XtreamAccount(source.serverUrl, source.username, password), fetcher)
                    ShortEpg.airings(channel, client.shortEpg(streamId, limit = 12))
                }.getOrDefault(emptyList())
            }
            cache[channel] = now() to list
            list
        }
    }
}
