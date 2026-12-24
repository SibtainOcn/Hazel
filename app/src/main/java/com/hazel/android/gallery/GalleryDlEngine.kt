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

package com.hazel.android.gallery

import android.content.Context
import android.net.Uri
import android.util.Log
import com.hazel.android.data.CookieRepository
import com.hazel.android.data.SaveKind
import com.hazel.android.data.SettingsRepository
import com.hazel.android.data.SiteKey
import com.hazel.android.data.SiteKeyRepository
import com.hazel.android.download.AdvancedSettingsStore
import com.hazel.android.download.NetworkProxy
import com.hazel.android.download.YtDlpEngine
import com.hazel.android.runtime.EngineRuntime
import com.hazel.android.runtime.EngineSpares
import com.hazel.android.runtime.RunCookies
import com.hazel.android.update.GalleryDlUpdater
import com.hazel.android.util.CaptionMetadata
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.StoragePaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The one door every gallery-dl run goes through.
 *
 * Runs hold the yt-dlp engine's shared lock: gallery-dl imports yt-dlp from the live zip
 * for the videos it hands over, and that zip is only replaced while nothing reads it.
 * Cancelling the calling coroutine ends the process and any ffmpeg it started.
 */
object GalleryDlEngine {

    private const val TAG = "HazelGallery"
    private const val LOG_TAIL_CHARS = 16_000
    private const val LISTING_MAX_CHARS = 16 * 1024 * 1024
    private const val SKIPPED_PREFIX = "# "

    /** Sites gallery-dl itself paces, in seconds, by its name for them. */
    private val SLOW_SITES = mapOf(
        "instagram" to 6..12, "bilibili" to 3..6, "exhentai" to 3..6, "behance" to 2..4,
        "imagefap" to 2..4, "nijie" to 2..4, "pholder" to 2..4
    )

    /**
     * Posts read when only a link's first post is used: two still tell a feed (search, board,
     * tag) from a single post, and the rest of the feed is never fetched.
     */
    const val FIRST_POST_LIMIT = 2
    private const val ARCHIVE_FILE = "gallery-dl-archive.sqlite3"

    /** The record of posts already saved, used by Skip already downloaded. */
    fun archiveFile(context: Context): File = File(context.filesDir, ARCHIVE_FILE)

    /** Forgets every saved post. Blocking; true when nothing is left. */
    fun clearArchive(context: Context): Boolean {
        val main = archiveFile(context)
        return listOf(main, File(main.path + "-journal"), File(main.path + "-wal"), File(main.path + "-shm"))
            .all { !it.exists() || it.delete() }
    }

    /**
     * Every file of the post at [url]. With [postLimit], the link is a search, profile or tag
     * page, and the files of its first [postLimit] posts are read.
     */
    suspend fun list(context: Context, url: String, postLimit: Int? = null): GalleryListing {
        val output = GalleryLinkOutput(listOf(url), LISTING_MAX_CHARS)
        val view = viewNow(context)
        run(context, listOf(url), listArgs(postLimit), view) { line -> output.feed(line) }
        // A download usually follows a read: have gallery-dl loaded for it.
        EngineSpares.warm(context, SPARE)
        return read(context, url, output.part(0), view).getOrThrow()
    }

    /**
     * Reads several links, one gallery-dl run per site (each with that site's sign-in), and
     * hands [onLink] each link's listing or failure in turn, as soon as its part is read.
     */
    suspend fun listEach(
        context: Context,
        urls: List<String>,
        postLimit: Int? = null,
        onLink: suspend (url: String, result: Result<GalleryListing>) -> Unit
    ) {
        val view = viewNow(context)
        urls.distinct().groupBy { Uri.parse(it).host.orEmpty().lowercase().removePrefix("www.") }.values.forEach { group ->
            coroutineScope {
                val output = GalleryLinkOutput(group, LISTING_MAX_CHARS)
                val closed = Channel<Int>(Channel.UNLIMITED)
                val reading = async {
                    try {
                        run(context, group, listArgs(postLimit), view) { line -> output.feed(line)?.let(closed::trySend) }
                        null
                    } catch (e: GalleryDlException) {
                        e
                    } finally {
                        closed.close()
                    }
                }
                val handed = BooleanArray(group.size)
                for (index in closed) {
                    handed[index] = true
                    onLink(group[index], read(context, group[index], output.part(index), view))
                }
                val failure = reading.await()
                group.indices.filterNot { handed[it] }.forEach { index ->
                    onLink(group[index], read(context, group[index], output.part(index), view, failure))
                }
            }
        }
        EngineSpares.warm(context, SPARE)
    }

