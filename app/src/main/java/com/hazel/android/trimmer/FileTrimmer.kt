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

package com.hazel.android.trimmer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.hazel.android.data.SettingsRepository
import com.hazel.android.data.SaveKind
import com.hazel.android.data.ToolDir
import com.hazel.android.download.LocalTrim
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.SdCards
import com.hazel.android.util.StoragePaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Trims any video or audio file the user picks: a working copy read once by ffmpeg, then a
 * stream copy of the range with the details the user edited, saved where downloads of its
 * kind go. Its ffmpeg and files sit outside the download roots, so stopping or cleaning up a
 * download never touches them.
 */
object FileTrimmer {

    /** A picked file, copied into its own work folder and read. */
    class Prepared internal constructor(
        val work: File,
        val input: File,
        val name: String,
        val extension: String,
        val durationSeconds: Double,
        internal val streams: List<LocalTrim.Stream>,
        val tags: Map<String, String>,
        /** The first audio stream's line from `ffmpeg -i`, for its codec, channels and depth. */
        internal val audioLine: String? = null
    ) {
        val hasVideo: Boolean get() = streams.any { it.type == "Video" && !it.cover }
        val vorbis: Boolean get() = extension in VORBIS
        val details: Details get() = Details.of(tags, vorbis)
        /** The details this container can keep; empty for one that holds no tags. */
        val fields: Set<Field> get() = fieldsFor(extension)
        /** How an audio file takes a cover; NONE for a video or a container without one. */
        internal val coverKind: CoverArt.Kind get() = if (hasVideo) CoverArt.Kind.NONE else CoverArt.kind(extension)
    }

    enum class Field { TITLE, ARTIST, ALBUM, DATE, GENRE, DESCRIPTION, LINK }

    /** The tags the user can edit; empty when the file has none. */
    data class Details(
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val date: String = "",
        val genre: String = "",
        val description: String = "",
        val link: String = ""
    ) {
        fun toList() = listOf(title, artist, album, date, genre, description, link)

        companion object {
            fun ofList(all: List<String>) = Details(all[0], all[1], all[2], all[3], all[4], all[5], all[6])

            /** In Vorbis comments (FLAC, Ogg, Opus) ffmpeg reads DESCRIPTION as comment, so the link is purl alone. */
            fun of(tags: Map<String, String>, vorbis: Boolean = false) = if (vorbis) Details(
                title = tags["title"].orEmpty(),
                artist = tags["artist"] ?: tags["album_artist"] ?: "",
                album = tags["album"].orEmpty(),
                date = tags["date"] ?: tags["year"] ?: "",
                genre = tags["genre"].orEmpty(),
                description = tags["comment"] ?: tags["description"] ?: "",
                link = tags["purl"]?.takeIf(::isLink).orEmpty()
            ) else Details(
                title = tags["title"].orEmpty(),
                artist = tags["artist"] ?: tags["album_artist"] ?: tags["author"] ?: "",
                album = tags["album"].orEmpty(),
                date = tags["date"] ?: tags["year"] ?: "",
                genre = tags["genre"].orEmpty(),
                description = tags["description"] ?: tags["synopsis"] ?: remark(tags) ?: "",
                link = listOfNotNull(tags["purl"], tags["comment"]).firstOrNull(::isLink).orEmpty()
            )
        }
    }

    /** The comment when it is words: downloads keep their link in it, other apps write any text there. */
    private fun remark(tags: Map<String, String>) = tags["comment"]?.takeIf { it.isNotBlank() && !isLink(it) }

    /** A whole http(s) address and nothing else. */
    internal fun isLink(text: String): Boolean = LINK.matches(text.trim())

    private val LINK = Regex("""(?i)https?://[^\s/]+\S*""")

    sealed interface Result {
        class Saved(val fileName: String, val savedPath: String, val uri: Uri?, val isVideo: Boolean, val sizeBytes: Long, val seconds: Double) : Result
        class Failed(val message: String) : Result
        data object Stopped : Result
    }

    private val VORBIS = setOf("flac", "ogg", "oga", "opus", "spx")
    /** Ogg keeps its tags on the stream, not on the file. */
    private val STREAM_TAGS = setOf("ogg", "oga", "opus", "spx")
    private val NO_TAGS = setOf("ts", "m2ts", "mts", "aac", "adts", "amr", "ac3", "eac3", "3gp", "3g2", "mpg", "mpeg", "vob")

