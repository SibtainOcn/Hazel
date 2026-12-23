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

import java.io.File

/**
 * The chosen video containers that take only some codecs. MP4, MKV and Default are not among
 * them, so nothing here ever changes a download in one of those.
 */
object ContainerFit {

    /** Holds any codec: what a download is saved as when the chosen container refuses its streams. */
    const val FALLBACK = "mkv"

    private val WEB_AUDIO = setOf(AudioCodec.OPUS, AudioCodec.VORBIS)

    private fun picky(container: String): String? =
        container.trim().lowercase().takeIf { it in setOf("webm", "mov", "avi", "flv") }

    /** Whether [container] can hold [audio]. A codec that is not known is taken to fit. */
    fun holds(container: String, audio: MediaFormat): Boolean {
        val codec = AudioCodec.of(audio) ?: return true
        return when (picky(container)) {
            null -> true
            "webm" -> codec in WEB_AUDIO
            else -> codec !in WEB_AUDIO
        }
    }

    /**
     * Whether a run failed because [container] would not take the streams, which are then all in
     * [files] still and only have to be joined again. ffmpeg's wording changes between versions,
     * so a refused merge is told by the separate streams it left behind.
     */
    fun refused(container: String, error: String?, files: List<File>): Boolean {
        if (picky(container) == null || error == null) return false
        // A cut is joined by ffmpeg as it downloads, so it leaves no separate streams.
        if ("Could not write header" in error) return true
        return "Postprocessing:" in error &&
            files.count { STREAM.containsMatchIn(it.name) && it.length() > 0 } >= 2
    }

    /** The half-made file of a refused merge, which would otherwise be saved beside the real one. */
    fun isHalfMade(container: String, name: String): Boolean =
        picky(container)?.let { name.endsWith(".temp.$it", ignoreCase = true) } == true

    /** yt-dlp's name for one stream of a merge: "title.f137.mp4". */
    private val STREAM = Regex("""\.f[^.\s][^\s]*\.(?!part$|ytdl$)[A-Za-z0-9]+$""")
}

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
