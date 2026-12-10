package com.lordoftheepgs.feature.onboarding

import com.lordoftheepgs.core.ingest.SourceInput
import com.lordoftheepgs.core.ingest.XtreamAccount

/** What the user typed on the Add playlist screen. toString never prints credentials. */
sealed interface PlaylistForm {
    val name: String

    /** Null when the form is fine, otherwise a short message for the user. */
    fun validate(): String?

    data class Xtream(
        override val name: String,
        val serverUrl: String,
        val username: String,
        val password: String,
    ) : PlaylistForm {
        override fun validate(): String? =
            FormRules.name(name) ?: FormRules.url(serverUrl, "Server URL")
                ?: if (username.isBlank()) "Enter your username." else if (password.isEmpty()) "Enter your password." else null

        override fun toString() = "Xtream(name=$name, server=***, username=***, password=***)"
    }

    data class M3u(
        override val name: String,
        val playlistUrl: String,
        val epgUrl: String = "",
    ) : PlaylistForm {
        override fun validate(): String? =
            FormRules.name(name) ?: FormRules.url(playlistUrl, "Playlist URL")
                ?: if (epgUrl.isNotBlank()) FormRules.url(epgUrl, "EPG URL", allowBare = false) else null

        override fun toString() = "M3u(name=$name, url=***, epg=***)"
    }

    /** A playlist file already copied into app storage; [path] is that copy. */
    data class LocalFile(
        override val name: String,
        val path: String,
    ) : PlaylistForm {
        /** The `file://` link the M3U source stores. */
        val fileUrl: String get() = "file://" + path.trim()

        override fun validate(): String? =
            FormRules.name(name) ?: if (path.isBlank()) "Choose a playlist file." else null

        override fun toString() = "LocalFile(name=$name, path=***)"
    }

    data class Stalker(
        override val name: String,
        val portalUrl: String,
        val mac: String,
    ) : PlaylistForm {
        override fun validate(): String? =
            FormRules.name(name) ?: FormRules.url(portalUrl, "Portal URL")
                ?: if (!FormRules.isMac(mac)) "Enter the MAC address as six pairs, like 00:1A:79:12:34:56." else null

        override fun toString() = "Stalker(name=$name, portal=***, mac=***)"
    }
}

internal object FormRules {
    private val MAC = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")

    fun name(value: String): String? = if (value.isBlank()) "Give the playlist a name." else null

    /**
     * A bare address such as "example.com:8080" is accepted when [allowBare]: adding the playlist then
     * tries https:// first and falls back to http://, the way providers' own setup notes are written.
     */
    fun url(value: String, label: String, allowBare: Boolean = true): String? {
        val v = value.trim()
        if (v.isEmpty()) return "Enter the $label."
        val rest = when {
            v.startsWith("http://", true) -> v.substring(7)
            v.startsWith("https://", true) -> v.substring(8)
            allowBare && !v.contains("://") -> v
            else -> return "$label must start with http:// or https://."
        }
        if (rest.isEmpty() || rest.any { it.isWhitespace() } || rest.startsWith("/")) return "$label is not a valid address."
        return null
    }

    fun isMac(value: String): Boolean = MAC.matches(value.trim())
}

/**
 * Maps the form to the ingest layer. Stalker portals are not a sync source yet, so they give null.
 * [id] is the stable source id the caller allocates.
 */
fun PlaylistForm.toSourceInput(id: String): SourceInput? = when (this) {
    is PlaylistForm.Xtream -> SourceInput.Xtream(id, XtreamAccount(serverUrl, username.trim(), password))
    is PlaylistForm.M3u -> SourceInput.M3u(
        id,
        playlistUrl.trim(),
        if (epgUrl.isBlank()) emptyList() else listOf(epgUrl.trim()),
    )
    is PlaylistForm.LocalFile -> SourceInput.M3u(id, fileUrl)
    is PlaylistForm.Stalker -> null
}

/**
 * A name for a playlist the viewer left unnamed. Never the server address: addresses mean nothing on a TV
 * screen and can carry account details. "My Xtream playlist", "My M3U playlist" and so on.
 */
object PlaylistNames {
    @Suppress("UNUSED_PARAMETER")
    fun suggest(kind: String, url: String): String = "My $kind playlist"
}
