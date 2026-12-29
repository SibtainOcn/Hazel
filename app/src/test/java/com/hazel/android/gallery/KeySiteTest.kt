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

import com.hazel.android.data.BackupCategory
import com.hazel.android.data.SiteKey
import com.hazel.android.data.SiteKeyRepository
import com.hazel.android.gallery.GalleryDlException.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeySiteTest {

    private val both = mapOf(KeyField.USER_ID to "123456", KeyField.API_KEY to "0a1b2c3d")

    @Test
    fun aKeyIsOnlyForItsOwnSite() {
        assertEquals(KeySite.RULE34, KeySite.of("https://www.rule34.xxx/index.php?page=post&s=list&tags=a|b"))
        assertEquals(KeySite.DANBOORU, KeySite.of("safebooru.donmai.us/posts/1"))
        assertNull(KeySite.of("https://notrule34.xxx/a"))
        assertNull(KeySite.of("https://rule34.xxx.evil.com/"))
        assertNull(KeySite.of("https://rule34.xxx@evil.com/"))
        assertNull(KeySite.of("https://evil.com/?u=https://rule34.xxx/"))
        assertNull(KeySite.of("https://www.instagram.com/p/x/"))
    }

    @Test
    fun pixivReadsWithATokenAndSketchDoesNot() {
        assertEquals(KeySite.PIXIV, KeySite.of("https://www.pixiv.net/artworks/153657461"))
        assertTrue(KeySite.PIXIV.usesWebCookies)
        assertNull(KeySite.of("https://sketch.pixiv.net/@name"))
        assertNull(KeySite.of("https://sub.sketch.pixiv.net/@name"))
        listOf("https://i.pximg.net/img-original/a_p0.jpg", "https://phixiv.net/artworks/1", "https://www.pixivision.net/en/a/1")
            .forEach { assertEquals(KeySite.PIXIV, KeySite.of(it)) }
        val missing = "AuthenticationError: 'refresh-token' required."
        assertEquals(KeySite.PIXIV, KeySite.askedBy("https://www.pixiv.net/artworks/1", "[pixiv][error] $missing"))
        val refused = "AuthenticationError: Invalid refresh token"
        assertEquals(Kind.KEY_REFUSED, GalleryDlException.withKey(GalleryDlException.classify(refused), refused, sent = true))
        val badCookie = "Invalid 'PHPSESSID' cookie"
        assertEquals(Kind.SIGN_IN_REFUSED, GalleryDlException.withKey(GalleryDlException.classify(badCookie), badCookie, sent = true))
        val busy = "HttpError: Pixiv sign-in server busy (HTTP 429)"
        assertEquals(Kind.OTHER, GalleryDlException.withKey(GalleryDlException.classifyError("HttpError", busy), busy, sent = true))
        assertEquals(
            listOf("--option", "extractor.pixiv.refresh-token=\"t\"", "--option", "extractor.pixiv-novel.refresh-token=\"t\""),
            KeySite.PIXIV.options(mapOf(KeyField.REFRESH_TOKEN to "t"))
        )
    }

    @Test
    fun readsTheSitesOwnLineOrABareKey() {
        assertEquals(both, KeySite.RULE34.read("API Access Credentials\n&api_key=0a1b2c3d&user_id=123456\n"))
        assertEquals(mapOf(KeyField.API_KEY to "0a1b2c3d"), KeySite.RULE34.read(" 0a1b2c3d\n"))
        assertTrue(KeySite.RULE34.read("https://rule34.xxx/").isEmpty())
        assertTrue(KeySite.RULE34.read("some copied words").isEmpty())
    }

    @Test
    fun valuesReachTheEngineAsText() {
        assertEquals(
            listOf("--option", "extractor.rule34.user-id=\"123456\"", "--option", "extractor.rule34.api-key=\"0a1b2c3d\""),
            KeySite.RULE34.options(both)
        )
    }

    @Test
    fun aMissingKeyIsAskedForAndARefusedOneSaysSo() {
        val missing = "AuthRequired: 'api-key' & 'user-id' needed to access the API"
        assertEquals(KeySite.GELBOORU, KeySite.askedBy("https://gelbooru.com/index.php?id=1", "[gelbooru][error] $missing"))
        assertNull(KeySite.askedBy("https://gelbooru.com/index.php?id=1", "[gelbooru][error] NotFoundError: post"))
        val kind = GalleryDlException.classify(missing)
        assertEquals(Kind.KEY_REQUIRED, GalleryDlException.withKey(kind, missing, sent = false))
        assertEquals(Kind.KEY_REFUSED, GalleryDlException.withKey(kind, missing, sent = true))
        assertEquals(Kind.NETWORK, GalleryDlException.withKey(Kind.NETWORK, "timed out", sent = true))
    }

    @Test
    fun savedKeysComeBackAndStayWithTheSignInsInABackup() {
        val keys = listOf(SiteKey(KeySite.RULE34, both, enabled = false, refused = true))
        assertEquals(keys, SiteKeyRepository.decode(SiteKeyRepository.encode(keys)))
        assertTrue(SiteKeyRepository.decode("""[{"site":"UNKNOWN","values":{}},{"site":"RULE34","values":{"API_KEY":"x"}}]""").isEmpty())
        assertEquals(BackupCategory.COOKIES, BackupCategory.of(SiteKeyRepository.KEY_NAME))
    }
}

// Hazel by SibtainOcn · https://github.com/SibtainOcn/Hazel
