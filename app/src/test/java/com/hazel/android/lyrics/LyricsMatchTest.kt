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
    fun `order parsing keeps switches, adds new providers and never all off`() {
        val order = LyricsProvider.parseOrder("lrclib,-kugou,unknown")
        assertEquals(LyricsProvider.LRCLIB, order[0].provider)
        assertEquals(false, order[1].enabled)
        assertEquals(LyricsProvider.entries.size, order.size)
        val allOff = LyricsProvider.parseOrder(LyricsProvider.entries.joinToString(",") { "-" + it.key })
        assertEquals(true, allOff.all { it.enabled })
        assertEquals(order, LyricsProvider.parseOrder(LyricsProvider.orderString(order)))
    }
}
