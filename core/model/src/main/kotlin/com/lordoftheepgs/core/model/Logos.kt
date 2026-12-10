package com.lordoftheepgs.core.model

import java.net.URI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Compiled once: each Regex holds native ICU memory that only a GC finaliser frees, and these run per channel.
private val LOGOS_RE0 = Regex("[\\(\\[\\{][^\\)\\]\\}]*[\\)\\]\\}]")
private val LOGOS_RE1 = Regex("[^\\p{L}\\p{N}]+")


/** Where a chosen logo URL came from, in priority order. */
enum class LogoSource { UserOverride, Playlist, Xmltv }

/** Candidate logo values for one channel; any of them may be missing or junk. */
data class LogoCandidates(
    val userOverride: String? = null,
    /** Playlist tvg-logo or Xtream stream_icon. */
    val playlist: String? = null,
    /** XMLTV channel icon src. */
    val xmltv: String? = null,
)

data class PickedLogo(val url: String, val source: LogoSource)

/**
 * Chooses one logo URL per channel. Priority: user override, playlist logo,
 * XMLTV icon, then null (the caller draws an initials tile).
 */
object LogoPicker {
    const val MAX_DATA_URI_CHARS = 64 * 1024

    private val junkWords = setOf("null", "none", "undefined", "nil", "n/a")

    /** File names (without extension) that providers use for "no logo". */
    private val placeholderStems = setOf(
        "no_logo", "no-logo", "nologo", "no_image", "no-image", "noimage",
        "default", "placeholder", "blank", "missing",
    )

    fun pick(candidates: LogoCandidates, httpsHosts: Set<String> = emptySet()): PickedLogo? {
        val ordered = listOf(
            LogoSource.UserOverride to candidates.userOverride,
            LogoSource.Playlist to candidates.playlist,
            LogoSource.Xmltv to candidates.xmltv,
        )
        for ((source, raw) in ordered) {
            val url = clean(raw, httpsHosts) ?: continue
            return PickedLogo(url, source)
        }
        return null
    }

    /** Returns a usable URL (trimmed, optionally upgraded to https) or null if the value is broken. */
    fun clean(raw: String?, httpsHosts: Set<String> = emptySet()): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.lowercase() in junkWords) return null
        val lower = value.lowercase()
        if (lower.startsWith("data:")) {
            return if (value.length <= MAX_DATA_URI_CHARS && lower.startsWith("data:image/")) value else null
        }
        val isHttp = lower.startsWith("http://")
        if (!isHttp && !lower.startsWith("https://")) return null
        val uri = try { URI(value) } catch (_: Exception) { return null }
        val host = uri.host?.lowercase() ?: return null
        if (isPlaceholder(uri.path)) return null
        if (isHttp && host in httpsHosts.map { it.lowercase() }.toSet()) {
            return "https://" + value.substring("http://".length)
        }
        return value
    }

    private fun isPlaceholder(path: String?): Boolean {
        val name = path.orEmpty().substringAfterLast('/').lowercase()
        if (name.isEmpty()) return false
        return name.substringBeforeLast('.') in placeholderStems
    }
}

/**
 * Initials tile content.
 *
 * Rule: the name is cleaned (bracketed text removed, punctuation becomes spaces) and split into words.
 * Filler words (the, tv, channel, hd, fhd, uhd, sd, 4k) are dropped. If the last remaining word is all
 * digits it is kept as a number (first two digits). Letters come from the first letter of each other
 * word, up to 3 minus the number's length (at least 1). A single word with no number gives its first
 * two letters; with a number it gives one. Examples: "Sportsnet 360" is "S36", "ESPN 2" is "E2",
 * "Fox Sports 1" is "FS1", "The Weather Channel" is "WE", "BBC One HD" is "BO", "CNN" is "CN".
 * A name with nothing usable gives "?".
 */
object Initials {
    const val PLACEHOLDER = "?"

