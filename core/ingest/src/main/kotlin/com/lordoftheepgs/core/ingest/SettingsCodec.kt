package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.AccentColor
import com.lordoftheepgs.core.model.AppSettings
import com.lordoftheepgs.core.model.DecoderMode
import com.lordoftheepgs.core.model.DefaultGuideView
import com.lordoftheepgs.core.model.GuideDensity
import com.lordoftheepgs.core.model.ResizeMode
import com.lordoftheepgs.core.model.BufferSize
import com.lordoftheepgs.core.model.ClockFormat
import com.lordoftheepgs.core.model.LogoStyle
import com.lordoftheepgs.core.model.OpenOn
import com.lordoftheepgs.core.model.ParentalLock
import com.lordoftheepgs.core.model.RemoteAction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** JSON form of [AppSettings], as stored and as included in backups. Unknown or bad fields fall back to defaults. */
object SettingsCodec {
    const val VERSION = 1

    fun encode(s: AppSettings): String = buildJsonObject {
        put("v", VERSION)
        put("refreshIntervalHours", s.refreshIntervalHours)
        put("bufferSize", s.bufferSize.name)
        put("clockFormat", s.clockFormat.name)
        put("guideHoursVisible", s.guideHoursVisible)
        put("showChannelNumbers", s.showChannelNumbers)
        put("showLogos", s.showLogos)
        put("theme", s.theme)
        put("customColors", s.customColors)
        put("logoStyle", s.logoStyle.name)
        put("startOnBoot", s.startOnBoot)
        put("openOn", s.openOn.name)
        s.parentalLock?.let {
            put("parental", buildJsonObject { put("salt", it.saltHex); put("hash", it.hashHex) })
        }
        put("lockedGroups", strings(s.lockedGroups.sorted()))
        put("hideAdultContent", s.hideAdultContent)
        put("sleepTimerDefaultMinutes", s.sleepTimerDefaultMinutes)
        s.externalPlayerPackage?.let { put("externalPlayerPackage", it) }
        put("autoFrameRate", s.autoFrameRate)
        put("remoteMapping", buildJsonObject { s.remoteMapping.toSortedMap().forEach { (k, v) -> put(k, v.name) } })
        put("updateCheck", s.updateCheck)
        put("decoder", s.decoder.name)
        put("tunnelledPlayback", s.tunnelledPlayback)
        s.preferredAudioLanguage?.let { put("preferredAudioLanguage", it) }
        s.preferredSubtitleLanguage?.let { put("preferredSubtitleLanguage", it) }
        put("subtitlesOn", s.subtitlesOn)
        put("surroundPassthrough", s.surroundPassthrough)
        put("audioDelayMs", s.audioDelayMs)
        put("resizeMode", s.resizeMode.name)
        put("showStatsOverlay", s.showStatsOverlay)
        put("bannerTimeoutSeconds", s.bannerTimeoutSeconds)
        put("panelOpacity", s.panelOpacity.toDouble())
        put("fontScale", s.fontScale.toDouble())
        put("accent", s.accent.name)
        put("confirmOnExit", s.confirmOnExit)
        put("longPressOkAction", s.longPressOkAction.name)
        put("defaultView", s.defaultView.name)
        put("collapseQualityVariants", s.collapseQualityVariants)
        put("guidePreview", s.guidePreview)
        put("guideOkPreviewsFirst", s.guideOkPreviewsFirst)
        put("guideDensity", s.guideDensity.name)
        put("defaultsV", DEFAULTS_VERSION)
        put("captionsOn", s.captionsOn)
        s.captionLanguage?.let { put("captionLanguage", it) }
        put("preferDescribedAudio", s.preferDescribedAudio)
    }.toString()

    /** Returns null only when [json] is not a JSON object. */
    /** Bumped when default values change in a way that should move viewers who never chose them. */
    const val DEFAULTS_VERSION = 4

