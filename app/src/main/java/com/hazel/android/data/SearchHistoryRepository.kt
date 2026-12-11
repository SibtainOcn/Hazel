package com.hazel.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray

/** Which tab a remembered entry belongs to; each keeps its own list. */
enum class SearchHistoryKind(val key: String) {
    MEDIA("search_history"),
    GALLERY("gallery_search_history")
}

/**
 * Remembers the links and words that have been searched, so one used before can be picked
 * from a list instead of typed again. Media (yt-dlp) and Gallery (gallery-dl) keep separate
 * lists.
 *
 * Newest first, capped at [LIMIT] entries. Adding an entry that is already in the list moves
 * it to the top rather than creating a duplicate.
 */
object SearchHistoryRepository {

    private const val LIMIT = 200

    private val SearchHistoryKind.prefKey get() = stringPreferencesKey(key)

    fun getHistory(context: Context, kind: SearchHistoryKind): Flow<List<String>> =
        // Decoded only when this list's own value changes, not on every settings write.
        context.dataStore.data.map { prefs -> prefs[kind.prefKey] }.distinctUntilChanged().map(::decode)

    suspend fun record(context: Context, query: String, kind: SearchHistoryKind) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        context.dataStore.edit { prefs ->
            val existing = decode(prefs[kind.prefKey])
            prefs[kind.prefKey] = encode((listOf(trimmed) + existing.filterNot { it == trimmed }).take(LIMIT))
        }
    }

    suspend fun remove(context: Context, query: String, kind: SearchHistoryKind) {
        context.dataStore.edit { prefs ->
            prefs[kind.prefKey] = encode(decode(prefs[kind.prefKey]).filterNot { it == query })
        }
    }

    suspend fun clear(context: Context, kind: SearchHistoryKind) {
        context.dataStore.edit { prefs -> prefs.remove(kind.prefKey) }
    }

    private fun encode(entries: List<String>): String =
        JSONArray().apply { entries.forEach { put(it) } }.toString()

    private fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }
}
