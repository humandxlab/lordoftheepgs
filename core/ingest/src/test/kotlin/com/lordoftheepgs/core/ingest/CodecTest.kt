package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodecTest {
    private val selectors = listOf(
        Selector.Id(ChannelId("src:42")),
        Selector.InGroup("Sports \"HD\""),
        Selector.NameMatches("^ESPN\\s*\\d+$"),
        Selector.GroupMatches("(?i)news|émission"),
    )

    private val rules: List<Rule> = selectors.flatMap { s ->
        listOf(Rule.Rename(s, "New – Name"), Rule.MoveToGroup(s, "Movies"), Rule.CrossList(s, "NHL"), Rule.Hide(s), Rule.Hide(s, "Because \"x\""))
    } + listOf(
        Rule.CleanNames(), Rule.CleanNames(stripPrefixes = false, stripQualityTags = true), Rule.CleanNames(true, false),
        Rule.RenameGroup("UK | Sport", "Sport"),
        Rule.ContentFilter(listOf("xxx", "adult")), Rule.ContentFilter(emptyList(), "Custom"),
        Rule.GroupOrder(listOf("Favourites", "News")), Rule.GroupOrder(emptyList()),
    )

    @Test fun everyRuleRoundTrips() {
        for (r in rules) {
            val json = RuleCodec.encode(r)
            assertTrue(json.contains("\"v\":1"), json)
            assertEquals(r, RuleCodec.decode(json), json)
        }
    }

    @Test fun unknownOrBrokenInputDecodesToNull() {
        assertNull(RuleCodec.decode("""{"v":1,"type":"teleport"}"""))
        assertNull(RuleCodec.decode("""{"v":1,"type":"hide","selector":{"type":"mystery"},"reason":"r"}"""))
        assertNull(RuleCodec.decode("""{"v":1,"type":"rename","selector":{"type":"id","id":"nocolon"},"name":"x"}"""))
        assertNull(RuleCodec.decode("""{"v":1,"type":"rename","selector":{"type":"name_matches","pattern":"("},"name":"x"}"""))
        assertNull(RuleCodec.decode("not json"))
        assertNull(RuleCodec.decode("[]"))
    }

    private val backup = Backup(
        sources = listOf(
            BackupSource("s1", "xtream", "Main", "http://host:8080", "alice", listOf("http://e/1.xml", "http://e/2.xml"), "hunter2-secret"),
            BackupSource("s2", "m3u", "Playlist", "http://p/list.m3u"),
        ),
        rules = listOf(BackupRule(Rule.Hide(selectors[0]), "s1", 0), BackupRule(Rule.CleanNames(), null, 1)),
        favourites = listOf("s1:3", "s1:1", "s2:9"),
        epgOverrides = mapOf("s1:3" to "bbc1.uk"),
        settings = mapOf("lastChannel" to "s1:3", "filter" to "all"),
    )

    @Test fun backupRoundTripWithSecrets() {
        val text = BackupCodec.encode(backup, includeSecrets = true)
        assertTrue(text.contains("hunter2-secret"))
        assertEquals(backup, BackupCodec.decode(text).getOrThrow())
    }

    @Test fun backupWithoutSecretsOmitsPasswords() {
        val text = BackupCodec.encode(backup, includeSecrets = false)
        assertFalse(text.contains("hunter2-secret"))
        assertFalse(text.contains(BackupCodec.PASSWORD_FIELD))
        val expected = backup.copy(sources = backup.sources.map { it.copy(password = null) })
        assertEquals(expected, BackupCodec.decode(text).getOrThrow())
    }

    @Test fun newerVersionIsRejectedWithClearMessage() {
        val r = BackupCodec.decode("""{"format":"lotepg-backup","version":2,"sources":[]}""")
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()!!.message!!.contains("newer version"))
    }

    @Test fun wrongFormatAndGarbageAreRejected() {
        assertTrue(BackupCodec.decode("""{"format":"other","version":1}""").isFailure)
        assertTrue(BackupCodec.decode("garbage").isFailure)
        assertTrue(BackupCodec.decode("""{"format":"lotepg-backup"}""").isFailure)
    }

    @Test fun unknownFieldsAreTolerated() {
        val text = """{"format":"lotepg-backup","version":1,"extra":{"a":1},
            "sources":[{"id":"s","kind":"m3u","name":"N","serverUrl":"u","color":"red"}],
            "rules":[{"rule":{"v":1,"type":"group_order","groups":["A"],"future":true},"position":2,"note":"x"}],
            "favourites":["s:1"],"epgOverrides":{"s:1":"e"},"settings":{"k":"v"},"newSection":[1,2]}"""
        val b = BackupCodec.decode(text).getOrThrow()
        assertEquals(listOf(BackupSource("s", "m3u", "N", "u")), b.sources)
        assertEquals(listOf(BackupRule(Rule.GroupOrder(listOf("A")), null, 2)), b.rules)
        assertEquals(listOf("s:1"), b.favourites)
        assertEquals(mapOf("s:1" to "e"), b.epgOverrides)
        assertEquals(mapOf("k" to "v"), b.settings)
    }
}
