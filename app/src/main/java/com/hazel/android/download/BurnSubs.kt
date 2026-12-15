package com.hazel.android.download

import android.content.Context
import android.util.Log
import com.hazel.android.util.StagedFiles
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Burns one subtitle track into the finished video with the bundled ffmpeg, in the work folder,
 * replacing the file in place. Runs after the trim, so the subtitle is already cut to match.
 */
object BurnSubs {

    class Result(val ok: Boolean, val stopped: Boolean, val message: String = "", val burned: Boolean = false)

    internal const val BURN_PREFIX = "hazel.burn."

    /** Written once the subtitles are in the picture, so a resumed run never burns them twice. */
    internal const val DONE_MARKER = ".hazel.burned"

    /** What the subtitles filter reads; ttml, json3 and srv formats it cannot. */
    internal val BURNABLE = setOf("srt", "vtt", "ass", "ssa")

    private const val WATCH_MS = 15_000L
    private const val STALL_MS = 5 * 60_000L
    private const val TAIL_CHARS = 2000
    private const val LINE_CHARS = 1000
    private const val SPACE_MARGIN = 64L * 1024 * 1024
    private val SUBTITLE_FILES = BURNABLE + setOf("ttml", "srv1", "srv2", "srv3", "json3", "sbv")
    private val FASTSTART = setOf("mp4", "m4v", "mov")
    private val DURATION = Regex("""Duration:\s*(\d+):(\d{2}):(\d{2}(?:\.\d+)?)""")
    private val OUT_TIME = Regex("""^out_time_us=(\d+)""")
    private val PROGRESS_LINE = Regex("""^[a-z_]+=""")
    private val PATH_PREFIX = Regex("""(?:/[^/\s:]+)+/""")

    @Volatile private var stopped = false
    @Volatile private var process: Process? = null

    /** Called as each download starts, so a stop during it is never lost. */
    fun arm() {
        stopped = false
    }

    fun stop() {
        stopped = true
        process?.destroy()
    }

