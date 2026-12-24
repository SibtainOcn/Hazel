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

package com.hazel.android.runtime

import android.content.Context
import android.system.Os
import android.system.OsConstants
import android.util.Log
import com.hazel.android.HazelApp
import com.hazel.android.R
import com.hazel.android.download.AdvancedSettingsStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Hazel's runner for the bundled Python, ffmpeg, QuickJS, Deno and yt-dlp.
 *
 * Every runtime file ships as a `lib*.so` in the app's native library folder and is used from
 * there: nothing is unpacked. Python reads its standard library and packages from the two
 * stored zips there. Each run starts in a process group of its own, so stopping it also ends
 * the ffmpeg and JavaScript runtime it started.
 */
object EngineRuntime {

    /** Folder (under `noBackupFilesDir`) and prefs name kept for the live yt-dlp of existing installs. */
    const val BASE_NAME = "youtubedl-android"
    const val YTDLP_DIR = "yt-dlp"
    const val YTDLP_BIN = "yt-dlp"
    const val TEMP_DIR = "engine-tmp"

    /** Where everything lives once [init] has run. */
    class Paths internal constructor(context: Context) {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val base = File(context.noBackupFilesDir, BASE_NAME)
        val python = File(nativeDir, "libpython.so")
        val ffmpeg = File(nativeDir, "libffmpeg.so")
        val quickJs = File(nativeDir, "libqjs.so")
        /** Deno, only in builds that carry it (see [JsRuntimes]). */
        val deno: File? = File(nativeDir, JsRuntimes.DENO_LIB).takeIf { it.isFile }
        val ytDlpDir = File(base, YTDLP_DIR)
        val ytDlp = File(ytDlpDir, YTDLP_BIN)
        val certificates = File(nativeDir, "libpython_cacert.so")
        /** Python's standard library and packages, read in place by zipimport. */
        val pythonPath: List<File> = listOf(File(nativeDir, "libpython_stdlib.so"), File(nativeDir, "libpython_site.so"))
        val cacheDir: File = context.cacheDir
        /** Temp files of engine runs; yt-dlp runs get a folder each, removed when they end. */
        val tempDir = File(cacheDir, TEMP_DIR)
    }

    @Volatile
    private var paths: Paths? = null
    private val running = ConcurrentHashMap<String, Process>()
    private val runCounter = AtomicInteger()

    /**
     * Puts the bundled yt-dlp in place when none is there and removes what older builds
     * unpacked. Returns at once after the first success.
     */
    @Synchronized
    @Throws(YtDlpException::class)
    fun init(context: Context): Paths {
        paths?.let { return it }
        val app = context.applicationContext
        val p = Paths(app)
        try {
            if (!p.python.isFile) throw YtDlpException("bundled Python missing")
            p.base.mkdirs()
            removeOldUnpack(app, p)
            if (!p.ytDlp.exists()) restoreBundledYtDlp(app)
            clearStaleTemp(p)
        } catch (e: YtDlpException) {
            throw e
        } catch (e: Exception) {
            throw YtDlpException("failed to initialize", e)
        }
        paths = p
        return p
    }

    /** Writes the yt-dlp bundled with the app over the live one. */
    @Throws(IOException::class)
    fun restoreBundledYtDlp(context: Context) {
        val p = Paths(context.applicationContext)
        p.ytDlpDir.mkdirs()
        val partial = File(p.ytDlpDir, "$YTDLP_BIN.tmp")
        try {
            context.resources.openRawResource(R.raw.ytdlp).use { input ->
                partial.outputStream().use { input.copyTo(it) }
            }
            if (!partial.renameTo(p.ytDlp)) throw IOException("cannot move the bundled yt-dlp in place")
        } finally {
            partial.delete()
        }
    }