    private fun listArgs(postLimit: Int?): List<String> =
        if (postLimit == null) listOf("--dump-json")
        else listOf("--resolve-json", "--post-range", "1-$postLimit", "--child-range", "1-$postLimit")

    /**
     * The listing in [text], read off the main thread. Without one, the run's [failure] (an
     * unreadable link makes the whole run exit with an error) or else an unsupported link.
     */
    private suspend fun read(
        context: Context,
        url: String,
        text: String?,
        view: GalleryView,
        failure: GalleryDlException? = null
    ): Result<GalleryListing> = try {
        if (text == null) throw failure ?: GalleryDlException(GalleryDlException.Kind.UNSUPPORTED, "no listing")
        val listing = withContext(Dispatchers.Default) { GalleryListing.parse(text, view) }
        val error = listing.error
        if (error != null && listing.isEmpty) throw readError(context, url, error)
        if (!listing.isEmpty) noteKey(context, url, refused = false)
        Result.success(listing)
    } catch (e: GalleryDlException) {
        Result.failure(e)
    }

    /**
     * What a read that stopped on [error] means. Sites that turn away anonymous readers say so
     * in many ways (X's "Unavailable", Reddit's "blocked by network security"): without a
     * sign-in for the site, anything that is not plainly gone or unsupported asks for one. With
     * one, a refusal asks to sign in again.
     */
    private suspend fun readError(context: Context, url: String, error: Pair<String, String>): GalleryDlException {
        val (name, message) = error
        val raw = "$name: $message"
        val key = SiteKeyRepository.activeFor(context, url)
        val detail = GalleryLogs.redact(raw, secretsOf(key))
        val found = GalleryDlException.classifyError(name, message)
        val kind = if (KeySite.of(url) != null) {
            GalleryDlException.withKey(found, raw, sent = key != null)
        } else {
            val signedIn = CookieRepository.signsIn(context.applicationContext, listOf(url)).first()
            GalleryDlException.withSignIn(found, raw, signedIn)
        }
        if (kind == GalleryDlException.Kind.KEY_REFUSED) noteKey(context, url, refused = true)
        return GalleryDlException(kind, detail, log = detail)
    }

    /** Keeps whether the site of [url] took its saved key, for the key's sheet and row. */
    private suspend fun noteKey(context: Context, url: String, refused: Boolean) {
        SiteKeyRepository.activeFor(context, url)?.let { SiteKeyRepository.mark(context, it, refused) }
    }

    /** What must not reach a log: the values as sent, and as an address would carry them. */
    private fun secretsOf(key: SiteKey?): List<String> =
        key?.values?.values.orEmpty().flatMap { listOf(it, Uri.encode(it)) }.distinct()

