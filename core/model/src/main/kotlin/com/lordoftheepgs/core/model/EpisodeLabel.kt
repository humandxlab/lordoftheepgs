package com.lordoftheepgs.core.model

/** Turns an XMLTV episode number into the short on-screen form TiviMate uses: "S9 E1". */
object EpisodeLabel {
    private val ONSCREEN = Regex("""(?i)\bS(?:eason)?\s*0*(\d{1,3})\s*[ .:x-]?\s*E(?:p(?:isode)?)?\s*0*(\d{1,4})\b""")
    private val NS = Regex("""^\s*(\d*)\s*(?:/\s*\d+)?\s*\.\s*(\d*)\s*(?:/\s*\d+)?\s*\.""")

    /**
     * Accepts "S1E5", "S01 E05", "Season 2 Episode 3" and xmltv_ns ("8.0.0/1", zero-based season.episode.part).
     * Returns null when there is nothing usable.
     */
    fun of(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        ONSCREEN.find(text)?.let { m -> return "S${m.groupValues[1].toInt()} E${m.groupValues[2].toInt()}" }
        NS.find(text)?.let { m ->
            val season = m.groupValues[1].toIntOrNull()?.plus(1)
            val episode = m.groupValues[2].toIntOrNull()?.plus(1)
            return when {
                season != null && episode != null -> "S$season E$episode"
                episode != null -> "E$episode"
                season != null -> "S$season"
                else -> null
            }
        }
        return null
    }
}