    /** Python and ffmpeg as older builds unpacked them (about 120 MB), and the sizes they kept. */
    private fun removeOldUnpack(context: Context, p: Paths) {
        val old = File(p.base, "packages")
        if (old.exists()) old.deleteRecursively()
        val prefs = context.getSharedPreferences(BASE_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(OLD_PYTHON_KEY) || prefs.contains(OLD_FFMPEG_KEY)) {
            prefs.edit().remove(OLD_PYTHON_KEY).remove(OLD_FFMPEG_KEY).apply()
        }
    }

    /**
     * Applies the variables every Python run needs to [env]; [importPath] is searched for
     * modules before the bundled packages.
     */
    fun applyEnvironment(p: Paths, env: MutableMap<String, String>, tempDir: File = p.tempDir, importPath: List<File> = emptyList()) {
        tempDir.mkdirs()
        val native = p.nativeDir.absolutePath
        env["LD_LIBRARY_PATH"] = native
        env["SSL_CERT_FILE"] = p.certificates.absolutePath
        env["PATH"] = listOfNotNull(System.getenv("PATH"), native).joinToString(":")
        env["PYTHONHOME"] = native
        env["PYTHONPATH"] = (importPath + p.pythonPath).joinToString(":") { it.absolutePath }
        env["HOME"] = p.base.absolutePath
        env["TMPDIR"] = tempDir.absolutePath
        env["DENO_DIR"] = File(tempDir, "deno").absolutePath
        env["DENO_NO_UPDATE_CHECK"] = "1"
    }

    /**
     * Removes temp files left by runs that were killed (a stopped run never deletes its own),
     * including QuickJS scripts older builds wrote straight into the cache folder.
     */
    private fun clearStaleTemp(p: Paths) {
        p.tempDir.deleteRecursively()
        RunCookies.sweep(p.cacheDir)
        p.cacheDir.listFiles { f -> f.isFile && f.name.startsWith("tmp") && f.name.endsWith(".js") }
            ?.forEach { it.delete() }
    }

    /** Adds the options every run gets: no cache unless one is named, the JavaScript runtimes and ffmpeg. */
    internal fun addEngineOptions(
        request: YtDlpRequest,
        quickJs: File,
        ffmpeg: File,
        deno: File? = null,
        quickJsOnly: Boolean = false
    ) {
        if (request.getOption("--cache-dir") == null) request.addOption("--no-cache-dir")
        JsRuntimes.runtimes(deno, quickJs, quickJsOnly).forEach { request.addOption("--js-runtimes", it) }
        request.addOption("--ffmpeg-location", ffmpeg.absolutePath)
    }

    /**
     * Runs yt-dlp with [request]. [callback] gets each output line with the download percent
     * and seconds left, or the last known values. A run stopped with [stop] throws
     * [RunCanceledException]; any other failure throws [YtDlpException] with yt-dlp's stderr.
     */
    @Throws(YtDlpException::class, InterruptedException::class, RunCanceledException::class)
    fun execute(
        request: YtDlpRequest,
        processId: String? = null,
        callback: ((Float, Long, String) -> Unit)? = null
    ): YtDlpResponse {
        // A restored queue can get here before the start-up that sets the engine up.
        val p = init(HazelApp.instance)
        if (processId != null && running.containsKey(processId)) throw YtDlpException("Process ID already exists")
        addEngineOptions(request, p.quickJs, p.ffmpeg, p.deno, AdvancedSettingsStore.current.quickJsOnly)
        return EngineSpares.tracked { RunCookies.of(request.buildCommand()) { newRunCookies(p) }.use { cookies ->
            val args = cookies.args
            val command = listOf(p.python.absolutePath, p.ytDlp.absolutePath) + args
            val started = System.currentTimeMillis()
            // A warmed-up yt-dlp takes the run when it fits; anything else starts one cold.
            val spare = EngineSpares.take(EngineSpares.Engine.YTDLP, spareKey(p), args)
            val runTemp = spare?.temp ?: newRunTemp(p)
            try {
                val process = spare?.process ?: startCold(p, command, runTemp)
                run(request, processId, process, command, started, callback)
            } finally {
                runTemp.deleteRecursively()
                // Started once the run is over, so it never competes with the run for the CPU;
                // a queue's next item then finds it loaded.
                EngineSpares.warm(HazelApp.instance, YTDLP_SPARE, afterRun = true)
            }
        } }
    }

