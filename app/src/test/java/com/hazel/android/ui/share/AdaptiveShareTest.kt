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

package com.hazel.android.ui.share

import com.hazel.android.gallery.GalleryDlException
import org.junit.Assert.assertEquals
import org.junit.Test

/** Hazel Adaptive sends a link to the engine that suits it, and the other engine gets what one misses. */
class AdaptiveShareTest {

    @Test
    fun `video links start on yt-dlp, everything else on gallery-dl`() {
        listOf(
            "https://www.youtube.com/watch?v=abc", "https://youtu.be/abc", "https://music.youtube.com/watch?v=abc",
            "https://m.youtube.com/shorts/abc", "https://soundcloud.com/a/b", "https://artist.bandcamp.com/track/x",
            "https://www.instagram.com/reel/C0/", "https://instagram.com/reels/C0", "https://www.tiktok.com/@a/video/1",
            "https://v.redd.it/abc", "https://fb.watch/abc", "https://www.facebook.com/watch/?v=1"
        ).forEach { assertEquals(it, true, AdaptiveShare.startsWithVideo(it)) }
        listOf(
            "https://www.instagram.com/p/C0/", "https://www.instagram.com/stories/user/1/", "https://www.instagram.com/user/",
            "https://www.tiktok.com/@a/photo/1", "https://x.com/a/status/1", "https://www.reddit.com/r/a/comments/1/b/",
            "https://i.redd.it/a.jpg", "https://pin.it/abc", "https://example.com/page", "not a link"
        ).forEach { assertEquals(it, false, AdaptiveShare.startsWithVideo(it)) }
    }

    @Test
    fun `only a missing site or no files hands the link over`() {
        assertEquals(true, AdaptiveShare.galleryMissed(GalleryDlException.Kind.UNSUPPORTED))
        assertEquals(true, AdaptiveShare.galleryMissed(GalleryDlException.Kind.NOTHING))
        assertEquals(false, AdaptiveShare.galleryMissed(GalleryDlException.Kind.OTHER))
        assertEquals(true, AdaptiveShare.videoMissed("ERROR: Unsupported URL: https://example.com/page"))
        assertEquals(true, AdaptiveShare.videoMissed("ERROR: [twitter] 1: No video could be found in this tweet"))
        assertEquals(true, AdaptiveShare.videoMissed("ERROR: [instagram] C0: There is no video in this post"))
        // A sign-in or a removed video is the right engine's answer: the dialog says so.
        assertEquals(false, AdaptiveShare.videoMissed("ERROR: [youtube] abc: Sign in to confirm you're not a bot"))
        assertEquals(false, AdaptiveShare.videoMissed("ERROR: [youtube] abc: This video is unavailable"))
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
