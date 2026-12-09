package com.lordoftheepgs.core.ingest

import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CatchupSupportTest {
    @Test fun streamIdFromLiveUrl() {
        assertEquals(1234L, CatchupSupport.xtreamStreamId("http://h:80/live/u/p/1234.ts"))
        assertEquals(77L, CatchupSupport.xtreamStreamId("http://h/live/u/p/77.m3u8?x=1"))
        assertEquals(5L, CatchupSupport.xtreamStreamId("http://h/live/u/p/5"))
    }

    @Test fun streamIdRejectsNonNumeric() {
        assertNull(CatchupSupport.xtreamStreamId("http://h/live/u/p/abc.ts"))
        assertNull(CatchupSupport.xtreamStreamId("stalker://x"))
        assertNull(CatchupSupport.xtreamStreamId(""))
    }

    @Test fun zoneFallsBackToUtc() {
        assertEquals(ZoneId.of("Europe/Paris"), CatchupSupport.zoneOrUtc("Europe/Paris"))
        assertEquals(ZoneOffset.UTC, CatchupSupport.zoneOrUtc(null))
        assertEquals(ZoneOffset.UTC, CatchupSupport.zoneOrUtc("Not/AZone"))
    }

    @Test fun m3uCatchupFromColumns() {
        assertEquals(M3uCatchup("shift", 3, null), CatchupSupport.m3uCatchup("shift", null, 3))
        assertEquals(M3uCatchup("default", 3, "?x={utc}"), CatchupSupport.m3uCatchup(null, "?x={utc}", 3))
        assertNull(CatchupSupport.m3uCatchup("shift", null, 0))
        assertNull(CatchupSupport.m3uCatchup("shift", null, null))
    }
}
