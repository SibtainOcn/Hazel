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

import android.content.Context
import android.os.Build
import android.util.Log
import com.hazel.android.trimmer.CoverArt
import com.hazel.android.util.StagedFiles
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Trim after download: cuts the finished file in the work folder with the bundled ffmpeg by
 * stream copy, replacing it in place. Sidecar subtitles are cut to match. The video is encoded
 * again only when the keyframe before the start is far back ([planCut]).
 */
object LocalTrim {

    class Result(val ok: Boolean, val stopped: Boolean, val message: String = "")

    private const val WATCH_MS = 15_000L
    private const val LEGACY_POLL_MS = 250L
    private const val TAIL_CHARS = 2000
    private const val STALL_MS = 5 * 60_000L
    private const val TRIM_PREFIX = "hazel.trim."

    /** Written once the file is cut, so a resumed run never cuts it twice. A dot file: the save purges it. */
    internal const val DONE_MARKER = ".hazel.trimmed"
    private val ASS_SUBTITLES = setOf("ass", "ssa")
    private val TEXT_SUBTITLES = setOf("srt", "vtt") + ASS_SUBTITLES
    private val FORMAT_FRAGMENT = Regex("""\.f\d+[\w-]*\.\w+$""")

    @Volatile private var stopped = false
    @Volatile private var process: Process? = null

    /** Whether ffmpeg is running for a cut; a failed read can leave its finished process here. */
    val busy: Boolean get() = process?.let { runCatching { it.exitValue() }.isFailure } == true

    /** Called as each download starts, so a stop during it is never lost. */
    fun arm() {
        stopped = false
    }

    fun stop() {
        stopped = true
        process?.destroy()
    }

    fun trim(context: Context, dir: File, startSeconds: Double, endSeconds: Double): Result {
        if (stopped) return Result(false, true)
        val range = rangeKey(startSeconds, endSeconds)
        val marker = File(dir, DONE_MARKER)
        if (runCatching { marker.readText() == range }.getOrDefault(false)) return Result(true, false)

        val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpeg.exists()) return Result(false, false, "ffmpeg is missing")

        dir.listFiles()?.filter { it.name.startsWith(TRIM_PREFIX) }?.forEach { it.delete() }
        val source = mainMedia(dir) ?: return Result(false, false, "the downloaded file was not found")
        if (source.extension.isBlank()) return Result(false, false, "the downloaded file has no extension")