    val palette: List<Int> = listOf(
        0xFF3A2A5C.toInt(), 0xFF4C3575.toInt(), 0xFF5B3F8C.toInt(),
        0xFF6D4AA3.toInt(), 0xFF7C3AED.toInt(), 0xFF8B5CF6.toInt(),
    )

    private val filler = setOf("the", "tv", "channel", "hd", "fhd", "uhd", "sd", "4k")

    fun of(name: String): String {
        val words = name
            .replace(LOGOS_RE0, " ")
            .split(LOGOS_RE1)
            .filter { it.isNotEmpty() }
        var kept = words.filter { it.lowercase() !in filler }
        if (kept.isEmpty()) kept = words
        if (kept.isEmpty()) return PLACEHOLDER

        var number = ""
        if (kept.size > 1 && kept.last().all { it.isDigit() }) {
            number = kept.last().take(2)
            kept = kept.dropLast(1)
        }
        val budget = max(1, 3 - number.length)
        val letters = if (kept.size == 1) {
            kept[0].take(if (number.isEmpty()) 2 else 1)
        } else {
            kept.take(budget).map { it.first().toString() }.joinToString("")
        }
        return (letters + number).uppercase()
    }

    /** Stable palette index (0..5) from the channel id, via FNV-1a so it never changes between runs. */
    fun colorIndex(channelId: String): Int {
        var h = 0x811C9DC5L
        for (b in channelId.toByteArray(Charsets.UTF_8)) {
            h = ((h xor (b.toLong() and 0xFF)) * 0x01000193L) and 0xFFFFFFFFL
        }
        return (h % palette.size).toInt()
    }

    fun color(channelId: String): Int = palette[colorIndex(channelId)]
}

enum class LogoTreatment { Plain, LightPlate, Inverted }

/** Pixel rectangle; right and bottom are exclusive. */
data class PixelBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

data class LogoAnalysis(
    val bounds: PixelBounds?,
    val mostlyEmpty: Boolean,
    val luminance: Double,
    val contrast: Double,
    val monochrome: Boolean,
    val treatment: LogoTreatment,
)

/** Decides how to draw a decoded logo on the dark guide tile. Works on plain ARGB pixel arrays. */
object LogoContrast {
    const val TILE_BACKGROUND: Int = 0xFF17111F.toInt()
    const val LIGHT_PLATE: Int = 0xFFF1EDF7.toInt()
    const val MIN_CONTRAST = 3.0

    /** Pixels with alpha below this count as transparent. */
    const val VISIBLE_ALPHA = 16

    /** A logo covering less than this share of its canvas is "mostly empty". */
    const val EMPTY_COVERAGE = 0.02

    private const val MONO_TOLERANCE = 8

    fun analyze(
        pixels: IntArray,
        width: Int,
        height: Int,
        allowInvert: Boolean = false,
        background: Int = TILE_BACKGROUND,
    ): LogoAnalysis {
        require(width > 0 && height > 0 && pixels.size >= width * height) { "bad pixel buffer" }
        val bounds = trimBounds(pixels, width, height)
        val coverage = visibleCount(pixels, width, height).toDouble() / (width * height)
        val mostlyEmpty = bounds == null || coverage < EMPTY_COVERAGE
        val lum = meanLuminance(pixels, width, height)
        val ratio = contrastRatio(lum, luminance(background))
        val mono = isMonochrome(pixels, width, height)
        val treatment = when {
            ratio >= MIN_CONTRAST -> LogoTreatment.Plain
            mono && allowInvert -> LogoTreatment.Inverted
            else -> LogoTreatment.LightPlate
        }
        return LogoAnalysis(bounds, mostlyEmpty, lum, ratio, mono, treatment)
    }

