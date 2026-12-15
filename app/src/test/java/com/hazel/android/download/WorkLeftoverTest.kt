package com.hazel.android.download

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkLeftoverTest {

    @Test
    fun `yt-dlp working files and the trim and burn markers are leftovers`() {
        listOf(
            "clip.mp4.part", "clip.f137.mp4.part-Frag12", "clip.mp4.ytdl", "clip.mp4.temp", LocalTrim.DONE_MARKER,
            BurnSubs.DONE_MARKER
        ).forEach { assertTrue(isWorkLeftover(it), it) }
    }

    @Test
    fun `a finished file whose title starts with a dot is kept`() {
        listOf("...And Justice for All.mp4", ".clip.webm", "clip.mp4", "clip.en.vtt", "Part 2.mp4")
            .forEach { assertFalse(isWorkLeftover(it), it) }
    }

    @Test
    fun `only a link's own working folder may be thrown away`() {
        assertTrue(isDownloadWorkDir(java.io.File("/w/Hazel", workDirName("https://a.example/v"))))
        listOf("Hazel", "gallery-1b2c", "Kept", "dl_", "dl_12").forEach {
            assertFalse(isDownloadWorkDir(java.io.File("/w", it)), it)
        }
    }
}
