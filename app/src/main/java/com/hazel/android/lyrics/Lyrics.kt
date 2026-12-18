package com.hazel.android.lyrics

/** How much timing lyrics carry, ordered so levels compare. */
enum class LyricsLevel(val key: String) {
    PLAIN("plain"), LINE("line"), WORD("word");

    companion object {
        fun of(key: String?): LyricsLevel? = entries.firstOrNull { it.key == key }
    }
}

data class LyricWord(val timeMs: Long, val text: String)

data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList())

/**
 * One provider's lyrics for a song. A search result may come without its text ([loaded] false)
 * and is completed by [LyricsLookup.load].
 */
data class Lyrics(
    val provider: LyricsProvider,
    val id: String,
    val track: String = "",
    val artist: String = "",
    val album: String = "",
    val durationSeconds: Int = 0,
    val lines: List<LyricLine> = emptyList(),
    val plain: String = "",
    /** The level the provider reported before the text was loaded. */
    val hint: LyricsLevel? = null
) {
    val loaded: Boolean get() = lines.isNotEmpty() || plain.isNotBlank()

    val level: LyricsLevel?
        get() = when {
            lines.any { it.words.isNotEmpty() } -> LyricsLevel.WORD
            lines.isNotEmpty() -> LyricsLevel.LINE
            plain.isNotBlank() -> LyricsLevel.PLAIN
            else -> hint
        }
}

/** What a song is looked up by. [youtubeId] only for YouTube links. */
data class LyricsQuery(
    val track: String,
    val artist: String = "",
    val album: String = "",
    val durationSeconds: Int = 0,
    val youtubeId: String? = null
)

/**
 * The sheet's lyrics choice for one download. Null in the options follows the Lyrics settings.
 * [provider] and [id] name lyrics picked on the Lyrics screen; blank matches automatically.
 */
data class LyricsPick(
    val mode: Mode = Mode.AUTO,
    val provider: String = "",
    val id: String = "",
    val offsetMs: Long = 0,
    val embed: Boolean = true,
    val saveLrc: Boolean = false
) {
    enum class Mode { AUTO, PICKED, NONE }

    val picked: Boolean get() = mode == Mode.PICKED && id.isNotBlank()

    companion object {
        const val MAX_OFFSET_MS = 30_000L
    }
}
