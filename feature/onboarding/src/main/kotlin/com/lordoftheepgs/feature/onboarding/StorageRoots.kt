package com.lordoftheepgs.feature.onboarding

import android.content.Context
import android.os.Environment
import java.io.File
import java.util.UUID

/** The folders a TV user can browse for a playlist file. */
object StorageRoots {
    /**
     * App folders, shared storage when it can be read, and mounted volumes such as USB sticks.
     * Only folders that can be listed are returned, without repeats.
     */
    fun list(context: Context): List<File> {
        val found = LinkedHashMap<String, File>()
        fun add(f: File?) {
            if (f == null) return
            val key = try { f.canonicalPath } catch (e: Exception) { f.absolutePath }
            if (f.isDirectory && f.canRead() && f.list() != null) found.putIfAbsent(key, f)
        }
        context.getExternalFilesDirs(null)?.forEach { add(it) }
        add(context.filesDir)
        @Suppress("DEPRECATION")
        add(Environment.getExternalStorageDirectory())
        // USB sticks and SD cards: /storage/<volume> and, on some boxes, /mnt/media_rw/<volume>.
        listOf("/storage", "/mnt/media_rw").forEach { base ->
            File(base).listFiles()?.forEach { v ->
                if (v.name != "self" && v.name != "emulated") add(v)
            }
        }
        return found.values.toList()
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
