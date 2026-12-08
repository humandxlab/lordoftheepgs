package com.lordoftheepgs.core.pairing

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class QrEncoderTest {

    private fun decode(m: QrMatrix, scale: Int = 6, quiet: Int = 4): String {
        val dim = (m.size + quiet * 2) * scale
        val pixels = IntArray(dim * dim) { 0xFFFFFF }
        for (y in 0 until m.size) for (x in 0 until m.size) if (m[x, y]) {
            for (dy in 0 until scale) for (dx in 0 until scale) {
                pixels[((y + quiet) * scale + dy) * dim + (x + quiet) * scale + dx] = 0x000000
            }
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(dim, dim, pixels)))
        return MultiFormatReader().decode(bitmap).text
    }

    @Test
    fun roundTripsUrls() {
        val urls = listOf(
            "http://192.168.1.23:8080/s/k3m9x2qa",
            "http://10.0.0.5:49152/s/abcdefgh",
            "http://172.16.254.100:80/s/z",
            "a",
            "http://192.168.100.200:65535/s/p7q8r9s2",
        )
        for (u in urls) assertEquals(u, decode(QrEncoder.encode(u)), u)
    }

    @Test
    fun coversAllVersionsAndBlockLayouts() {
        // Lengths chosen to land in each of versions 1..10 (including v7+ version info and v10 16-bit count).
        for (len in listOf(1, 14, 26, 42, 62, 84, 106, 122, 152, 180, 213)) {
            val text = (0 until len).joinToString("") { ('a' + (it * 7) % 26).toString() }
            assertEquals(text, decode(QrEncoder.encode(text)), "len=$len")
        }
    }

    @Test
    fun roundTripsNonAscii() {
        val s = "http://tv.local/s/éü中"
        assertEquals(s, decode(QrEncoder.encode(s)))
    }

    @Test
    fun rejectsTooLong() {
        assertFailsWith<IllegalArgumentException> { QrEncoder.encode("x".repeat(QrEncoder.MAX_BYTES + 1)) }
    }
}
