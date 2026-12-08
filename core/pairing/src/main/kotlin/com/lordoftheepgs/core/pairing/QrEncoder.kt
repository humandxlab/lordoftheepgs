package com.lordoftheepgs.core.pairing

/** Square QR module grid; true = dark. Row-major, index = y * size + x. */
class QrMatrix(val size: Int, val modules: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

/** Byte-mode QR encoder, error correction level M, versions 1 to 10. */
object QrEncoder {

    // Per version (index 0 = version 1): EC codewords per block, then (blocks, data codewords) groups.
    private class Spec(val ecPerBlock: Int, val groups: List<Pair<Int, Int>>) {
        val dataCodewords get() = groups.sumOf { it.first * it.second }
    }

    private val SPECS = listOf(
        Spec(10, listOf(1 to 16)),
        Spec(16, listOf(1 to 28)),
        Spec(26, listOf(1 to 44)),
        Spec(18, listOf(2 to 32)),
        Spec(24, listOf(2 to 43)),
        Spec(16, listOf(4 to 27)),
        Spec(18, listOf(4 to 31)),
        Spec(22, listOf(2 to 38, 2 to 39)),
        Spec(22, listOf(3 to 36, 2 to 37)),
        Spec(26, listOf(4 to 43, 1 to 44)),
    )

    private val ALIGN = listOf(
        listOf(), listOf(6, 18), listOf(6, 22), listOf(6, 26), listOf(6, 30),
        listOf(6, 34), listOf(6, 22, 38), listOf(6, 24, 42), listOf(6, 26, 46), listOf(6, 28, 50),
    )

    const val MAX_BYTES = 213 // version 10-M byte capacity

    fun encode(text: String): QrMatrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        var version = 0
        for (v in 1..10) {
            val countBits = if (v < 10) 8 else 16
            if (4 + countBits + bytes.size * 8 <= SPECS[v - 1].dataCodewords * 8) { version = v; break }
        }
        require(version != 0) { "Text too long for a version 1-10 QR code" }
        val spec = SPECS[version - 1]
        val data = buildData(bytes, version, spec.dataCodewords)
        val codewords = interleave(data, spec)
        return build(version, codewords)
    }

    private fun buildData(bytes: ByteArray, version: Int, capacity: Int): ByteArray {
        val bits = ArrayList<Boolean>()
        fun put(value: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((value ushr i) and 1 == 1) }
        put(0b0100, 4)
        put(bytes.size, if (version < 10) 8 else 16)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        val capBits = capacity * 8
        put(0, minOf(4, capBits - bits.size))
        while (bits.size % 8 != 0) bits.add(false)
        val out = ByteArray(capacity)
        for (i in 0 until bits.size / 8) {
            var v = 0
            for (j in 0 until 8) v = (v shl 1) or (if (bits[i * 8 + j]) 1 else 0)
            out[i] = v.toByte()
        }
        var pad = 0xEC
        for (i in bits.size / 8 until capacity) { out[i] = pad.toByte(); pad = pad xor (0xEC xor 0x11) }
        return out
    }

    private fun interleave(data: ByteArray, spec: Spec): ByteArray {
        val dataBlocks = ArrayList<ByteArray>()
        var off = 0
        for ((count, len) in spec.groups) repeat(count) { dataBlocks.add(data.copyOfRange(off, off + len)); off += len }
        val gen = generator(spec.ecPerBlock)
        val ecBlocks = dataBlocks.map { remainder(it, gen) }
        val out = ArrayList<Byte>()
        val maxData = dataBlocks.maxOf { it.size }
        for (i in 0 until maxData) for (b in dataBlocks) if (i < b.size) out.add(b[i])
        for (i in 0 until spec.ecPerBlock) for (b in ecBlocks) out.add(b[i])
        return out.toByteArray()
    }

    // GF(256), primitive polynomial 0x11D.
    private fun gfMul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var r = 0
        while (y != 0) {
            if (y and 1 != 0) r = r xor x
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
            y = y ushr 1
        }
        return r
    }

    private fun generator(degree: Int): IntArray {
        val result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        repeat(degree) {
            for (j in 0 until degree) {
                result[j] = gfMul(result[j], root)
                if (j + 1 < degree) result[j] = result[j] xor result[j + 1]
            }
            root = gfMul(root, 2)
        }
        return result
    }

    private fun remainder(data: ByteArray, gen: IntArray): ByteArray {
        val rem = IntArray(gen.size)
        for (d in data) {
            val factor = (d.toInt() and 0xFF) xor rem[0]
            for (i in 0 until rem.size - 1) rem[i] = rem[i + 1]
            rem[rem.size - 1] = 0
            for (i in rem.indices) rem[i] = rem[i] xor gfMul(gen[i], factor)
        }
        return ByteArray(rem.size) { rem[it].toByte() }
    }

    private class Grid(val size: Int) {
        val dark = BooleanArray(size * size)
        val fn = BooleanArray(size * size)
        fun set(x: Int, y: Int, v: Boolean, function: Boolean = true) {
            dark[y * size + x] = v
            if (function) fn[y * size + x] = true
        }
    }

    private fun build(version: Int, codewords: ByteArray): QrMatrix {
        val size = version * 4 + 17
        val g = Grid(size)
        drawFunctionPatterns(g, version)
        placeData(g, codewords)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var best: BooleanArray? = null
        for (mask in 0..7) {
            val trial = Grid(size)
            g.dark.copyInto(trial.dark)
            g.fn.copyInto(trial.fn)
            applyMask(trial, mask)
            drawFormat(trial, mask)
            val p = penalty(trial.dark, size)
            if (p < bestPenalty) { bestPenalty = p; bestMask = mask; best = trial.dark }
        }
        check(bestMask in 0..7)
        return QrMatrix(size, best!!)
    }

    private fun drawFunctionPatterns(g: Grid, version: Int) {
        val size = g.size
        for (i in 0 until size) {
            g.set(6, i, i % 2 == 0)
            g.set(i, 6, i % 2 == 0)
        }
        finder(g, 3, 3)
        finder(g, size - 4, 3)
        finder(g, 3, size - 4)
        val pos = ALIGN[version - 1]
        for (i in pos.indices) for (j in pos.indices) {
            val skip = (i == 0 && j == 0) || (i == 0 && j == pos.size - 1) || (i == pos.size - 1 && j == 0)
            if (!skip) alignment(g, pos[i], pos[j])
        }
        drawFormat(g, 0) // reserve
        if (version >= 7) {
            var rem = version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val bit = (bits ushr i) and 1 == 1
                val a = size - 11 + i % 3
                val b = i / 3
                g.set(a, b, bit)
                g.set(b, a, bit)
            }
        }
    }

    private fun finder(g: Grid, cx: Int, cy: Int) {
        for (dy in -4..4) for (dx in -4..4) {
            val x = cx + dx
            val y = cy + dy
            if (x < 0 || y < 0 || x >= g.size || y >= g.size) continue
            val d = maxOf(Math.abs(dx), Math.abs(dy))
            g.set(x, y, d != 2 && d != 4)
        }
    }

    private fun alignment(g: Grid, cx: Int, cy: Int) {
        for (dy in -2..2) for (dx in -2..2) {
            g.set(cx + dx, cy + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
        }
    }

    private fun drawFormat(g: Grid, mask: Int) {
        val size = g.size
        val data = (0 shl 3) or mask // level M = 00
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412
        fun bit(i: Int) = (bits ushr i) and 1 == 1
        for (i in 0..5) g.set(8, i, bit(i))
        g.set(8, 7, bit(6))
        g.set(8, 8, bit(7))
        g.set(7, 8, bit(8))
        for (i in 9..14) g.set(14 - i, 8, bit(i))
        for (i in 0..7) g.set(size - 1 - i, 8, bit(i))
        for (i in 8..14) g.set(8, size - 15 + i, bit(i))
        g.set(8, size - 8, true)
    }

    private fun placeData(g: Grid, data: ByteArray) {
        val size = g.size
        var i = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) for (j in 0..1) {
                val x = right - j
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                if (!g.fn[y * size + x] && i < data.size * 8) {
                    g.dark[y * size + x] = (data[i ushr 3].toInt() ushr (7 - (i and 7))) and 1 == 1
                    i++
                }
            }
            right -= 2
        }
    }

    private fun applyMask(g: Grid, mask: Int) {
        for (y in 0 until g.size) for (x in 0 until g.size) {
            if (g.fn[y * g.size + x]) continue
            val invert = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                else -> ((x + y) % 2 + x * y % 3) % 2 == 0
            }
            if (invert) g.dark[y * g.size + x] = !g.dark[y * g.size + x]
        }
    }

    private fun penalty(m: BooleanArray, n: Int): Int {
        var total = 0
        fun at(x: Int, y: Int) = m[y * n + x]
        // Rule 1: runs of 5+ same-colour modules in rows and columns.
        for (a in 0 until n) for (horizontal in listOf(true, false)) {
            var run = 1
            for (b in 1 until n) {
                val cur = if (horizontal) at(b, a) else at(a, b)
                val prev = if (horizontal) at(b - 1, a) else at(a, b - 1)
                if (cur == prev) run++ else { if (run >= 5) total += run - 2; run = 1 }
            }
            if (run >= 5) total += run - 2
        }
        // Rule 2: 2x2 blocks.
        for (y in 0 until n - 1) for (x in 0 until n - 1) {
            val c = at(x, y)
            if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) total += 3
        }
        // Rule 3: finder-like 1:1:3:1:1 pattern with 4 light modules on a side.
        val p1 = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
        val p2 = p1.reversedArray()
        for (a in 0 until n) for (horizontal in listOf(true, false)) for (s in 0..n - 11) {
            var m1 = true
            var m2 = true
            for (k in 0 until 11) {
                val v = if (horizontal) at(s + k, a) else at(a, s + k)
                if (v != p1[k]) m1 = false
                if (v != p2[k]) m2 = false
            }
            if (m1) total += 40
            if (m2) total += 40
        }
        // Rule 4: dark/light balance.
        val dark = m.count { it }
        val percent = dark * 100 / (n * n)
        val k = Math.abs(percent - 50) / 5
        total += k * 10
        return total
    }
}