    private fun startCold(p: Paths, command: List<String>, runTemp: File): Process {
        val builder = ProcessBuilder(listOf(p.python.absolutePath, "-c", SESSION_BOOT) + command)
        applyEnvironment(p, builder.environment(), runTemp)
        return try {
            builder.start()
        } catch (e: IOException) {
            throw YtDlpException(e)
        }
    }

    /** What a spare yt-dlp must have been started with to serve a run now. */
    private fun spareKey(p: Paths): String = "${p.ytDlp.absolutePath}@${p.ytDlp.lastModified()}:${p.nativeDir.absolutePath}"

    /** Starts a yt-dlp spare: Python with yt-dlp loaded, waiting for its arguments. */
    internal val YTDLP_SPARE = EngineSpares.Starter(
        EngineSpares.Engine.YTDLP,
        key = { spareKey(init(it)) },
        start = { context, temp ->
            val p = init(context)
            val builder = ProcessBuilder(p.python.absolutePath, "-c", SPARE_BOOT, p.ytDlp.absolutePath)
            applyEnvironment(p, builder.environment(), temp)
            builder.start() to null
        }
    )

    /** Warms a yt-dlp spare when one is likely needed soon (Home shown, a link shared). */
    fun warm(context: Context) = EngineSpares.warm(context, YTDLP_SPARE)

    /** A fresh temp folder for one engine process; its owner deletes it when the process ends. */
    internal fun newRunTemp(context: Context): File = newRunTemp(init(context))

    /** A name for one run's own cookie file; see [RunCookies]. */
    internal fun newRunCookies(context: Context): File = newRunCookies(init(context))

    private fun newRunCookies(p: Paths): File = RunCookies.fileFor(p.cacheDir, runCounter.incrementAndGet())

    private fun newRunTemp(p: Paths): File = File(p.tempDir, "run-${runCounter.incrementAndGet()}")

    private fun run(
        request: YtDlpRequest,
        processId: String?,
        process: Process,
        command: List<String>,
        started: Long,
        callback: ((Float, Long, String) -> Unit)?
    ): YtDlpResponse {
        if (processId != null) running[processId] = process
        val out = StringBuffer()
        val err = StringBuffer()
        val outReader = thread(name = "ytdlp-out") { readOutput(process.inputStream, out, callback) }
        val errReader = thread(name = "ytdlp-err") { readAll(process.errorStream, err) }
        val exitCode = try {
            outReader.join()
            errReader.join()
            process.waitFor()
        } catch (e: InterruptedException) {
            killGroup(process)
            if (processId != null) running.remove(processId, process)
            throw e
        }
        val stdout = out.toString()
        val stderr = err.toString()
        if (exitCode > 0) {
            if (processId != null && running[processId] !== process) throw RunCanceledException()
            if (!(request.hasOption("--dump-json") && request.hasOption("--ignore-errors") && stdout.isNotEmpty())) {
                if (processId != null) running.remove(processId, process)
                throw YtDlpException(stderr)
            }
        }
        if (processId != null) running.remove(processId, process)
        return YtDlpResponse(command, exitCode, System.currentTimeMillis() - started, stdout, stderr)
    }

    /**
     * Stops the run under [processId] together with every process it started. Returns
     * whether a live run was found. Never waits, so it is safe on the main thread.
     */
    fun stop(processId: String): Boolean {
        val process = running[processId] ?: return false
        // A run that already ended reports its own result, not a stop.
        if (!com.hazel.android.util.Processes.isAlive(process)) return false
        if (!running.remove(processId, process)) return false
        killGroup(process)
        return true
    }

