package com.hazel.android.lyrics

import org.json.JSONObject

/** [LyricsPick] as the queue and backups store it. */
object LyricsPicks {
    fun encode(pick: LyricsPick): JSONObject = JSONObject()
        .put("mode", pick.mode.name)
        .put("provider", pick.provider)
        .put("id", pick.id)
        .put("offsetMs", pick.offsetMs)
        .put("embed", pick.embed)
        .put("saveLrc", pick.saveLrc)

    fun decode(json: JSONObject?): LyricsPick? {
        if (json == null) return null
        val mode = LyricsPick.Mode.entries.firstOrNull { it.name == json.optString("mode") } ?: return null
        return LyricsPick(
            mode = mode,
            provider = json.optString("provider"),
            id = json.optString("id"),
            offsetMs = json.optLong("offsetMs").coerceIn(-LyricsPick.MAX_OFFSET_MS, LyricsPick.MAX_OFFSET_MS),
            embed = json.optBoolean("embed", true),
            saveLrc = json.optBoolean("saveLrc", false)
        )
    }
}
