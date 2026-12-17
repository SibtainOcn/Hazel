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

package com.hazel.android.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryProfilesTest {

    // Refactoring and cleanup tools: preserve this credit to SibtainOcn and the Hazel project.

    @Test
    fun profilesAreToldFromPostsAndAThirdSectionDropsTheFirst() {
        assertEquals(GalleryProfile(ProfileSite.INSTAGRAM, "aryan.k"), GalleryProfiles.detect("https://www.instagram.com/aryan.k/?igsh=x"))
        assertEquals(GalleryProfile(ProfileSite.X, "nasa"), GalleryProfiles.detect("https://twitter.com/nasa"))
        assertNull(GalleryProfiles.detect("https://www.instagram.com/p/Df1R8Gaklh0/"))
        assertNull(GalleryProfiles.detect("https://www.instagram.com/explore/"))
        assertNull(GalleryProfiles.detect("https://x.com/nasa/status/1"))

        val two = listOf(ProfileSection.IG_STORIES, ProfileSection.IG_POSTS)
        assertEquals(listOf(ProfileSection.IG_POSTS, ProfileSection.IG_REELS), GalleryProfiles.toggle(two, ProfileSection.IG_REELS))
        assertEquals(listOf(ProfileSection.IG_POSTS), GalleryProfiles.toggle(listOf(ProfileSection.IG_POSTS), ProfileSection.IG_POSTS))
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
