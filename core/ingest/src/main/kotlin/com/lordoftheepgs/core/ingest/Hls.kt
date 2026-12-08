package com.lordoftheepgs.core.ingest

import java.net.URI

data class HlsSegment(val sequence: Long, val uri: String, val durationSec: Double)

data class HlsVariant(val uri: String, val bandwidth: Long)

/**
 * A parsed HLS playlist. A master playlist has [variants] and no [segments]; a media playlist the reverse.
 * [encrypted] is true when segments use a key method other than NONE, which the recorder cannot copy as-is.
 */
data class HlsPlaylist(
    val variants: List<HlsVariant>,
    val segments: List<HlsSegment>,
    val targetDurationSec: Int,
    val ended: Boolean,
    val initUri: String?,
    val encrypted: Boolean,
) {
    val isMaster: Boolean get() = variants.isNotEmpty() && segments.isEmpty()
}

object HlsParser {
    fun isHlsUrl(url: String): Boolean = url.substringBefore('#').substringBefore('?').lowercase().endsWith(".m3u8")

    /** Highest-bandwidth variant of a master playlist. */
    fun bestVariant(p: HlsPlaylist): HlsVariant? = p.variants.maxByOrNull { it.bandwidth }

    fun parse(text: String, baseUrl: String): HlsPlaylist {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var mediaSequence = 0L
        var target = 0
        var ended = false
        var initUri: String? = null
        var encrypted = false
        var pendingDuration = 0.0
        var pendingBandwidth: Long? = null
        val segments = mutableListOf<HlsSegment>()
        val variants = mutableListOf<HlsVariant>()
        var seq = 0L
        var seqSet = false
        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                line.startsWith("#EXT-X-TARGETDURATION:") -> target = line.substringAfter(':').trim().toIntOrNull() ?: 0
                line.startsWith("#EXT-X-ENDLIST") -> ended = true
                line.startsWith("#EXT-X-MAP:") -> attr(line, "URI")?.let { initUri = resolve(baseUrl, it) }
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = attr(line, "METHOD")
                    if (method != null && !method.equals("NONE", ignoreCase = true)) encrypted = true
                }
                line.startsWith("#EXTINF:") ->
                    pendingDuration = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                line.startsWith("#EXT-X-STREAM-INF:") ->
                    pendingBandwidth = attr(line, "BANDWIDTH")?.toLongOrNull() ?: 0L
                line.startsWith("#") -> Unit
                else -> {
                    if (pendingBandwidth != null) {
                        variants += HlsVariant(resolve(baseUrl, line), pendingBandwidth!!)
                        pendingBandwidth = null
                    } else {
                        if (!seqSet) { seq = mediaSequence; seqSet = true }
                        segments += HlsSegment(seq, resolve(baseUrl, line), pendingDuration)
                        seq++
                        pendingDuration = 0.0
                    }
                }
            }
        }
        return HlsPlaylist(variants, segments, target, ended, initUri, encrypted)
    }

    /** Value of attribute [name] in a tag line, quoted or bare. */
    private fun attr(line: String, name: String): String? {
        val list = line.substringAfter(':')
        val m = Regex("(?:^|,)$name=(\"([^\"]*)\"|[^,]*)").find(list) ?: return null
        return m.groupValues[2].ifEmpty { m.groupValues[1].trim('"') }
    }

    /** Resolves [ref] against [base]: absolute stays, relative and root-relative join. */
    fun resolve(base: String, ref: String): String {
        val cleanRef = ref.trim().replace(" ", "%20")
        if (cleanRef.contains("://")) return cleanRef
        return try {
            URI(base.substringBefore('#').replace(" ", "%20")).resolve(cleanRef).toString()
        } catch (_: Exception) {
            cleanRef
        }
    }
}
