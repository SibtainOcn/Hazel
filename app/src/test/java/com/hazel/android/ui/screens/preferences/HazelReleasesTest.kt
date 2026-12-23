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

package com.hazel.android.ui.screens.preferences

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Release notes are listed from the project's own changelog, so its headings have to stay readable. */
class HazelReleasesTest {

    private val changelog = listOf(File("../CHANGELOG.md"), File("CHANGELOG.md")).first { it.exists() }.readText()

    @Test
    fun everyReleasedVersionIsListedOnceWithItsText() {
        val all = HazelReleases.of(changelog)
        assertEquals(changelog.lines().count { it.startsWith("## [") && !it.startsWith("## [Unreleased]") }, all.size)
        assertEquals(all.size, all.distinctBy { it.version }.size)
        assertTrue(all.all { HazelReleases.section(changelog, it.version)!!.isNotBlank() })
    }

    @Test
    fun aVersionHasOnlyItsOwnPart() {
        val text = "## [Unreleased]\n- new\n\n## [2.0.10] - 2026-12-17\n### Fixes\n- ten\n## [2.0.1] - 2026-12-01\n- one\n"
        assertEquals(listOf(HazelRelease("2.0.10", "2026-12-17"), HazelRelease("2.0.1", "2026-12-01")), HazelReleases.of(text))
        assertEquals("### Fixes\n- ten", HazelReleases.section(text, "2.0.10"))
        assertEquals("- one", HazelReleases.section(text, "2.0.1"))
        assertNull(HazelReleases.section(text, "2.0"))
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