        val env = libraryPath(context)
        val streams = streamsOf(ffmpeg, env, source)
        if (streams.isEmpty()) return Result(false, false, "the downloaded file could not be read")
        val output = File(dir, TRIM_PREFIX + source.extension)
        val cutFile = File(dir, TRIM_PREFIX + "cut." + source.extension)
        val covered = if (CoverArt.kind(source.extension) == CoverArt.Kind.BLOCK) {
            blockCover(context, ffmpeg, env, dir, source, streams)
                ?.let { CoverArt.blockCommand(ffmpeg.absolutePath, cutFile.absolutePath, it.absolutePath, output.absolutePath) }
        } else {
            coverCommand(ffmpeg.absolutePath, cutFile.absolutePath, source.absolutePath, output.absolutePath, streams)
        }
        val first = if (covered != null) cutFile else output
        val keyframe = videoIndex(streams)?.let { keyframeBefore(ffmpeg, env, source, it, startSeconds) }
        val cut = planCut(startSeconds, keyframe, source.extension)
        var result = run(
            context,
            trimCommand(ffmpeg.absolutePath, source.absolutePath, first.absolutePath, streams, cut.start, endSeconds, cut.encodeVideo),
            env,
            first
        )
        if (!result.ok && !result.stopped && cut.encodeVideo) {
            first.delete()
            result = run(
                context,
                trimCommand(ffmpeg.absolutePath, source.absolutePath, first.absolutePath, streams, keyframe ?: startSeconds, endSeconds),
                env,
                first
            )
        }
        if (covered != null && result.ok && first.length() > 0L) {
            // A container that cannot take the cover back keeps the cut without it.
            val withCover = run(context, covered, env, output)
            if (withCover.ok || withCover.stopped) result = withCover
            else {
                output.delete()
                if (!cutFile.renameTo(output)) result = withCover
            }
        }
        cutFile.delete()
        dir.listFiles()?.filter { it.name.startsWith(TRIM_PREFIX + "cover") }?.forEach { it.delete() }
        if (!result.ok || output.length() <= 0L) {
            output.delete()
            return if (result.ok) Result(false, false, "ffmpeg wrote nothing") else result
        }
        if (!output.renameTo(source)) {
            output.delete()
            return Result(false, false, "could not replace the downloaded file")
        }
        runCatching { marker.writeText(range) }
        trimSidecarSubtitles(dir, cut.start, endSeconds)
        // The save takes the newest file as the download's name and size.
        source.setLastModified(System.currentTimeMillis())
        return Result(true, false)
    }

    /**
     * An Ogg or Opus cover is a tag, not a stream the muxer can copy back, so it is written as a
     * picture tag through an ffmetadata file. The picture keeps its own bytes; only one over
     * [EXACT_COVER_BYTES] is made a 1200 px JPEG. Null when there is no cover or it cannot be read.
     */
    private fun blockCover(context: Context, ffmpeg: File, env: String, dir: File, source: File, streams: List<Stream>): File? {
        val cover = streams.firstOrNull { it.cover } ?: return null
        val raw = File(dir, TRIM_PREFIX + "cover.img")
        val extract = listOf(
            ffmpeg.absolutePath, "-y", "-hide_banner", "-loglevel", "error", "-i", source.absolutePath,
            "-map", "0:${cover.index}", "-c", "copy", "-frames:v", "1", "-f", "image2", raw.absolutePath
        )
        if (!run(context, extract, env, raw).ok || raw.length() <= 0L) return null
        val block = raw.takeIf { it.length() <= EXACT_COVER_BYTES }?.let(CoverArt::exactBlock)
            ?: File(dir, TRIM_PREFIX + "cover.jpg").takeIf { CoverArt.importPicture(raw, it, CoverArt.Kind.STREAM) }
                ?.let(CoverArt::exactBlock)
            ?: return null
        return File(dir, TRIM_PREFIX + "cover.txt").takeIf { CoverArt.writeBlockMetadata(block, it) }
    }

    private const val EXACT_COVER_BYTES = 2L * 1024 * 1024

    private fun rangeKey(start: Double, end: Double) = "%.3f-%.3f".format(Locale.ROOT, start, end)

    internal class Stream(val index: Int, val type: String, val cover: Boolean)

    private val STREAM_LINE = Regex("""Stream #0:(\d+)\S*: (Video|Audio|Subtitle|Attachment|Data):""")

    /**
     * `ffmpeg -i`'s report read to the end, with tag text kept up to [budget] chars; the duration
     * and stream lines are kept past it, since long tags print before a file's cover stream.
     */
    internal fun readListing(reader: java.io.Reader, budget: Int = LISTING_BUDGET): String {
        val out = StringBuilder()
        val line = StringBuilder()
        fun flush() {
            val text = line.trimEnd('\r')
            if (out.length + text.length < budget || KEEP_LINE.containsMatchIn(text)) out.append(text).append('\n')
            line.setLength(0)
        }
        val buffer = CharArray(8192)
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            for (i in 0 until read) {
                val c = buffer[i]
                if (c == '\n') flush() else if (line.length < budget) line.append(c)
            }
        }
        if (line.isNotEmpty()) flush()
        return out.toString()
    }

    private const val LISTING_BUDGET = 64 * 1024
    private val KEEP_LINE = Regex("""^\s*(?:Stream #0:|Duration:|displaymatrix:|Display Matrix:)""")

    /** Streams as `ffmpeg -i` lists them; an embedded cover is tagged `(attached pic)`. */
    internal fun parseStreams(listing: String): List<Stream> = listing.lines().mapNotNull { line ->
        val m = STREAM_LINE.find(line) ?: return@mapNotNull null
        Stream(m.groupValues[1].toInt(), m.groupValues[2], "(attached pic)" in line)
    }

    /**
     * Streams are mapped by index, covers last with their flag set again: a remux drops it,
     * turning the cover into a second video track. Data tracks (mp4 chapter text) are rebuilt
     * by the muxer.
     */
    internal fun trimCommand(
        ffmpeg: String,
        source: String,
        output: String,
        streams: List<Stream>,
        startSeconds: Double,
        endSeconds: Double,
        encodeVideo: Boolean = false
    ): List<String> {
        val main = streams.filter { !it.cover && it.type != "Data" }
        val videos = main.count { it.type == "Video" }
        val lead = (startSeconds - SEEK_LEAD).coerceAtLeast(0.0)
        return buildList {
            addAll(listOf(ffmpeg, "-y", "-hide_banner", "-loglevel", "error"))
            addAll(listOf("-ss", seconds(lead), "-i", source))
            addAll(listOf("-ss", seconds(startSeconds - lead), "-t", seconds(endSeconds - startSeconds)))
            main.forEach { addAll(listOf("-map", "0:${it.index}")) }
            addAll(listOf("-map_metadata", "0", "-map_chapters", "0", "-c", "copy"))
            if (encodeVideo && videos > 0) addAll(videoEncoder(output))
            add(output)
        }
    }

    /**
     * An embedded cover is one picture at the file's start, so the cut's output-side seek drops
     * it. This lossless pass takes the [cut] and adds the covers back from [source], flagged as
     * covers again (a remux would make them a second video track). Null when there are none.
     */
    internal fun coverCommand(ffmpeg: String, cut: String, source: String, output: String, streams: List<Stream>): List<String>? {
        val covers = streams.filter { it.cover }.ifEmpty { return null }
        val videos = streams.count { !it.cover && it.type == "Video" }
        return buildList {
            addAll(listOf(ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-i", cut, "-i", source))
            addAll(listOf("-map", "0", "-map", "-0:d"))
            covers.forEach { addAll(listOf("-map", "1:${it.index}")) }
            addAll(listOf("-map_metadata", "0", "-map_chapters", "0", "-c", "copy"))
            covers.indices.forEach { addAll(listOf("-disposition:v:${videos + it}", "attached_pic")) }
            add(output)
        }
    }

    /**
     * How a cut starts. Copied packets from before the start would stay in the file as hidden
     * lead-in (players that skip the edit list show the old length), so the start is seeked on
     * the output side and a copy starts on a keyframe: the one at or just before the asked
     * start. When that keyframe is far back the video is encoded again from the exact start
     * (visually lossless); audio and every other stream are always copied.
     */
    internal class Cut(val start: Double, val encodeVideo: Boolean)

    internal fun planCut(start: Double, keyframe: Double?, extension: String): Cut = when {
        keyframe == null -> Cut(start, false)
        start - keyframe <= KEYFRAME_SNAP -> Cut(keyframe.coerceAtMost(start), false)
        extension.lowercase() in H264_CONTAINERS || extension.equals("webm", true) -> Cut(start, true)
        else -> Cut(keyframe, false)
    }

    /** What `-progress` adds to output time: the part of the start seeked on the output side. */
    internal fun outputSeek(start: Double): Double = start - (start - SEEK_LEAD).coerceAtLeast(0.0)

    internal fun videoIndex(streams: List<Stream>): Int? = streams.firstOrNull { it.type == "Video" && !it.cover }?.index

    /** The keyframe at or before [seconds] in stream [index], decoding keyframes only; null when unread. */
    internal fun keyframeBefore(ffmpeg: File, env: String, source: File, index: Int, seconds: Double): Double? = try {
        val p = ProcessBuilder(
            ffmpeg.absolutePath, "-hide_banner", "-ss", seconds(seconds), "-noaccurate_seek", "-skip_frame", "nokey",
            "-i", source.absolutePath, "-map", "0:$index", "-frames:v", "1", "-vf", "showinfo", "-f", "null", "-"
        ).redirectErrorStream(true).apply { environment()["LD_LIBRARY_PATH"] = env }.start()
        process = p
        val offset = p.inputStream.bufferedReader().useLines { lines ->
            lines.firstNotNullOfOrNull { PTS_TIME.find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
        }
        if (!waitFor(p, 30_000L)) p.destroy()
        process = null
        offset?.let { (seconds + it).coerceIn(0.0, seconds) }
    } catch (_: IOException) {
        null
    }

    /** The main video only, at a quality meant to look the same: H.264, or VP9 where WebM needs it. */
    private fun videoEncoder(output: String): List<String> =
        if (output.endsWith(".webm", ignoreCase = true)) {
            listOf("-c:v:0", "libvpx-vp9", "-crf", VP9_CRF, "-b:v:0", "0", "-deadline", "realtime", "-cpu-used", "5", "-row-mt", "1")
        } else {
            listOf("-c:v:0", "libx264", "-preset", "veryfast", "-crf", ENCODE_CRF)
        }

    private fun seconds(value: Double) = "%.3f".format(Locale.ROOT, value)
    private val PTS_TIME = Regex("pts_time:(-?[0-9.]+)")
    private const val SEEK_LEAD = 5.0
    private const val KEYFRAME_SNAP = 3.0
    private const val ENCODE_CRF = "17"
    private const val VP9_CRF = "20"
    private val H264_CONTAINERS = setOf("mp4", "m4v", "mov", "mkv", "3gp", "ts", "m2ts", "mts", "flv", "avi")

    internal fun streamsOf(ffmpeg: File, env: String, source: File): List<Stream> = parseStreams(listingOf(ffmpeg, env, source))

    /** `ffmpeg -i`'s report on [source]; blank when it could not be read. */
    internal fun listingOf(ffmpeg: File, env: String, source: File): String = try {
        val p = ProcessBuilder(ffmpeg.absolutePath, "-hide_banner", "-i", source.absolutePath)
            .redirectErrorStream(true)
            .apply { environment()["LD_LIBRARY_PATH"] = env }
            .start()
        val listing = p.inputStream.bufferedReader().use { readListing(it) }
        if (!waitFor(p, 30_000L)) p.destroy()
        listing
    } catch (_: Exception) {
        ""
    }

    /**
     * The finished media file: the newest that is not a fragment, part or side file, as the
     * save picks it. With "keep video" and audio extraction, the extracted audio is newest.
     */
    fun mainMedia(dir: File): File? = try {
        // Includes files in folders from the user's output template.
        StagedFiles.list(dir).map { it.file }
            .filter { f ->
                f.name != DONE_MARKER && f.name != BurnSubs.DONE_MARKER &&
                    !f.name.startsWith(TRIM_PREFIX) && !f.name.startsWith(BurnSubs.BURN_PREFIX) &&
                    !f.name.endsWith(".part") && !f.name.endsWith(".ytdl") && !f.name.endsWith(".temp") &&
                    f.extension.lowercase() !in CutProgress.SIDE_FILE_EXTENSIONS
            }
            .let { files -> files.filterNot { FORMAT_FRAGMENT.containsMatchIn(it.name) }.ifEmpty { files } }
            .maxWithOrNull(compareBy<File>({ it.lastModified() }, { it.length() }))
    } catch (_: Exception) {
        null
    }

    /** Best effort: a sidecar left uncut is only out of step, never a failed download. */
    private fun trimSidecarSubtitles(dir: File, start: Double, end: Double) {
        StagedFiles.list(dir).map { it.file }
            .filter { it.extension.lowercase() in TEXT_SUBTITLES }
            .forEach { sub ->
                try {
                    val ext = sub.extension.lowercase()
                    sub.writeText(
                        if (ext in ASS_SUBTITLES) SubtitleText.cutAss(sub.readText(), start, end)
                        else cutSubtitles(sub.readText(), ext == "srt", start, end)
                    )
                } catch (e: Exception) {
                    Log.w("Hazel", "Could not trim ${sub.name}: ${e.message}")
                }
            }
    }

    private val CUE_TIME = Regex("""((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})\s*-->\s*((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})(.*)""")
    private val INLINE_TIME = Regex("""<((?:\d+:)?\d{1,2}:\d{2}\.\d{3})>""")

    /**
     * SRT or WebVTT [text] cut to [start]..[end] seconds: cues outside are dropped, the rest
     * clipped and shifted to begin at zero. Blocks without a timing line (headers, styles) stay.
     */
    internal fun cutSubtitles(text: String, srt: Boolean, start: Double, end: Double): String {
        val blocks = text.replace("\r\n", "\n").trim().split(Regex("\n{2,}"))
        val kept = mutableListOf<String>()
        var index = 0
        for (block in blocks) {
            val lines = block.lines()
            val timing = lines.indexOfFirst { CUE_TIME.containsMatchIn(it) }
            if (timing < 0) {
                if (!srt) kept += block
                continue
            }
            val match = CUE_TIME.find(lines[timing]) ?: continue
            val from = seconds(match.groupValues[1]) ?: continue
            val to = seconds(match.groupValues[2]) ?: continue
            if (to <= start || from >= end) continue
            val line = stamp(maxOf(from, start) - start, srt) + " --> " +
                stamp(minOf(to, end) - start, srt) + match.groupValues[3]
            val body = lines.drop(timing + 1).map { cue ->
                INLINE_TIME.replace(cue) { m ->
                    val at = seconds(m.groupValues[1]) ?: return@replace m.value
                    "<" + stamp((at - start).coerceIn(0.0, end - start), false) + ">"
                }
            }
            kept += if (srt) (listOf((++index).toString(), line) + body).joinToString("\n")
            else (lines.take(timing) + line + body).joinToString("\n")
        }
        return kept.joinToString("\n\n", postfix = "\n")
    }

    private fun seconds(stamp: String): Double? {
        val parts = stamp.replace(',', '.').split(':')
        return try {
            when (parts.size) {
                3 -> parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toDouble()
                2 -> parts[0].toLong() * 60 + parts[1].toDouble()
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun stamp(value: Double, srt: Boolean): String {
        val millis = Math.round(value.coerceAtLeast(0.0) * 1000)
        val text = "%02d:%02d:%02d.%03d".format(
            Locale.ROOT, millis / 3_600_000, millis / 60_000 % 60, millis / 1000 % 60, millis % 1000
        )
        return if (srt) text.replace('.', ',') else text
    }

    private fun run(context: Context, command: List<String>, env: String, writes: File): Result {
        if (stopped) return Result(false, true)
        val started = try {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .apply { environment()["LD_LIBRARY_PATH"] = env }
                .start()
        } catch (e: Exception) {
            return Result(false, false, e.message ?: "ffmpeg did not start")
        }
        process = started
        if (stopped) started.destroy()
        val tail = StringBuilder()
        // Drained as it comes, or ffmpeg blocks once the pipe is full.
        val drain = thread(isDaemon = true, name = "hazel-trim-output") {
            try {
                started.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val read = reader.read(buffer)
                        if (read < 0) break
                        synchronized(tail) {
                            tail.append(buffer, 0, read)
                            if (tail.length > TAIL_CHARS * 2) tail.delete(0, tail.length - TAIL_CHARS)
                        }
                    }
                }
            } catch (_: IOException) {
            }
        }

        return try {
            var lastSize = -1L
            var lastChange = System.currentTimeMillis()
            var stalled = false
            while (!waitFor(started, WATCH_MS)) {
                val size = writes.length()
                val now = System.currentTimeMillis()
                if (size != lastSize) {
                    lastSize = size
                    lastChange = now
                } else if (now - lastChange > STALL_MS) {
                    stalled = true
                    started.destroy()
                }
            }
            val code = started.exitValue()
            drain.join(1_000L)
            when {
                stopped -> Result(false, true)
                stalled -> Result(false, false, "ffmpeg stopped making progress")
                code != 0 -> Result(false, false, clean(synchronized(tail) { tail.toString() }))
                else -> Result(true, false)
            }
        } catch (e: Exception) {
            started.destroy()
            Result(false, stopped, e.message ?: "ffmpeg stopped")
        } finally {
            process = null
        }
    }

    /** The last lines ffmpeg wrote, without file paths. */
    private fun clean(output: String): String =
        output.takeLast(TAIL_CHARS).trim().replace(PATH_PREFIX, "")

    private val PATH_PREFIX = Regex("""(?:/[^/\s:]+)+/""")

    /** `Process.waitFor(timeout)` needs Android 8; below it the exit is polled. */
    internal fun waitFor(
        p: Process,
        timeoutMs: Long,
        legacy: Boolean = false
    ): Boolean {
        if (!legacy && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        }
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (true) {
            try {
                p.exitValue()
                return true
            } catch (_: IllegalThreadStateException) {
            }
            val leftMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (leftMs <= 0) return false
            Thread.sleep(minOf(leftMs, LEGACY_POLL_MS))
        }
    }

    private fun libraryPath(context: Context): String = context.applicationInfo.nativeLibraryDir
}
