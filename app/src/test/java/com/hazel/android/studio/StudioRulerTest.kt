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

    /** Every step met on the way from closest to widest, in frames below a second and seconds above. */
    private fun steps(rate: Int): List<String> {
        val met = mutableListOf<String>()
        var scale = 900f
        while (scale > 0.01f) {
            val step = StudioRuler.step(scale, rate, 45f)
            val told = if (step < rate) "${step}f" else "${step / rate}"
            if (told !in met) met += told
            if (step < rate) assertEquals("restarts at $rate", 0L, rate % step)
            scale *= 0.98f
        }
        return met
    }

    @Test
    fun `the ruler goes from frames to hours and restarts at every second`() {
        val seconds = listOf("1", "2", "3", "5", "10", "15", "30", "60", "120", "300", "600", "1800")
        assertEquals(listOf("2f", "3f", "5f", "10f", "15f") + seconds, steps(30).take(17))
        assertEquals(listOf("2f", "3f", "6f", "12f") + seconds, steps(24).take(16))
        assertEquals(listOf("5f") + seconds, steps(25).take(13))
        assertEquals(listOf("5f", "10f", "25f") + seconds, steps(50).take(15))
        assertEquals(listOf("3f", "5f", "10f", "15f", "30f") + seconds, steps(60).take(17))
    }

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
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
