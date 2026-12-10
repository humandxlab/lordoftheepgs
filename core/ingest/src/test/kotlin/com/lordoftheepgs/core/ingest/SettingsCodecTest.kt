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
    @Test fun captionAndDescribedFieldsRoundTripAndDefault() {
        val s = AppSettings(captionsOn = true, captionLanguage = "fr", preferDescribedAudio = true)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val old = SettingsCodec.decode("{\"v\":1}")!!
        assertEquals(false, old.captionsOn)
        assertNull(old.captionLanguage)
        assertEquals(false, old.preferDescribedAudio)
    }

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

    @Test fun playbackSettingsRoundTrip() {
        val s = AppSettings(
            decoder = com.lordoftheepgs.core.model.DecoderMode.Software,
            tunnelledPlayback = true,
            preferredAudioLanguage = "de",
            preferredSubtitleLanguage = "en",
            subtitlesOn = true,
            surroundPassthrough = true,
            audioDelayMs = -120,
            resizeMode = com.lordoftheepgs.core.model.ResizeMode.Zoom,
            showStatsOverlay = true,
            bannerTimeoutSeconds = 7,
            panelOpacity = 0.75f,
            fontScale = 1.15f,
            accent = com.lordoftheepgs.core.model.AccentColor.Indigo,
            confirmOnExit = false,
            longPressOkAction = RemoteAction.Favorites,
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
    }

    @Test fun oldBackupsGetPlaybackDefaults() {
        val s = SettingsCodec.decode("""{"v":1,"refreshIntervalHours":12}""")!!
        assertEquals(12, s.refreshIntervalHours)
        assertEquals(AppSettings().copy(refreshIntervalHours = 12), s)
    }

    @Test fun playbackValuesAreClamped() {
        val s = SettingsCodec.decode("""{"audioDelayMs":9000,"bannerTimeoutSeconds":1,"panelOpacity":0.1,"fontScale":2.0,"decoder":"Nope"}""")!!
        assertEquals(500, s.audioDelayMs)
        assertEquals(2, s.bannerTimeoutSeconds)
        assertEquals(0.6f, s.panelOpacity)
        assertEquals(0.9f, s.fontScale)
        assertEquals(com.lordoftheepgs.core.model.DecoderMode.Auto, s.decoder)
    }

    @Test fun guideSettingsRoundTripAndOldBackupsDecode() {
        val s = AppSettings(
            defaultView = com.lordoftheepgs.core.model.DefaultGuideView.Sports,
            collapseQualityVariants = false,
            guideDensity = com.lordoftheepgs.core.model.GuideDensity.Large,
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        val old = SettingsCodec.decode("""{"v":1,"bufferSize":"Large"}""")!!
        assertEquals(com.lordoftheepgs.core.model.DefaultGuideView.All, old.defaultView)
        assertTrue(old.collapseQualityVariants)
        assertEquals(com.lordoftheepgs.core.model.GuideDensity.Compact, old.guideDensity)
        val bad = SettingsCodec.decode("""{"defaultView":"Nope","guideDensity":3,"collapseQualityVariants":"x"}""")!!
        assertEquals(AppSettings(), bad)
    }

    @Test fun oldMiddleDefaultsMoveToSmallerDefaultsOnce() {
        val old = SettingsCodec.decode("""{"fontScale":1.0,"guideDensity":"Regular","bufferSize":"Large"}""")!!
        assertEquals(0.9f, old.fontScale)
        assertEquals(com.lordoftheepgs.core.model.GuideDensity.Compact, old.guideDensity)
        val chosen = SettingsCodec.decode("""{"fontScale":1.3,"guideDensity":"Large"}""")!!
        assertEquals(1.3f, chosen.fontScale)
        assertEquals(com.lordoftheepgs.core.model.GuideDensity.Large, chosen.guideDensity)
        // Once saved with the new marker, a viewer who picks the middle size keeps it.
        val picked = AppSettings(fontScale = 1.0f, guideDensity = com.lordoftheepgs.core.model.GuideDensity.Regular)
        assertEquals(picked, SettingsCodec.decode(SettingsCodec.encode(picked)))
    }

    @Test fun openOnMovesToLastChannelOnce() {
        val old = SettingsCodec.decode("""{"openOn":"TvGuide","defaultsV":2,"fontScale":1.0}""")!!
        assertEquals(com.lordoftheepgs.core.model.OpenOn.LastChannel, old.openOn)
        assertEquals(1.0f, old.fontScale) // v2 settings keep their text size
        val picked = AppSettings(openOn = com.lordoftheepgs.core.model.OpenOn.TvGuide)
        assertEquals(picked, SettingsCodec.decode(SettingsCodec.encode(picked)))
    }
}
