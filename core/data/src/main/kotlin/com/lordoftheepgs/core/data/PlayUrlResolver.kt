package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.CatchupOptions
import com.lordoftheepgs.core.ingest.CatchupResolver
import com.lordoftheepgs.core.ingest.CatchupResult
import com.lordoftheepgs.core.ingest.CatchupSupport
import com.lordoftheepgs.core.ingest.HeaderHttpFetcher
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.XtreamAccount
import com.lordoftheepgs.core.ingest.XtreamUrls
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import java.time.Instant
import com.lordoftheepgs.core.ingest.StalkerAccount
import com.lordoftheepgs.core.ingest.StalkerLinkResolver
import com.lordoftheepgs.core.ingest.StalkerLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Turns a stored stream URL into one the player can open. Stalker channels carry a `stalker://` placeholder
 * that needs `create_link` at play time; every other URL passes through unchanged.
 */
class PlayUrlResolver(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    headerFetcher: HeaderHttpFetcher = defaultHeaderFetcher(),
) {
    private val stalker = StalkerLinkResolver(headerFetcher)

    /** [sourceId] is the channel's source; a Stalker placeholder carries its own, which wins. Throws [IOException] if it can't be resolved. */
    suspend fun resolvePlayUrl(sourceId: String, url: String): String {
        if (!StalkerLinks.isStalker(url)) return url
        return withContext(Dispatchers.IO) {
            val owner = stalker.sourceId(url) ?: sourceId
            val source = db.sources().get(owner) ?: throw IOException("Unknown source")
            val mac = vault.get(owner) ?: throw IOException("Missing credentials")
            val account = try {
                StalkerAccount(source.serverUrl, mac)
            } catch (e: IllegalArgumentException) {
                throw IOException("Invalid portal login")
            }
            stalker.resolve(url, account)
        }
    }

    /** Archive URL for [airing] on [channel], or [CatchupResult.Unsupported] with a short reason (never a URL). */
    suspend fun catchupUrl(channel: Channel, airing: Airing, now: Instant): CatchupResult = withContext(Dispatchers.IO) {
        val entity = db.channels().get(channel.id.value) ?: return@withContext CatchupResult.Unsupported("Channel not found")
        val source = db.sources().get(entity.sourceId) ?: return@withContext CatchupResult.Unsupported("Source not found")
        val zone = CatchupSupport.zoneOrUtc(source.serverTimezone)
        val days = channel.catchup?.windowDays ?: 0
        val options = source.options()
        val builder = when (source.kind) {
            SourceSetup.KIND_XTREAM -> {
                val password = vault.get(source.id)
                val user = source.username
                if (user.isNullOrBlank() || password.isNullOrBlank()) {
                    return@withContext CatchupResult.Unsupported("Account details are missing")
                }
                val streamId = CatchupSupport.xtreamStreamId(entity.streamUrl)
                    ?: return@withContext CatchupResult.Unsupported("Catch-up isn't available for this channel")
                val account = try {
                    XtreamAccount(source.serverUrl, user, password)
                } catch (e: IllegalArgumentException) {
                    return@withContext CatchupResult.Unsupported("Invalid account details")
                }
                val byUrl = CatchupOptions.forLiveUrl(days, options.catchupType)
                if (byUrl != null) CatchupResolver.m3u(entity.streamUrl, byUrl, zone)
                else CatchupResolver.xtream(XtreamUrls(account), streamId, days, zone)
            }
            SourceSetup.KIND_M3U -> {
                val catchup = CatchupOptions.override(
                    CatchupSupport.m3uCatchup(entity.catchupMode, entity.catchupSource, entity.catchupDays),
                    options.catchupType,
                ) ?: return@withContext CatchupResult.Unsupported("Channel has no catch-up")
                CatchupResolver.m3u(entity.streamUrl, catchup, zone)
            }
            SourceSetup.KIND_STALKER -> return@withContext CatchupResult.Unsupported("Catch-up isn't available for this portal yet")
            else -> return@withContext CatchupResult.Unsupported("Catch-up isn't available for this source")
        }
        CatchupResolver.resolve(channel, airing, now, CatchupOptions.withOffset(builder, options.catchupOffsetHours))
    }
}
