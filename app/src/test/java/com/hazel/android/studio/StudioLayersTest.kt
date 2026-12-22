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

package com.hazel.android.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class StudioLayersTest {

    private fun s(seconds: Double) = (seconds * 1_000_000).toLong()
    private fun clip(id: Long, seconds: Double) = StudioClip(id, id.toInt(), s(seconds))

    /** Three clips of 10 seconds, and songs of 4 seconds at 2 and 12. */
    private val project = StudioProject(listOf(StudioRow(listOf(clip(1, 10.0), clip(2, 10.0), clip(3, 10.0)))))
        .addLayer(clip(10, 4.0), s(2.0)).addLayer(clip(11, 4.0), s(12.0))

    private fun StudioProject.told() = lanes.map { row -> row.clips.map { "${it.id}@${it.startUs / 1e6}+${it.lengthUs / 1e6}" } }

    @Test
    fun `a clip joins a row with room and never covers another`() {
        assertEquals(listOf(listOf("10@2.0+4.0", "11@12.0+4.0")), project.told())
        assertEquals(listOf(listOf("10@2.0+4.0", "11@12.0+4.0"), listOf("12@3.0+4.0")), project.addLayer(clip(12, 4.0), s(3.0)).told())
        // Dragged onto a taken spot it gets a row just below, onto a free one it joins.
        assertEquals(listOf(listOf("11@12.0+4.0"), listOf("10@11.0+4.0")), project.moveLayer(10, 0, s(11.0))!!.told())
        assertEquals(listOf(listOf("11@12.0+4.0", "10@20.0+4.0")), project.moveLayer(10, 0, s(20.0))!!.told())
        // Its row is gone once nothing is left in it.
        assertEquals(1, project.moveLayer(10, 1, 0)!!.moveLayer(10, 0, 0)!!.lanes.size)
    }

    @Test
    fun `nothing goes on after the main row`() {
        assertEquals(listOf("12@28.0+2.0"), project.addLayer(clip(12, 9.0), s(28.0)).told()[0].takeLast(1))
        assertEquals(listOf("12@21.0+9.0"), project.addLayer(clip(12, 9.0), s(30.0)).told()[0].takeLast(1))
        assertEquals(listOf(listOf("10@2.0+4.0", "11@26.0+4.0")), project.moveLayer(11, 0, s(99.0))!!.told())
    }

    @Test
    fun `layers stay with the clip they start over`() {
        val moved = project.withMain(project.main.move(1, 0))
        assertEquals(listOf(listOf("11@2.0+4.0"), listOf("10@12.0+4.0")).map { it.toSet() }.flatten().toSet(), moved.told().flatten().toSet())
        // Two seconds cut from the start of the first clip.
        assertEquals(listOf(listOf("10@0.0+4.0", "11@10.0+4.0")), project.trim(1, start = true, s(2.0))!!.told())
        assertEquals(listOf(listOf("10@2.0+4.0", "11@12.0+4.0")), project.withMain(project.main.split(s(1.0), 20)!!).told())
        // Its clip deleted, the song at 2 keeps its time and the later one moves up; there is room for both only in two rows.
        assertEquals(setOf("10@2.0+4.0", "11@2.0+4.0"), project.delete(1)!!.told().flatten().toSet())
    }

    @Test
    fun `an end stops at its neighbour, the file and the main row`() {
        val near = project.moveLayer(11, 0, s(8.0))!!
        val long = near.replace(10, 30, s(60.0))!!
        assertEquals(s(6.0), long.reachOf(10, start = false)!!.last)
        assertEquals(s(4.0), near.reachOf(10, start = false)!!.last)
        val cut = project.trim(11, start = true, s(1.0))!!
        assertEquals(s(13.0), cut.clip(11)!!.startUs)
        assertEquals(0L, cut.reachOf(11, start = true)!!.first)
    }

    @Test
    fun `a song goes to an audio row and back`() {
        val down = project.toLane(2)!!
        assertEquals(listOf(1L, 3L), down.main.clips.map { it.id })
        assertEquals(s(10.0), down.clip(2)!!.startUs)
        val back = down.toMain(2, 1)!!
        assertEquals(project.main, back.main)
        assertNull(StudioProject(listOf(StudioRow(listOf(clip(1, 5.0))))).toLane(1))
    }

    @Test
    fun `layers are added at their time and loudness`() {
        val out = ByteArrayOutputStream()
        fun sound(vararg v: Float) = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { v.forEach(::putFloat) }.array()
        val layer = StudioMixer.Layer(1, 3, 0.5f, { ByteArrayInputStream(sound(0.4f, 0.4f, 0.4f, 0.4f)) }, {})
        StudioMixer(out, 2, listOf(layer)).use { mixer ->
            mixer.gain = 2f
            // In pieces that end inside a sample, as pipes give them.
            val all = sound(0.1f, 0.1f, 0.1f, 0.1f, 0.6f, 0.1f, 0.1f, 0.1f)
            mixer.write(all, 0, 5)
            mixer.write(all, 5, all.size - 5)
        }
        val heard = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { b -> List(b.remaining()) { b.get() } }
        listOf(0.2f, 0.2f, 0.4f, 0.4f, 1f, 0.4f, 0.2f, 0.2f).zip(heard).forEach { (want, got) -> assertEquals(want, got, 0.0001f) }
        assertEquals(8, heard.size)
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
