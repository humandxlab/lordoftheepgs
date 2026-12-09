package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId

/** Helpers for restoring a backup onto fresh source ids. Channel ids look like "sourceId:key". */
object BackupRemap {
    /** Key in [Backup.settings] that holds the app settings JSON. */
    const val APP_SETTINGS_KEY = "appSettings"

    /** Replaces the source-id prefix of [channelId] using [idMap] (old id to new id). Unknown prefixes are kept. */
    fun channelId(channelId: String, idMap: Map<String, String>): String {
        val i = channelId.indexOf(':')
        if (i <= 0) return channelId
        val mapped = idMap[channelId.substring(0, i)] ?: return channelId
        return mapped + channelId.substring(i)
    }

    private fun selector(s: Selector, idMap: Map<String, String>): Selector =
        when (s) {
            is Selector.Id -> Selector.Id(ChannelId(channelId(s.id.value, idMap)))
            is Selector.AnyOf -> Selector.AnyOf(s.ids.map { ChannelId(channelId(it.value, idMap)) }.toSet())
            else -> s
        }

    fun rule(rule: Rule, idMap: Map<String, String>): Rule = when (rule) {
        is Rule.Rename -> rule.copy(selector = selector(rule.selector, idMap))
        is Rule.MoveToGroup -> rule.copy(selector = selector(rule.selector, idMap))
        is Rule.CrossList -> rule.copy(selector = selector(rule.selector, idMap))
        is Rule.Hide -> rule.copy(selector = selector(rule.selector, idMap))
        is Rule.ChannelOrder -> Rule.ChannelOrder(rule.ids.map { ChannelId(channelId(it.value, idMap)) })
        else -> rule
    }
}
