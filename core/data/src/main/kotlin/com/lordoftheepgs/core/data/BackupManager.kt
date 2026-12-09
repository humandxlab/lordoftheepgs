package com.lordoftheepgs.core.data

import android.content.Context
import androidx.room.withTransaction
import com.lordoftheepgs.core.ingest.Backup
import com.lordoftheepgs.core.ingest.BackupCodec
import com.lordoftheepgs.core.ingest.BackupFormatException
import com.lordoftheepgs.core.ingest.BackupRemap
import com.lordoftheepgs.core.ingest.BackupRule
import com.lordoftheepgs.core.ingest.BackupSource
import com.lordoftheepgs.core.ingest.RuleCodec
import com.lordoftheepgs.core.ingest.SourceSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class BackupSummary(val sources: Int, val rules: Int, val favorites: Int, val epgOverrides: Int, val includesSecrets: Boolean)

data class RestoreResult(val settingsJson: String?, val sourcesAdded: Int, val rulesAdded: Int, val favoritesAdded: Int)

/**
 * Writes and restores a backup file. Sources are restored through [SourceRepository.add] so passwords go to the vault.
 * Recent channels are not part of the backup format and are not exported.
 */
class BackupManager(
    private val db: GuideDatabase,
    private val vault: CredentialVault,
    private val sourceRepository: SourceRepository,
) {
    /** Writes the backup to [file]. [settingsJson] is the app settings JSON; passwords are written only with [includeSecrets]. */
    suspend fun export(file: File, settingsJson: String, includeSecrets: Boolean): BackupSummary = withContext(Dispatchers.IO) {
        val sources = db.sources().all()
        val backupSources = sources.map { s ->
            BackupSource(
                id = s.id,
                kind = s.kind,
                name = s.name,
                serverUrl = s.serverUrl,
                username = s.username,
                epgUrls = SourceSetup.decodeEpgUrls(s.epgUrls),
                password = if (includeSecrets) vault.get(s.id) else null,
            )
        }
        val scopes = sources.map { it.id } + ""
        val entities = scopes.flatMap { db.viewer().rules(it) }.distinctBy { it.id }.sortedBy { it.position }
        val rules = entities.mapNotNull { e -> RuleCodec.decode(e.json)?.let { BackupRule(it, e.sourceId, e.position) } }
        val favourites = db.viewer().observeFavorites().first().map { it.channelId }
        val overrides = db.viewer().epgOverrides().associate { it.channelId to it.epgChannelId }
        val backup = Backup(
            sources = backupSources,
            rules = rules,
            favourites = favourites,
            epgOverrides = overrides,
            settings = mapOf(BackupRemap.APP_SETTINGS_KEY to settingsJson),
        )
        val text = BackupCodec.encode(backup, includeSecrets)
        file.absoluteFile.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.delete()
                throw IOException("The backup file could not be written.")
            }
        }
        BackupSummary(backupSources.size, rules.size, favourites.size, overrides.size, includeSecrets)
    }

    /** Restores from [file]. Throws [BackupFormatException] with a user-safe message for an unreadable or newer file. */
    suspend fun import(file: File): RestoreResult = withContext(Dispatchers.IO) {
        if (!file.isFile) throw BackupFormatException("The backup file was not found.")
        if (file.length() > MAX_BYTES) throw BackupFormatException("This file is too large to be a backup.")
        val backup = BackupCodec.decode(file.readText(Charsets.UTF_8)).getOrThrow()

        val existing = db.sources().all()
        val idMap = mutableMapOf<String, String>()
        var sourcesAdded = 0
        for (s in backup.sources) {
            val address = if (s.kind == SourceSetup.KIND_XTREAM || s.kind == SourceSetup.KIND_STALKER) s.serverUrl else (s.password ?: s.serverUrl)
            val stored = try {
                SourceSetup.storedLocation(s.kind, address).serverUrl
            } catch (e: Exception) {
                s.serverUrl
            }
            val match = existing.firstOrNull { it.kind == s.kind && it.serverUrl == stored && it.username == s.username }
            if (match != null) {
                idMap[s.id] = match.id
                continue
            }
            val needsSecret = s.kind == SourceSetup.KIND_XTREAM || s.kind == SourceSetup.KIND_STALKER
            val newId = if (needsSecret && s.password.isNullOrBlank()) {
                // Backup made without secrets: keep the source, the user enters the password in Edit source.
                val id = UUID.randomUUID().toString()
                db.sources().upsert(
                    SourceEntity(
                        id = id, kind = s.kind, name = s.name, serverUrl = stored, username = s.username,
                        epgUrls = SourceSetup.encodeEpgUrls(s.epgUrls), serverTimezone = null,
                        position = db.sources().nextPosition(), lastSyncEpochSec = null,
                    ),
                )
                id
            } else {
                try {
                    sourceRepository.add(SourceDraft(s.kind, s.name, address, s.username, s.password, s.epgUrls))
                } catch (e: IllegalArgumentException) {
                    continue // an entry this version rejects; the rest still restore
                }
            }
            idMap[s.id] = newId
            sourcesAdded++
        }

        var rulesAdded = 0
        var favoritesAdded = 0
        db.withTransaction {
            val viewer = db.viewer()
            val known = (idMap.values.toSet() + "").flatMap { viewer.rules(it) }.distinctBy { it.id }
                .mapTo(mutableSetOf()) { it.sourceId to it.json }
            for (r in backup.rules) {
                val scope = r.sourceId?.let { idMap[it] ?: return@let "" }
                if (r.sourceId != null && scope == "") continue // its source was not restored
                val json = RuleCodec.encode(BackupRemap.rule(r.rule, idMap))
                if (!known.add(scope to json)) continue
                viewer.addRule(RuleEntity(sourceId = scope, position = r.position, json = json))
                rulesAdded++
            }
            for ((channel, epg) in backup.epgOverrides) {
                viewer.putEpgOverride(EpgOverrideEntity(BackupRemap.channelId(channel, idMap), epg))
            }
            val have = viewer.observeFavorites().first()
            val haveIds = have.mapTo(mutableSetOf()) { it.channelId }
            var next = (have.maxOfOrNull { it.position } ?: -1) + 1
            for (f in backup.favourites) {
                val id = BackupRemap.channelId(f, idMap)
                if (!haveIds.add(id)) continue
                viewer.addFavorite(FavoriteEntity(id, next++))
                favoritesAdded++
            }
        }
        RestoreResult(backup.settings[BackupRemap.APP_SETTINGS_KEY], sourcesAdded, rulesAdded, favoritesAdded)
    }

    companion object {
        const val FILE_NAME = "lordoftheepgs-backup.json"
        private const val MAX_BYTES = 16L * 1024 * 1024

        fun defaultFile(context: Context): File {
            val dir = context.getExternalFilesDir("backup") ?: context.filesDir
            return File(dir, FILE_NAME)
        }
    }
}
