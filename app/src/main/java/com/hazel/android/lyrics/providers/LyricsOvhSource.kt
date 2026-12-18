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

package com.hazel.android.lyrics.providers

import com.hazel.android.lyrics.Lyrics
import com.hazel.android.lyrics.LyricsHttp
import com.hazel.android.lyrics.LyricsLevel
import com.hazel.android.lyrics.LyricsProvider
import com.hazel.android.lyrics.LyricsQuery

/** lyrics.ovh: plain lyrics by artist and title; its suggest search names the songs it may have. */
class LyricsOvhSource(http: LyricsHttp) : LyricsSource(http) {
    override val provider = LyricsProvider.LYRICS_OVH

    override fun search(text: String): List<Lyrics> {
        if (text.isBlank()) return emptyList()
        val res = json(http.get("$API/suggest/${LyricsHttp.path(text)}"))
        return res?.optJSONArray("data").objects().mapNotNull {
            val artist = it.optJSONObject("artist")?.str("name").orEmpty()
            val title = it.str("title")
            if (artist.isBlank() || title.isBlank()) null
            else result(id(artist, title), title, artist, it.optJSONObject("album")?.str("title"), it.optInt("duration"), hint = LyricsLevel.PLAIN)
        }.distinctBy { it.id }.take(10)
    }

    override fun candidates(q: LyricsQuery): List<Lyrics> =
        if (q.artist.isNotBlank()) listOf(result(id(q.artist, q.track), q.track, q.artist, durationSeconds = q.durationSeconds)) else super.candidates(q)

    override fun get(id: String): Lyrics? {
        val artist = id.substringBefore('\n')
        val title = id.substringAfter('\n', "")
        if (artist.isBlank() || title.isBlank()) return null
        return load(result(id, title, artist))
    }

    override fun load(result: Lyrics): Lyrics? {
        if (result.loaded) return result
        val artist = result.id.substringBefore('\n')
        val title = result.id.substringAfter('\n', "")
        if (artist.isBlank() || title.isBlank()) return null
        val text = clean(json(http.get("$API/v1/${LyricsHttp.path(artist)}/${LyricsHttp.path(title)}"))?.str("lyrics").orEmpty())
        return withText(result, emptyList(), text.ifBlank { return null })
    }

    companion object {
        private const val API = "https://api.lyrics.ovh"

        fun id(artist: String, title: String) = "$artist\n$title"

        /** Drops the "Paroles de la chanson ... par ..." line it puts first and its CRLFs. */
        fun clean(text: String): String {
            val lines = text.replace("\r\n", "\n").replace('\r', '\n').lines()
            val body = if (lines.firstOrNull()?.startsWith("Paroles de la chanson") == true) lines.drop(1) else lines
            return body.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
        }
    }
}
