package com.hazel.android.lyrics

import android.content.Context
import java.io.File

/**
 * Lyrics inside audio files, read and written in place through the bundled Python's mutagen.
 * Works on a plain file path; content URIs are copied to a work file first by the caller.
 */
object LyricsTags {

    data class Embedded(val text: String, val lines: List<LyricLine>)

    /** The file's own tags, used to match lyrics after a download. */
    data class Song(val title: String, val artist: String, val album: String, val durationSeconds: Int)

    fun canEmbed(file: File): Boolean = TODO("core")

    suspend fun read(context: Context, file: File): Embedded? = TODO("core")

    suspend fun song(context: Context, file: File): Song? = TODO("core")

    /** Writes [text] (rendered LRC or plain) and, for mp3, the synced [lines]. */
    suspend fun write(context: Context, file: File, text: String, lines: List<LyricLine>): Boolean = TODO("core")

    suspend fun remove(context: Context, file: File): Boolean = TODO("core")
}