    /**
     * Downloads the post at [url] into the gallery save folder: only the files at [indexes]
     * (counted from 1) when given, else all of them; with [files], those file addresses instead.
     * [name] is what a zip or caption file is called. [onFetched] gets the count of files fetched
     * so far, [onSaved] each file once it is in the save folder. Returns how many were saved.
     *
     * A run that fails part way still saves the files it finished, hands [onPartSaved] the marks
     * a retry passes back as [fetched] to get only the rest, and then fails.
     */
    suspend fun download(
        context: Context,
        url: String,
        indexes: List<Int>? = null,
        options: GalleryOptions? = null,
        files: List<String>? = null,
        name: String = "",
        author: String = "",
        /** The post's caption: written into the images when the options ask, and saved as a text file with [saveCaption]. */
        caption: String = "",
        saveCaption: Boolean = false,
        /** False when only the caption is saved. */
        media: Boolean = true,
        /** What the list the files were picked from was read under; the settings when null. */
        view: GalleryView? = null,
        fetched: List<String> = emptyList(),
        onPartSaved: (List<String>) -> Unit = {},
        onFetched: (Int) -> Unit = {},
        onSaved: (Uri) -> Unit = {}
    ): Int {
        val chosen = options ?: SettingsRepository.getGalleryOptions(context).first()
        val incognito = SettingsRepository.getIncognito(context).first()
        val archive = archiveFile(context).takeIf { chosen.skipDownloaded && !incognito }
        val hadArchive = archive?.isFile == true
        val record = GalleryRunRecord(File(context.cacheDir, GalleryRunRecord.FILE_NAME))
        val work = File(StoragePaths.tempDownloads, "gallery-${UUID.randomUUID()}")
        try {
            if (!work.mkdirs()) throw GalleryDlException(GalleryDlException.Kind.SETUP, "no work folder")
            val direct = !files.isNullOrEmpty()
            val args = buildList {
                add("--directory"); add(work.absolutePath)
                if (!direct && !indexes.isNullOrEmpty()) { add("--range"); add(indexes.sorted().joinToString(",")) }
                addAll(speedArgs(SettingsRepository.getSpeedLimit(context).first()))
                addAll(chosen.toArgs(record.file, direct, author))
            }
            val finished = HashSet<String>()
            var failure: GalleryDlException? = null
            if (media) {
                withContext(Dispatchers.IO) { record.begin(archive, fetched) }
                var count = 0
                try {
                    run(context, files?.takeIf { direct } ?: listOf(url), args, view) { line ->
                        finished += File(line).name
                        onFetched(++count)
                    }
                } catch (e: GalleryDlException) {
                    withContext(Dispatchers.IO) { dropUnfinished(work, finished) }
                    if (work.list().isNullOrEmpty()) throw e
                    failure = e
                }
                if (!direct && count > 0 && failure == null) noteKey(context, url, refused = false)
            }
            withContext(Dispatchers.IO) {
                if (chosen.embedCaption && caption.isNotBlank()) {
                    work.walkTopDown().filter { it.isFile && CaptionMetadata.canEmbed(it) }.forEach { file ->
                        runCatching { CaptionMetadata.embed(file, caption) }
                            .onFailure { Log.w(TAG, "Caption not written into ${file.extension}", it) }
                    }
                }
                if (saveCaption && caption.isNotBlank()) File(work, captionFileName(name)).writeText(caption)
                if (chosen.packZip && media) {
                    // Files that could not be packed, for want of space say, are saved as they are.
                    runCatching { GalleryZip.pack(work, fileStem(name, "gallery")) }
                        .onFailure { Log.w(TAG, "Not packed into a zip", it) }
                }
            }
            val saved = moveToSaveFolder(context, work, onSaved)
            withContext(Dispatchers.IO) {
                if (failure != null) onPartSaved(if (archive == null) record.entries() else emptyList())
                // A record cleared while this ran stays cleared.
                if (media && archive != null && archive.isFile == hadArchive) record.keepAs(archive)
            }
            failure?.let { throw it }
            return saved
        } finally {
            // A cancelled job would skip a cleanup that can be cancelled itself.
            withContext(NonCancellable + Dispatchers.IO) {
                work.deleteRecursively()
                record.discard()
            }
        }
    }

    /** Leaves in [work] only the [finished] files and their metadata files: a failed run also leaves pieces. */
    internal fun dropUnfinished(work: File, finished: Set<String>) {
        work.listFiles()?.forEach { if (it.name !in finished && it.name.removeSuffix(".json") !in finished) it.deleteRecursively() }
    }

    /** A text file name for [title]: no path characters, a short readable stem. */
    internal fun captionFileName(title: String): String =
        fileStem(title, "caption") + ".txt"

    private fun fileStem(title: String, blank: String): String =
        title.replace(Regex("""[\\/:*?"<>|\n\r\t]"""), " ").trim().take(80).trim().ifBlank { blank }

