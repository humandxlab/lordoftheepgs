package com.lordoftheepgs.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QualityVariantsTest {
    private fun ch(id: String, name: String, number: String?) = Channel(ChannelId("s:$id"), name, number)

    @Test fun stripsQualityTokensBracketsAndPipes() {
        assertEquals("cnn", QualityVariants.baseKey("CNN HD"))
        assertEquals("cnn", QualityVariants.baseKey("[FHD] CNN"))
        assertEquals("cnn", QualityVariants.baseKey("CNN | 4K"))
        assertEquals("cnn", QualityVariants.baseKey("CNN (1080p) HEVC"))
        assertEquals("cnn", QualityVariants.baseKey("CNN ʜᴅ"))
        assertEquals("cnn", QualityVariants.baseKey("CNN H.265 UHD"))
        assertEquals("us cnn", QualityVariants.baseKey("US| CNN SD"))
        assertEquals("tele quebec", QualityVariants.baseKey("Télé-Québec HD"))
    }

    @Test fun readsQuality() {
        assertEquals(Quality.Uhd, QualityVariants.qualityOf("CNN 4K"))
        assertEquals(Quality.Fhd, QualityVariants.qualityOf("CNN FHD"))
        assertEquals(Quality.Hd, QualityVariants.qualityOf("CNN ʜᴅ"))
        assertEquals(Quality.Hd, QualityVariants.qualityOf("CNN 720p"))
        assertEquals(Quality.Sd, QualityVariants.qualityOf("CNN SD"))
        assertEquals(Quality.Unknown, QualityVariants.qualityOf("CNN"))
    }

    @Test fun collapsesToBestAndKeepsLowestNumber() {
        val sd = ch("a", "CNN SD", "52")
        val hd = ch("b", "CNN HD", "1052")
        val uhd = ch("c", "CNN 4K", "2052")
        val other = ch("d", "BBC", "60")
        val rows = QualityVariants.collapse(listOf(sd, other, hd, uhd))
        assertEquals(2, rows.size)
        assertEquals(uhd, rows[0].primary)
        assertEquals("52", rows[0].number)
        assertEquals("52", rows[0].row.displayNumber)
        assertEquals(uhd.id, rows[0].row.id)
        assertEquals(listOf(uhd, hd, sd), rows[0].variants.map { it.channel })
        assertEquals(other, rows[1].primary)
        assertTrue(rows[1].variants.size == 1 && !rows[1].hasVariants)
    }

    @Test fun neverDropsChannelsAndKeepsOrder() {
        val list = listOf(ch("1", "A HD", "1"), ch("2", "B", "2"), ch("3", "A SD", "3"), ch("4", "HD", "4"), ch("5", "FHD", "5"), ch("6", "B 4K", null))
        val rows = QualityVariants.collapse(list)
        assertEquals(list.map { it.id }.toSet(), rows.flatMap { r -> r.variants.map { it.channel.id } }.toSet())
        assertEquals(list.size, rows.sumOf { it.variants.size })
        assertEquals(listOf("A", "B", "HD", "FHD"), rows.map { it.primary.name.removeSuffix(" HD").removeSuffix(" 4K").let { n -> if (n == "A") "A" else if (n == "B") "B" else it.primary.name } })
        assertEquals(4, rows.size) // quality-only names stay alone
    }

    @Test fun tiesKeepFirstChannelAndNumbersCompareNumerically() {
        val a = ch("a", "News HD", "10")
        val b = ch("b", "News HD", "9")
        val row = QualityVariants.collapse(listOf(a, b)).single()
        assertEquals(a, row.primary)
        assertEquals("9", row.number)
        val dotted = QualityVariants.collapse(listOf(ch("x", "Z HD", "5.1"), ch("y", "Z", "5"))).single()
        assertEquals("5", dotted.number)
        val noNumber = QualityVariants.collapse(listOf(ch("x", "Q HD", null), ch("y", "Q", "7"))).single()
        assertEquals("7", noNumber.number)
        assertNull(QualityVariants.collapse(listOf(ch("x", "Q HD", null))).single().number)
    }

    @Test fun visibleOffKeepsEveryChannelOwnRow() {
        val list = listOf(ch("a", "CNN SD", "1"), ch("b", "CNN HD", "2"))
        assertEquals(2, QualityVariants.visible(list, collapse = false).size)
        assertEquals(1, QualityVariants.visible(list, collapse = true).size)
    }

    @Test fun numberEntryAndPlayingResolveToRow() {
        val rows = QualityVariants.collapse(listOf(ch("a", "CNN SD", "52"), ch("b", "CNN HD", "1052"), ch("c", "BBC", "60")))
        assertEquals("CNN HD", QualityVariants.byNumber(rows, "1052")?.primary?.name)
        assertEquals("CNN HD", QualityVariants.byNumber(rows, "52")?.primary?.name)
        assertEquals("BBC", QualityVariants.byNumber(rows, "60")?.primary?.name)
        assertNull(QualityVariants.byNumber(rows, "99"))
        assertEquals("CNN HD", QualityVariants.rowFor(rows, ChannelId("s:a"))?.primary?.name)
        assertNull(QualityVariants.rowFor(rows, null))
    }
}
