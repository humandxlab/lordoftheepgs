package com.lordoftheepgs.core.model

/** A tile rectangle as fractions (0f to 1f) of the multiview area. */
data class FractionalRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/** Tile layouts for multiview: 1 full, 2 side by side, 3 one large plus two, 4 grid. */
object MultiviewLayout {
    const val MAX_TILES = 4
    private const val LARGE = 2f / 3f

    fun rects(count: Int): List<FractionalRect> = when (count.coerceIn(0, MAX_TILES)) {
        0 -> emptyList()
        1 -> listOf(FractionalRect(0f, 0f, 1f, 1f))
        2 -> listOf(FractionalRect(0f, 0f, 0.5f, 1f), FractionalRect(0.5f, 0f, 0.5f, 1f))
        3 -> listOf(
            FractionalRect(0f, 0f, LARGE, 1f),
            FractionalRect(LARGE, 0f, 1f - LARGE, 0.5f),
            FractionalRect(LARGE, 0.5f, 1f - LARGE, 0.5f),
        )
        else -> listOf(
            FractionalRect(0f, 0f, 0.5f, 0.5f),
            FractionalRect(0.5f, 0f, 0.5f, 0.5f),
            FractionalRect(0f, 0.5f, 0.5f, 0.5f),
            FractionalRect(0.5f, 0.5f, 0.5f, 0.5f),
        )
    }

    /** Focus after a D-pad move from [index], or [index] when nothing lies that way. */
    fun move(count: Int, index: Int, dx: Int, dy: Int): Int {
        val rs = rects(count)
        if (index !in rs.indices) return index.coerceIn(0, (rs.size - 1).coerceAtLeast(0))
        val from = rs[index]
        val cx = from.left + from.width / 2
        val cy = from.top + from.height / 2
        var best = index
        var bestDist = Float.MAX_VALUE
        rs.forEachIndexed { i, r ->
            if (i == index) return@forEachIndexed
            val tx = r.left + r.width / 2
            val ty = r.top + r.height / 2
            val ok = (dx > 0 && tx > cx) || (dx < 0 && tx < cx) || (dy > 0 && ty > cy) || (dy < 0 && ty < cy)
            if (!ok) return@forEachIndexed
            val d = (tx - cx) * (tx - cx) + (ty - cy) * (ty - cy)
            if (d < bestDist) { bestDist = d; best = i }
        }
        return best
    }
}
