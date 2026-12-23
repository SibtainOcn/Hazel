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

package com.hazel.android.studio

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.system.OsConstants
import androidx.annotation.RequiresApi

/** Whether the phone has memory left, and how the last time in the editor ended. */
internal object StudioSession {

    enum class End { MEMORY, CRASH }

    private const val FRONT = "front"

    private fun notes(context: Context) = context.getSharedPreferences("studio_session", Context.MODE_PRIVATE)

    /** Noted while the editor is on screen, so that a note still there tells of an end nobody asked for. */
    fun front(context: Context, on: Boolean) = notes(context).edit().putBoolean(FRONT, on).apply()

    /** Null when the editor was left as it should be. */
    fun lastEnd(context: Context): End? {
        if (!notes(context).getBoolean(FRONT, false)) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) toldEnd(context) else End.CRASH
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun toldEnd(context: Context): End? {
        val last = runCatching { context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() }.getOrNull()
        return when (last?.reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> End.MEMORY
            // How phones that do not tell of memory say it.
            ApplicationExitInfo.REASON_SIGNALED ->
                if (last.status == OsConstants.SIGKILL && !ActivityManager.isLowMemoryKillReportSupported()) End.MEMORY else End.CRASH
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> End.CRASH
            else -> null
        }
    }

    fun short(context: Context): Boolean =
        ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo).lowMemory
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
