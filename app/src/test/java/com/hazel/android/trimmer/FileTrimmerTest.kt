package com.hazel.android.trimmer

import com.hazel.android.download.LocalTrim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileTrimmerTest {

    @Test
    fun `export command reports progress on stdout before the input`() {
        val streams = LocalTrim.parseStreams("  Stream #0:0(und): Video: h264\n  Stream #0:1(und): Audio: aac")
        val command = FileTrimmer.exportCommand(LocalTrim.trimCommand("ffmpeg", "in.mp4", "out.mp4", streams, 5.0, 12.5))
        assertEquals(listOf("ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-progress", "pipe:1", "-nostats"), command.take(8))
        assertEquals(listOf("-ss", "5.000", "-t", "7.500", "-i", "in.mp4"), command.subList(8, 14))
        assertEquals("out.mp4", command.last())
    }

    @Test
    fun `progress lines and output name`() {
        assertEquals(3.5, FileTrimmer.progressSeconds("out_time_us=3500000")!!, 1e-9)
        assertEquals(3.5, FileTrimmer.progressSeconds("out_time_ms=3500000")!!, 1e-9)
        assertNull(FileTrimmer.progressSeconds("out_time=00:00:03.500000"))
        assertNull(FileTrimmer.progressSeconds("progress=continue"))
        assertEquals("my clip (trim).mp4", FileTrimmer.outputName("my clip.mp4", "mp4"))
        assertEquals("a_b (trim).m4a", FileTrimmer.outputName("a/b.m4a", "m4a"))
    }
}
