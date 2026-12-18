package com.hazel.android.lyrics

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hazel.android.data.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Media settings > Lyrics. Off by default. */
data class LyricsSettings(
    val enabled: Boolean = false,
    val embed: Boolean = true,
    val saveLrc: Boolean = false,
    val level: LyricsLevel = LyricsLevel.LINE,
    val order: List<LyricsProvider.Entry> = LyricsProvider.parseOrder(null)
) {
    val activeOrder: List<LyricsProvider> get() = order.filter { it.enabled }.map { it.provider }
}

/** Kept with the other settings, so backups carry it. */
object LyricsSettingsStore {
    private val ENABLED = booleanPreferencesKey("lyrics_enabled")
    private val EMBED = booleanPreferencesKey("lyrics_embed")
    private val SAVE_LRC = booleanPreferencesKey("lyrics_save_lrc")
    private val LEVEL = stringPreferencesKey("lyrics_level")
    private val ORDER = stringPreferencesKey("lyrics_providers")

    private fun Preferences.settings(): LyricsSettings {
        val d = LyricsSettings()
        return LyricsSettings(
            enabled = this[ENABLED] ?: d.enabled,
            embed = this[EMBED] ?: d.embed,
            saveLrc = this[SAVE_LRC] ?: d.saveLrc,
            level = LyricsLevel.of(this[LEVEL]) ?: d.level,
            order = LyricsProvider.parseOrder(this[ORDER])
        )
    }

    fun flow(context: Context): Flow<LyricsSettings> =
        context.dataStore.data.map { it.settings() }.distinctUntilChanged()

    suspend fun current(context: Context): LyricsSettings = context.dataStore.data.first().settings()

    suspend fun update(context: Context, change: (LyricsSettings) -> LyricsSettings) {
        context.dataStore.edit { prefs ->
            val next = change(prefs.settings())
            prefs[ENABLED] = next.enabled
            prefs[EMBED] = next.embed
            prefs[SAVE_LRC] = next.saveLrc
            prefs[LEVEL] = next.level.key
            prefs[ORDER] = LyricsProvider.orderString(next.order)
        }
    }
}
