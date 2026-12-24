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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.StringRes
import com.hazel.android.R
import com.hazel.android.gallery.queue.GalleryQueue

/**
 * The one word Hazel says when a link is saved or handed to the queue. Shown in the app's own
 * card while the app is in front, else as a system toast (a share over another app).
 */
object DownloadToasts {

    enum class Kind(@StringRes val text: Int) {
        SAVED(R.string.toast_saved_pick),
        SECURED(R.string.toast_download_secured),
        STANDBY(R.string.toast_download_standby),
        NOT_SAVED_INCOGNITO(R.string.toast_saved_incognito),
        KEPT(R.string.toast_files_kept),
        SUBTITLES_REFUSED(R.string.toast_subtitles_refused),
        ALSO_QUEUED(R.string.repeat_also_queued),
        REPEAT_SKIPPED(R.string.already_downloaded_title)
    }

    /** A run of adds (a profile's sections, a mixed post) says it once. */
    private const val QUIET_MS = 1500L

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var host: ((String, Boolean) -> Unit)? = null

    /** Download Activity is on screen: what was queued shows up there, so it is not said again. */
    @Volatile
    var activityInFront = false
    private var lastShownAt = 0L

    fun attach(show: (String, Boolean) -> Unit) {
        host = show
    }

    fun detach(show: (String, Boolean) -> Unit) {
        if (host === show) host = null
    }

    /** Whether a download added now would wait behind another, in either engine. */
    fun anythingInHand(): Boolean = DownloadTurn.busy || GalleryQueue.jobs.value.isNotEmpty()

    fun queued(context: Context, waits: Boolean) = show(context, if (waits) Kind.STANDBY else Kind.SECURED)

    /** Whether Hazel's own screen is in front, where it may still open an activity. */
    val inFront: Boolean get() = host != null

    /** Says [text] on the app's own card while the app is in front, over any sheet, else as a system toast. */
    fun say(context: Context, text: String, ok: Boolean = true) {
        val app = context.applicationContext
        main.post { tell(app, text, ok) }
    }

    fun say(context: Context, @StringRes text: Int, ok: Boolean = true) = say(context, context.getString(text), ok)

    private fun tell(app: Context, text: String, ok: Boolean) {
        host?.invoke(text, ok) ?: Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    }

    fun show(context: Context, kind: Kind) {
        val app = context.applicationContext
        main.post {
            val queued = kind == Kind.SECURED || kind == Kind.STANDBY
            if (queued && activityInFront && host != null) return@post
            val now = SystemClock.elapsedRealtime()
            if (kind != Kind.NOT_SAVED_INCOGNITO && kind != Kind.KEPT && kind != Kind.SUBTITLES_REFUSED && kind != Kind.REPEAT_SKIPPED && now - lastShownAt < QUIET_MS) return@post
            lastShownAt = now
            tell(app, app.getString(kind.text), ok = kind != Kind.SUBTITLES_REFUSED)
        }
    }
}
