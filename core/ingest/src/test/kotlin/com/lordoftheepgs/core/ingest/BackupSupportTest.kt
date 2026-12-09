package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupSupportTest {
    @Test fun settingsSurviveBackupAndOldFilesStillDecode() {
        val b = Backup(settings = mapOf(BackupRemap.APP_SETTINGS_KEY to """{"v":1}"""))
        assertEquals(b, BackupCodec.decode(BackupCodec.encode(b, false)).getOrThrow())
        val old = BackupCodec.decode("""{"format":"lotepg-backup","version":1,"sources":[]}""").getOrThrow()
        assertNull(old.settings[BackupRemap.APP_SETTINGS_KEY])
    }

    @Test fun remapsChannelIdsAndSelectors() {
        val map = mapOf("old" to "new")
        assertEquals("new:7", BackupRemap.channelId("old:7", map))
        assertEquals("other:7", BackupRemap.channelId("other:7", map))
        val r = BackupRemap.rule(Rule.Hide(Selector.Id(ChannelId("old:3"))), map)
        assertEquals(Rule.Hide(Selector.Id(ChannelId("new:3"))), r)
        assertEquals(Rule.CleanNames(), BackupRemap.rule(Rule.CleanNames(), map))
    }

    @Test fun versionCompare() {
        assertTrue(AppUpdate.isNewer("1.2.0", "1.1.9"))
        assertTrue(AppUpdate.isNewer("1.10.0", "1.9.0"))
        assertTrue(AppUpdate.isNewer("v2", "1.9.9"))
        assertFalse(AppUpdate.isNewer("1.2", "1.2.0"))
        assertFalse(AppUpdate.isNewer("1.0.0", "1.0.1"))
        assertTrue(AppUpdate.isNewer("1.0.0", "1.0.0-beta"))
        assertFalse(AppUpdate.isNewer("1.0.0-beta", "1.0.0"))
    }

    @Test fun registryParsing() {
        val json = """{"app":{"latestVersion":"1.2.0","downloadUrl":"https://x.test/app.apk"},"other":1}"""
        assertEquals(UpdateInfo("1.2.0", "https://x.test/app.apk"), AppUpdate.newerThan(json, "1.1.0"))
        assertNull(AppUpdate.newerThan(json, "1.2.0"))
        assertNull(AppUpdate.newerThan("""{"other":1}""", "1.0"))
        assertNull(AppUpdate.newerThan("nope", "1.0"))
        assertNull(AppUpdate.newerThan(null, "1.0"))
        assertNull(AppUpdate.fromRegistry("""{"app":{"latestVersion":"2","downloadUrl":"javascript:x"}}""")?.downloadUrl)
    }

    @Test fun crashRedaction() {
        val t = "at x failed for http://u:p@h.test:80/get.php?username=a&password=b and HTTPS://a.b/c\nnext"
        val r = CrashRedaction.redact(t)
        assertEquals("at x failed for <link> and <link>\nnext", r)
        assertEquals("line2\nline3", CrashRedaction.tail("line1\nline2\nline3", 12))
        assertEquals("abc", CrashRedaction.tail("abc", 10))
    }
}
