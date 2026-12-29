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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryListingTest {

    @Test
    fun `reads files in range order with type, author and title`() {
        val output = """
            [
              [2, {"category": "instagram"}],
              [3, "https://cdn.example/a.jpg", {"category": "instagram", "extension": "jpg",
                  "username": "spacebrief", "description": "First line\nsecond", "width": 1080, "height": 1350}],
              [3, "https://cdn.example/b.mp4", {"category": "instagram", "extension": "mp4",
                  "username": "spacebrief", "display_url": "https://cdn.example/b.jpg", "title": "", "seo_alt_text": "a cat"}]
            ]
        """.trimIndent()

        val listing = GalleryListing.parse(output)

        assertEquals(2, listing.items.size)
        val image = listing.items[0]
        assertEquals(1, image.index)
        assertEquals("spacebrief", image.author)
        assertEquals("First line", image.title)
        assertEquals("https://cdn.example/a.jpg", image.thumbnail)
        assertFalse(image.isVideo)
        val video = listing.items[1]
        assertEquals(2, video.index)
        assertTrue(video.isVideo)
        assertEquals("https://cdn.example/b.jpg", video.thumbnail)
        assertEquals("a cat", video.title)
    }



    @Test
    fun `a bare file link has no site name`() {
        val listing = GalleryListing.parse("""[[3, "https://i.example/a.jpg", {"category": "directlink", "extension": "jpg"}]]""")

        assertEquals("", listing.items.single().site)
    }

    @Test
    fun `a video handed to yt-dlp plays from the site's own file`() {
        val output = """
            [[3, "ytdl:https://www.instagram.com/stories/user/1.mp4",
              {"extension": "mp4", "video_url": "https://cdn.example/story.mp4"}]]
        """
        assertEquals("https://cdn.example/story.mp4", GalleryListing.parse(output).items.single().playUrl)
    }

    @Test
    fun `a stream manifest handed to yt-dlp plays as it is`() {
        val output = """
            [[3, "ytdl:https://v1.pinimg.com/videos/iht/hls/f1/a.m3u8", {"extension": "m3u8"}]]
        """
        assertEquals("https://v1.pinimg.com/videos/iht/hls/f1/a.m3u8", GalleryListing.parse(output).items.single().playUrl)
    }



    @Test
    fun `zip animations read thumbnail metadata and never use the zip address`() {
        val output = """
            [
              [3, "https://i.pximg.net/img-zip-ugoira/1_ugoira1920x1080.zip",
               {"extension": "zip", "thumbnail": "https://i.pximg.net/img-master/1_p0_master1200.jpg"}],
              [3, "https://i.pximg.net/img-zip-ugoira/2_ugoira1920x1080.zip",
               {"extension": "zip"}]
            ]
        """
        val items = GalleryListing.parse(output).items
        assertEquals(true, items[0].isZip)
        assertEquals("https://i.pximg.net/img-master/1_p0_master1200.jpg", items[0].thumbnail)
        assertEquals(null, items[1].thumbnail)
    }

    @Test
    fun `pixiv images use preview thumbnails while keeping full originals`() {
        val output = """
            [
              [3, "https://i.pximg.net/img-original/1_p0.png",
               {"category": "pixiv", "extension": "png", "thumbnail": "https://i.pximg.net/c/600x1200/img-master/1_p0_master1200.jpg"}],
              [3, "https://cdn.example/full.png",
               {"category": "instagram", "extension": "png", "display_url": "https://cdn.example/thumb.jpg"}]
            ]
        """
        val items = GalleryListing.parse(output).items
        assertEquals("https://i.pximg.net/c/600x1200/img-master/1_p0_master1200.jpg", items[0].thumbnail)
        assertEquals("https://i.pximg.net/img-original/1_p0.png", items[0].url)
        assertEquals("https://cdn.example/full.png", items[1].thumbnail)
    }

    @Test(expected = GalleryDlException::class)
    fun `unreadable output fails as a gallery error`() {
        GalleryListing.parse("not json")
    }


}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
