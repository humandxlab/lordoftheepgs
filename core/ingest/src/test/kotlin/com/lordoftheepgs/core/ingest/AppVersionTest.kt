package com.lordoftheepgs.core.ingest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppVersionTest {
    @Test fun readsVersionFile() {
        val v = AppUpdate.fromVersionJson("""{"versionCode":142,"versionName":"0.1.42","url":"https://matriarch.humandx.ca/tv","sha256":"ab","size":1}""")
        assertEquals(AppVersion(142, "0.1.42", "https://matriarch.humandx.ca/tv"), v)
    }

    @Test fun toleratesStringsAndDropsPlainHttp() {
        assertEquals(AppVersion(7, "7", null), AppUpdate.fromVersionJson("""{"versionCode":"7","url":"http://x"}"""))
    }

    @Test fun rejectsBadFiles() {
        assertNull(AppUpdate.fromVersionJson(null))
        assertNull(AppUpdate.fromVersionJson("<html>"))
        assertNull(AppUpdate.fromVersionJson("""{"versionName":"0.1.2"}"""))
        assertNull(AppUpdate.fromVersionJson("""{"versionCode":0}"""))
        assertNull(AppUpdate.fromVersionJson("""{"versionCode":1.5}"""))
        assertNull(AppUpdate.fromVersionJson("[1]"))
    }

    @Test fun noticeOnlyForNewerUndismissed() {
        val v = AppVersion(150, "0.1.50", null)
        assertEquals(v, AppUpdate.noticeFor(v, 149, null))
        assertNull(AppUpdate.noticeFor(v, 150, null))
        assertNull(AppUpdate.noticeFor(v, 151, null))
        assertNull(AppUpdate.noticeFor(v, 149, 150))
        assertEquals(v, AppUpdate.noticeFor(v, 149, 148))
        assertNull(AppUpdate.noticeFor(null, 1, null))
    }
}
