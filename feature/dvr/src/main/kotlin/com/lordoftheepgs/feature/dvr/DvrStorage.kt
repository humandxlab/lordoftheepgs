package com.lordoftheepgs.feature.dvr

import android.content.Context
import java.io.File

/** A place recordings can go. [path] is the recordings folder itself. */
data class StorageChoice(val label: String, val path: String, val freeBytes: Long)

/** The folder recordings use, and why it isn't the one the user picked, if so. */
data class StorageResolution(val dir: File, val fellBackReason: String?)

object DvrStorage {
    /** App-specific external storage when present, else internal storage. Needs no storage permission. */
    fun recordingsDir(context: Context): File = resolve(context, null).dir

    /**
     * Uses [storageRoot] when it can be written (a USB drive's app folder, say), otherwise the default
     * folder with a [StorageResolution.fellBackReason] such as an unplugged drive.
     */
    fun resolve(context: Context, storageRoot: String?): StorageResolution {
        var reason: String? = null
        if (!storageRoot.isNullOrBlank()) {
            val chosen = File(storageRoot)
            if (usable(chosen)) return StorageResolution(chosen, null)
            reason = "The chosen recording drive isn't available, so recordings use the TV's own storage."
        }
        val external = context.getExternalFilesDir("recordings")
        if (external != null && usable(external)) return StorageResolution(external, reason)
        return StorageResolution(File(context.filesDir, "recordings").also { it.mkdirs() }, reason)
    }

    fun freeBytes(context: Context, storageRoot: String? = null): Long = resolve(context, storageRoot).dir.usableSpace

    /**
     * Internal storage plus each external volume's app-specific folder (USB drives and SD cards).
     * Those folders need no permission. Unmounted or unwritable volumes are left out.
     */
    fun candidates(context: Context): List<StorageChoice> {
        val out = mutableListOf<StorageChoice>()
        val internal = File(context.filesDir, "recordings").also { it.mkdirs() }
        out += StorageChoice("TV storage", internal.path, internal.usableSpace)
        val dirs = try {
            context.getExternalFilesDirs("recordings")
        } catch (e: Exception) {
            emptyArray()
        }
        var removable = 0
        dirs.forEachIndexed { i, dir ->
            if (dir == null || !usable(dir)) return@forEachIndexed
            // Index 0 is the primary shared storage; the others are removable volumes.
            val label = if (i == 0) "Shared storage" else "USB or SD drive ${++removable}"
            out += StorageChoice(label, dir.path, dir.usableSpace)
        }
        return out
    }

    private fun usable(dir: File): Boolean = (dir.isDirectory || dir.mkdirs()) && dir.canWrite()
}
