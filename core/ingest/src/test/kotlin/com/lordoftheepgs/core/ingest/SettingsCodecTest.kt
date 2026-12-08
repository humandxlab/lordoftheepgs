package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.BufferSize
import com.lordoftheepgs.core.model.LogoStyle
import com.lordoftheepgs.core.model.ParentalLock
import com.lordoftheepgs.core.model.RemoteAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsCodecTest {
    @Test fun roundTrip() {
        val s = AppSettings(
            refreshIntervalHours = 6,
            bufferSize = BufferSize.Large,
            logoStyle = LogoStyle.Inverted,
            parentalLock = ParentalLock.create("1234"),
            lockedGroups = setOf("Adult", "News"),
            externalPlayerPackage = "org.videolan.vlc",
            remoteMapping = mapOf("Red" to RemoteAction.Guide, "Blue" to RemoteAction.None),
            startOnBoot = true,
        )
        val back = SettingsCodec.decode(SettingsCodec.encode(s))!!
        assertEquals(s, back)
        assertTrue(back.parentalLock!!.verify("1234"))
    }

    @Test fun defaultsRoundTrip() {
        assertEquals(AppSettings(), SettingsCodec.decode(SettingsCodec.encode(AppSettings())))
    }

    @Test fun badFieldsFallBack() {
        val s = SettingsCodec.decode("""{"refreshIntervalHours":7,"bufferSize":"Huge","remoteMapping":{"Red":"Nope","Blue":"Search"}}""")!!
        assertEquals(24, s.refreshIntervalHours)
        assertEquals(BufferSize.Normal, s.bufferSize)
        assertEquals(mapOf("Blue" to RemoteAction.Search), s.remoteMapping)
    }

    @Test fun notAnObjectIsNull() {
        assertNull(SettingsCodec.decode("[1]"))
        assertNull(SettingsCodec.decode("garbage"))
    }
}
