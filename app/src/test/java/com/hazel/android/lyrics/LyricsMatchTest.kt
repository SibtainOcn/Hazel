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

package com.hazel.android.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsMatchTest {

    @Test
    fun `titles split into artist and track`() {
        assertEquals("Coldplay" to "Yellow", LyricsMatch.parseTitle("Coldplay - Yellow (Official Video)", "ColdplayVEVO"))
        assertEquals("Adele" to "Hello", LyricsMatch.parseTitle("Hello - Adele", "Adele"))
        assertEquals("Some Label" to "Track - Live at Wembley", LyricsMatch.parseTitle("Track - Live at Wembley", "Some Label - Topic"))
        assertEquals("TWICE" to "FANCY", LyricsMatch.parseTitle("TWICE \"FANCY\" M/V", "JYP Entertainment"))
        assertEquals("Daft Punk" to "Get Lucky", LyricsMatch.parseTitle("Daft Punk - Get Lucky (feat. Pharrell Williams)", "x"))
        assertEquals("Simon & Garfunkel" to "Mrs. Robinson", LyricsMatch.parseTitle("Simon & Garfunkel - Mrs. Robinson | Lyrics", "y"))
    }

    @Test
    fun `real track metadata wins over the title`() {
        val q = LyricsMatch.query("Whatever upload", "Uploader", track = "Song - Acoustic", artist = "Band, Guest", durationSeconds = 200)
        assertEquals("Song - Acoustic", q.track)
        assertEquals("Band", q.artist)
    }

    @Test
    fun `ranking drops far lengths and puts the same title first`() {
        val q = LyricsQuery("Yellow", "Coldplay", durationSeconds = 266)
        val remix = Lyrics(LyricsProvider.LRCLIB, "1", "Yellow Remix", durationSeconds = 266)
        val far = Lyrics(LyricsProvider.LRCLIB, "2", "Yellow", durationSeconds = 400)
        val same = Lyrics(LyricsProvider.LRCLIB, "3", "Yellow", durationSeconds = 269)
        assertEquals(listOf("3", "1"), LyricsMatch.rank(q, listOf(remix, far, same), LyricsLevel.LINE).map { it.id })
    }

    @Test
    fun `a result with no length must name the very track`() {
        val q = LyricsQuery("Love", "Someone", durationSeconds = 200)
        val longer = Lyrics(LyricsProvider.GENIUS, "1", "Lovely", "Other")
        val same = Lyrics(LyricsProvider.GENIUS, "2", "Love (feat. Guest)", "Someone")
        val timed = Lyrics(LyricsProvider.LRCLIB, "3", "Love Song", durationSeconds = 201)
        assertEquals(listOf("3", "2"), LyricsMatch.rank(q, listOf(longer, same, timed), LyricsLevel.LINE).map { it.id })
    }

    @Test
    fun `covers, other songs and other artists are dropped, spelling is forgiven`() {
        val q = LyricsQuery("晴天", "周杰伦", durationSeconds = 269, artistSure = true)
        val cover = Lyrics(LyricsProvider.NETEASE, "1", "晴天 (原唱 周杰伦)", "RyaVocal", durationSeconds = 270)
        val other = Lyrics(LyricsProvider.NETEASE, "2", "七里香", "周杰伦", durationSeconds = 270)
        val someone = Lyrics(LyricsProvider.NETEASE, "3", "晴天", "舟子", durationSeconds = 268)
        val right = Lyrics(LyricsProvider.NETEASE, "4", "晴天", "周杰伦", durationSeconds = 269)
        assertEquals(listOf("4"), LyricsMatch.rank(q, listOf(cover, other, someone, right), LyricsLevel.LINE).map { it.id })
        val label = LyricsMatch.query("Teri Meri Kahaani | Full Song", "T-Series", durationSeconds = 331)
        assertEquals(false, label.artistSure)
        val spelled = Lyrics(LyricsProvider.LRCLIB, "5", "Teri Meri Kahani", "Arijit Singh", durationSeconds = 330)
        assertEquals(listOf("5"), LyricsMatch.rank(label, listOf(spelled), LyricsLevel.LINE).map { it.id })
    }

    @Test
    fun `order parsing keeps switches, adds new providers and never all off`() {
        val order = LyricsProvider.parseOrder("lrclib,-kugou,unknown,qqmusic")
        assertEquals(LyricsProvider.LRCLIB, order[0].provider)
        assertEquals(false, order[1].enabled)
        assertEquals(LyricsProvider.entries.size, order.size)
        // Providers it didn't list come as they are by default.
        assertEquals(LyricsProvider.entries.filter { it != LyricsProvider.LRCLIB && it != LyricsProvider.KUGOU }.map { it.onByDefault },
            order.drop(2).map { it.enabled })
        val fresh = LyricsProvider.parseOrder(null)
        assertEquals(listOf(LyricsProvider.LRCRED, LyricsProvider.LRCLIB, LyricsProvider.KUGOU, LyricsProvider.GENIUS),
            fresh.filter { it.enabled }.map { it.provider })
        val allOff = LyricsProvider.parseOrder(LyricsProvider.entries.joinToString(",") { "-" + it.key })
        assertEquals(LyricsProvider.entries.filter { it.onByDefault }, allOff.filter { it.enabled }.map { it.provider })
        assertEquals(order, LyricsProvider.parseOrder(LyricsProvider.orderString(order)))
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