    /**
     * Ends the run's whole process group, then Python itself. Before the run has started its
     * session there is no group yet and nothing of its own running, so ending Python is enough.
     */
    internal fun killGroup(process: Process) {
        pidOf(process)?.takeIf { it > 0 }?.let { pid ->
            try {
                Os.kill(-pid, OsConstants.SIGKILL)
            } catch (e: Exception) {
                Log.d(TAG, "no process group to stop: ${e.message}")
            }
        }
        com.hazel.android.util.Processes.kill(process)
    }

    private fun pidOf(process: Process): Int? = try {
        process.javaClass.getDeclaredField("pid").run {
            isAccessible = true
            getInt(process)
        }
    } catch (_: Exception) {
        PID_TEXT.find(process.toString())?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun readOutput(stream: InputStream, buffer: StringBuffer, callback: ((Float, Long, String) -> Unit)?) {
        val progress = ProgressParser()
        val line = StringBuilder()
        val chunk = CharArray(8 * 1024)
        try {
            InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                while (true) {
                    val read = reader.read(chunk)
                    if (read < 0) break
                    buffer.append(chunk, 0, read)
                    if (callback == null) continue
                    for (i in 0 until read) {
                        val c = chunk[i]
                        if (c == '\r' || c == '\n') {
                            val text = line.toString()
                            line.setLength(0)
                            callback(progress.percent(text), progress.eta(text), text)
                        } else {
                            line.append(c)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "output stopped: ${e.message}")
        }
    }

    private fun readAll(stream: InputStream, buffer: StringBuffer) {
        val chunk = CharArray(8 * 1024)
        try {
            InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                while (true) {
                    val read = reader.read(chunk)
                    if (read < 0) break
                    buffer.append(chunk, 0, read)
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "error output stopped: ${e.message}")
        }
    }

    /** Percent and seconds left from yt-dlp's download lines; ffmpeg's `size=` lines count as 99 %. */
    internal class ProgressParser {
        private var percent = -1f
        private var eta = -1L

        fun percent(line: String): Float {
            DOWNLOAD.find(line)?.let { return it.groupValues[1].toFloat().also { v -> percent = v } }
            if (FFMPEG.containsMatchIn(line)) return 99f.also { percent = it }
            return percent
        }

        fun eta(line: String): Long {
            DOWNLOAD.find(line)?.let {
                return (it.groupValues[2].toLong() * 60 + it.groupValues[3].toLong()).also { v -> eta = v }
            }
            return eta
        }
    }

    /**
     * Starts a new session (so the run and everything it starts share one process group),
     * then becomes `python yt-dlp ...` in the same process.
     */
    private const val SESSION_BOOT = "import os, sys\n" +
        "try:\n    os.setsid()\nexcept OSError:\n    pass\n" +
        "os.execv(sys.argv[1], sys.argv[1:])\n"

    /**
     * Starts a new session, loads yt-dlp and its YouTube extractor, then waits for one line of
     * JSON arguments and runs as `python yt-dlp ...` would. argv[1] is the yt-dlp zip.
     */
    private const val SPARE_BOOT = "import os, sys, json\n" +
        "try:\n    os.setsid()\nexcept OSError:\n    pass\n" +
        "zip_path = sys.argv[1]\n" +
        "sys.path.insert(0, zip_path)\n" +
        "import yt_dlp\n" +
        "try:\n    import yt_dlp.extractor.youtube\nexcept Exception:\n    pass\n" +
        "args = json.loads(sys.stdin.buffer.readline() or b'null')\n" +
        "if args is None:\n    sys.exit(0)\n" +
        "sys.argv = [zip_path] + args\n" +
        "yt_dlp.main()\n"

    private const val OLD_PYTHON_KEY = "pythonLibVersion"
    private const val OLD_FFMPEG_KEY = "ffmpegLibVersion"
    private const val TAG = "EngineRuntime"
    private val PID_TEXT = Regex("""pid=(\d+)""")
    private val DOWNLOAD = Regex("""\[download\]\s+(\d+\.\d)% .* ETA (\d+):(\d+)""")
    private val FFMPEG = Regex("size=")
}
