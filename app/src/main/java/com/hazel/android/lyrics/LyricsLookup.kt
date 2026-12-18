package com.hazel.android.lyrics

/** Searches and matches lyrics across providers. Every call does network work: call off the main thread. */
object LyricsLookup {

    /** Best automatic match: tries [order] until one reaches [wanted], else the most detailed found. */
    suspend fun find(query: LyricsQuery, order: List<LyricsProvider>, wanted: LyricsLevel): Lyrics? =
        TODO("core")

    /** A provider's results for typed text; [youtubeId] for providers that match by video. */
    suspend fun search(provider: LyricsProvider, text: String, youtubeId: String? = null): List<Lyrics> =
        TODO("core")

    /** [result] with its text, or null when it has none. */
    suspend fun load(result: Lyrics): Lyrics? = TODO("core")

    /** Lyrics by a provider's id, as kept in [LyricsPick]. */
    suspend fun get(provider: LyricsProvider, id: String): Lyrics? = TODO("core")

    /** Artist and track from a video title, with [uploader] as the artist when the title names none. */
    fun parseTitle(title: String, uploader: String): Pair<String, String> = TODO("core")
}
