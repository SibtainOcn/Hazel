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
import org.junit.Test

/** Permanent: guards that the timeline's rows never change what is in front of what. */
class StudioKindsTest {

    private fun s(seconds: Int) = seconds * 1_000_000L
    private fun clip(id: Long, at: Int, seconds: Int, words: Boolean = false) =
        StudioClip(id, 1, s(60), toUs = s(seconds), startUs = s(at), words = if (words) StudioWords("a") else null)

    /** The frontmost first: a picture alone, then one that shares its row with words, words alone, and a picture. */
    private val mixed = StudioProject(
        listOf(
            StudioRow(listOf(clip(1, 0, 30))),
            StudioRow(listOf(clip(10, 0, 5)), RowKind.OVER),
            StudioRow(listOf(clip(11, 2, 4), clip(20, 8, 4, words = true), clip(12, 14, 3)), RowKind.OVER),
            StudioRow(listOf(clip(21, 0, 6, words = true)), RowKind.OVER),
            StudioRow(listOf(clip(13, 1, 20)), RowKind.OVER),
            StudioRow(listOf(clip(30, 0, 4)), RowKind.AUDIO)
        )
    )

    private fun StudioProject.ids(kind: LayerKind) = shown(kind).map { row -> row.clips.map { it.id } }
    private fun StudioProject.order() = overs.map { row -> row.clips.map { it.id } }

    @Test
    fun `each kind has its own rows, the frontmost last`() {
        assertEquals(listOf(listOf(13L), listOf(11L, 12L), listOf(10L)), mixed.ids(LayerKind.OVERLAY))
        assertEquals(listOf(listOf(21L), listOf(20L)), mixed.ids(LayerKind.TEXT))
        assertEquals(listOf(listOf(30L)), mixed.ids(LayerKind.AUDIO))
        assertEquals(listOf(13L to false, 11L to false, 12L to true, 10L to true), mixed.shown(LayerKind.OVERLAY).merged().map { it.clip.id to it.head })
        val covered = listOf(KindRow(2, listOf(clip(1, 2, 6))), KindRow(1, listOf(clip(2, 0, 5))), KindRow(0, listOf(clip(3, 5, 9))))
        assertEquals("two together cover a third", listOf(2L, 3L), covered.merged().map { it.clip.id })
    }

    @Test
    fun `a full row is passed, on the way up before it and on the way down after it`() {
        assertEquals(StudioDrop(1, joins = false, above = true), mixed.dropOf(10, 1, s(3)))
        assertEquals("past the row, not past the words behind it", listOf(listOf(11L, 20L, 12L), listOf(10L), listOf(21L), listOf(13L)), mixed.dropLayer(10, 1, s(3))!!.order())
        assertEquals(listOf(listOf(10L), listOf(13L), listOf(11L, 20L, 12L), listOf(21L)), mixed.dropLayer(13, 1, s(1))!!.order())
        assertEquals(listOf(listOf(11L, 20L, 12L), listOf(21L), listOf(13L), listOf(10L)), mixed.dropLayer(10, -1, 0)!!.order())
        assertEquals(listOf(listOf(13L), listOf(10L), listOf(11L, 20L, 12L), listOf(21L)), mixed.dropLayer(13, 3, s(1))!!.order())
        assertEquals("let go where it was", mixed, mixed.dropLayer(11, 1, s(2)))
    }

    @Test
    fun `words in the way go in front of their row, all of them`() {
        val joined = mixed.dropLayer(10, 1, s(8))!!
        assertEquals(listOf(listOf(20L), listOf(11L, 10L, 12L), listOf(21L), listOf(13L)), joined.order())
        assertEquals(listOf(listOf(13L), listOf(11L, 10L, 12L)), joined.ids(LayerKind.OVERLAY))
        assertEquals("words over a picture", listOf(listOf(10L), listOf(21L, 20L), listOf(11L, 12L), listOf(13L)), mixed.dropLayer(21, 1, 0)!!.order().let { listOf(it[0], it[1], it[2], it[3]) })
        assertEquals("a trim goes on to the next picture", s(12), mixed.reachOf(11, start = false)!!.last)
        assertEquals(listOf(listOf(10L), listOf(20L), listOf(11L, 12L), listOf(21L), listOf(13L)), mixed.trim(11, start = false, s(10))!!.order())
        assertEquals("nothing in the way", mixed.order(), mixed.trim(11, start = false, s(5))!!.order())
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
