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

import android.app.NotificationChannel
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.hazel.android.HazelActivity
import com.hazel.android.R
import com.hazel.android.ui.screens.cookies.CookieWebViewActivity
import com.hazel.android.util.NotificationSwitches

/**
 * Manages download notifications.
 * - Progress: silent, ongoing, in notification bar only (no popup/sound)
 * - Completion: sound + popup ONLY when app is minimized/background
 * - Cancel/Error: silent, brief
 */
object DownloadNotificationHelper {

    private const val CHANNEL_PROGRESS = "hazel_dl_progress"
    private const val CHANNEL_COMPLETE = "hazel_dl_complete"
    /** The notice Android requires while a download runs, used when progress notifications are off. */
    private const val CHANNEL_RUNNING = "hazel_dl_running"
    /**
     * Public so the foreground service can post the very same notification rather than one
     * of its own. Two ids would mean two entries in the shade for one download.
     */
    const val PROGRESS_NOTIFICATION_ID = 1001
    private const val COMPLETE_NOTIFICATION_ID = 1002

    /**
     * The held download sits under an id of its own.
     *
     * The running notification belongs to the foreground service, and stopping that service
     * takes its notification down with it. A pause stops the service, so posting the paused
     * state under the same id would be posting something on its way out.
     */
    private const val PAUSED_NOTIFICATION_ID = 1003
    private const val TIME_LIMIT_NOTIFICATION_ID = 1004

    private const val REQUEST_PAUSE = 2001
    private const val REQUEST_RESUME = 2002
    private const val REQUEST_CANCEL = 2003
    private const val REQUEST_DISMISS_FAILURE = 2004

    /**
     * Longest title the notification shows. A title past this length wraps onto a second
     * line and pushes the progress figures off the collapsed notification, which are the
     * part worth reading while a download runs.
     */
    private const val TITLE_LIMIT = 48

