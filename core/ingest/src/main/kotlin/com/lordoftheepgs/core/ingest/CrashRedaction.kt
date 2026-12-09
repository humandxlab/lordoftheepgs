package com.lordoftheepgs.core.ingest

object CrashRedaction {
    private val link = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /** Replaces every http(s) link, which may carry credentials, with "<link>". */
    fun redact(text: String): String = link.replace(text, "<link>")

    /** Keeps the last [maxChars] characters, starting at a line boundary when possible. */
    fun tail(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val cut = text.substring(text.length - maxChars)
        val nl = cut.indexOf('\n')
        return if (nl in 0 until cut.length - 1) cut.substring(nl + 1) else cut
    }
}
