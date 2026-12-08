package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.AppSettings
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
    }.toString()

    /** Returns null only when [json] is not a JSON object. */
    fun decode(json: String): AppSettings? {
        val o = try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return null
        val d = AppSettings()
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
            logoStyle = o.str("logoStyle")?.let { enumOrNull<LogoStyle>(it) } ?: d.logoStyle,
            startOnBoot = o.bool("startOnBoot") ?: d.startOnBoot,
            openOn = o.str("openOn")?.let { enumOrNull<OpenOn>(it) } ?: d.openOn,
            parentalLock = parental,
            lockedGroups = o.strings("lockedGroups")?.toSet() ?: d.lockedGroups,
            hideAdultContent = o.bool("hideAdultContent") ?: d.hideAdultContent,
            sleepTimerDefaultMinutes = o.int("sleepTimerDefaultMinutes")?.takeIf { it > 0 } ?: d.sleepTimerDefaultMinutes,
            externalPlayerPackage = o.str("externalPlayerPackage"),
            autoFrameRate = o.bool("autoFrameRate") ?: d.autoFrameRate,
            remoteMapping = mapping,
            updateCheck = o.bool("updateCheck") ?: d.updateCheck,
        )
    }

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? = enumValues<E>().firstOrNull { it.name == name }

    private fun strings(l: List<String>) = kotlinx.serialization.json.buildJsonArray { l.forEach { add(JsonPrimitive(it)) } }
}
