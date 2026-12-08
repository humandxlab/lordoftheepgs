package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogosTest {
    private val clear = 0
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private fun canvas(w: Int, h: Int, fill: (Int, Int) -> Int) =
        IntArray(w * h) { fill(it % w, it / w) }

    // picker

    @Test
    fun `picker priority`() {
        val c = LogoCandidates("https://a/u.png", "https://a/p.png", "https://a/x.png")
        assertEquals(PickedLogo("https://a/u.png", LogoSource.UserOverride), LogoPicker.pick(c))
        assertEquals(LogoSource.Playlist, LogoPicker.pick(c.copy(userOverride = null))?.source)
        assertEquals(LogoSource.Xmltv, LogoPicker.pick(c.copy(userOverride = " ", playlist = "null"))?.source)
        assertNull(LogoPicker.pick(LogoCandidates()))
    }

    @Test
    fun `picker rejects broken values and falls through`() {
        val bad = listOf(
            "", "  ", "NULL", "ftp://h/a.png", "file:///a.png", "/relative.png", "http://",
            "https://h/no_logo.png", "http://h/img/Default.png?x=1", "https://h/placeholder.jpg",
            "data:text/plain;base64,AAAA",
            "data:image/png;base64," + "A".repeat(LogoPicker.MAX_DATA_URI_CHARS),
        )
        for (b in bad) assertNull(LogoPicker.clean(b), b)
        val picked = LogoPicker.pick(LogoCandidates("null", "https://h/default.png", "https://h/ok.png"))
        assertEquals(PickedLogo("https://h/ok.png", LogoSource.Xmltv), picked)
    }

    @Test
    fun `small data uri accepted and https upgrade only for listed hosts`() {
        val data = "data:image/png;base64,AAAA"
        assertEquals(data, LogoPicker.clean(data))
        assertEquals("https://cdn.x/a.png", LogoPicker.clean("http://cdn.x/a.png", setOf("CDN.x")))
        assertEquals("http://other.x/a.png", LogoPicker.clean("http://other.x/a.png", setOf("cdn.x")))
        assertEquals("http://cdn.x/a.png", LogoPicker.clean(" http://cdn.x/a.png "))
    }

    // initials

    @Test
    fun `initials rules`() {
        assertEquals("S36", Initials.of("Sportsnet 360"))
        assertEquals("E2", Initials.of("ESPN 2"))
        assertEquals("FS1", Initials.of("Fox Sports 1"))
        assertEquals("WE", Initials.of("The Weather Channel"))
        assertEquals("BO", Initials.of("BBC One HD"))
        assertEquals("SSM", Initials.of("Sky Sports Main Event"))
        assertEquals("CN", Initials.of("CNN"))
        assertEquals("TF", Initials.of("TF1"))
        assertEquals("TS", Initials.of("TSN (CA) [HD]"))
        assertEquals("TH", Initials.of("TV HD"))
        assertEquals("?", Initials.of("   "))
        assertEquals("?", Initials.of("***"))
    }

    @Test
    fun `colour index is stable and in palette`() {
        assertEquals(6, Initials.palette.size)
        assertEquals(Initials.colorIndex("cbc.ca"), Initials.colorIndex("cbc.ca"))
        val ids = (1..200).map { "channel-$it" }
        assertTrue(ids.all { Initials.colorIndex(it) in 0..5 })
        assertTrue(ids.map { Initials.colorIndex(it) }.toSet().size > 3)
        assertEquals(0xFF7C3AED.toInt(), Initials.palette[4])
    }

    // contrast

    @Test
    fun `black logo on transparent gets light plate`() {
        val px = canvas(10, 10) { x, y -> if (x in 2..7 && y in 3..6) black else clear }
        val a = LogoContrast.analyze(px, 10, 10)
        assertEquals(LogoTreatment.LightPlate, a.treatment)
        assertTrue(a.contrast < 3.0)
        assertEquals(PixelBounds(2, 3, 8, 7), a.bounds)
        assertTrue(!a.mostlyEmpty)
    }

    @Test
    fun `white logo is plain`() {
        val px = canvas(8, 8) { x, _ -> if (x in 1..6) white else clear }
        val a = LogoContrast.analyze(px, 8, 8)
        assertEquals(LogoTreatment.Plain, a.treatment)
        assertTrue(a.contrast > 10.0)
    }

    @Test
    fun `flat dark colour can be inverted only when allowed`() {
        val navy = 0xFF101830.toInt()
        val px = canvas(6, 6) { _, _ -> navy }
        assertTrue(LogoContrast.analyze(px, 6, 6).monochrome)
        assertEquals(LogoTreatment.LightPlate, LogoContrast.analyze(px, 6, 6).treatment)
        assertEquals(LogoTreatment.Inverted, LogoContrast.analyze(px, 6, 6, allowInvert = true).treatment)
        val multi = canvas(6, 6) { x, _ -> if (x < 3) navy else 0xFF202020.toInt() }
        assertTrue(!LogoContrast.analyze(multi, 6, 6, allowInvert = true).monochrome)
        assertEquals(LogoTreatment.LightPlate, LogoContrast.analyze(multi, 6, 6, allowInvert = true).treatment)
    }

    @Test
    fun `semi transparent edge pixels are weighted by alpha`() {
        val faint = 0x10FFFFFF // below visible threshold, ignored
        val px = intArrayOf(white, faint, black, faint)
        val lum = LogoContrast.meanLuminance(px, 2, 2)
        assertTrue(lum in 0.4..0.6, "lum=$lum")
    }

    @Test
    fun `transparent border trimming and empty images`() {
        val px = canvas(20, 10) { x, y -> if (x in 5..9 && y in 2..3) white else clear }
        assertEquals(PixelBounds(5, 2, 10, 4), LogoContrast.trimBounds(px, 20, 10))
        assertTrue(LogoContrast.analyze(px, 20, 10).mostlyEmpty.not())

        val empty = IntArray(100)
        assertNull(LogoContrast.trimBounds(empty, 10, 10))
        assertTrue(LogoContrast.analyze(empty, 10, 10).mostlyEmpty)

        val dot = IntArray(100 * 100).also { it[5050] = white }
        assertTrue(LogoContrast.analyze(dot, 100, 100).mostlyEmpty)
    }

    // cache

    @Test
    fun `cache key depends on url and size`() {
        val k = LogoCachePolicy.cacheKey("https://a/b.png", LogoSize(92, 60))
        assertEquals(k, LogoCachePolicy.cacheKey(" https://a/b.png ", LogoSize(92, 60)))
        assertNotEquals(k, LogoCachePolicy.cacheKey("https://a/c.png", LogoSize(92, 60)))
        assertNotEquals(k, LogoCachePolicy.cacheKey("https://a/b.png", LogoSize(46, 30)))
        assertTrue(k.endsWith("_92x60"))
    }

    @Test
    fun `target size keeps aspect inside slot`() {
        assertEquals(LogoSize(92, 60), LogoCachePolicy.targetSize(920, 600, 2f))
        assertEquals(LogoSize(30, 30), LogoCachePolicy.targetSize(300, 300, 1f))
        assertEquals(LogoSize(46, 5), LogoCachePolicy.targetSize(460, 50, 1f))
        assertEquals(LogoSize(20, 10), LogoCachePolicy.targetSize(20, 10, 3f))
    }

    @Test
    fun `eviction is least recently used first and stops when under budget`() {
        val e = listOf(
            CachedLogo("c", 40, 300),
            CachedLogo("a", 40, 100),
            CachedLogo("b", 40, 200),
        )
        assertEquals(emptyList(), LogoCachePolicy.evictionOrder(e, 120))
        assertEquals(listOf("a"), LogoCachePolicy.evictionOrder(e, 80))
        assertEquals(listOf("a", "b"), LogoCachePolicy.evictionOrder(e, 40))
        assertEquals(listOf("a", "b", "c"), LogoCachePolicy.evictionOrder(e, 0))
    }

    @Test
    fun `refresh after seven days`() {
        val day = 24L * 60 * 60 * 1000
        assertTrue(!LogoCachePolicy.needsRefresh(0, 7 * day - 1))
        assertTrue(LogoCachePolicy.needsRefresh(0, 7 * day))
    }
}