    /**
     * [wanted] is the ordered `--sub-langs` list the track was fetched with; the first file it
     * takes is burned. [cut] shifts it to a part fetched on its own, which yt-dlp leaves uncut.
     * Fetched subtitle files go once burned, unless [keepFiles]. No subtitle on disk saves the
     * video as it is.
     */
    fun burn(
        context: Context,
        dir: File,
        wanted: List<String>,
        keepFiles: Boolean,
        cut: ClosedFloatingPointRange<Double>?,
        onProgress: (Int) -> Unit
    ): Result {
        if (stopped) return Result(false, true)
        clearTemp(dir)
        val marker = File(dir, DONE_MARKER)
        if (marker.exists()) {
            // A resumed run fetches the subtitles again.
            if (!keepFiles) deleteSubtitles(dir)
            return Result(true, false, burned = true)
        }

        val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpeg.exists()) return Result(false, false, "ffmpeg is missing")
        val source = LocalTrim.mainMedia(dir) ?: return Result(false, false, "the downloaded file was not found")
        val folder = source.parentFile ?: return Result(false, false, "the downloaded file was not found")
        val base = source.nameWithoutExtension
        val subtitles = folder.listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in BURNABLE }
            .mapNotNull { file -> BurnLanguage.languageOf(file.name, base)?.let { it to file } }
            .sortedBy { it.first }
        val language = BurnLanguage.pickFile(subtitles.map { it.first }, wanted)
        val subtitle = subtitles.firstOrNull { it.first == language }?.second
        if (subtitle == null) {
            Log.i("Hazel", "Burn subtitles: none were fetched, saving the video as it is")
            if (!keepFiles) deleteSubtitles(dir)
            return Result(true, false)
        }

        val env = context.applicationInfo.nativeLibraryDir
        val listing = LocalTrim.listingOf(ffmpeg, env, source)
        val streams = LocalTrim.parseStreams(listing)
        if (LocalTrim.videoIndex(streams) == null) {
            if (!keepFiles) deleteSubtitles(dir)
            return Result(true, false)
        }
        // Zero is "unknown", not "full".
        if (folder.usableSpace in 1 until source.length() + SPACE_MARGIN) {
            return Result(false, false, "not enough free space to burn the subtitles")
        }

        val prepared = try {
            prepare(subtitle, folder, cut)
        } catch (_: Exception) {
            return Result(false, false, "the subtitles could not be read")
        }
        if (prepared == null) {
            Log.i("Hazel", "Burn subtitles: no lines to show, saving the video as it is")
            if (!keepFiles) deleteSubtitles(dir)
            return Result(true, false)
        }
        val output = File(folder, BURN_PREFIX + source.extension)
        val cover = if (output.extension.lowercase(Locale.ROOT) == "mkv") coverFile(ffmpeg, env, source, folder, listing, streams) else null
        val fonts = fontsConfig(context)
        val result = run(
            burnCommand(ffmpeg.absolutePath, source.absolutePath, output.absolutePath, prepared.name, streams, cover?.name),
            env, fonts, folder, output, duration(listing), onProgress
        )
        prepared.delete()
        cover?.delete()
        if (!result.ok || output.length() <= 0L) {
            output.delete()
            return if (result.ok) Result(false, false, "ffmpeg wrote nothing") else result
        }
        if (!output.renameTo(source)) {
            output.delete()
            return Result(false, false, "could not replace the downloaded file")
        }
        if (!keepFiles) deleteSubtitles(dir)
        runCatching { marker.writeText(language.orEmpty()) }
        // The save takes the newest file as the download's name and size.
        source.setLastModified(System.currentTimeMillis())
        return Result(true, false, burned = true)
    }

    /**
     * The track as the filter reads it, under a plain name in the video's folder: ffmpeg runs
     * there, so no path has to survive the filter's escaping. WebVTT becomes SRT. Emoji go, since
     * the phone's only emoji font is in colour, which the filter draws as empty boxes. Null when
     * no line is left to show.
     */
    private fun prepare(subtitle: File, folder: File, cut: ClosedFloatingPointRange<Double>?): File? {
        val ext = subtitle.extension.lowercase(Locale.ROOT)
        var text = subtitle.readText().removePrefix("﻿")
        val kind = when (ext) {
            "vtt" -> "srt".also { text = SubtitleText.vttToSrt(text) }
            "ssa" -> "ass"
            else -> ext
        }
        if (cut != null) {
            text = if (kind == "ass") SubtitleText.cutAss(text, cut.start, cut.endInclusive)
            else LocalTrim.cutSubtitles(text, true, cut.start, cut.endInclusive)
        }
        text = SubtitleText.withoutEmoji(text)
        if (!SubtitleText.hasCues(text, kind == "ass")) return null
        return File(folder, BURN_PREFIX + "sub." + kind).apply { writeText(text) }
    }

    /**
     * The main video goes through the filter; audio and other video tracks are copied, covers
     * with their flag set again. Subtitle and data tracks are left out, and attachments but in mkv.
     */
    internal fun burnCommand(
        ffmpeg: String,
        source: String,
        output: String,
        subtitle: String,
        streams: List<LocalTrim.Stream>,
        mkvCover: String? = null
    ): List<String> {
        val main = LocalTrim.videoIndex(streams)
        val others = streams.filter { !it.cover && it.index != main && (it.type == "Video" || it.type == "Audio") }
        val mkv = output.substringAfterLast('.').lowercase(Locale.ROOT) == "mkv"
        // Matroska keeps its cover, and an ASS track's fonts, as attachments; its writer turns a
        // flagged cover stream into a video track, so the cover goes back in as a file.
        val covers = if (mkv) emptyList() else streams.filter { it.cover }
        val attachments = if (mkv) streams.filter { it.type == "Attachment" } else emptyList()
        val videos = 1 + others.count { it.type == "Video" }
        val webm = output.endsWith(".webm", ignoreCase = true)
        return buildList {
            addAll(listOf(ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-nostats", "-progress", "pipe:1"))
            addAll(listOf("-i", source))
            add("-map"); add("0:$main")
            others.forEach { add("-map"); add("0:${it.index}") }
            covers.forEach { add("-map"); add("0:${it.index}") }
            attachments.forEach { add("-map"); add("0:${it.index}") }
            addAll(listOf("-map_metadata", "0", "-map_chapters", "0", "-c", "copy"))
            addAll(listOf("-filter:v:0", "subtitles=$subtitle,format=yuv420p"))
            if (webm) {
                addAll(listOf("-c:v:0", "libvpx-vp9", "-crf", "20", "-b:v:0", "0", "-deadline", "realtime", "-cpu-used", "5", "-row-mt", "1"))
            } else {
                addAll(listOf("-c:v:0", "libx264", "-preset", "veryfast", "-crf", "20"))
            }
            covers.indices.forEach { addAll(listOf("-disposition:v:${videos + it}", "attached_pic")) }
            if (mkv && mkvCover != null) {
                val ext = mkvCover.substringAfterLast('.')
                val t = "-metadata:s:t:${attachments.size}"
                addAll(listOf("-attach", mkvCover, t, "mimetype=image/${if (ext == "jpg") "jpeg" else ext}", t, "filename=cover.$ext"))
            }
            if (output.substringAfterLast('.').lowercase(Locale.ROOT) in FASTSTART) addAll(listOf("-movflags", "+faststart"))
            add(output)
        }
    }

    /**
     * An mkv's cover copied out as the picture it is, to attach again; null when it has none
     * or the copy fails, and the burned file then goes without it.
     */
    private fun coverFile(ffmpeg: File, env: String, source: File, folder: File, listing: String, streams: List<LocalTrim.Stream>): File? {
        val cover = streams.firstOrNull { it.cover } ?: return null
        val codec = Regex("""Stream #0:${cover.index}\S*: Video: (\w+)""").find(listing)?.groupValues?.get(1)
        val file = File(folder, BURN_PREFIX + "cover." + when (codec) { "png" -> "png"; "webp" -> "webp"; else -> "jpg" })
        val copied = run(
            listOf(ffmpeg.absolutePath, "-y", "-hide_banner", "-loglevel", "error", "-i", source.absolutePath,
                "-map", "0:${cover.index}", "-c", "copy", "-frames:v", "1", "-f", "image2", file.absolutePath),
            env, null, folder, file, 0.0
        ) {}
        if (copied.ok && file.length() > 0L) return file
        file.delete()
        Log.w("Hazel", "Burn subtitles: the mkv cover could not be kept")
        return null
    }

    internal fun duration(listing: String): Double {
        val m = DURATION.find(listing) ?: return 0.0
        return m.groupValues[1].toLong() * 3600 + m.groupValues[2].toLong() * 60 + m.groupValues[3].toDouble()
    }

    /**
     * The ffmpeg build ships no font setup, so libass would find no font. This one points it at
     * the phone's own fonts, with its cache in the app's cache. Null when it cannot be written.
     */
    private fun fontsConfig(context: Context): File? = try {
        val root = File(context.cacheDir, "fontconfig").apply { mkdirs() }
        val file = File(root, "fonts.conf")
        val cache = File(root, "cache").absolutePath
        val text = listOf(
            "<?xml version=\"1.0\"?>",
            "<!DOCTYPE fontconfig SYSTEM \"fonts.dtd\">",
            "<fontconfig>",
            "<dir>/system/fonts</dir>",
            "<dir>/product/fonts</dir>",
            "<cachedir>$cache</cachedir>",
            "<alias><family>Arial</family><prefer><family>Roboto</family></prefer></alias>",
            "</fontconfig>"
        ).joinToString("\n")
        if (!file.exists() || file.readText() != text) file.writeText(text)
        file
    } catch (_: IOException) {
        Log.w("Hazel", "Burn subtitles: no font setup")
        null
    }

    private fun run(
        command: List<String>,
        env: String,
        fonts: File?,
        folder: File,
        writes: File,
        duration: Double,
        onProgress: (Int) -> Unit
    ): Result {
        if (stopped) return Result(false, true)
        val started = try {
            ProcessBuilder(command)
                .directory(folder)
                .redirectErrorStream(true)
                .apply {
                    environment()["LD_LIBRARY_PATH"] = env
                    if (fonts != null) environment()["FONTCONFIG_FILE"] = fonts.absolutePath
                }
                .start()
        } catch (e: Exception) {
            return Result(false, false, e.message ?: "ffmpeg did not start")
        }
        process = started
        if (stopped) started.destroy()
        val tail = StringBuilder()
        val lastSign = AtomicLong(System.currentTimeMillis())
        // Drained as it comes, or ffmpeg blocks once the pipe is full.
        val drain = thread(isDaemon = true, name = "hazel-burn-output") {
            var percent = -1
            val line = StringBuilder()
            fun take() {
                val text = line.toString().trimEnd('\r')
                line.setLength(0)
                lastSign.set(System.currentTimeMillis())
                val time = OUT_TIME.find(text)?.groupValues?.get(1)?.toLongOrNull()
                if (time != null) {
                    if (duration > 0) {
                        val next = (time / 1e6 / duration * 100).toInt().coerceIn(0, 99)
                        if (next != percent) {
                            percent = next
                            onProgress(next)
                        }
                    }
                } else if (!PROGRESS_LINE.containsMatchIn(text)) {
                    synchronized(tail) {
                        tail.append(text).append('\n')
                        if (tail.length > TAIL_CHARS * 2) tail.delete(0, tail.length - TAIL_CHARS)
                    }
                }
            }
            try {
                started.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val read = reader.read(buffer)
                        if (read < 0) break
                        for (i in 0 until read) {
                            val c = buffer[i]
                            if (c == '\n') take() else if (line.length < LINE_CHARS) line.append(c)
                        }
                    }
                    if (line.isNotEmpty()) take()
                }
            } catch (_: IOException) {
            }
        }

        return try {
            var lastSize = -1L
            var stalled = false
            while (!LocalTrim.waitFor(started, WATCH_MS)) {
                val size = writes.length()
                if (size != lastSize) {
                    lastSize = size
                    lastSign.set(System.currentTimeMillis())
                } else if (System.currentTimeMillis() - lastSign.get() > STALL_MS) {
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
    private fun clean(output: String): String = output.takeLast(TAIL_CHARS).trim().replace(PATH_PREFIX, "")

    private fun clearTemp(dir: File) {
        runCatching { StagedFiles.list(dir).map { it.file }.filter { it.name.startsWith(BURN_PREFIX) }.forEach { it.delete() } }
    }

    /** The subtitle files fetched for the burn, so the save does not publish them. */
    private fun deleteSubtitles(dir: File) {
        runCatching {
            StagedFiles.list(dir).map { it.file }
                .filter { it.extension.lowercase(Locale.ROOT) in SUBTITLE_FILES }
                .forEach { it.delete() }
        }
    }
}
