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
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioRulerTest {

    @Test
    fun `times snap to whole frames without drifting`() {
        for (rate in listOf(24, 25, 30, 50, 60)) for (frame in listOf(0L, 1L, 2L, 7L, 1_799L, 10L * 3600 * rate + 1)) {
            val us = StudioFrames.timeOf(frame, rate)
            assertEquals(frame, StudioFrames.at(us, rate))
            assertEquals(us, StudioFrames.snap(us + 7_000, rate))
            assertEquals(us, StudioFrames.snap(us, rate))
            // The export counts the same frame.
            assertEquals(frame, StudioCommands.frames(us, rate))
        }
        assertEquals(36_000_000_000L, StudioFrames.snap(36_000_000_100L, 30))
        assertTrue(StudioFrames.snap(16_700, 30) == 33_333L && StudioFrames.snap(16_600, 30) == 0L)
    }

    @Test
    fun `every edit opens at the same zoom and keeps its own`() {
        val minute = 60_000_000L
        val most = 900f
        // Nothing kept: the same for a moment, a song, a mix and hours, on a phone and a tablet.
        for (width in listOf(320f, 360f, 800f)) for (length in listOf(100_000L, 3_000_000L, 3 * minute, 15 * minute, 600 * minute)) {
            assertEquals(StudioZoom.NORMAL, StudioZoom.of(0f, width, length, most))
            assertTrue(StudioZoom.least(width, length) < StudioZoom.NORMAL)
        }
        // A long clip added, taken away again, or the phone turned leaves a zoom that is still allowed.
        for (length in listOf(3_000_000L, 15 * minute)) for (width in listOf(360f, 800f)) assertEquals(25f, StudioZoom.of(25f, width, length, most))
        // All of a long edit fits, and what is left of one after its long clips are gone is not a speck.
        val far = StudioZoom.of(0.001f, 360f, 15 * minute, most)
        assertEquals(324f, far * 15 * 60, 0.1f)
        assertEquals(10f, StudioZoom.of(far, 360f, 5_000_000, most))
        assertEquals(most, StudioZoom.of(5_000f, 360f, minute, most))
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
