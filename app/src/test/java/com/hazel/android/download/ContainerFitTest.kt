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

import com.hazel.android.data.toPlan
import com.hazel.android.data.toQueued
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContainerFitTest {

    private val merge = "ERROR: Postprocessing: Error opening output files: Invalid argument"
    private val untouched = listOf("", "Default", "mp4", "mkv")
    private val picky = listOf("webm", "mov", "avi", "flv")
    private val dir: File = Files.createTempDirectory("fit").toFile()

    @AfterTest
    fun clean() { dir.deleteRecursively() }

    private fun audio(id: String, codec: String, language: String? = null, hls: Boolean = false) = MediaFormat(
        formatId = id, selector = id, label = id, language = language, ext = "m4a", vcodec = null, acodec = codec,
        height = 0, fps = 0, bitrateKbps = 0.0, fileSizeBytes = 1L, hasVideo = false, hasAudio = true, hls = hls
    )

    private val video = MediaFormat(
        formatId = "137", selector = "137", label = "1080p", ext = "mp4", vcodec = "avc1", acodec = null, height = 1080,
        fps = 30, bitrateKbps = 0.0, fileSizeBytes = 1L, hasVideo = true, hasAudio = false
    )

    private fun info(vararg audio: MediaFormat) = MediaInfo("u", "t", "", null, 10, listOf(video), audio.toList())

    private fun files(vararg names: String): List<File> = names.map { File(dir, it).apply { writeText("x") } }

    @Test
    fun `Default, MP4 and MKV keep the soundtrack they had and are never tried again`() {
        val info = info(audio("251", "opus"), audio("140", "mp4a.40.2"))
        for (container in untouched) {
            assertEquals("251", info.mergeAudioFor(null, container)?.formatId, container)
            assertFalse(ContainerFit.refused(container, merge, files("t.f137.mp4", "t.f251.webm")), container)
            assertFalse(ContainerFit.refused(container, "Could not write header", emptyList()), container)
        }
    }

    @Test
    fun `a container takes the best soundtrack it can hold`() {
        val opusFirst = info(audio("251", "opus"), audio("140", "mp4a.40.2"))
        val aacFirst = info(audio("140", "mp4a.40.2"), audio("251", "opus"))
        for (container in listOf("mov", "avi", "flv")) {
            assertEquals("140", opusFirst.mergeAudioFor(null, container)?.formatId, container)
            assertEquals("140", aacFirst.mergeAudioFor(null, container)?.formatId, container)
        }
        assertEquals("251", aacFirst.mergeAudioFor(null, "WEBM")?.formatId)
        // Nothing fits, or the codec is one it is not known to refuse: the best stays.
        assertEquals("251", info(audio("251", "opus")).mergeAudioFor(null, "avi")?.formatId)
        assertEquals("ac3", info(audio("ac3", "ac-3"), audio("140", "mp4a.40.2")).mergeAudioFor(null, "avi")?.formatId)
    }

    @Test
    fun `the soundtrack language is never given up for the container`() {
        val dubbed = info(audio("251-en", "opus", "en"), audio("140-de", "mp4a.40.2", "de"), audio("251-de", "opus", "de"))
        assertEquals("251-en", dubbed.mergeAudioFor("en", "mov")?.formatId)
        assertEquals("251-en", dubbed.mergeAudioFor(null, "mov")?.formatId)
        assertEquals("140-de", dubbed.mergeAudioFor("de", "mov")?.formatId)
    }

    @Test
    fun `the queue keeps the soundtrack picked for the container`() {
        val info = info(audio("251", "opus"), audio("140", "mp4a.40.2"))
        val queued = DownloadPlan(info, video, "t", "", null).toQueued(DownloadOptions(videoContainer = "mov"), "")
        assertEquals("140", queued.mergeAudioSelector)
        assertEquals("140", queued.toPlan().info.mergeAudioFor(null, "mov")?.selector)
    }

    @Test
    fun `a refused merge is told from other failures`() {
        for (container in picky) {
            val left = files("My.f1.video.f137.mp4", "My.f1.video.f251.webm", "My.f1.video.temp.$container")
            assertTrue(ContainerFit.refused(container, merge, left), container)
            assertEquals(1, left.count { ContainerFit.isHalfMade(container, it.name) })
        }
        val both = files("t.f137.mp4", "t.f251.webm")
        assertFalse(ContainerFit.refused("mov", "ERROR: HTTP Error 403: Forbidden", both))
        assertFalse(ContainerFit.refused("mov", null, both))
        // Failed after the merge, or before both streams were in.
        assertFalse(ContainerFit.refused("mov", merge, files("t.mov")))
        assertFalse(ContainerFit.refused("mov", merge, files("t.f137.mp4", "t.f251.webm.part")))
        assertFalse(ContainerFit.isHalfMade("mov", "t.mov"))
    }
}
