package com.lordoftheepgs.core.ingest

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Compiled once (each Regex holds native ICU memory freed only by a GC finaliser; these run per item).
private val RECORDINGNAMES_RX0 = Regex("\\s+")

object RecordingNames {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    private val illegal = Regex("[^\\p{L}\\p{N} ._-]+")

    /** A safe file-name stem: no path separators or reserved characters, collapsed spaces, capped length. */
    fun sanitise(text: String, maxLength: Int = 60): String {
        val cleaned = illegal.replace(text, "").replace(RECORDINGNAMES_RX0, " ").trim(' ', '.', '-', '_')
        val capped = if (cleaned.length > maxLength) cleaned.take(maxLength).trimEnd(' ', '.', '-', '_') else cleaned
        return capped.ifEmpty { "Recording" }
    }

    /** "Title - Channel - 20260101-2030.ts", unique per start time. */
    fun fileName(title: String, channelName: String, start: Instant, zone: ZoneId, extension: String = "ts"): String {
        val ext = sanitise(extension, 5).lowercase().replace(" ", "")
        return "${sanitise(title, 50)} - ${sanitise(channelName, 30)} - ${stamp.format(start.atZone(zone))}.$ext"
    }

    /** Returns [name] or, when [taken] has it, "name (2).ext" and so on. */
    fun unique(name: String, taken: (String) -> Boolean): String {
        if (!taken(name)) return name
        val stem = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var n = 2
        while (taken("$stem ($n)$ext")) n++
        return "$stem ($n)$ext"
    }
}
