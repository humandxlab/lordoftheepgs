package com.lordoftheepgs.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

/**
 * The themes. Every preset is checked by PalettesTest against WCAG 2.2: body text 4.5:1 or more on
 * its surfaces (1.4.3), and focus borders, the now line and outlines 3:1 or more (1.4.11).
 * Custom colours are adjusted until they pass the same checks.
 */
object Palettes {
    data class Theme(val id: String, val label: String)

    val themes = listOf(
        Theme("purple", "Purple"),
        Theme("teal", "Teal"),
        Theme("contrast", "High contrast"),
        Theme("blue", "Deep blue"),
        Theme("light", "Light lavender"),
        Theme("daylight", "Light daylight"),
        Theme("custom", "Custom"),
    )

    val Purple = Palette(
        background = Color(0xFF0E0A16), surface = Color(0xFF1C1529), surfaceRaised = Color(0xFF241B35),
        surfaceSunken = Color(0xFF140F1C), channelColumn = Color(0xFF17111F), focused = Color(0xFF3A2A5C), onFocused = Color.White,
        outline = Color(0xFF6B5C86), accent = Color(0xFFA78BFA), primary = Color(0xFF7C3AED), onPrimary = Color.White,
        primaryFocused = Color(0xFF6D28D9), catchUp = Color(0xFFC4A6FF), textPrimary = Color(0xFFF1EDF7),
        textSecondary = Color(0xFFB3A9C4), textBody = Color(0xFFD3CCE0), live = Color(0xFFC0352A), stale = Color(0xFFE9A8F2),
        focusRing = Color.White, ink = Color.White, isLight = false,
    )

    val Teal = Palette(
        background = Color(0xFF061416), surface = Color(0xFF0F2427), surfaceRaised = Color(0xFF162F33),
        surfaceSunken = Color(0xFF0A1A1C), channelColumn = Color(0xFF0C1E21), focused = Color(0xFF1C4A50), onFocused = Color.White,
        outline = Color(0xFF4F8088), accent = Color(0xFF5EEAD4), primary = Color(0xFF0F766E), onPrimary = Color.White,
        primaryFocused = Color(0xFF0B5F58), catchUp = Color(0xFF99F6E4), textPrimary = Color(0xFFEFFAF9),
        textSecondary = Color(0xFFA8C7C4), textBody = Color(0xFFCDE4E1), live = Color(0xFFC0352A), stale = Color(0xFFE9A8F2),
        focusRing = Color.White, ink = Color.White, isLight = false,
    )

    /** Black and teal at the highest contrast: pure black, white text, bright teal focus. */
    val Contrast = Palette(
        background = Color(0xFF000000), surface = Color(0xFF0D0D0D), surfaceRaised = Color(0xFF1A1A1A),
        surfaceSunken = Color(0xFF000000), channelColumn = Color(0xFF080808), focused = Color(0xFF004D49), onFocused = Color.White,
        outline = Color(0xFF00E5D0), accent = Color(0xFF00F5E0), primary = Color(0xFF00736A), onPrimary = Color.White,
        primaryFocused = Color(0xFF005C55), catchUp = Color(0xFF7FFFF2), textPrimary = Color.White,
        textSecondary = Color(0xFFE6E6E6), textBody = Color(0xFFF5F5F5), live = Color(0xFFD32F2F), stale = Color(0xFFFFB3FF),
        focusRing = Color.White, ink = Color.White, isLight = false,
    )

    /** A deep navy blue, close to the classic IPTV player look. */
    val Blue = Palette(
        background = Color(0xFF0A1428), surface = Color(0xFF12203D), surfaceRaised = Color(0xFF182A4D),
        surfaceSunken = Color(0xFF0C1830), channelColumn = Color(0xFF0F1C36), focused = Color(0xFF214285), onFocused = Color.White,
        outline = Color(0xFF5B76A8), accent = Color(0xFF7FB2FF), primary = Color(0xFF2563EB), onPrimary = Color.White,
        primaryFocused = Color(0xFF1D4ED8), catchUp = Color(0xFFA9C8FF), textPrimary = Color(0xFFEEF3FB),
        textSecondary = Color(0xFFA9B8D4), textBody = Color(0xFFCFDAEE), live = Color(0xFFC0352A), stale = Color(0xFFE9A8F2),
        focusRing = Color.White, ink = Color.White, isLight = false,
    )

