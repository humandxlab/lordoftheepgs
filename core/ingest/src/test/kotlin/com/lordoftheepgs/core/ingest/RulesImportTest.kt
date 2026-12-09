package com.lordoftheepgs.core.ingest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RulesImportTest {
    private fun file(vararg rules: String, version: Int = 1, format: String = "lordoftheepgs-rules") =
        """{"format":"$format","version":$version,"rules":[${rules.joinToString(",")}]}"""

    @Test
    fun parsesWebToolRules() {
        val rules = RulesImport.parse(
            file(
                """{"v":1,"type":"clean_names","stripPrefixes":true,"stripQualityTags":true}""",
                """{"v":1,"type":"hide","selector":{"type":"in_group","group":"Adult"},"reason":"Hidden by you"}""",
                """{"type":"rename_group","from":"UK","to":"United Kingdom"}""",
            ),
        )
        assertEquals(
            listOf(
                Rule.CleanNames(true, true),
                Rule.Hide(Selector.InGroup("Adult"), "Hidden by you"),
                Rule.RenameGroup("UK", "United Kingdom"),
            ),
            rules,
        )
    }

    @Test
    fun roundTripsRuleCodecOutput() {
        val original = listOf(Rule.CleanNames(), Rule.GroupOrder(listOf("News", "Sport")), Rule.ContentFilter(listOf("xxx"), "Filter"))
        val json = file(*original.map { RuleCodec.encode(it) }.toTypedArray())
        assertEquals(original, RulesImport.parse(json))
    }

    @Test
    fun skipsBadRulesButKeepsGoodOnes() {
        val rules = RulesImport.parse(
            file(
                """{"type":"mystery"}""",
                """{"type":"hide","selector":{"type":"name_matches","pattern":"("},"reason":"x"}""",
                """{"type":"clean_names"}""",
            ),
        )
        assertEquals(listOf<Rule>(Rule.CleanNames()), rules)
    }

    @Test
    fun rejectsWrongEnvelope() {
        val one = """{"type":"clean_names"}"""
        assertTrue(RulesImport.parse("not json").isEmpty())
        assertTrue(RulesImport.parse("[]").isEmpty())
        assertTrue(RulesImport.parse(file(one, format = "lotepg-rules")).isEmpty())
        assertTrue(RulesImport.parse(file(one, version = 2)).isEmpty())
        assertTrue(RulesImport.parse("""{"format":"lordoftheepgs-rules","version":1}""").isEmpty())
    }

    @Test
    fun capsRuleCount() {
        val many = Array(RulesImport.MAX_RULES + 50) { """{"type":"clean_names"}""" }
        assertEquals(RulesImport.MAX_RULES, RulesImport.parse(file(*many)).size)
    }
}
