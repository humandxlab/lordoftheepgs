package com.lordoftheepgs.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG 2.2: text 4.5:1 (1.4.3), focus indicators and outlines 3:1 (1.4.11), for every theme. */
class PalettesTest {
    private fun check(name: String, p: Palette) {
        fun at(what: String, a: Color, b: Color, min: Double) {
            val r = Palettes.contrast(a, b)
            assertTrue("$name: $what is %.2f:1, needs $min:1".format(r), r >= min)
        }
        at("text on background", p.textPrimary, p.background, 4.5)
        at("text on surface", p.textPrimary, p.surface, 4.5)
        at("text on raised", p.textPrimary, p.surfaceRaised, 4.5)
        at("secondary text on background", p.textSecondary, p.background, 4.5)
        at("secondary text on surface", p.textSecondary, p.surface, 4.5)
        at("focus accent on background", p.accent, p.background, 3.0)
        at("outline on background", p.outline, p.background, 3.0)
        at("button text", p.onPrimary, p.primary, 4.5)
        at("focused button text", p.onPrimary, p.primaryFocused, 4.5)
        at("focused row text", p.onFocused, p.focused, 4.5)
    }

    @Test fun presetsMeetContrast() {
        listOf("purple", "teal", "contrast", "blue", "light", "daylight").forEach { check(it, Palettes.byId(it)!!) }
    }

    @Test fun everyCustomCombinationIsAdjustedToMeetContrast() {
        for (bg in Palettes.customBackgrounds) for (ac in Palettes.customAccents) {
            check("custom ${Palettes.toHex(bg)}/${Palettes.toHex(ac)}", Palettes.custom(bg, ac))
        }
    }

    @Test fun customColoursRoundTrip() {
        val p = Palettes.resolve("custom", "#000000,#5EEAD4")
        assertTrue(p.background == Color(0xFF000000))
    }
}