    val Light = Palette(
        background = Color(0xFFF7F5FB), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFEFEAF7),
        surfaceSunken = Color(0xFFECE8F2), channelColumn = Color(0xFFF1EDF8), focused = Color(0xFFDCCCFB), onFocused = Color(0xFF1A1324),
        outline = Color(0xFF857499), accent = Color(0xFF6D28D9), primary = Color(0xFF6D28D9), onPrimary = Color.White,
        primaryFocused = Color(0xFF5B21B6), catchUp = Color(0xFF7C3AED), textPrimary = Color(0xFF1A1324),
        textSecondary = Color(0xFF4E4460), textBody = Color(0xFF2E2540), live = Color(0xFFB3261E), stale = Color(0xFF8E24AA),
        focusRing = Color(0xFF1A1324), ink = Color(0xFF1A1324), isLight = true,
    )

    val Daylight = Palette(
        background = Color(0xFFF4F7FB), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFE8EEF6),
        surfaceSunken = Color(0xFFE9EDF3), channelColumn = Color(0xFFEEF2F8), focused = Color(0xFFCFE0FA), onFocused = Color(0xFF0F1A2A),
        outline = Color(0xFF6F809A), accent = Color(0xFF1D5BBF), primary = Color(0xFF1D5BBF), onPrimary = Color.White,
        primaryFocused = Color(0xFF174A9C), catchUp = Color(0xFF2563EB), textPrimary = Color(0xFF0F1A2A),
        textSecondary = Color(0xFF45536B), textBody = Color(0xFF233046), live = Color(0xFFB3261E), stale = Color(0xFF8E24AA),
        focusRing = Color(0xFF0F1A2A), ink = Color(0xFF0F1A2A), isLight = true,
    )

    /** Swatches offered for custom colours: a remote can't type a hex code comfortably. */
    val customBackgrounds = listOf(
        Color(0xFF0E0A16), Color(0xFF000000), Color(0xFF101418), Color(0xFF0A1428), Color(0xFF061416),
        Color(0xFF1A0F14), Color(0xFF14121A), Color(0xFFF7F5FB), Color(0xFFF4F7FB), Color(0xFFFFFFFF),
    )
    val customAccents = listOf(
        Color(0xFFA78BFA), Color(0xFFE9A8F2), Color(0xFF5EEAD4), Color(0xFF7FB2FF), Color(0xFFF472B6),
        Color(0xFFFB7185), Color(0xFF38BDF8), Color(0xFFC084FC), Color(0xFF2DD4BF), Color(0xFF818CF8),
    )

    fun byId(id: String): Palette? = when (id) {
        "purple" -> Purple
        "teal" -> Teal
        "contrast" -> Contrast
        "blue" -> Blue
        "light" -> Light
        "daylight" -> Daylight
        else -> null
    }

    /** The palette for settings: a preset, custom colours, or purple with an older accent choice. */
    fun resolve(theme: String, custom: String, accent: String = "Purple"): Palette {
        if (theme == "custom") {
            val parts = custom.split(',').mapNotNull { parseHex(it.trim()) }
            if (parts.size == 2) return custom(parts[0], parts[1])
        }
        val base = byId(theme) ?: Purple
        if (base !== Purple) return base
        return when (accent) {
            "Violet" -> base.copy(accent = Color(0xFFC4A6FF), primary = Color(0xFF7C4DEB), focused = Color(0xFF45306E))
            "Orchid" -> base.copy(accent = Color(0xFFE9A8F2), primary = Color(0xFF9D44BF), focused = Color(0xFF4A2A5C))
            "Indigo" -> base.copy(accent = Color(0xFF9DA8FF), primary = Color(0xFF5546D6), focused = Color(0xFF2E2D66))
            else -> base
        }
    }

    /**
     * Builds a full palette from a background and an accent. Surfaces step away from the
     * background; text is the strongest of white or near-black; the accent is lightened or
     * darkened until it reaches 3:1 on the background, and the button colour until its text
     * reaches 4.5:1.
     */
    fun custom(background: Color, accentIn: Color): Palette {
        val light = background.luminance() > 0.4f
        val ink = if (light) Color(0xFF14121A) else Color.White
        val step = { t: Float -> lerp(background, ink, t) }
        val text = if (light) Color(0xFF14121A) else Color(0xFFF4F2F8)
        val accent = towardContrast(accentIn, background, 3.2, darken = light)
        val primaryBase = towardContrast(accentIn, Color.White, 4.6, darken = true)
        val focused = if (light) lerp(background, accent, 0.22f) else lerp(background, accent, 0.30f)
        return Palette(
            background = background, surface = step(0.06f), surfaceRaised = step(0.10f), surfaceSunken = step(0.03f),
            channelColumn = step(0.045f), focused = focused, onFocused = bestText(focused),
            outline = towardContrast(step(0.35f), background, 3.2, darken = light), accent = accent,
            primary = primaryBase, onPrimary = Color.White, primaryFocused = lerp(primaryBase, Color.Black, 0.15f),
            catchUp = accent, textPrimary = text, textSecondary = towardContrast(step(0.62f), background, 5.2, darken = light),
            textBody = towardContrast(step(0.8f), background, 7.0, darken = light),
            live = Color(0xFFB3261E), stale = if (light) Color(0xFF8E24AA) else Color(0xFFE9A8F2),
            focusRing = ink, ink = ink, isLight = light,
        )
    }

    fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble(); val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun bestText(on: Color): Color =
        if (contrast(Color.White, on) >= contrast(Color.Black, on)) Color.White else Color.Black

    /** Moves [c] toward black or white in small steps until it reaches [target]:1 against [on]. */
    fun towardContrast(c: Color, on: Color, target: Double, darken: Boolean): Color {
        var x = c
        val goal = if (darken) Color.Black else Color.White
        var i = 0
        while (contrast(x, on) < target && i < 40) { x = lerp(x, goal, 0.05f); i++ }
        if (contrast(x, on) < target) {
            val other = if (darken) Color.White else Color.Black
            x = c; i = 0
            while (contrast(x, on) < target && i < 40) { x = lerp(x, other, 0.05f); i++ }
        }
        return x
    }

    fun parseHex(s: String): Color? {
        val h = s.removePrefix("#")
        if (h.length != 6) return null
        return h.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    }

    fun toHex(c: Color): String = "#%06X".format(
        ((c.red * 255).toInt() shl 16) or ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt(),
    )
}
