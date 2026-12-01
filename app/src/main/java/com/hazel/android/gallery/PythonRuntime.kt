package com.hazel.android.gallery

import android.content.Context
import com.hazel.android.runtime.EngineRuntime
import java.io.File

/**
 * The bundled Python, ffmpeg and yt-dlp as gallery-dl runs them: the engine runtime's paths
 * and environment, plus what gallery-dl needs on top.
 */
internal class PythonRuntime private constructor(private val paths: EngineRuntime.Paths) {

    val python: File get() = paths.python
    val ffmpeg: File get() = paths.ffmpeg

    /** The live yt-dlp zip, importable as the `yt_dlp` package when it is on the path. */
    val ytDlp: File get() = paths.ytDlp

    /** Applies the runtime's variables to [env], with [importPath] searched for modules. */
    fun applyTo(env: MutableMap<String, String>, importPath: List<File>, tempDir: File = paths.tempDir) {
        EngineRuntime.applyEnvironment(paths, env, tempDir)
        env["REQUESTS_CA_BUNDLE"] = paths.certificates.absolutePath
        env["PYTHONDONTWRITEBYTECODE"] = "1"
        env["PYTHONIOENCODING"] = "utf-8"
        if (importPath.isNotEmpty()) env["PYTHONPATH"] = importPath.joinToString(":") { it.absolutePath }
    }

    companion object {
        /** The runtime, unpacked if needed. Cheap after the first call. */
        fun ready(context: Context): PythonRuntime = PythonRuntime(EngineRuntime.init(context))
    }
}
