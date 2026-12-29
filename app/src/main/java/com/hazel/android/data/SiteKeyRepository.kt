/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hazel.android.gallery.KeyField
import com.hazel.android.gallery.KeySite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** The key or password saved for one [site]. */
data class SiteKey(
    val site: KeySite,
    val values: Map<KeyField, String>,
    val enabled: Boolean = true,
    /** The site turned it away the last time it was sent. */
    val refused: Boolean = false
)

/** Saved site keys, kept in the app's private storage and handed only to gallery-dl for their own site. */
object SiteKeyRepository {

    const val KEY_NAME = "site_keys"
    private val KEY = stringPreferencesKey(KEY_NAME)

    fun all(context: Context): Flow<List<SiteKey>> = context.dataStore.data.map { decode(it[KEY]) }

    /** The key a read of [url] is sent with, or null. */
    suspend fun activeFor(context: Context, url: String): SiteKey? {
        val site = KeySite.of(url) ?: return null
        return all(context).first().firstOrNull { it.site == site && it.enabled }
    }

    suspend fun save(context: Context, key: SiteKey) {
        edit(context) { keys -> keys.filter { it.site != key.site } + key }
        CookieRepository.forgetEngineSessions(context)
    }

    suspend fun delete(context: Context, site: KeySite) {
        edit(context) { keys -> keys.filter { it.site != site } }
        CookieRepository.forgetEngineSessions(context)
    }

    suspend fun setEnabled(context: Context, site: KeySite, enabled: Boolean) {
        edit(context) { keys -> keys.map { if (it.site == site) it.copy(enabled = enabled) else it } }
        CookieRepository.forgetEngineSessions(context)
    }

    /** Notes whether the site took [key]; nothing is written when that was already known. */
    suspend fun mark(context: Context, key: SiteKey, refused: Boolean) {
        if (key.refused == refused) return
        edit(context) { keys ->
            keys.map { if (it.site == key.site && it.values == key.values) it.copy(refused = refused) else it }
        }
    }

    private suspend fun edit(context: Context, change: (List<SiteKey>) -> List<SiteKey>) {
        context.dataStore.edit { prefs -> prefs[KEY] = encode(change(decode(prefs[KEY]))) }
    }

    internal fun encode(keys: List<SiteKey>): String = JSONArray().apply {
        keys.forEach { key ->
            put(JSONObject().apply {
                put("site", key.site.name)
                put("values", JSONObject().apply { key.values.forEach { (field, value) -> put(field.name, value) } })
                put("enabled", key.enabled)
                if (key.refused) put("refused", true)
            })
        }
    }.toString()

    /** Skips a site or a set of values this version does not know, as a newer backup may hold. */
    internal fun decode(raw: String?): List<SiteKey> = runCatching {
        val array = JSONArray(raw ?: return emptyList())
        (0 until array.length()).mapNotNull { index ->
            val json = array.optJSONObject(index) ?: return@mapNotNull null
            val site = KeySite.entries.firstOrNull { it.name == json.optString("site") } ?: return@mapNotNull null
            val stored = json.optJSONObject("values") ?: return@mapNotNull null
            val values = site.fields.associateWith { stored.optString(it.name) }
            if (!site.isComplete(values)) return@mapNotNull null
            SiteKey(site, values, json.optBoolean("enabled", true), json.optBoolean("refused", false))
        }
    }.getOrDefault(emptyList())
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