    /** Shortens a title to one line, ending on a word wherever that is possible. */
    private fun shortTitle(title: String): String {
        val clean = title.trim()
        if (clean.length <= TITLE_LIMIT) return clean
        val cut = clean.take(TITLE_LIMIT)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > TITLE_LIMIT / 2) cut.take(lastSpace) else cut).trimEnd() + "\u2026"
    }

    /** Create notification channels (safe to call multiple times) */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java)

            // Delete old channels if they exist (importance change needs new channel)
            try { mgr.deleteNotificationChannel("fetchkit_progress") } catch (_: Exception) {}
            try { mgr.deleteNotificationChannel("fetchkit_complete") } catch (_: Exception) {}

            // Progress channel — IMPORTANCE_DEFAULT shows icon in status bar
            // setSilent(true) on each notification ensures no sound/popup
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS, "Download Progress",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description =
                    context.getString(R.string.notification_channel_progress_description)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            mgr.createNotificationChannel(progressChannel)

            // Completion channel — sound + popup for background alerts
            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE, "Download Complete",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    context.getString(R.string.notification_channel_complete_description)
                setShowBadge(true)
            }
            mgr.createNotificationChannel(completeChannel)

            val runningChannel = NotificationChannel(
                CHANNEL_RUNNING, context.getString(R.string.notification_channel_running),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            mgr.createNotificationChannel(runningChannel)
        }
    }

    fun isAppInForeground(): Boolean {
        return try {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        } catch (_: Exception) { true }
    }

    /**
     * Opens the finished file in the app chosen for its kind, a picture in Hazel's viewer unless
     * another was picked (decided when tapped, so an app removed since still falls back), or
     * the app when no location is known.
     */
    private fun openFileIntent(context: Context, fileUri: Uri?, mimeType: String): PendingIntent {
        if (fileUri == null) return launchPendingIntent(context, ROUTE_HISTORY)

        val zip = mimeType == "application/zip"
        if (zip && !com.hazel.android.util.MediaOpener.canOpenZip(context, fileUri)) return launchPendingIntent(context, ROUTE_HISTORY)
        val view = Intent(Intent.ACTION_VIEW).apply {
            if (!zip) setClass(context, com.hazel.android.ui.player.PlayerActivity::class.java)
            setDataAndType(fileUri, mimeType)
            putExtra(com.hazel.android.ui.player.PlayerActivity.EXTRA_DOWNLOAD, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            context, 1,
            if (zip) Intent.createChooser(view, context.getString(R.string.media_open_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else view,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Reopens the app on the failure this notification is about.
     *
     * The reason travels in the intent rather than being looked up again once the app is
     * open, because by then it may not exist: the process can be gone, taking the state
     * that held it. Carrying it means the tap always lands on the dialog that offers the
     * log and the sign-in, rather than on an ordinary home screen with no explanation.
     */
    private fun failurePendingIntent(
        context: Context,
        message: String,
        signInUrl: String?
    ): PendingIntent {
        val intent = Intent(context, HazelActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // Home, where the failure dialog is shown, whichever tab the app was left on.
            putExtra(HazelActivity.EXTRA_NAVIGATE_TO, "download")
            putExtra(EXTRA_FAILURE_MESSAGE, message)
            signInUrl?.let { putExtra(EXTRA_FAILURE_URL, it) }
        }
        return PendingIntent.getActivity(
            context, 3, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Extras naming the failure a notification tap should reopen the app on. */
    const val EXTRA_FAILURE_MESSAGE = "hazel.failure.message"
    const val EXTRA_FAILURE_URL = "hazel.failure.url"

    /**
     * Opens the app on [route], the screen the notification is about. Each route has its
     * own request code, so one notification's tap target never overwrites another's.
     */
    private fun launchPendingIntent(context: Context, route: String): PendingIntent {
        val intent = Intent(context, HazelActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(HazelActivity.EXTRA_NAVIGATE_TO, route)
        }
        return PendingIntent.getActivity(
            context, ROUTE_REQUEST_BASE + ROUTES.indexOf(route), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Where a notification tap lands: the queue on one of its tabs, or the history. */
    const val ROUTE_RUNNING = "queue#running"
    const val ROUTE_FAILED = "queue#failed"
    const val ROUTE_HISTORY = "history"
    private val ROUTES = listOf(ROUTE_RUNNING, ROUTE_FAILED, ROUTE_HISTORY)
    private const val ROUTE_REQUEST_BASE = 3000

    /**
     * A notification button, wired to the receiver that hands it to the running download.
     *
     * Each action needs a request code of its own. Two buttons built with the same one are
     * the same pending intent as far as the system is concerned, and the second would
     * quietly replace the first, leaving Resume doing whatever Pause was asked to do.
     */
    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java)
            .setAction(action)
            .setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Shows or updates the progress notification. Always silent, never a popup.
     *
     * The media's own title heads the notification and the live yt-dlp line sits under it,
     * so the notification says what is being downloaded and how far along it is. Both are
     * kept to one line each: the title is shortened here, and the status line arrives with
     * its stage prefix and any file path already stripped out, because a path fills the
     * notification on its own and tells the reader nothing they can act on.
     *
     * @param progress percent complete, or a negative value while that is not yet known.
     */
    fun showProgress(
        context: Context,
        progress: Int,
        statusLine: String = "",
        mediaTitle: String = "",
        doneBytes: Long = 0L,
        totalBytes: Long = 0L,
        canPause: Boolean = true,
        stage: Stage? = null
    ) {
        if (!NotificationSwitches.on(NotificationSwitches.Kind.PROGRESS)) return
        createChannels(context)

        val builder = progressBuilder(context, progress, statusLine, mediaTitle, doneBytes, totalBytes, canPause, stage)

        val mgr = context.getSystemService(NotificationManager::class.java)
        mgr.notify(PROGRESS_NOTIFICATION_ID, builder.build())
    }

    private fun progressBuilder(
        context: Context,
        progress: Int,
        statusLine: String,
        mediaTitle: String,
        doneBytes: Long,
        totalBytes: Long,
        canPause: Boolean = true,
        stage: Stage? = null
    ): NotificationCompat.Builder {
        // Past the transfer the figures stay at 100 %, so the stage the card shows takes their place.
        val detail = stage?.let {
            if (it.percent >= 0) "${it.label}  ·  ${it.percent}%  ·  ${it.number}/${it.count}" else "${it.label}  ·  ${it.number}/${it.count}"
        }
            ?: progressLine(progress, statusLine, doneBytes, totalBytes)

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(shortTitle(mediaTitle).ifBlank { "Hazel" })
            .setContentText(detail)
            // Stated as a style as well as as content text. Some builders collapse a
            // notification carrying a progress bar down to its title alone, and the figures
            // under the bar are the whole reason to look at it.
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setSubText(if (stage == null && progress in 0..100) "$progress%" else null)
            .apply {
                if (stage != null && stage.percent >= 0) setProgress(100, stage.percent, false)
                else if (stage != null) setProgress(stage.count, stage.number, false)
                else setProgress(100, progress.coerceIn(0, 100), progress < 0)
                // The system counts the stage's time itself, so no extra updates are posted for it.
                val clock = stage?.startedAt?.takeIf { it > 0L }
                setShowWhen(clock != null)
                setUsesChronometer(clock != null)
                if (clock != null) setWhen(clock)
            }
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // A download the user walked away from is one they can only reach from the
            // shade, so the two things worth doing to it are offered there as well as on
            // the card: hold it, or give it up.
        if (canPause) {
            builder.addAction(
                R.drawable.ic_notification_pause,
                context.getString(R.string.notification_action_pause),
                actionIntent(context, DownloadActionReceiver.ACTION_PAUSE, REQUEST_PAUSE)
            )
        }
        return builder.addAction(
            R.drawable.ic_notification_cancel,
            context.getString(R.string.notification_action_cancel),
            actionIntent(context, DownloadActionReceiver.ACTION_CANCEL, REQUEST_CANCEL)
        )
    }

    /** A processing stage after the transfer: its name and its place among the planned ones. */
    data class Stage(val label: String, val number: Int, val count: Int, val startedAt: Long = 0L, val percent: Int = -1)

    /**
     * The same notification [showProgress] posts, handed back rather than shown.
     *
     * A foreground service has to be given its notification directly, and it has to be the
     * one the download already updates, or the shade ends up holding two entries for one
     * download.
     */
    fun buildProgressNotification(
        context: Context,
        progress: Int,
        statusLine: String = "",
        mediaTitle: String = ""
    ): Notification {
        createChannels(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.PROGRESS)) return quietRunning(context)
        return progressBuilder(context, progress, statusLine, mediaTitle, 0L, 0L).build()
    }

    /**
     * Progress notifications are off, but Android still needs one while the download runs.
     * Collapsed and silent, with nothing in it that could go out of date.
     */
    private fun quietRunning(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Hazel")
            .setContentText(context.getString(R.string.notification_running_text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()


    /**
     * The line under the title: how far along, how much of how much, and how fast.
     *
     * The percentage and the byte counts are the app's own, rather than read back out of
     * the engine's output, because that output is a moving target and a line that failed to
     * parse would leave the notification saying nothing. Speed and time remaining are taken
     * from the engine where it reports them, since it is the only thing that knows them,
     * and simply left out where it does not.
     */
    private fun progressLine(
        progress: Int,
        statusLine: String,
        doneBytes: Long,
        totalBytes: Long
    ): String {
        val parts = mutableListOf<String>()

        if (progress in 0..100) parts += "$progress%"

        if (totalBytes > 0) {
            parts += "${formatSize(doneBytes)} / ${formatSize(totalBytes)}"
        } else if (doneBytes > 0) {
            parts += formatSize(doneBytes)
        }

        ProgressText.rate(statusLine)?.let { parts += it }
        ProgressText.eta(statusLine)?.let { parts += "ETA $it" }

        // Nothing measurable yet, so whatever stage the engine named stands in for it.
        if (parts.isEmpty()) return statusLine.ifBlank { "Downloading" }

        return parts.joinToString("  ·  ")
    }

    // Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.

    private fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "0 MB"
        bytes >= 1_073_741_824 -> "%.2f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
        else -> "%.0f KB".format(bytes / 1024.0)
    }

    /**
     * Takes down whatever the download had in the shade, running or held.
     *
     * Both go, because every caller is a download that has ended. Leaving the paused entry
     * behind would offer a Resume button for a download that finished.
     */
    /** Takes down a failure notification the user has acted on. */
    fun cancelFailure(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(COMPLETE_NOTIFICATION_ID)
    }

    /** Only the running download's notification: a paused one belongs to its own item and goes when that item resumes or is removed. */
    fun cancelProgress(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(PROGRESS_NOTIFICATION_ID)
    }

    /**
     * Says the download is held, and how far it got, with the button that starts it again.
     *
     * The figures are the ones the card shows, passed in rather than worked out here, so a
     * download reading 39 percent on screen does not read as something else in the shade.
     */
    fun showPaused(
        context: Context,
        progress: Int,
        mediaTitle: String,
        doneBytes: Long,
        totalBytes: Long
    ) {
        createChannels(context)
        val mgr = context.getSystemService(NotificationManager::class.java)
        mgr.cancel(PROGRESS_NOTIFICATION_ID)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.PROGRESS)) return

        val detail = buildList {
            add("Paused")
            // Nothing in hand says nothing, so the figure only shows once there is some.
            if (progress in 1..100) add("$progress%")
            if (totalBytes > 0) add("${formatSize(doneBytes)} / ${formatSize(totalBytes)}")
        }.joinToString("  ·  ")
        // Resuming from the shade would be refused: only opening the app gives the time back.
        val openToResume = DownloadService.outOfTime
        val note = context.getString(R.string.notification_time_limit_text)

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(shortTitle(mediaTitle).ifBlank { "Hazel" })
            .setContentText(if (openToResume) note else detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (openToResume) "$detail\n$note" else detail))
            .setSubText(if (progress in 1..100) "$progress%" else null)
            .setProgress(100, progress.coerceIn(0, 100), false)
            // Held in the shade rather than swept away with the run that stopped. A paused
            // download is still owed, and this is the only thing that says so once the app
            // is off screen.
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .apply {
                if (!openToResume) addAction(
                    R.drawable.ic_notification_resume,
                    context.getString(R.string.notification_action_resume),
                    actionIntent(context, DownloadActionReceiver.ACTION_RESUME, REQUEST_RESUME)
                )
            }
            .addAction(
                R.drawable.ic_notification_cancel,
                context.getString(R.string.notification_action_cancel),
                actionIntent(context, DownloadActionReceiver.ACTION_CANCEL, REQUEST_CANCEL)
            )

        mgr.notify(PAUSED_NOTIFICATION_ID, builder.build())
    }

    /** Says a gallery download needs the app open to go on, once Android's background time is used up. */
    fun showTimeLimit(context: Context) {
        cancelProgress(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.PROGRESS)) return
        createChannels(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_time_limit_title))
            .setContentText(context.getString(R.string.notification_time_limit_text))
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        context.getSystemService(NotificationManager::class.java).notify(TIME_LIMIT_NOTIFICATION_ID, builder.build())
    }

    fun cancelTimeLimit(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(TIME_LIMIT_NOTIFICATION_ID)
    }

    /** Takes the held notification down, for a download that is running again. */
    fun cancelPaused(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(PAUSED_NOTIFICATION_ID)
    }

    /**
     * Shows the completion notification. Sound only when the app is in the background.
     *
     * Tapping it opens the file in whatever app the device uses for that media type, which
     * is the one thing worth doing with a finished download. When the file's location could
     * not be resolved the notification falls back to opening Hazel.
     */
    fun showComplete(
        context: Context,
        title: String,
        isVideo: Boolean,
        fileUri: Uri? = null,
        mimeType: String? = null
    ) {
        cancelProgress(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.FINISHED)) return

        val inForeground = isAppInForeground()
        // If app is in foreground, use the silent channel; if background, use the alert channel
        val channelId = if (inForeground) CHANNEL_PROGRESS else CHANNEL_COMPLETE

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(shortTitle(title).ifBlank { "Hazel" })
            .setContentText(if (fileUri != null) "Tap to open" else "Saved")
            .setAutoCancel(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(openFileIntent(context, fileUri, mimeType ?: if (isVideo) "video/*" else "audio/*"))
            .setCategory(NotificationCompat.CATEGORY_STATUS)

        if (!inForeground) {
            // App is minimized — play system notification sound + heads-up popup
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            builder.setSound(soundUri)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
        } else {
            builder.setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
        }

        val mgr = context.getSystemService(NotificationManager::class.java)
        mgr.notify(COMPLETE_NOTIFICATION_ID, builder.build()).also { wifiNoticeUp = false }
    }

    /** Show cancellation — silent, auto-dismiss after 4s */
    fun showCancelled(context: Context) {
        cancelProgress(context)
        cancelPaused(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.STOPPED)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_cancelled_text))
            .setAutoCancel(true)
            .setSilent(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setTimeoutAfter(4000)

        val mgr = context.getSystemService(NotificationManager::class.java)
        mgr.notify(COMPLETE_NOTIFICATION_ID, builder.build()).also { wifiNoticeUp = false }
    }

    /**
     * Reports how a run of several links ended: how many were saved, how many failed and how
     * many were cancelled.
     *
     * A run stopped part way used to be reported by its failures alone, so cancelling a
     * playlist of eighty with one bad link in it read "1 of 83 could not be downloaded", which
     * says nothing of the eighty-odd that were cancelled or of the ones already saved. Tapping
     * it opens the queue, where the failures are listed with their logs.
     *
     * A run the user cancelled is reported quietly, since they were there for it. One that
     * ended with failures follows the failure rule: quiet in the app, audible outside it.
     */
    fun showRunSummary(
        context: Context,
        done: Int,
        failed: Int,
        cancelled: Int,
        cancelledByUser: Boolean
    ) {
        createChannels(context)
        cancelProgress(context)
        val kind = when {
            cancelledByUser -> NotificationSwitches.Kind.STOPPED
            failed > 0 -> NotificationSwitches.Kind.FAILED
            else -> NotificationSwitches.Kind.FINISHED
        }
        if (!NotificationSwitches.on(kind)) return

        val heading = context.getString(
            when {
                cancelledByUser -> R.string.notification_run_cancelled_title
                failed > 0 -> R.string.notification_run_failed_title
                else -> R.string.notification_run_finished_title
            }
        )
        val summary = context.getString(R.string.notification_run_summary, done, failed, cancelled)
        val loud = failed > 0 && !cancelledByUser && !isAppInForeground()

        // Failures are listed with their logs; a clean run's files are in the history.
        val open = launchPendingIntent(context, if (failed > 0) ROUTE_FAILED else ROUTE_HISTORY)

        val builder = NotificationCompat.Builder(context, if (loud) CHANNEL_COMPLETE else CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(heading)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(open)
            .setCategory(if (failed > 0) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)

        if (loud) {
            builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
        } else {
            builder.setSilent(true).setPriority(NotificationCompat.PRIORITY_LOW)
        }

        context.getSystemService(NotificationManager::class.java)
            .notify(COMPLETE_NOTIFICATION_ID, builder.build()).also { wifiNoticeUp = false }
    }

    /**
     * Says a run is waiting for Wi-Fi, and only when there is nobody looking at the screen.
     *
     * While the app is open the card already says it, over its own artwork, and a
     * notification repeating it is one the user has to sweep away for having been told
     * something they were looking straight at. In the background it is the only way to say
     * it at all, so it goes out there. Silent either way: nothing failed and nothing needs
     * attention this second.
     */
    fun showWaitingForWifi(context: Context) {
        cancelProgress(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.WAITING_WIFI)) return
        if (isAppInForeground()) return

        createChannels(context)

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_wifi_title))
            .setContentText(context.getString(R.string.notification_wifi_text))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Downloads are set to Wi-Fi only. They start when you are back on Wi-Fi."
                )
            )
            .setAutoCancel(true)
            .setSilent(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(launchPendingIntent(context, ROUTE_RUNNING))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)

        context.getSystemService(NotificationManager::class.java)
            .notify(COMPLETE_NOTIFICATION_ID, builder.build())
        wifiNoticeUp = true
    }

    /** The waiting notice shares its slot with finished and failed ones, so it is only taken down while it is still the one shown. */
    @Volatile private var wifiNoticeUp = false

    fun cancelWaitingForWifi(context: Context) {
        if (!wifiNoticeUp) return
        wifiNoticeUp = false
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(COMPLETE_NOTIFICATION_ID) }
    }

    /**
     * Reports a failure, and does it as loudly as a success is reported.
     *
     * A download is started and then left alone, so the app is usually in the background by
     * the time it fails. A silent failure there is one the user finds out about later, by
     * looking for a file that never arrived, which is worse than being told. It therefore
     * follows the same rule as completion: quiet while the app is open, audible when it is
     * not.
     *
     * @param title names the item where one failed inside a set, so a batch says which.
     * @param signInUrl the site to sign in to, where the failure was one that signing in
     *   would fix. It becomes an action on the notification, because the alternative is
     *   asking the user to reopen the app and repeat the link to be told the same thing.
     * @param heading replaces "Download failed" for a failure that was not a download, and
     *   leaves any running download's progress up.
     * @param recorded the failure is on the Failed tab, which the tap opens; otherwise the
     *   tap opens the failure dialog.
     */
    fun showError(
        context: Context,
        errorMsg: String,
        title: String = "",
        signInUrl: String? = null,
        heading: String? = null,
        recorded: Boolean = false
    ) {
        createChannels(context)
        if (heading == null) cancelProgress(context)
        if (!NotificationSwitches.on(NotificationSwitches.Kind.FAILED)) return

        val inForeground = isAppInForeground()
        val channelId = if (inForeground) CHANNEL_PROGRESS else CHANNEL_COMPLETE

        val headline = heading ?: if (title.isBlank()) "Download failed"
        else "Download failed: ${shortTitle(title)}"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(headline)
            .setContentText(errorMsg)
            // The reason can run past one line, and truncating it leaves the user with a
            // failure they cannot act on.
            .setStyle(NotificationCompat.BigTextStyle().bigText(errorMsg))
            .setAutoCancel(true)
            .setColorized(true)
            .setColor(0xFF000000.toInt())
            .setContentIntent(
                if (recorded) launchPendingIntent(context, ROUTE_FAILED)
                else failurePendingIntent(context, errorMsg, signInUrl)
            )
            .setCategory(NotificationCompat.CATEGORY_ERROR)

        if (inForeground) {
            builder.setSilent(true).setPriority(NotificationCompat.PRIORITY_LOW)
        } else {
            builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
        }

        if (signInUrl != null) {
            builder.addAction(
                0,
                context.getString(R.string.notification_action_sign_in),
                PendingIntent.getActivity(
                    context,
                    2,
                    CookieWebViewActivity.intent(context, signInUrl)
                        .putExtra(CookieWebViewActivity.EXTRA_FROM_FAILURE, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            builder.addAction(
                0,
                context.getString(R.string.notification_action_dismiss),
                actionIntent(context, DownloadActionReceiver.ACTION_DISMISS_FAILURE, REQUEST_DISMISS_FAILURE)
            )
        }

        val mgr = context.getSystemService(NotificationManager::class.java)
        mgr.notify(COMPLETE_NOTIFICATION_ID, builder.build()).also { wifiNoticeUp = false }
    }
}

/** A failure notification the user tapped, with the site its sign-in is for, if any. */
data class FailureNotice(val message: String, val signInSite: String?)
