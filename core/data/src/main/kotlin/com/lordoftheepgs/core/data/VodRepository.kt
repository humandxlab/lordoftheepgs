package com.lordoftheepgs.core.data

import androidx.room.withTransaction
import com.lordoftheepgs.core.ingest.Episode
import com.lordoftheepgs.core.ingest.HttpFetcher
import com.lordoftheepgs.core.ingest.ResumePoint
import com.lordoftheepgs.core.ingest.SeriesInfo
import com.lordoftheepgs.core.ingest.SourceSetup
import com.lordoftheepgs.core.ingest.VodCachePolicy
import com.lordoftheepgs.core.ingest.VodCatalog
import com.lordoftheepgs.core.ingest.VodCatalogCodec
import com.lordoftheepgs.core.ingest.VodInfo
import com.lordoftheepgs.core.ingest.VodProgress
import com.lordoftheepgs.core.ingest.VodStream
import com.lordoftheepgs.core.ingest.WatchEntry
import com.lordoftheepgs.core.ingest.XtreamAccount
import com.lordoftheepgs.core.ingest.XtreamVodClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** An Xtream source, the only kind with movies and series. */
data class VodSource(val id: String, val name: String)

/**
 * Movies and series for Xtream sources, plus resume points and favourites.
 *
 * The catalogue is cached in memory and as one JSON file per source in [cacheDir] (see
 * [VodCatalogCodec]; it holds titles and ids only, never credentials), and re-fetched after
 * [VodCachePolicy.TTL_MS] or on `forceRefresh`. If a refresh fails and an older copy exists,
 * the older copy is served.
 */
class VodRepository(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    private val fetcher: HttpFetcher,
    private val cacheDir: File,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()
    private val memory = HashMap<String, Pair<VodCatalog, Long>>()

    suspend fun xtreamSources(): List<VodSource> =
        db.sources().all().filter { it.kind == SourceSetup.KIND_XTREAM }.map { VodSource(it.id, it.name) }

    suspend fun catalog(sourceId: String, forceRefresh: Boolean = false): VodCatalog = lock.withLock {
        withContext(Dispatchers.IO) {
            val now = nowMs()
            val cached = memory[sourceId] ?: readDisk(sourceId)?.also { memory[sourceId] = it }
            if (!forceRefresh && cached != null && VodCachePolicy.isFresh(cached.second, now)) return@withContext cached.first
            try {
                val client = client(sourceId)
                val fresh = VodCatalog(
                    movieCategories = client.vodCategories(),
                    seriesCategories = client.seriesCategories(),
                    movies = client.vodStreams(),
                    series = client.series(),
                )
                memory[sourceId] = fresh to now
                writeDisk(sourceId, fresh, now)
                fresh
            } catch (e: java.io.IOException) {
                cached?.first ?: throw e
            }
        }
    }

    suspend fun movieInfo(sourceId: String, streamId: Long): VodInfo? =
        withContext(Dispatchers.IO) { client(sourceId).vodInfo(streamId) }

    suspend fun seriesInfo(sourceId: String, seriesId: Long): SeriesInfo? =
        withContext(Dispatchers.IO) { client(sourceId).seriesInfo(seriesId) }

    /** The stream link for a movie. Contains the account password: pass it to the player, never log it. */
    suspend fun movieUrl(sourceId: String, movie: VodStream): String =
        client(sourceId).urls.movie(movie.streamId, movie.containerExtension ?: DEFAULT_EXTENSION)

    /** The stream link for an episode. Contains the account password: pass it to the player, never log it. */
    suspend fun episodeUrl(sourceId: String, episode: Episode): String =
        client(sourceId).urls.episode(episode.id, episode.containerExtension ?: DEFAULT_EXTENSION)

    suspend fun saveProgress(contentId: String, positionMs: Long, durationMs: Long, title: String, sourceId: String) {
        db.vod().upsertProgress(
            VodProgressEntity(contentId, positionMs.coerceAtLeast(0), durationMs.coerceAtLeast(0), nowMs(), title, sourceId),
        )
    }

    fun observeContinueWatching(limit: Int = 50): Flow<List<WatchEntry>> =
        db.vod().observeProgress(limit).map { rows ->
            rows.map { VodProgress.entry(it.contentId, it.positionMs, it.durationMs, it.lastWatchedMs) }
        }

    suspend fun resume(contentId: String): ResumePoint? =
        db.vod().progress(contentId)?.let { VodProgress.entry(it.contentId, it.positionMs, it.durationMs, it.lastWatchedMs).point }

    suspend fun clearProgress(contentId: String) = db.vod().deleteProgress(contentId)

    /** Adds or removes the favourite; returns true when it is now a favourite. */
    suspend fun toggleFavorite(contentId: String): Boolean = db.withTransaction {
        if (db.vod().isFavorite(contentId)) {
            db.vod().removeFavorite(contentId)
            false
        } else {
            db.vod().addFavorite(VodFavoriteEntity(contentId))
            true
        }
    }

    fun observeFavorites(): Flow<Set<String>> = db.vod().observeFavorites().map { it.toSet() }

    private suspend fun client(sourceId: String): XtreamVodClient {
        val source = db.sources().get(sourceId)
        require(source != null && source.kind == SourceSetup.KIND_XTREAM) { "Not an Xtream source" }
        val password = withContext(Dispatchers.IO) { vault.get(sourceId) }
        require(!source.username.isNullOrBlank() && !password.isNullOrBlank()) { "Account details are missing" }
        return XtreamVodClient(XtreamAccount(source.serverUrl, source.username, password), fetcher)
    }

    private fun file(sourceId: String) = File(cacheDir, "vod/${sourceId.filter { it.isLetterOrDigit() || it == '-' }}.json")

    private fun readDisk(sourceId: String): Pair<VodCatalog, Long>? =
        runCatching { file(sourceId).takeIf { it.isFile }?.readText()?.let(VodCatalogCodec::decode) }.getOrNull()

    private fun writeDisk(sourceId: String, catalog: VodCatalog, at: Long) {
        runCatching {
            val target = file(sourceId)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(VodCatalogCodec.encode(catalog, at))
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
        }
    }

    private companion object {
        const val DEFAULT_EXTENSION = "mp4"
    }
}
