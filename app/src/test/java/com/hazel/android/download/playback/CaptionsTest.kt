package com.hazel.android.download.playback

import com.hazel.android.download.BurnLanguagePref
import com.hazel.android.download.TimedLine
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CaptionsTest {

    private fun file(ext: String) = """{"ext":"$ext","url":"https://x/$ext"}"""

    private val media = JSONObject(
        """{
          "subtitles": {"en": [${file("json3")}, ${file("vtt")}], "live_chat": [${file("json")}]},
          "automatic_captions": {
            "en-orig": [${file("srv3")}, ${file("vtt")}],
            "en": [${file("vtt")}],
            "de": [${file("vtt")}],
            "de-en": [${file("vtt")}]
          }
        }"""
    )

    @Test
    fun `yt-dlp's lists become uploaded, spoken and translated tracks, as vtt`() {
        val tracks = Captions.fromYtDlp(media)
        assertEquals(listOf("UPLOADED:en", "AUTO:en-orig"), tracks.take(2).map { it.id })
        assertEquals(setOf("TRANSLATED:en", "TRANSLATED:de"), tracks.drop(2).map { it.id }.toSet())
        assertEquals("https://x/vtt", tracks.first().url)
    }

    @Test
    fun `the original picks the uploaded track over the auto one sharing its name`() {
        val tracks = Captions.fromYtDlp(media)
        assertEquals("UPLOADED:en", Captions.choose(tracks, BurnLanguagePref.ORIGINAL)?.id)
        assertNull(Captions.choose(emptyList(), BurnLanguagePref.ORIGINAL))
    }

    @Test
    fun `the line at a moment is the one begun last and not yet ended`() {
        val lines = listOf(TimedLine(0, 1000, "a"), TimedLine(1000, 2000, "b"), TimedLine(1000, 1500, "c"), TimedLine(3000, 4000, "d"))
        assertEquals("a", Captions.at(lines, 500))
        assertEquals("b\nc", Captions.at(lines, 1200))
        assertEquals("b", Captions.at(lines, 1700))
        assertNull(Captions.at(lines, 2500))
        assertNull(Captions.at(emptyList(), 10))
    }
}