    /** Saves [text] as [name].txt in the gallery save folder, as a download would. True when it landed. */
    suspend fun saveCaptionText(context: Context, name: String, text: String): Boolean {
        val work = File(StoragePaths.tempDownloads, "caption-${UUID.randomUUID()}")
        return try {
            withContext(Dispatchers.IO) {
                if (!work.mkdirs()) return@withContext false
                File(work, captionFileName(name)).writeText(text)
                true
            } && moveToSaveFolder(context, work) {} > 0
        } catch (e: Exception) {
            Log.w(TAG, "Caption text not saved", e)
            false
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { work.deleteRecursively() }
        }
    }

    /** Moves everything in [work] into the gallery save folder; [onSaved] gets each file. Returns how many. */
    private suspend fun moveToSaveFolder(context: Context, work: File, onSaved: (Uri) -> Unit): Int {
        val target = SettingsRepository.getSaveDirs(context).first().of(SaveKind.GALLERY)
        return withContext(Dispatchers.IO) {
            var saved = 0
            val count: (Uri) -> Unit = { saved++; onSaved(it) }
            val inTree = target.isCustom && runCatching {
                MediaStoreHelper.moveToTree(context, work, Uri.parse(target.uri), onMoved = count)
            }.onFailure { Log.w(TAG, "Picked gallery folder failed, using the built-in one", it) }
                .getOrDefault(false)
            if (!inTree) {
                // The work folder is deleted after this, so whatever Downloads refuses is kept, not lost.
                val kept = com.hazel.android.util.KeptDownloads.dirBeside(work.parentFile ?: StoragePaths.tempDownloads)
                MediaStoreHelper.moveToPublicStorage(
                    context, work, StoragePaths.DOWNLOAD_GALLERY_RELATIVE_PATH, keepTo = kept, onMoved = count
                )
            }
            saved
        }
    }

    /** The speed limit from Preferences > Downloads, spelled the way yt-dlp and gallery-dl both read it. */
    internal fun speedArgs(limit: String): List<String> =
        limit.trim().takeIf { it.isNotEmpty() }?.let { listOf("--limit-rate", it) }.orEmpty()

    /**
     * Pause between requests from Advanced. Given as an option rather than --sleep-request, which
     * would also shorten the longer pause a site needs; [SLOW_SITES] keep theirs.
     */
    internal fun pauseArgs(seconds: Int): List<String> {
        if (seconds <= 0) return emptyList()
        val kept = SLOW_SITES.filterValues { it.first > seconds }
            .map { (site, pause) -> "extractor.$site.sleep-request=${pause.first}-${pause.last}" }
        return (listOf("extractor.sleep-request=$seconds") + kept).flatMap { listOf("--option", it) }
    }

    /** Runs gallery-dl on [urls] listing or taking what [view] shows, or what the settings say now when null. */
    private suspend fun run(context: Context, urls: List<String>, extra: List<String>, view: GalleryView?, onLine: (String) -> Unit) {
        val app = context.applicationContext
        val access = CookieRepository.accessFor(app, urls.first())
        val key = SiteKeyRepository.activeFor(app, urls.first())
        val preferences = (view ?: viewNow(app)).toArgs()
        val forceIpv4 = SettingsRepository.getForceIpv4(app).first()
        coroutineScope {
            val running = AtomicReference<Process?>()
            val job = coroutineContext[Job]
            val work = async(Dispatchers.IO) {
                val runtime = PythonRuntime.ready(app)
                val command = buildList {
                    add(runtime.python.absolutePath)
                    add("-c"); add(RUN)
                    addAll(fixedOptions(app, runtime))
                    access.cookieFile?.let { add("--cookies"); add(it.absolutePath) }
                    access.userAgent.takeIf { access.hasCookies && it.isNotBlank() }?.let { add("--user-agent"); add(it) }
                    NetworkProxy.current()?.let { add("--proxy"); add(it.url) }
                    if (forceIpv4) add("--force-ipv4")
                    addAll(pauseArgs(AdvancedSettingsStore.ready().sleepRequestsSeconds))
                    key?.let { addAll(it.site.options(it.values)) }
                    addAll(preferences)
                    addAll(extra)
                    add("--")
                    addAll(urls)
                }
                val secrets = listOfNotNull(access.cookieFile?.absolutePath) + secretsOf(key)
                try {
                    YtDlpEngine.shared { EngineSpares.tracked {
                        RunCookies.of(command) { EngineRuntime.newRunCookies(app) }.use { cookies ->
                            execute(app, runtime, cookies.args, running, job, secrets + listOfNotNull(cookies.file?.absolutePath), onLine)
                        }
                    } }
                } catch (e: GalleryDlException) {
                    val kind = when {
                        KeySite.of(urls.first()) != null -> GalleryDlException.withKey(e.kind, e.detail, sent = key != null)
                        access.hasCookies -> GalleryDlException.withSignIn(e.kind, e.detail, signedIn = true)
                        else -> e.kind
                    }
                    if (kind == GalleryDlException.Kind.KEY_REFUSED) noteKey(app, urls.first(), refused = true)
                    throw if (kind == e.kind) e else GalleryDlException(kind, e.detail, e, e.log)
                } finally {
                    // A gallery-dl update fetched during this run goes live once nothing runs.
                    runCatching { GalleryDlUpdater.applyStagedUpdate(app) }
                }
            }
            try {
                work.await()
            } catch (e: CancellationException) {
                running.get()?.let(EngineRuntime::killGroup)
                YtDlpEngine.killStrayFfmpeg()
                throw e
            }
        }
    }

