package com.lordoftheepgs.core.data

import com.lordoftheepgs.core.ingest.HeaderHttpFetcher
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
}
