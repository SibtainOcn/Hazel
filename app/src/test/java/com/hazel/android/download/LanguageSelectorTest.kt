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

package com.hazel.android.download

import com.hazel.android.data.toQueued
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageSelectorTest {

    @Test
    fun `every audio alternative is tried in the language first`() {
        assertEquals("bv*[language~=?'^hi(-|$)']+ba[language~='^hi(-|$)']/bv*+ba/b", LanguageSelector.prefer("bv*+ba/b", "hi"))
        assertEquals(
            "bv*[height>0][language=?hi-IN]+ba[language=hi-IN]/bv*[language=?hi-IN]+ba[language=hi-IN]/" +
                "bv*[height>0][language~=?'^hi(-|$)']+ba[language~='^hi(-|$)']/bv*[language~=?'^hi(-|$)']+ba[language~='^hi(-|$)']/" +
                WORST_VIDEO.selector,
            LanguageSelector.prefer(WORST_VIDEO.selector, "hi-IN")
        )
        assertEquals(
            "ba[acodec^=opus][language~='^hi(-|$)']/ba[language~='^hi(-|$)']/ba[acodec^=opus]/ba/b",
            LanguageSelector.prefer(AudioCodec.OPUS.genericFormat().selector, "hi")
        )
        assertEquals("137+ba[language=hi-IN]/137+ba[language~='^hi(-|$)']/137+ba", LanguageSelector.prefer("137+ba", "hi-IN"))
    }

    @Test
    fun `no language, or something that is not one, changes nothing`() {
        listOf(null, "", " ", "hi]+x", "a/b").forEach { assertEquals("bv*+ba/b", LanguageSelector.prefer("bv*+ba/b", it)) }
    }

    @Test
    fun `the preferred language is matched to the tracks a link has`() {
        fun audio(language: String?) = MediaFormat(
            "a$language", "a$language", "", language, "m4a", null, "mp4a", 0, 0, 128.0, 0, hasVideo = false, hasAudio = true
        )
        val read = MediaInfo("u", "t", "", null, 1, emptyList(), listOf(audio("en"), audio("hi-IN")))
        assertEquals("hi-IN", read.languageFor(null, "hi"))
        assertEquals("en", read.languageFor("en", "hi"))
        assertEquals(null, read.languageFor(null, "fr"))
        assertEquals(null, read.languageFor(null, ""))
        // Not read yet: yt-dlp matches it.
        val unread = MediaInfo("u", "t", "", null, 1, listOf(MediaProbe.BEST_VIDEO), listOf(MediaProbe.BEST_AUDIO))
        assertEquals("hi", unread.languageFor(null, "hi"))
        val options = DownloadOptions(preferredAudioLanguage = "hi")
        assertEquals("hi", DownloadPlan(unread, MediaProbe.BEST_VIDEO, "t", "", null).toQueued(options, "").audioLanguage)
        assertEquals(null, DownloadPlan(read, MediaProbe.BEST_VIDEO, "t", "", null).toQueued(options, "").audioLanguage)
    }

    private fun sound(id: String, language: String?, kbps: Double, codec: String = "mp4a.40.2") = MediaFormat(
        id, id, "", language, "m4a", null, codec, 0, 0, kbps, 0, hasVideo = false, hasAudio = true
    )

    private fun picture(id: String, height: Int, codec: String, ownSound: String? = null) = MediaFormat(
        id, id, "", ownSound, "mp4", codec, ownSound?.let { "mp4a.40.2" }, height, 30, 0.0, 0,
        hasVideo = true, hasAudio = ownSound != null, width = height * 16 / 9
    )

    private val dubbed = MediaInfo(
        "u", "t", "", null, 1,
        listOf(picture("137", 1080, "avc1"), picture("18", 360, "avc1", "en"), picture("243", 360, "vp9"), picture("134", 360, "avc1")),
        listOf(
            sound("251-en", "en", 130.0, "opus"), sound("140-en", "en", 129.0), sound("139-en", "en", 48.0),
            sound("251-hi", "hi-IN", 128.0, "opus"), sound("140-hi", "hi-IN", 129.0), sound("139-hi", "hi-IN", 48.0)
        )
    )

    @Test
    fun `a video with sound of its own does not replace the language asked for`() {
        val h264 = VideoCodec.H264
        assertEquals("18", dubbed.autoPick(true, 360, videoCodec = h264)?.formatId)
        assertEquals("134", dubbed.autoPick(true, 360, "hi", videoCodec = h264)?.formatId)
        assertEquals("243", dubbed.autoPick(true, 360, "hi", videoCodec = VideoCodec.VP9)?.formatId)
        // Its own sound is the one asked for, or the link has no such language.
        assertEquals("18", dubbed.autoPick(true, 360, "en", videoCodec = h264)?.formatId)
        assertEquals("18", dubbed.autoPick(true, 360, "fr", videoCodec = h264)?.formatId)
    }

    @Test
    fun `a change of language keeps the quality and codec picked`() {
        fun moved(id: String, language: String?) =
            dubbed.inLanguage((dubbed.videoFormats + dubbed.audioFormats).first { it.formatId == id }, language).formatId
        assertEquals("139-hi", moved("139-en", "hi"))
        assertEquals("251-hi", moved("251-en", "hi-IN"))
        assertEquals("139-en", moved("139-hi", null))
        assertEquals("140-en", moved("140-en", "fr"))
        assertEquals("134", moved("18", "hi"))
        assertEquals("18", moved("18", null))
        assertEquals("137", moved("137", "hi"))
    }

    @Test
    fun `the preferred codec is kept in the chosen language, however the source writes it`() {
        assertEquals("140-hi", dubbed.bestAudioFor("hi", AudioCodec.AAC)?.formatId)
        assertEquals("251-hi", dubbed.mergeAudioFor("hi")?.formatId)
        // No such language: still the preferred codec.
        assertEquals("140-en", dubbed.bestAudioFor("fr", AudioCodec.AAC)?.formatId)
    }

    @Test
    fun `source default picked for a link not read yet is not replaced by the preference`() {
        val unread = MediaInfo("u", "t", "", null, 1, listOf(MediaProbe.BEST_VIDEO), listOf(MediaProbe.BEST_AUDIO))
        val options = DownloadOptions(preferredAudioLanguage = "hi")
        assertEquals(null, DownloadPlan(unread, MediaProbe.BEST_VIDEO, "t", "", "").toQueued(options, "").audioLanguage)
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
