package com.hazel.android.runtime

import android.content.Context
import java.io.File

/**
 * The JavaScript runtimes yt-dlp gets for YouTube's challenges. QuickJS ships in every build;
 * Deno only in GitHub builds for 64-bit phones, so whether it is there is read from the app's
 * own native library folder rather than from the flavor or ABI.
 */
object JsRuntimes {
    const val DENO_LIB = "libdeno.so"

    @Volatile
    private var deno: Boolean? = null

    /** Whether this build carries Deno. Read once: an installed app's native files never change while it runs. */
    fun hasDeno(context: Context): Boolean =
        deno ?: File(context.applicationInfo.nativeLibraryDir, DENO_LIB).isFile.also { deno = it }

    /** The `--js-runtimes` values in the order yt-dlp should try them: Deno first when present and allowed. */
    fun runtimes(deno: File?, quickJs: File, quickJsOnly: Boolean): List<String> = buildList {
        if (deno != null && !quickJsOnly) add("deno:${deno.absolutePath}")
        add("quickjs:${quickJs.absolutePath}")
    }
}
