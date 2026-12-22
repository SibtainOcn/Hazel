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

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

/** Permanent: guards that a Studio export leaves room for downloads, memory and a hot phone. */
class StudioLoadTest {

    private val free = StudioLoad(cores = 8, lowRam = false, freeBytes = 2L shl 30, downloading = false, heat = 0)

    @Test
    fun `an export takes fewer threads the busier the phone is`() {
        assertEquals(4, free.threads())
        assertEquals(1, free.copy(cores = 1).threads())
        assertEquals(2, free.copy(downloading = true).threads())
        assertEquals(1, free.copy(lowRam = true).threads())
        assertEquals(1, free.copy(freeBytes = 100L shl 20).threads())
        assertEquals("severe heat", 1, free.copy(heat = 3).threads())
    }

    @Test
    fun `a long clip is cut into pieces that leave nothing out`() {
        assertEquals(listOf(100), StudioPieces.of(100, 1000, 30, emptyList()))
        assertEquals("no crumb is left at the end", listOf(0, 900), StudioPieces.of(0, 1810, 30, emptyList()))
        // Forty layers, each ten seconds long and one second after the one before.
        val layers = List(40) { it * 30 to it * 30 + 300 }
        val pieces = StudioPieces.of(0, 1500, 30, layers)
        assertEquals(0, pieces.first())
        assertEquals("in order", pieces.distinct().sorted(), pieces)
        for ((a, b) in pieces.zipWithNext()) {
            assertTrue("$a to $b", b - a in 150..900)
            assertTrue("$a to $b has too many layers", layers.count { it.first < b && it.second > a } <= 16)
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
