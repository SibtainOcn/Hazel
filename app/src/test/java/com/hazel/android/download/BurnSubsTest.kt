package com.hazel.android.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BurnSubsTest {

    private val streams = LocalTrim.parseStreams(
        """
          Stream #0:0[0x1](und): Video: h264 (High), yuv420p, 1920x1080
          Stream #0:1[0x2](eng): Audio: aac (LC), 44100 Hz, stereo
          Stream #0:2[0x3](eng): Subtitle: mov_text
          Stream #0:3[0x4](und): Data: bin_data (text / 0x74786574)
          Stream #0:4[0x0]: Video: mjpeg (Baseline), yuvj420p, 1280x720 (attached pic)
        """.trimIndent()
    )

    @Test
    fun `the main video goes through the filter, audio and cover are copied`() {
        val command = BurnSubs.burnCommand("ffmpeg", "/w/clip.mp4", "/w/hazel.burn.mp4", "hazel.burn.sub.srt", streams)
        val text = command.joinToString(" ")
        assertTrue("-map 0:0 -map 0:1 -map 0:4 " in text, text)
        assertFalse("0:2" in text || "0:3" in text, text)
        assertTrue("-filter:v:0 subtitles=hazel.burn.sub.srt,format=yuv420p" in text, text)
        assertTrue("-c:v:0 libx264" in text, text)
        assertTrue("-disposition:v:1 attached_pic" in text, text)
        assertTrue("-progress pipe:1" in text, text)
        assertTrue("-movflags +faststart" in text, text)
        assertEquals("/w/hazel.burn.mp4", command.last())
    }

    @Test
    fun `a webm stays VP9`() {
        val text = BurnSubs.burnCommand("ffmpeg", "/w/clip.webm", "/w/hazel.burn.webm", "s.ass", streams.take(2)).joinToString(" ")
        assertTrue("-c:v:0 libvpx-vp9" in text, text)
        assertFalse("faststart" in text, text)
    }

    @Test
    fun `an mkv keeps its attachments and attaches its cover again`() {
        val mkv = LocalTrim.parseStreams(
            "  Stream #0:0: Video: h264, yuv420p, 640x360\n  Stream #0:1: Audio: aac\n  Stream #0:2: Attachment: ttf\n" +
                "  Stream #0:3: Video: mjpeg, yuvj420p, 320x180 (attached pic)"
        )
        val kept = BurnSubs.burnCommand("ffmpeg", "/w/a.mkv", "/w/hazel.burn.mkv", "s.srt", mkv, "hazel.burn.cover.jpg").joinToString(" ")
        assertTrue("-map 0:0 -map 0:1 -map 0:2 " in kept, kept)
        assertFalse("0:3" in kept || "attached_pic" in kept, kept)
        assertTrue("-attach hazel.burn.cover.jpg -metadata:s:t:1 mimetype=image/jpeg -metadata:s:t:1 filename=cover.jpg" in kept, kept)
        val mp4 = BurnSubs.burnCommand("ffmpeg", "/w/a.mp4", "/w/hazel.burn.mp4", "s.srt", mkv).joinToString(" ")
        assertFalse("0:2" in mp4 || "-attach" in mp4, mp4)
        assertTrue("-map 0:3" in mp4 && "-disposition:v:1 attached_pic" in mp4, mp4)
    }

    @Test
    fun `the duration is read from the listing`() {
        assertEquals(3723.5, BurnSubs.duration("  Duration: 01:02:03.50, start: 0.000000, bitrate: 1 kb/s"))
        assertEquals(0.0, BurnSubs.duration("  Duration: N/A"))
    }
}
