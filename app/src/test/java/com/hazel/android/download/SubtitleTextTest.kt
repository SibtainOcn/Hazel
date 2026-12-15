package com.hazel.android.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubtitleTextTest {

    @Test
    fun `plain WebVTT becomes SRT with only simple styling kept`() {
        val vtt = "﻿WEBVTT\n\nSTYLE\n::cue { color: red }\n\n" +
            "00:01.000 --> 00:00:02.500 align:start\n<v Sam><i>Hello</i> &amp; <c.yellow>bye</c>\n\n" +
            "00:00:03.000 --> 00:00:04.000\nAgain\n"
        assertEquals(
            "1\n00:00:01,000 --> 00:00:02,500\n<i>Hello</i> & bye\n\n2\n00:00:03,000 --> 00:00:04,000\nAgain\n\n",
            SubtitleText.vttToSrt(vtt)
        )
    }

    @Test
    fun `rolling auto captions show each line once`() {
        val vtt = "WEBVTT\n\n" +
            "00:00:01.000 --> 00:00:03.000\n \nhello<00:00:01.500><c> world</c>\n\n" +
            "00:00:03.000 --> 00:00:03.010\nhello world\n \n\n" +
            "00:00:03.010 --> 00:00:05.000\nhello world\nhow<00:00:03.500><c> are</c><00:00:04.000><c> you</c>\n\n" +
            "00:00:05.000 --> 00:00:05.010\nhow are you\n \n"
        assertEquals(
            "1\n00:00:01,000 --> 00:00:03,000\nhello world\n\n2\n00:00:03,010 --> 00:00:05,000\nhow are you\n\n",
            SubtitleText.vttToSrt(vtt)
        )
    }

    @Test
    fun `ASS events are clipped and shifted, everything else kept`() {
        val ass = "[Script Info]\nTitle: x\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,before\n" +
            "Dialogue: 0,0:00:09.50,0:00:12.25,Default,,0,0,0,,inside, with comma\n" +
            "Dialogue: 0,0:00:30.00,0:00:31.00,Default,,0,0,0,,after"
        assertEquals(
            "[Script Info]\nTitle: x\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
                "Dialogue: 0,0:00:00.00,0:00:02.25,Default,,0,0,0,,inside, with comma",
            SubtitleText.cutAss(ass, 10.0, 20.0)
        )
    }

    @Test
    fun `emoji go, music notes and Hindi joiners stay`() {
        assertEquals("Party  time ♪", SubtitleText.withoutEmoji("Party 🎉 time ♪"))
        assertEquals("ok ❤", SubtitleText.withoutEmoji("ok ❤\uFE0F"))
        assertEquals("क्\u200Dष", SubtitleText.withoutEmoji("क्\u200Dष"))
    }

    @Test
    fun `a track with no line to show is noticed`() {
        assertFalse(SubtitleText.hasCues("", ass = false))
        assertTrue(SubtitleText.hasCues("1\n00:00:01,000 --> 00:00:02,000\nhi\n", ass = false))
        assertFalse(SubtitleText.hasCues("[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n", ass = true))
        assertTrue(SubtitleText.hasCues("Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,hi, there", ass = true))
    }
}
