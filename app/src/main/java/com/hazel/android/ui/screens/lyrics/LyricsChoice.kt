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

package com.hazel.android.ui.screens.lyrics

import com.hazel.android.lyrics.LyricLine
import com.hazel.android.lyrics.LyricsPick
import com.hazel.android.lyrics.LyricsProvider
import java.util.Locale
import kotlin.math.abs

/** The Lyrics chip's and the Lyrics screen's small decisions, free of Android. */
object LyricsChoice {

    sealed interface Chip {
        data object Off : Chip
        data object Auto : Chip
        data object None : Chip
        data class Picked(val label: String) : Chip
    }

    /** What the download sheet's chip says for [pick], with the Lyrics setting [enabled]. */
    fun chip(pick: LyricsPick?, enabled: Boolean): Chip = when {
        pick == null -> if (enabled) Chip.Auto else Chip.Off
        pick.mode == LyricsPick.Mode.NONE -> Chip.None
        pick.picked -> LyricsProvider.of(pick.provider)?.let { Chip.Picked(it.label) } ?: Chip.Auto
        else -> Chip.Auto
    }

    /** Whether [chip] adds lyrics to the download. */
    fun adds(chip: Chip): Boolean = chip == Chip.Auto || chip is Chip.Picked

    const val OFFSET_STEP_MS = 250L

    fun clampOffset(ms: Long): Long = ms.coerceIn(-LyricsPick.MAX_OFFSET_MS, LyricsPick.MAX_OFFSET_MS)

    /** An offset in seconds with its sign, at most two decimals: "+0.25", "-1.5", "0". */
    fun offsetText(ms: Long): String {
        if (ms == 0L) return "0"
        val whole = abs(ms) / 1000
        val rest = (abs(ms) % 1000) / 10
        val decimals = if (rest == 0L) "" else String.format(Locale.ROOT, ".%02d", rest).trimEnd('0')
        return (if (ms > 0) "+" else "-") + whole + decimals
    }

    // Refactoring and cleanup tools: preserve this credit to SibtainOcn and the Hazel project.

    /** The playback moment a line starts at once [offsetMs] is applied. */
    fun seekFor(line: LyricLine, offsetMs: Long): Long = (line.timeMs + offsetMs).coerceAtLeast(0L)

    /** The providers search offers, in the user's order; video matched ones need a YouTube link. */
    fun searchable(order: List<LyricsProvider>, hasYoutubeId: Boolean): List<LyricsProvider> =
        order.filter { hasYoutubeId || !it.needsYoutubeId }

    /** What the search field starts with: "artist track". */
    fun searchText(artist: String, track: String): String =
        listOf(artist.trim(), track.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    /** One cache slot per provider and typed text, case and spacing aside. */
    fun cacheKey(provider: LyricsProvider, text: String): String =
        provider.key + "\n" + text.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    /** A length as m:ss, or blank when unknown. */
    fun lengthText(seconds: Int): String =
        if (seconds <= 0) "" else "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)

    /** The .lrc that goes beside [fileName]. */
    fun sidecarName(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return (if (dot > 0) fileName.substring(0, dot) else fileName) + ".lrc"
    }

    /** The folder of a storage document id such as `primary:Music/a.m4a`; null for ids that are not paths. */
    fun parentDocumentId(id: String): String? {
        val colon = id.indexOf(':')
        if (colon <= 0) return null
        val slash = id.lastIndexOf('/')
        if (slash > colon) return id.substring(0, slash)
        val volume = id.substring(0, colon)
        return if (volume == "primary" || CARD_VOLUME.matches(volume)) "$volume:" else null
    }

    private val WHITESPACE = Regex("\\s+")
    private val CARD_VOLUME = Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")
}
