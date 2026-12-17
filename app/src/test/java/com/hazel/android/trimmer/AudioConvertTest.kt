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

package com.hazel.android.trimmer

import com.hazel.android.trimmer.AudioConvert.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioConvertTest {

    private fun source(line: String) = AudioConvert.source(
        FileTrimmer.Prepared(java.io.File("w"), java.io.File("w/s"), "s", "mp4", 3.0, emptyList(), emptyMap(), line)
    )!!

    private val aac = source("Stream #0:1[0x2](und): Audio: aac (LC) (mp4a / 0x6134706D), 44100 Hz, stereo, fltp, 128 kb/s (default)")
    private val ac3 = source("Stream #0:1: Audio: ac3, 48000 Hz, 5.1(side), fltp, 448 kb/s")
    private val flac24 = source("Stream #0:0: Audio: flac, 48000 Hz, stereo, s32 (24 bit)")

    // Hazel by SibtainOcn · https://github.com/SibtainOcn/Hazel

    @Test
    fun sameCodecIsCopied() {
        assertTrue(AudioConvert.plan(Target.AAC, aac).copy)
        assertEquals("m4a", AudioConvert.plan(Target.ORIGINAL, aac).extension)
        assertEquals("mka", AudioConvert.plan(Target.ORIGINAL, ac3).extension)
        assertFalse(AudioConvert.plan(Target.MP3, aac).copy)
    }

    @Test
    fun encodesKeepDepthAndDownmixWhereNeeded() {
        assertEquals(listOf("-c:a", "pcm_s24le"), AudioConvert.plan(Target.WAV, flac24).codecArgs)
        assertTrue(AudioConvert.plan(Target.MP3, ac3).codecArgs.containsAll(listOf("-ac", "2")))
        assertFalse("-ac" in AudioConvert.plan(Target.AAC, ac3).codecArgs)
    }

    @Test
    fun linkReplacesTheSourceComment() {
        val args = AudioConvert.metadataArgs(FileTrimmer.Details(title = "T", link = "https://l"), "mp3")
        assertTrue(args.containsAll(listOf("-metadata", "comment=https://l", "purl=https://l")))
        val ogg = AudioConvert.metadataArgs(FileTrimmer.Details(title = "T"), "opus")
        assertTrue(ogg.containsAll(listOf("-metadata:s:a:0", "title=T", "comment=")))
    }
}
