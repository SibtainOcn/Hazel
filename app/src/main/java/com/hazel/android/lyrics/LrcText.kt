package com.hazel.android.lyrics

/** LRC text in and out. */
object LrcText {

    /** Lines of LRC or enhanced LRC text, sorted by time; plain text gives none. */
    fun parse(text: String): List<LyricLine> = TODO("core")

    /** Text at [wanted] detail or lower: enhanced LRC, LRC or plain; [offsetMs] added to every stamp. */
    fun render(lyrics: Lyrics, wanted: LyricsLevel, offsetMs: Long = 0): String = TODO("core")

    /** Index of the line playing at [positionMs], or -1 before the first. */
    fun lineAt(lines: List<LyricLine>, positionMs: Long): Int = TODO("core")
}
