package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MultiviewTest {
    @Test fun counts() {
        for (n in 0..4) assertEquals(n, MultiviewLayout.rects(n).size)
        assertEquals(4, MultiviewLayout.rects(9).size)
    }

    @Test fun twoSideBySide() {
        val r = MultiviewLayout.rects(2)
        assertEquals(0.5f, r[0].width); assertEquals(1f, r[0].height); assertEquals(0.5f, r[1].left)
    }

    @Test fun threeHasOneLarge() {
        val r = MultiviewLayout.rects(3)
        assertTrue(r[0].width > r[1].width)
        assertEquals(1f, r[0].height)
        assertEquals(r[1].bottom, r[2].top)
    }

    @Test fun tilesCoverAreaWithoutOverlap() {
        for (n in 1..4) {
            val rs = MultiviewLayout.rects(n)
            assertEquals(1f, rs.sumOf { (it.width * it.height).toDouble() }.toFloat(), 0.001f)
            for (i in rs.indices) for (j in i + 1 until rs.size) {
                val a = rs[i]; val b = rs[j]
                val overlap = a.left < b.right - 1e-4 && b.left < a.right - 1e-4 && a.top < b.bottom - 1e-4 && b.top < a.bottom - 1e-4
                assertTrue(!overlap, "n=$n tiles $i,$j overlap")
            }
        }
    }

    @Test fun moveInGrid() {
        assertEquals(1, MultiviewLayout.move(4, 0, 1, 0))
        assertEquals(2, MultiviewLayout.move(4, 0, 0, 1))
        assertEquals(0, MultiviewLayout.move(4, 0, -1, 0))
        assertEquals(0, MultiviewLayout.move(4, 0, 0, -1))
        assertEquals(3, MultiviewLayout.move(4, 1, 0, 1))
    }

    @Test fun moveInThree() {
        assertEquals(1, MultiviewLayout.move(3, 0, 1, 0))
        assertEquals(0, MultiviewLayout.move(3, 2, -1, 0))
        assertEquals(2, MultiviewLayout.move(3, 1, 0, 1))
    }
}
