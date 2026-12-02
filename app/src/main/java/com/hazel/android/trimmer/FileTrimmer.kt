package com.hazel.android.trimmer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.LocalTrim
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.StoragePaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Trims any video or audio file the user picks: a working copy, an ffmpeg stream copy of the
 * range, then the result is saved where downloads of its kind go. Its ffmpeg works outside
 * the download roots, so stopping or cleaning up a download never touches it.
 */
object FileTrimmer {

    class Picked(val name: String, val extension: String, val sizeBytes: Long, val durationSeconds: Double, val hasVideo: Boolean)

    sealed interface Result {
        class Saved(val fileName: String, val savedPath: String, val uri: Uri?, val isVideo: Boolean, val sizeBytes: Long) : Result
        class Failed(val message: String) : Result
        data object Stopped : Result
    }

    private const val TAIL_LINES = 20
    private val OUT_TIME = Regex("""^out_time_(?:us|ms)=(\d+)$""")

    @Volatile private var stopped = false
    @Volatile private var process: Process? = null

    /** True while an export is running, so its working files are not cleared under it. */
    @Volatile var running = false
        private set

    fun stop() {
        stopped = true
        process?.destroy()
    }

    /** Name, size, length and kind of [uri]; null when it cannot be read as media. */
    suspend fun inspect(context: Context, uri: Uri): Picked? = withContext(Dispatchers.IO) {
        runCatching {
            var name = ""
            var size = -1L
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0).orEmpty()
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            val extension = name.substringAfterLast('.', "").lowercase().takeIf { it.isNotBlank() && it.length <= 5 }
                ?: context.contentResolver.getType(uri)?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?: return@runCatching null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val video = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
                val audio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                if (ms <= 0L || (!video && !audio)) return@runCatching null
                Picked(name.ifBlank { "media.$extension" }, extension, size, ms / 1000.0, video)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    /**
     * Copies [uri], cuts [start]..[end] seconds by stream copy and saves the result.
     * [onProgress] gets 0..1 over the copy and the cut, weighted by the bytes each moves.
     */
    suspend fun export(
        context: Context,
        uri: Uri,
        picked: Picked,
        start: Double,
        end: Double,
        onProgress: (Float) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        stopped = false
        running = true
        val work = File(StoragePaths.tempTrims, "run-${System.currentTimeMillis()}")
        try {
            val out = File(work, "out").apply { mkdirs() }
            val input = File(work, "source.${picked.extension}")
            val kept = (end - start).coerceAtLeast(0.1)
            val cutShare = (kept / picked.durationSeconds).coerceIn(0.05, 1.0)
            val copyWeight = 1.0 / (1.0 + cutShare)

            if (!copy(context, uri, input, picked.sizeBytes) { onProgress((it * copyWeight).toFloat()) }) {
                return@withContext if (stopped) Result.Stopped else Result.Failed("read")
            }
            if (stopped) return@withContext Result.Stopped

            val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            if (!ffmpeg.exists()) return@withContext Result.Failed("ffmpeg is missing")
            val env = context.applicationInfo.nativeLibraryDir
            val streams = LocalTrim.streamsOf(ffmpeg, env, input)
            if (streams.none { !it.cover && (it.type == "Video" || it.type == "Audio") }) return@withContext Result.Failed("read")
            val hasVideo = streams.any { it.type == "Video" && !it.cover }

            val output = File(out, outputName(picked.name, picked.extension))
            val command = exportCommand(
                LocalTrim.trimCommand(ffmpeg.absolutePath, input.absolutePath, output.absolutePath, streams, start, end)
            )
            val failure = run(command, env) { done ->
                onProgress((copyWeight + (done / kept).coerceIn(0.0, 1.0) * (1 - copyWeight)).toFloat())
            }
            input.delete()
            when {
                stopped -> return@withContext Result.Stopped
                failure != null -> return@withContext Result.Failed(failure)
                output.length() <= 0L -> return@withContext Result.Failed("ffmpeg wrote nothing")
            }
            onProgress(1f)
            val size = output.length()
            val name = output.name
            publish(context, out, hasVideo)?.let { (path, saved) -> Result.Saved(name, path, saved, hasVideo, size) }
                ?: Result.Failed("save")
        } finally {
            process = null
            running = false
            runCatching { work.deleteRecursively() }
        }
    }

    /** `ffmpeg -progress` on stdout for a real percentage; stats off so only it and errors come out. */
    internal fun exportCommand(trim: List<String>): List<String> =
        trim.take(5) + listOf("-progress", "pipe:1", "-nostats") + trim.drop(5)

    /** Seconds written so far, from one `-progress` line; null for any other line. */
    internal fun progressSeconds(line: String): Double? =
        OUT_TIME.find(line.trim())?.groupValues?.get(1)?.toLongOrNull()?.let { it / 1_000_000.0 }

    /** "clip.mp4" becomes "clip (trim).mp4"; the save numbers a name that is taken. */
    internal fun outputName(sourceName: String, extension: String): String {
        val base = sourceName.substringBeforeLast('.').ifBlank { "media" }
            .replace(Regex("""[\\/:*?"<>|]"""), "_").take(120)
        return "$base (trim).$extension"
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

    /** Runs ffmpeg to the end; null on success, else its last lines without paths. */
    private fun run(command: List<String>, env: String, onSeconds: (Double) -> Unit): String? {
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

    private val PATH_PREFIX = Regex("""(?:/[^/\s:]+)+/""")

    /** Saves [out]'s file where downloads of its kind go; null when it could not be published. */
    private suspend fun publish(context: Context, out: File, isVideo: Boolean): Pair<String, Uri?>? {
        val dirs = SettingsRepository.getSaveDirs(context).first()
        val tree = (if (isVideo) dirs.video else dirs.audio).uri.takeIf { it.isNotBlank() }?.let(Uri::parse)
        var saved: Uri? = null
        if (tree != null && runCatching { MediaStoreHelper.moveToTree(context, out, tree) { saved = it } }.getOrDefault(false)) {
            return MediaStoreHelper.describeTree(tree) to saved
        }
        saved = null
        val final = runCatching {
            MediaStoreHelper.moveToPublicStorage(
                context, out, StoragePaths.downloadRelativePath(isAudio = !isVideo), isMusic = !isVideo
            ) { saved = it }
        }.getOrDefault(out)
        return if (final != out && saved != null) StoragePaths.downloadsDisplay(isAudio = !isVideo) to saved else null
    }
}
