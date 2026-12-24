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

import android.util.Log
import java.io.Closeable
import java.io.File
import java.io.IOException

/**
 * One engine run's own copy of its site's cookie file. Both engines write the file they were
 * given again as they end, so runs sharing one could read it half written and go out signed out.
 * [close] deletes the copy, which holds a sign-in, however the run ended.
 */
internal class RunCookies private constructor(
    /** The run's arguments, naming the copy in place of the shared file. */
    val args: List<String>,
    /** The copy, or null for a run without cookies. */
    val file: File?
) : Closeable {

    override fun close() {
        // gallery-dl writes to a .tmp beside it first, which a stopped run leaves behind.
        file?.let { listOf(it, File(it.path + ".tmp")).forEach(File::delete) }
    }

    companion object {
        private const val OPTION = "--cookies"

        /**
         * In the cache itself, beside the shared files and named like them: signing out removes them
         * too, clearing the cache leaves them to their run, and the engine can always write there.
         */
        private const val PREFIX = "cookies-run-"

        fun fileFor(cacheDir: File, run: Int) = File(cacheDir, "$PREFIX$run.txt")

        /** Deletes the copies of runs the app did not live to end. Only before the first run. */
        fun sweep(cacheDir: File) {
            cacheDir.listFiles { f -> f.isFile && f.name.startsWith(PREFIX) }?.forEach { it.delete() }
        }

        /** Copies the cookie file named in [args] to [ownFile], a name for this run alone. */
        fun of(args: List<String>, ownFile: () -> File): RunCookies {
            val at = args.indexOf(OPTION) + 1
            val shared = args.getOrNull(at)?.takeIf { at > 0 }?.let(::File) ?: return RunCookies(args, null)
            val own = ownFile()
            return try {
                shared.copyTo(own, overwrite = true)
                RunCookies(args.toMutableList().apply { this[at] = own.absolutePath }, own)
            } catch (e: IOException) {
                Log.w("Hazel", "Cookies not copied for this run: ${e.javaClass.simpleName}")
                own.delete()
                RunCookies(args, null)
            }
        }
    }
}
