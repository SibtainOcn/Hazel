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

package com.hazel.android.download

import com.hazel.android.runtime.YtDlpRequest

/** What yt-dlp's error text says about a failed run, where that decides what Hazel does next. */
object RunFaults {

    /**
     * Whether only SponsorBlock's marks are missing. yt-dlp asks for them first, carries on when
     * the service does not answer, and fails the run after the finished file is written. Segments
     * to cut out are another matter: a video still holding them is not what was asked for.
     */
    fun onlyMarksMissing(request: YtDlpRequest, error: String?): Boolean =
        !request.hasOption("--sponsorblock-remove") && onlySponsorBlock(error)

    /** SponsorBlock not answering is all that went wrong. */
    fun onlySponsorBlock(error: String?): Boolean {
        val errors = error.orEmpty().lineSequence().filter { it.startsWith("ERROR:") }.toList()
        return errors.isNotEmpty() && errors.all { "communicate with SponsorBlock" in it }
    }

    /** The subtitle language the site refused, which yt-dlp fails the whole download over. */
    fun refusedSubtitle(error: String?): String? =
        REFUSED_SUBTITLE.find(error.orEmpty())?.groupValues?.get(1)

    /**
     * [request] without the subtitles in [refused], or without any once there are more than
     * [MAX_REFUSED]: a site that refuses one after another is not going to give the rest.
     */
    fun withoutSubtitles(request: YtDlpRequest, refused: List<String>): YtDlpRequest {
        val wanted = request.getArguments("--sub-langs")?.lastOrNull()
        if (wanted == null || refused.size > MAX_REFUSED) return request.copyWith(SUBTITLE_OPTIONS)
        return request.copyWith(emptySet(), "--sub-langs" to refused.fold(wanted) { langs, it -> "$langs,-$it" })
    }

    /** The option yt-dlp does not know, as it names it. */
    fun unknownOption(error: String?): String? =
        UNKNOWN_OPTION.find(error.orEmpty())?.groupValues?.get(1)

    /** Whether [option] comes from [arguments], the ones the user typed. */
    fun isTyped(option: String, arguments: List<String>): Boolean = arguments.any {
        it.substringBefore('=') == option || (!option.startsWith("--") && !it.startsWith("--") && it.startsWith(option))
    }

    /** "page", "message" and "language" hold the word too, so only the word itself counts. */
    fun isAgeLimit(lower: String): Boolean =
        AGE.containsMatchIn(lower) && ("restricted" in lower || "gate" in lower || "verify" in lower)

    const val MAX_REFUSED = 4
    private val SUBTITLE_OPTIONS = setOf("--write-subs", "--write-auto-subs", "--embed-subs", "--sub-langs", "--sub-format")
    private val REFUSED_SUBTITLE = Regex("""Unable to download video subtitles for '([^']+)'""")
    private val UNKNOWN_OPTION = Regex("""no such option: (\S+)""", RegexOption.IGNORE_CASE)
    private val AGE = Regex("""(?<![a-z])age(?![a-z])""")
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
