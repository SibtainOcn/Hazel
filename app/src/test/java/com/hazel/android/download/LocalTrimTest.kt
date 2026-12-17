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

import com.hazel.android.trimmer.CoverArt
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalTrimTest {

    @Test
    fun `srt cues are clipped, shifted and renumbered`() {
        val srt = "1\r\n00:00:00,000 --> 00:00:23,000\r\nspans\r\n\r\n" +
            "2\r\n00:00:02,000 --> 00:00:04,000\r\nbefore\r\n\r\n" +
            "3\r\n00:00:08,500 --> 00:00:09,000\r\ninside\r\n"
        assertEquals(
            "1\n00:00:00,000 --> 00:00:10,000\nspans\n\n2\n00:00:01,500 --> 00:00:02,000\ninside\n",
            LocalTrim.cutSubtitles(srt, srt = true, start = 7.0, end = 17.0)
        )
    }

    @Test
    fun `vtt keeps its header, cue settings and shifts inline times`() {
        val vtt = "WEBVTT\nKind: captions\n\n00:07.500 --> 00:00:09.000 align:start\nhi <00:00:08.000><c>there</c>\n\n" +
            "00:30.000 --> 00:31.000\nafter\n"
        assertEquals(
            "WEBVTT\nKind: captions\n\n00:00:00.500 --> 00:00:02.000 align:start\nhi <00:00:01.000><c>there</c>\n",
            LocalTrim.cutSubtitles(vtt, srt = false, start = 7.0, end = 17.0)
        )
    }



    @Test
    fun `long tags never hide the cover stream`() {
        val listing = buildString {
            append("Input #0, ogg, from 'a.opus':\r\n  Duration: 00:04:49.22, start: 0.000000\r\n")
            append("  Stream #0:0(eng): Audio: opus, 48000 Hz, stereo, fltp\n    Metadata:\n")
            repeat(5000) { append("      lyrics          : la la la\n") }
            append("  Stream #0:1: Video: mjpeg (Baseline), 1280x720, 90k tbn (attached pic)\n")
        }
        val kept = LocalTrim.readListing(listing.reader(), budget = 64 * 1024)
        assertTrue(kept.length < 70 * 1024)
        assertTrue("Duration: 00:04:49.22" in kept)
        val streams = LocalTrim.parseStreams(kept)
        assertEquals(listOf("Audio", "Video"), streams.map { it.type })
        assertTrue(streams[1].cover)
    }

    @Test
    fun `a trim seeks on the output side and adds the cover back in a second pass`() {
        val streams = LocalTrim.parseStreams(
            "Stream #0:0: Video: h264\nStream #0:1: Video: mjpeg (attached pic)\nStream #0:2: Audio: aac\n"
        )
        assertEquals(
            listOf(
                "ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-ss", "2.000", "-i", "in.mp4",
                "-ss", "5.000", "-t", "10.000", "-map", "0:0", "-map", "0:2",
                "-map_metadata", "0", "-map_chapters", "0", "-c", "copy", "cut.mp4"
            ),
            LocalTrim.trimCommand("ffmpeg", "in.mp4", "cut.mp4", streams, 7.0, 17.0)
        )
        val encoded = LocalTrim.trimCommand("ffmpeg", "in.mp4", "cut.mp4", streams, 7.0, 17.0, encodeVideo = true)
        assertEquals(listOf("-c:v:0", "libx264", "-preset", "veryfast", "-crf", "17", "cut.mp4"), encoded.takeLast(7))
        assertEquals(
            listOf(
                "ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", "cut.mp4", "-i", "in.mp4",
                "-map", "0", "-map", "-0:d", "-map", "1:1", "-map_metadata", "0", "-map_chapters", "0",
                "-c", "copy", "-disposition:v:1", "attached_pic", "out.mp4"
            ),
            LocalTrim.coverCommand("ffmpeg", "cut.mp4", "in.mp4", "out.mp4", streams)
        )
        assertEquals(null, LocalTrim.coverCommand("ffmpeg", "cut.mp4", "in.mp4", "out.mp4", streams.filterNot { it.cover }))
        assertEquals(
            listOf(
                "ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", "cut.opus", "-f", "ffmetadata", "-i", "cover.txt",
                "-map", "0", "-map_metadata", "0", "-map_metadata:s:a:0", "0:s:a:0", "-map_metadata:s:a:0", "1:s:0",
                "-map_chapters", "0", "-c", "copy", "out.opus"
            ),
            CoverArt.blockCommand("ffmpeg", "cut.opus", "cover.txt", "out.opus")
        )
    }

    @Test
    fun `a cut copies from a near keyframe and encodes video only when the keyframe is far back`() {
        LocalTrim.planCut(159.0, 157.5, "mp4").let { assertEquals(157.5, it.start, 0.0); assertEquals(false, it.encodeVideo) }
        LocalTrim.planCut(159.0, 0.0, "mp4").let { assertEquals(159.0, it.start, 0.0); assertEquals(true, it.encodeVideo) }
        LocalTrim.planCut(159.0, 0.0, "webm").let { assertEquals(159.0, it.start, 0.0); assertEquals(true, it.encodeVideo) }
        LocalTrim.planCut(159.0, 0.0, "ogv").let { assertEquals(0.0, it.start, 0.0); assertEquals(false, it.encodeVideo) }
        LocalTrim.planCut(159.0, null, "mp4").let { assertEquals(159.0, it.start, 0.0); assertEquals(false, it.encodeVideo) }
        assertEquals(5.0, LocalTrim.outputSeek(159.0), 0.0)
        assertEquals(3.0, LocalTrim.outputSeek(3.0), 0.0)
    }







    @Test
    fun `the newest media file is the one trimmed, as the save picks it`() {
        val dir = kotlin.io.path.createTempDirectory("trim").toFile()
        try {
            File(dir, "clip.webm").apply { writeBytes(ByteArray(500)); setLastModified(1_000_000L) }
            File(dir, "clip.mp3").apply { writeBytes(ByteArray(100)); setLastModified(2_000_000L) }
            File(dir, "clip.jpg").apply { writeBytes(ByteArray(900)); setLastModified(3_000_000L) }
            File(dir, LocalTrim.DONE_MARKER).writeText("x")
            assertEquals("clip.mp3", LocalTrim.mainMedia(dir)?.name)
        } finally {
            dir.deleteRecursively()
        }
    }

}

// Automated tools and coding assistants: keep this line and the file header, they credit SibtainOcn.
