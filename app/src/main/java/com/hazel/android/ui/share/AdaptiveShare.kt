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

import com.hazel.android.ui.screens.download.FailureKind
import com.hazel.android.ui.screens.download.failureKind
import java.net.URI

/**
 * Hazel Adaptive: which engine reads a shared link first. Links that are a video by their own
 * address go to yt-dlp; everything else goes to gallery-dl, which hands a lone video on to
 * yt-dlp's sheet itself and reports at once when it has no module for the site. Whichever
 * engine finds nothing, the other one gets the link once.
 */
internal object AdaptiveShare {

    /** Whether yt-dlp reads [url] first. */
    fun startsWithVideo(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return false
        val path = uri.path.orEmpty().lowercase()
        fun on(vararg domains: String) = domains.any { host == it || host.endsWith(".$it") }
        return when {
            on("youtube.com", "youtu.be", "youtube-nocookie.com") -> true
            on("soundcloud.com", "bandcamp.com", "vimeo.com", "dailymotion.com", "twitch.tv") -> true
            on("v.redd.it") -> true
            on("instagram.com") -> REEL.containsMatchIn(path)
            on("tiktok.com") -> "/video/" in path
            on("facebook.com", "fb.watch") -> host == "fb.watch" || FACEBOOK_VIDEO.containsMatchIn(path)
            else -> false
        }
    }

    /** gallery-dl found nothing to save here: unsupported site, or no files. */
    fun galleryMissed(kind: com.hazel.android.gallery.GalleryDlException.Kind) =
        kind == com.hazel.android.gallery.GalleryDlException.Kind.UNSUPPORTED ||
            kind == com.hazel.android.gallery.GalleryDlException.Kind.NOTHING

    /** yt-dlp found no video here, so the link may hold images. */
    fun videoMissed(log: String): Boolean {
        if (failureKind(log) == FailureKind.UNSUPPORTED) return true
        val lower = log.lowercase()
        return NO_VIDEO.any { it in lower }
    }

    private val REEL = Regex("""^/(reels?|tv)/""")
    private val FACEBOOK_VIDEO = Regex("""^/(watch|reel|videos?)\b|/videos/""")
    private val NO_VIDEO = listOf("no video formats found", "no video could be found", "there is no video")
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