    internal fun fieldsFor(extension: String): Set<Field> = when (extension.lowercase()) {
        in NO_TAGS -> emptySet()
        "avi" -> setOf(Field.TITLE, Field.ARTIST, Field.DATE, Field.GENRE, Field.LINK)
        "wav", "wma", "asf", "wmv", "mov" -> Field.entries.toSet() - Field.DESCRIPTION
        else -> Field.entries.toSet()
    }

    private const val TAIL_LINES = 20
    private val OUT_TIME = Regex("""^out_time_(?:us|ms)=(\d+)$""")
    private val DURATION = Regex("""Duration: (\d+):(\d{2}):(\d{2}(?:\.\d+)?)""")

    @Volatile internal var stopped = false
    @Volatile private var process: Process? = null
    @Volatile internal var open: File? = null
        private set
    @Volatile internal var exporting = false

    /** True while a file is open in the trimmer or exporting, so its work files are not cleared under it. */
    val inUse: Boolean get() = open != null || exporting

    fun stop() {
        stopped = true
        process?.destroy()
    }

    /**
     * Copies [uri] into a fresh work folder and reads it. Null when it is not media ffmpeg can
     * read, or when [stop] came first. Work left by an earlier session goes first.
     */
    suspend fun prepare(
        context: Context,
        uri: Uri,
        root: File = StoragePaths.tempTrims,
        onProgress: (Float) -> Unit
    ): Prepared? = withContext(Dispatchers.IO) {
        stopped = false
        if (!exporting) root.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        val work = File(root, "run-${System.currentTimeMillis()}").apply { mkdirs() }
        open = work
        var ready: Prepared? = null
        try {
            var name = ""
            var size = -1L
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        name = c.getString(0).orEmpty()
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
            }
            val extension = name.substringAfterLast('.', "").lowercase().takeIf { it.isNotBlank() && it.length <= 5 }
                ?: context.contentResolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?: return@withContext null
            val input = File(work, "source.$extension")
            if (!copy(context, uri, input, size) { onProgress(it.toFloat()) }) return@withContext null
            val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            if (!ffmpeg.exists()) return@withContext null
            val listing = listing(ffmpeg, context.applicationInfo.nativeLibraryDir, input) ?: return@withContext null
            val streams = LocalTrim.parseStreams(listing)
            if (streams.none { !it.cover && (it.type == "Video" || it.type == "Audio") }) return@withContext null
            ready = Prepared(work, input, name.ifBlank { "media.$extension" }, extension, parseDuration(listing), streams, parseTags(listing), audioLine(listing))
            ready
        } finally {
            if (ready == null) discard(work)
        }
    }

    /** Removes an open file's work folder. */
    fun discard(work: File) {
        if (open == work) open = null
        if (!exporting) runCatching { work.deleteRecursively() }
    }

    /**
     * Cuts [start]..[end] seconds of [prepared] by stream copy, writes the [edited] details
     * that differ from the file's own, and saves the result in [tool]'s folder once [finish]
     * has done its own work on it. [onProgress] gets 0..1.
     */
    suspend fun export(
        context: Context,
        prepared: Prepared,
        start: Double,
        end: Double,
        edited: Details,
        cover: CoverChoice = CoverChoice.Keep,
        artwork: File? = null,
        tool: ToolDir = ToolDir.trimmer(prepared.hasVideo),
        finish: suspend (File) -> Boolean = { true },
        onProgress: (Float) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        stopped = false
        exporting = true
        val out = File(prepared.work, "out")
        try {
            runCatching { out.deleteRecursively() }
            out.mkdirs()
            if (!prepared.input.isFile) return@withContext Result.Failed("read")
            val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            if (!ffmpeg.exists()) return@withContext Result.Failed("ffmpeg is missing")
            val env = context.applicationInfo.nativeLibraryDir
            val base = edited.title.trim().takeIf { it.isNotBlank() && it != prepared.details.title } ?: prepared.name
            val output = File(out, outputName(base, prepared.extension))
            val cutFile = File(prepared.work, "cut.${prepared.extension}")
            val kind = prepared.coverKind
            val picture = File(prepared.work, "cover.jpg").takeIf {
                when {
                    cover is CoverChoice.Replace -> CoverArt.importPicture(context, cover.uri, it, kind)
                    cover == CoverChoice.Keep && kind == CoverArt.Kind.BLOCK -> artwork != null && CoverArt.importPicture(artwork, it, kind)
                    else -> false
                }
            }
            val covered = when {
                cover == CoverChoice.Keep && kind != CoverArt.Kind.BLOCK ->
                    LocalTrim.coverCommand(ffmpeg.absolutePath, cutFile.absolutePath, prepared.input.absolutePath, output.absolutePath, prepared.streams)
                picture != null && kind == CoverArt.Kind.STREAM ->
                    CoverArt.attachCommand(ffmpeg.absolutePath, cutFile.absolutePath, picture.absolutePath, output.absolutePath)
                else -> null
            }
            val first = if (covered != null) cutFile else output
            val block = picture?.takeIf { kind == CoverArt.Kind.BLOCK }?.let(CoverArt::pictureBlock)
            val metadata = metadataArgs(prepared.tags, edited, prepared.extension) + (block?.let(CoverArt::blockArgs) ?: emptyList())
            val keyframe = LocalTrim.videoIndex(prepared.streams)
                ?.let { LocalTrim.keyframeBefore(ffmpeg, env, prepared.input, it, start) }
            val cut = LocalTrim.planCut(start, keyframe, prepared.extension)
            fun attempt(from: Double, encode: Boolean): String? {
                val kept = (end - from).coerceAtLeast(0.1)
                // A fully encoded FLAC reports output time from zero; anything copied counts the output-side seek too.
                val shift = if (prepared.extension.equals("flac", true)) 0.0 else LocalTrim.outputSeek(from)
                val command = exportCommand(
                    LocalTrim.trimCommand(ffmpeg.absolutePath, prepared.input.absolutePath, first.absolutePath, prepared.streams, from, end, encode),
                    metadata
                )
                return run(command, env) { done -> onProgress(((done - shift) / kept).coerceIn(0.0, 1.0).toFloat()) }
            }
            var from = cut.start
            var failure = attempt(from, cut.encodeVideo)
            if (failure != null && !stopped && cut.encodeVideo) {
                // No H.264 encoder on this build: a lossless cut from the keyframe instead.
                runCatching { first.delete() }
                from = keyframe ?: start
                failure = attempt(from, false)
            }
            if (covered != null && failure == null && !stopped && run(covered, env) {} != null && !stopped) {
                // A container that cannot take the cover back keeps the cut without it.
                runCatching { output.delete() }
                if (!cutFile.renameTo(output)) failure = "save"
            }
            runCatching { cutFile.delete() }
            when {
                stopped -> return@withContext Result.Stopped
                failure != null -> return@withContext Result.Failed(failure)
                output.length() <= 0L -> return@withContext Result.Failed("ffmpeg wrote nothing")
            }
            if (!finish(output)) return@withContext Result.Failed("finish")
            if (stopped) return@withContext Result.Stopped
            onProgress(1f)
            val size = output.length()
            publish(context, out, tool)?.let { (path, saved) ->
                Result.Saved(savedName(context, saved) ?: output.name, path, saved, prepared.hasVideo, size, end - from)
            } ?: Result.Failed("save")
        } finally {
            process = null
            exporting = false
            runCatching { out.deleteRecursively() }
            if (open != prepared.work) runCatching { prepared.work.deleteRecursively() }
        }
    }

    /**
     * `ffmpeg -progress` on stdout for a real percentage; stats off so only it and errors come
     * out. [metadata] goes last, over the tags copied from the source.
     */
    internal fun exportCommand(trim: List<String>, metadata: List<String> = emptyList()): List<String> {
        val head = trim.take(5) + listOf("-progress", "pipe:1", "-nostats")
        // FLAC frames carry their sample position, so a copied range keeps the old start and
        // length; FLAC is lossless, so its audio is encoded again instead, losing nothing.
        return head + trim.drop(5).let { args ->
            val extra = metadata + if (args.last().endsWith(".flac", ignoreCase = true)) listOf("-c:a", "flac") else emptyList()
            args.dropLast(1) + extra + args.last()
        }
    }

    /**
     * `-metadata` for each detail the user changed. A field the file keeps under more than one
     * key (description and synopsis, purl and comment) is written to each key it has; an
     * emptied field removes the tag.
     */
    internal fun metadataArgs(tags: Map<String, String>, edited: Details, extension: String = ""): List<String> {
        val ext = extension.lowercase()
        val vorbis = ext in VORBIS
        val fields = fieldsFor(ext)
        val option = if (ext in STREAM_TAGS) "-metadata:s:a:0" else "-metadata"
        val original = Details.of(tags, vorbis)
        fun keys(vararg names: String) = names.filter { it in tags }.ifEmpty { listOf(names.first()) }
        // A comment of words was read as the description, which moves to its own key before anything is written over it.
        val moves = !vorbis && remark(tags) != null && "description" !in tags && "synopsis" !in tags && Field.DESCRIPTION in fields &&
            (edited.description.trim() != original.description || edited.link.trim() != original.link)
        return buildList {
            fun put(changed: Boolean, value: String, keys: List<String>) {
                if (changed) keys.forEach { addAll(listOf(option, "$it=${value.trim()}")) }
            }
            if (fields.isEmpty()) return@buildList
            put(edited.title.trim() != original.title, edited.title, listOf("title"))
            put(edited.artist.trim() != original.artist, edited.artist, keys("artist", "album_artist"))
            put(edited.album.trim() != original.album, edited.album, listOf("album"))
            put(edited.date.trim() != original.date, edited.date, listOf("date"))
            put(edited.genre.trim() != original.genre, edited.genre, listOf("genre"))
            put(moves, if (Field.LINK in fields) edited.link else "", listOf("comment"))
            put((moves || edited.description.trim() != original.description) && Field.DESCRIPTION in fields, edited.description,
                if (vorbis) listOf("comment") else keys("description", "synopsis"))
            put(!moves && edited.link.trim() != original.link && Field.LINK in fields, edited.link,
                if (vorbis) listOf("purl") else keys("purl", "comment"))
        }
    }

    internal fun audioLine(listing: String): String? =
        listing.lines().firstOrNull { "Stream #0:" in it && ": Audio:" in it }?.trim()

    /** Seconds written so far, from one `-progress` line; null for any other line. */
    internal fun progressSeconds(line: String): Double? =
        OUT_TIME.find(line.trim())?.groupValues?.get(1)?.toLongOrNull()?.let { it / 1_000_000.0 }

    /** The input's length from `ffmpeg -i`; 0 when it has none. */
    internal fun parseDuration(listing: String): Double =
        DURATION.find(listing)?.destructured?.let { (h, m, s) -> h.toLong() * 3600 + m.toLong() * 60 + s.toDouble() } ?: 0.0

    /**
     * The file's tags from `ffmpeg -i`, keys in lower case; values may span lines. Ogg keeps
     * them on its audio stream, read when the file itself has none.
     */
    internal fun parseTags(listing: String): Map<String, String> {
        val lines = listing.lines()
        val from = lines.indexOfFirst { it.startsWith("Input #0") }
        if (from < 0) return emptyMap()
        if (lines.getOrNull(from + 1) == "  Metadata:") block(lines, from + 2, 4).takeIf { it.isNotEmpty() }?.let { return it }
        val audio = lines.indexOfFirst { "Stream #0:" in it && ": Audio:" in it }
        return if (audio >= 0 && lines.getOrNull(audio + 1) == "    Metadata:") block(lines, audio + 2, 6) - "encoder" else emptyMap()
    }

    private fun block(lines: List<String>, from: Int, indent: Int): Map<String, String> {
        val tagLine = Regex("^ {$indent}(\\S[^:]*?)\\s*: ?(.*)$")
        val moreLine = Regex("^ {${indent + 1},}: ?(.*)$")
        val tags = LinkedHashMap<String, String>()
        var last: String? = null
        for (line in lines.drop(from)) {
            val more = moreLine.find(line)
            if (more != null && last != null) {
                tags[last] = tags[last] + "\n" + more.groupValues[1]
                continue
            }
            val tag = tagLine.find(line) ?: break
            last = tag.groupValues[1].trim().lowercase()
            tags[last] = tag.groupValues[2]
        }
        return tags
    }

    /**
     * A safe file name from a source name or an edited title, with [extension] once at the end;
     * the save numbers a name that is taken.
     */
    internal fun outputName(sourceName: String, extension: String): String {
        val bare = if (sourceName.endsWith(".$extension", ignoreCase = true)) sourceName.dropLast(extension.length + 1) else sourceName
        val cleaned = bare.replace(UNSAFE_NAME, "_").trim(' ', '.')
        // Capped in bytes, with room left for the " (12)" a taken name gets.
        val base = fitBytes(cleaned, NAME_BYTES - extension.toByteArray().size - 1 - 8).trimEnd(' ', '.').ifBlank { "media" }
        return "$base.$extension"
    }

    /** [text] cut to at most [limit] UTF-8 bytes, never inside a character. */
    private fun fitBytes(text: String, limit: Int): String {
        var bytes = 0
        var end = 0
        while (end < text.length) {
            val cp = text.codePointAt(end)
            val size = String(Character.toChars(cp)).toByteArray().size
            if (bytes + size > limit) break
            bytes += size
            end += Character.charCount(cp)
        }
        return text.substring(0, end)
    }

    private const val NAME_BYTES = 255
    private val UNSAFE_NAME = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")

    private fun listing(ffmpeg: File, env: String, input: File): String? = try {
        val p = ProcessBuilder(ffmpeg.absolutePath, "-hide_banner", "-i", input.absolutePath)
            .redirectErrorStream(true)
            .apply { environment()["LD_LIBRARY_PATH"] = env }
            .start()
        process = p
        val text = p.inputStream.bufferedReader().use { LocalTrim.readListing(it) }
        if (!LocalTrim.waitFor(p, 30_000L)) p.destroy()
        process = null
        text.takeUnless { stopped }
    } catch (_: IOException) {
        null
    }

    private fun copy(context: Context, uri: Uri, target: File, total: Long, onProgress: (Double) -> Unit): Boolean =
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    var reported = 0L
                    while (!stopped) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0 && copied - reported >= 4L * 1024 * 1024) {
                            reported = copied
                            onProgress((copied.toDouble() / total).coerceAtMost(1.0))
                        }
                    }
                }
            } != null && !stopped && target.length() > 0
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }

    /**
     * The audio file's own cover as a picture in its working folder, for the editor to show; null
     * for a video or a file without one. Android's reader finds most covers; one it cannot read
     * (an Ogg or Opus picture block) is taken from the cover stream ffmpeg listed.
     */
    suspend fun artwork(context: Context, prepared: Prepared): File? = withContext(Dispatchers.IO) {
        if (prepared.hasVideo) return@withContext null
        val out = File(prepared.work, "artwork")
        val bytes = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(prepared.input.absolutePath)
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        if (bytes != null && bytes.isNotEmpty()) return@withContext runCatching { out.writeBytes(bytes); out }.getOrNull()
        val cover = prepared.streams.firstOrNull { it.cover } ?: return@withContext null
        val env = context.applicationInfo.nativeLibraryDir
        val ffmpeg = File(env, "libffmpeg.so")
        val picture = File(prepared.work, "artwork.jpg")
        val command = listOf(
            ffmpeg.absolutePath, "-hide_banner", "-y", "-i", prepared.input.absolutePath,
            "-map", "0:${cover.index}", "-frames:v", "1", picture.absolutePath
        )
        picture.takeIf { run(command, env) {} == null && it.length() > 0 }
    }

    /** Runs ffmpeg to the end; null on success, else its last lines without paths. */
    internal fun run(command: List<String>, env: String, onSeconds: (Double) -> Unit): String? {
        val started = try {
            ProcessBuilder(command).redirectErrorStream(true)
                .apply { environment()["LD_LIBRARY_PATH"] = env }
                .start()
        } catch (e: IOException) {
            return e.message ?: "ffmpeg did not start"
        }
        process = started
        if (stopped) started.destroy()
        val tail = ArrayDeque<String>()
        try {
            started.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val seconds = progressSeconds(line)
                    if (seconds != null) onSeconds(seconds)
                    else if ('=' !in line && line.isNotBlank()) {
                        tail.addLast(line)
                        if (tail.size > TAIL_LINES) tail.removeFirst()
                    }
                }
            }
        } catch (_: IOException) {
        }
        val code = runCatching { started.waitFor() }.getOrDefault(-1)
        return if (code == 0 || stopped) null
        else tail.joinToString("\n").replace(PATH_PREFIX, "").ifBlank { "ffmpeg exited with $code" }
    }

    /** The name the saved file got: a repeat of an existing name is numbered by the system. */
    internal fun savedName(context: Context, uri: Uri?): String? = uri?.let {
        runCatching {
            context.contentResolver.query(it, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { name -> name.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private val PATH_PREFIX = Regex("""(?:/[^/\s:]+)+/""")

    /** Saves [out]'s file to [tool]'s own folder; null when it could not be published. */
    internal suspend fun publish(context: Context, out: File, tool: ToolDir): Pair<String, Uri?>? {
        val kind = tool.kind
        val tree = SettingsRepository.getToolDir(context, tool).first().uri.takeIf { it.isNotBlank() }?.let { SdCards.ensureFolder(context, Uri.parse(it)) }
        var saved: Uri? = null
        if (tree != null && runCatching { MediaStoreHelper.moveToTree(context, out, tree) { saved = it } }.getOrDefault(false)) {
            return MediaStoreHelper.describeTree(tree) to saved
        }
        saved = null
        val final = runCatching {
            MediaStoreHelper.moveToPublicStorage(
                context, out, kind.relativePath, isMusic = kind == SaveKind.AUDIO
            ) { saved = it }
        }.getOrDefault(out)
        return if (final != out && saved != null) kind.display to saved else null
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