    /** Bounding box of visible pixels, or null if there are none. */
    fun trimBounds(pixels: IntArray, width: Int, height: Int): PixelBounds? {
        var l = width; var t = height; var r = -1; var b = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (alpha(pixels[y * width + x]) >= VISIBLE_ALPHA) {
                l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y)
            }
        }
        return if (r < 0) null else PixelBounds(l, t, r + 1, b + 1)
    }

    /** Alpha-weighted mean relative luminance (WCAG) of visible pixels; 0.0 when none. */
    fun meanLuminance(pixels: IntArray, width: Int, height: Int): Double {
        var sum = 0.0; var weight = 0.0
        for (i in 0 until width * height) {
            val a = alpha(pixels[i])
            if (a < VISIBLE_ALPHA) continue
            sum += luminance(pixels[i]) * a
            weight += a
        }
        return if (weight == 0.0) 0.0 else sum / weight
    }

    /** True if every visible pixel has (nearly) the same RGB; false when nothing is visible. */
    fun isMonochrome(pixels: IntArray, width: Int, height: Int): Boolean {
        var ref = 0; var found = false
        for (i in 0 until width * height) {
            val p = pixels[i]
            if (alpha(p) < VISIBLE_ALPHA) continue
            if (!found) { ref = p; found = true; continue }
            if (kotlin.math.abs(red(p) - red(ref)) > MONO_TOLERANCE ||
                kotlin.math.abs(green(p) - green(ref)) > MONO_TOLERANCE ||
                kotlin.math.abs(blue(p) - blue(ref)) > MONO_TOLERANCE
            ) return false
        }
        return found
    }

    fun contrastRatio(a: Double, b: Double): Double =
        (max(a, b) + 0.05) / (min(a, b) + 0.05)

    /** WCAG relative luminance of one ARGB colour (alpha ignored). */
    fun luminance(argb: Int): Double =
        0.2126 * linear(red(argb)) + 0.7152 * linear(green(argb)) + 0.0722 * linear(blue(argb))

    private fun visibleCount(pixels: IntArray, w: Int, h: Int): Int {
        var n = 0
        for (i in 0 until w * h) if (alpha(pixels[i]) >= VISIBLE_ALPHA) n++
        return n
    }

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun alpha(p: Int) = (p ushr 24) and 0xFF
    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF
}

data class LogoSize(val width: Int, val height: Int)

/** One cached logo file on disk. */
data class CachedLogo(val key: String, val bytes: Long, val lastUsedMs: Long, val fetchedAtMs: Long = lastUsedMs)

object LogoCachePolicy {
    const val SLOT_WIDTH_DP = 46
    const val SLOT_HEIGHT_DP = 30
    const val REFRESH_AFTER_MS = 7L * 24 * 60 * 60 * 1000

    /** File-name-safe key from the URL and the decoded size (FNV-1a 64 of the URL, then size). */
    fun cacheKey(url: String, size: LogoSize): String {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        for (b in url.trim().toByteArray(Charsets.UTF_8)) {
            h = (h xor (b.toLong() and 0xFF)) * 0x100000001b3L
        }
        return "%016x_%dx%d".format(h, size.width, size.height)
    }

    /**
     * Decode size that keeps the source aspect ratio inside the 46x30 dp slot at [density].
     * Never upscales past the source.
     */
    fun targetSize(srcWidth: Int, srcHeight: Int, density: Float): LogoSize {
        require(srcWidth > 0 && srcHeight > 0 && density > 0f) { "bad size" }
        val slotW = SLOT_WIDTH_DP * density.toDouble()
        val slotH = SLOT_HEIGHT_DP * density.toDouble()
        val scale = min(1.0, min(slotW / srcWidth, slotH / srcHeight))
        return LogoSize(
            max(1, (srcWidth * scale).roundToInt()),
            max(1, (srcHeight * scale).roundToInt()),
        )
    }

    /** Keys to delete, least recently used first, until the remaining total is within [maxBytes]. */
    fun evictionOrder(entries: List<CachedLogo>, maxBytes: Long): List<String> {
        var total = entries.sumOf { it.bytes }
        val out = mutableListOf<String>()
        for (e in entries.sortedBy { it.lastUsedMs }) {
            if (total <= maxBytes) break
            out += e.key
            total -= e.bytes
        }
        return out
    }

    fun needsRefresh(fetchedAtMs: Long, nowMs: Long): Boolean = nowMs - fetchedAtMs >= REFRESH_AFTER_MS
}