    private suspend fun viewNow(context: Context) = GalleryView(
        show = SettingsRepository.getGalleryShow(context).first(),
        reposts = !SettingsRepository.getGallerySkipReposts(context).first(),
        quotes = SettingsRepository.getGalleryXQuotes(context).first()
    )

    /** The downloaded gallery-dl update first, then the bundled one, then yt-dlp for post videos. */
    private fun importPath(context: Context, runtime: PythonRuntime, wheel: File? = GalleryDlUpdater.liveWheel(context)): List<File> =
        listOfNotNull(wheel, GalleryDlPayload.file(context), runtime.ytDlp.takeIf { it.isFile })

    /**
     * Whether gallery-dl from [wheel] starts here and reports [version]. Runs outside the engine
     * lock, so only call it while that lock is held exclusively, as an update swap does.
     */
    internal fun probe(context: Context, wheel: File, version: String): Boolean = runCatching {
        val runtime = PythonRuntime.ready(context)
        val builder = ProcessBuilder(runtime.python.absolutePath, "-c", PROBE).redirectErrorStream(true)
        runtime.applyTo(builder.environment(), importPath = importPath(context, runtime, wheel))
        val process = builder.start()
        try {
            process.outputStream.close()
            if (!com.hazel.android.util.Processes.waitFor(process, PROBE_TIMEOUT_S, TimeUnit.SECONDS)) return@runCatching false
            val output = process.inputStream.bufferedReader().readText()
            val reported = output.lines().map { it.trim() }.lastOrNull { it.isNotEmpty() }
            if (reported != version) Log.w(TAG, "gallery-dl probe: ${output.takeLast(400)}")
            process.exitValue() == 0 && reported == version
        } finally {
            com.hazel.android.util.Processes.kill(process)
        }
    }.getOrDefault(false)

    /** What a spare gallery-dl must have been started with to serve a run now. */
    internal fun importKey(context: Context): String =
        importPath(context, PythonRuntime.ready(context)).joinToString(":") { "${it.absolutePath}@${it.lastModified()}" }

    /** A gallery-dl spare: gallery-dl loaded in its own session, waiting for its arguments. */
    internal val SPARE = EngineSpares.Starter(
        EngineSpares.Engine.GALLERY,
        key = ::importKey,
        start = { context, temp ->
            val runtime = PythonRuntime.ready(context)
            val stderr = GalleryLogs.rawFile(GalleryLogs.dir(context))
            val builder = ProcessBuilder(runtime.python.absolutePath, "-c", SPARE_BOOT)
            runtime.applyTo(builder.environment(), importPath = importPath(context, runtime), tempDir = temp)
            try {
                com.hazel.android.util.Processes.startWithErrorTo(builder, stderr) to stderr
            } catch (e: Exception) {
                stderr.delete()
                throw e
            }
        }
    )