    fun decode(json: String): AppSettings? {
        val o = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return null
        val d = AppSettings()
        // Settings saved before the smaller defaults hold the old middle text size and Regular rows even when the
        // viewer never touched them, so those two values move to the new defaults once. Other choices stay.
        val savedDefaults = o.int("defaultsV") ?: 1
        val legacy = savedDefaults < 2
        // v3: "Open on" moved from TV Guide to Last channel.
        val beforeOpenOn = savedDefaults < 3
        // v4: no "Exit the app?" prompt by default.
        val beforeExit = savedDefaults < 4
        val parental = o.obj("parental")?.let { p ->
            val salt = p.str("salt")
            val hash = p.str("hash")
            if (salt != null && hash != null) ParentalLock(salt, hash) else null
        }
        val mapping = o.obj("remoteMapping")?.let { m ->
            m.keys.mapNotNull { k -> m.str(k)?.let { enumOrNull<RemoteAction>(it) }?.let { k to it } }.toMap()
        } ?: d.remoteMapping
        return AppSettings(
            refreshIntervalHours = o.int("refreshIntervalHours")?.takeIf { it in AppSettings.REFRESH_CHOICES } ?: d.refreshIntervalHours,
            bufferSize = o.str("bufferSize")?.let { enumOrNull<BufferSize>(it) } ?: d.bufferSize,
            clockFormat = o.str("clockFormat")?.let { enumOrNull<ClockFormat>(it) } ?: d.clockFormat,
            guideHoursVisible = o.int("guideHoursVisible")?.takeIf { it in 1..12 } ?: d.guideHoursVisible,
            showChannelNumbers = o.bool("showChannelNumbers") ?: d.showChannelNumbers,
            showLogos = o.bool("showLogos") ?: d.showLogos,
            theme = o.str("theme") ?: d.theme,
            customColors = o.str("customColors") ?: d.customColors,
            logoStyle = o.str("logoStyle")?.let { enumOrNull<LogoStyle>(it) } ?: d.logoStyle,
            startOnBoot = o.bool("startOnBoot") ?: d.startOnBoot,
            openOn = o.str("openOn")?.let { enumOrNull<OpenOn>(it) }
                ?.let { v -> if (beforeOpenOn && v == OpenOn.TvGuide) d.openOn else v } ?: d.openOn,
            parentalLock = parental,
            lockedGroups = o.strings("lockedGroups")?.toSet() ?: d.lockedGroups,
            hideAdultContent = o.bool("hideAdultContent") ?: d.hideAdultContent,
            sleepTimerDefaultMinutes = o.int("sleepTimerDefaultMinutes")?.takeIf { it > 0 } ?: d.sleepTimerDefaultMinutes,
            externalPlayerPackage = o.str("externalPlayerPackage"),
            autoFrameRate = o.bool("autoFrameRate") ?: d.autoFrameRate,
            remoteMapping = mapping,
            updateCheck = o.bool("updateCheck") ?: d.updateCheck,
            decoder = o.str("decoder")?.let { enumOrNull<DecoderMode>(it) } ?: d.decoder,
            tunnelledPlayback = o.bool("tunnelledPlayback") ?: d.tunnelledPlayback,
            preferredAudioLanguage = o.str("preferredAudioLanguage")?.takeIf { it.isNotBlank() },
            preferredSubtitleLanguage = o.str("preferredSubtitleLanguage")?.takeIf { it.isNotBlank() },
            subtitlesOn = o.bool("subtitlesOn") ?: d.subtitlesOn,
            surroundPassthrough = o.bool("surroundPassthrough") ?: d.surroundPassthrough,
            audioDelayMs = o.int("audioDelayMs")?.coerceIn(AppSettings.AUDIO_DELAY_MIN, AppSettings.AUDIO_DELAY_MAX) ?: d.audioDelayMs,
            resizeMode = o.str("resizeMode")?.let { enumOrNull<ResizeMode>(it) } ?: d.resizeMode,
            showStatsOverlay = o.bool("showStatsOverlay") ?: d.showStatsOverlay,
            bannerTimeoutSeconds = o.int("bannerTimeoutSeconds")?.coerceIn(AppSettings.BANNER_SECONDS_RANGE.first, AppSettings.BANNER_SECONDS_RANGE.last) ?: d.bannerTimeoutSeconds,
            panelOpacity = o.float("panelOpacity")?.coerceIn(AppSettings.PANEL_OPACITY_MIN, AppSettings.PANEL_OPACITY_MAX) ?: d.panelOpacity,
            fontScale = o.float("fontScale")?.takeIf { v -> AppSettings.FONT_SCALE_CHOICES.any { kotlin.math.abs(it - v) < 0.001f } }
                ?.let { v -> if (legacy && kotlin.math.abs(v - 1.0f) < 0.001f) d.fontScale else v } ?: d.fontScale,
            accent = o.str("accent")?.let { enumOrNull<AccentColor>(it) } ?: d.accent,
            confirmOnExit = o.bool("confirmOnExit")?.let { v -> if (beforeExit && v) d.confirmOnExit else v } ?: d.confirmOnExit,
            longPressOkAction = o.str("longPressOkAction")?.let { enumOrNull<RemoteAction>(it) } ?: d.longPressOkAction,
            defaultView = o.str("defaultView")?.let { enumOrNull<DefaultGuideView>(it) } ?: d.defaultView,
            collapseQualityVariants = o.bool("collapseQualityVariants") ?: d.collapseQualityVariants,
            guidePreview = o.bool("guidePreview") ?: d.guidePreview,
            guideOkPreviewsFirst = o.bool("guideOkPreviewsFirst") ?: d.guideOkPreviewsFirst,
            guideDensity = o.str("guideDensity")?.let { enumOrNull<GuideDensity>(it) }
                ?.let { g -> if (legacy && g == GuideDensity.Regular) d.guideDensity else g } ?: d.guideDensity,
            captionsOn = o.bool("captionsOn") ?: d.captionsOn,
            captionLanguage = o.str("captionLanguage")?.takeIf { it.isNotBlank() },
            preferDescribedAudio = o.bool("preferDescribedAudio") ?: d.preferDescribedAudio,
        )
    }

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun JsonObject.float(key: String): Float? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toFloat()

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? = enumValues<E>().firstOrNull { it.name == name }

    private fun strings(l: List<String>) = kotlinx.serialization.json.buildJsonArray { l.forEach { add(JsonPrimitive(it)) } }
}
