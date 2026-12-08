package com.lordoftheepgs.feature.dvr

import android.content.Context
import java.io.File

object DvrStorage {
    /** App-specific external storage when present, else internal storage. Needs no storage permission. */
    fun recordingsDir(context: Context): File {
        val external = context.getExternalFilesDir("recordings")
        if (external != null && (external.isDirectory || external.mkdirs()) && external.canWrite()) return external
        return File(context.filesDir, "recordings").also { it.mkdirs() }
    }

    fun freeBytes(context: Context): Long = recordingsDir(context).usableSpace
}
