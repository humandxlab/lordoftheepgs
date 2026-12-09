package com.lordoftheepgs.feature.onboarding

import android.content.Context
import android.os.Environment
import java.io.File
import java.util.UUID

/** The folders a TV user can browse for a playlist file. */
object StorageRoots {
    /** Friendly names for the folders [list] returned, by path. */
    val labels = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Downloads and internal storage first, then USB sticks and SD cards by their names, then this app's
     * shared folder. The app-private files folder only appears in debug builds (the emulator check uses it).
     * Only folders that can be listed are returned, without repeats.
     */
    fun list(context: Context): List<File> {
        val found = LinkedHashMap<String, File>()
        fun add(f: File?, label: String) {
            if (f == null) return
            val key = try { f.canonicalPath } catch (e: Exception) { f.absolutePath }
            if (f.isDirectory && f.canRead() && f.list() != null && found.putIfAbsent(key, f) == null) labels[f.path] = label
        }
        @Suppress("DEPRECATION")
        val shared = Environment.getExternalStorageDirectory()
        add(File(shared, Environment.DIRECTORY_DOWNLOADS), "Downloads")
        add(shared, "Internal storage")
        // USB sticks and SD cards: /storage/<volume> and, on some boxes, /mnt/media_rw/<volume>.
        val names = volumeNames(context)
        listOf("/storage", "/mnt/media_rw").forEach { base ->
            File(base).listFiles()?.forEach { v ->
                if (v.name != "self" && v.name != "emulated") add(v, names[v.name] ?: "USB drive (${v.name})")
            }
        }
        context.getExternalFilesDirs(null)?.forEach { add(it, "MatriArch TV folder") }
        val debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable) add(context.filesDir, "App files (test builds only)")
        return found.values.toList()
    }

    /** Volume id (the folder name under /storage) to the name Android shows, such as "SanDisk USB". */
    private fun volumeNames(context: Context): Map<String, String> {
        if (android.os.Build.VERSION.SDK_INT < 24) return emptyMap()
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? android.os.storage.StorageManager ?: return emptyMap()
        return runCatching {
            sm.storageVolumes.mapNotNull { v -> v.uuid?.let { id -> v.getDescription(context)?.takeIf { it.isNotBlank() }?.let { id to it } } }.toMap()
        }.getOrDefault(emptyMap())
    }
}

/** Where a picked playlist is kept, so the source keeps working when a USB stick is removed. */
object LocalPlaylists {
    /** Copies [picked] to filesDir/playlists/<id>.m3u and returns the copy. Throws IOException when unreadable. */
    fun import(context: Context, picked: File, id: String = UUID.randomUUID().toString()): File {
        val dir = File(context.filesDir, "playlists").also { it.mkdirs() }
        val target = File(dir, "$id.m3u")
        picked.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        return target
    }
}