    /**
     * Loads gallery-dl, then waits for one line of JSON arguments and runs as `python -m gallery_dl`
     * would. The line is read from the byte stream: gallery-dl reconfigures stdin, which fails once
     * its text layer has been read.
     */
    private const val SPARE_BOOT = GalleryLinkOutput.RUN_PREFIX + "import json\n" +
        "args = json.loads(sys.stdin.buffer.readline() or b'null')\n" +
        "if args is None: sys.exit(0)\n" +
        "sys.argv = ['gallery-dl'] + args\n" +
        "sys.exit(gallery_dl.main())"

    private const val PROBE ="import gallery_dl, gallery_dl.extractor, gallery_dl.job, gallery_dl.version as v; print(v.__version__)"
    private const val PROBE_TIMEOUT_S = 60L

    /** `python -c RUN` at the head of every run's command; a spare gets what follows. */
    private const val COMMAND_PREFIX = 3
    private const val RUN = GalleryLinkOutput.RUN_PREFIX + "sys.exit(gallery_dl.main())"

    private fun fixedOptions(context: Context, runtime: PythonRuntime): List<String> = listOf(
        "--config-ignore",
        "--cache-file", File(context.cacheDir, "gallery-dl.sqlite3").absolutePath,
        "--option", "downloader.ytdl.module=yt_dlp",
        "--option", "downloader.ytdl.raw-options={\"ffmpeg_location\": \"${runtime.ffmpeg.absolutePath}\"}"
    )

    private fun execute(
        context: Context,
        runtime: PythonRuntime,
        command: List<String>,
        running: AtomicReference<Process?>,
        job: Job?,
        secrets: List<String>,
        onLine: (String) -> Unit
    ) {
        val logs = GalleryLogs.dir(context)
        var raw: File? = null
        var temp: File? = null
        try {
            // A warmed-up gallery-dl takes the run when it fits; anything else starts one cold.
            val spare = EngineSpares.take(EngineSpares.Engine.GALLERY, importKey(context), command.drop(COMMAND_PREFIX))
            val process = if (spare != null) {
                raw = checkNotNull(spare.stderr)
                temp = spare.temp
                spare.process
            } else {
                raw = GalleryLogs.rawFile(logs)
                temp = EngineRuntime.newRunTemp(context)
                val builder = ProcessBuilder(command)
                runtime.applyTo(builder.environment(), importPath = importPath(context, runtime), tempDir = temp)
                com.hazel.android.util.Processes.startWithErrorTo(builder, raw)
            }
            running.set(process)
            try {
                if (job?.isActive == false) throw CancellationException()
                process.outputStream.close()
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> if (!line.startsWith(SKIPPED_PREFIX)) onLine(line) }
                }
                val code = process.waitFor()
                if (job?.isActive == false) throw CancellationException()
                if (code != 0) {
                    val log = GalleryLogs.keep(logs, raw, secrets)
                    val last = lastError(log)
                    Log.w(TAG, "gallery-dl exited with $code: $last")
                    throw GalleryDlException(GalleryDlException.classify(last), last, log = log.takeLast(LOG_TAIL_CHARS))
                }
            } finally {
                running.set(null)
                EngineRuntime.killGroup(process)
            }
        } catch (e: GalleryDlException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Stopping a run closes the output being read: that is a stop, not a failure.
            if (job?.isActive == false) throw CancellationException()
            throw GalleryDlException(GalleryDlException.Kind.SETUP, e.message ?: e.javaClass.simpleName, e)
        } finally {
            temp?.deleteRecursively()
            EngineSpares.warm(context, SPARE, afterRun = true)
            raw?.takeIf { it.exists() }?.let { runCatching { GalleryLogs.keep(logs, it, secrets) } }
        }
    }

    /** gallery-dl's last error line, without its `[site][error]` prefix. */
    internal fun lastError(text: String): String {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val line = lines.lastOrNull { "error" in it.lowercase() } ?: lines.lastOrNull().orEmpty()
        return line.replace(ERROR_PREFIX, "").trim()
    }

    private val ERROR_PREFIX = Regex("""^(\[[^\]]+\])+\s*""")
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
