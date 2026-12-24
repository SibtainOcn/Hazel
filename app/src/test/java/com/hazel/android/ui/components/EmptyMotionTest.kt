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

package com.hazel.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyMotionTest {

    @Test
    fun `every spring has settled by the end of the drawing`() {
        assertEquals(0f, springAt(-1f, 300f, 0.75f), 0f)
        assertEquals(1f, springAt(EmptyMotion.DRAWN, 300f, 0.75f), 0.002f)
        assertEquals(1f, springAt(EmptyMotion.DRAWN - 0.72f, 330f, 0.5f), 0.002f)
        assertEquals(1f, springAt(EmptyMotion.DRAWN - 0.45f, 260f, 0.85f), 0.002f)
    }

    @Test
    fun `an icon counts as drawn until the app is opened again`() {
        DrawnIcons.startOver()
        DrawnIcons.add(DrawnIcon.VIDEO)
        assertTrue(DrawnIcon.VIDEO in DrawnIcons)
        assertFalse(DrawnIcon.GALLERY in DrawnIcons)
        DrawnIcons.startOver()
        assertFalse(DrawnIcon.VIDEO in DrawnIcons)
    }
}
