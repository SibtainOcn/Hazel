package com.hazel.android.lyrics

import android.content.Context
import kotlinx.coroutines.flow.Flow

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

object LyricsSettingsStore {
    fun flow(context: Context): Flow<LyricsSettings> = TODO("core")

    suspend fun current(context: Context): LyricsSettings = TODO("core")

    suspend fun update(context: Context, change: (LyricsSettings) -> LyricsSettings): Unit = TODO("core")
}
