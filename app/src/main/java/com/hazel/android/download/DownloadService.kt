package com.hazel.android.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps a running download alive once the app is no longer on screen.
 *
 * Android suspends an app's work shortly after it stops being visible, and kills the process
 * outright when the task is swiped away. A download is minutes of network work that the user
 * has already asked for and walked away from, which is exactly the case a foreground service
 * exists for: while one is running the system leaves the process alone, so a set of ten links
 * finishes on its own with the phone in a pocket.
 *
 * The service does no work of its own. It holds the same progress notification the download
 * already posts, so the two do not stack up as separate entries, and it exists only for as
 * long as there is something to download.
 */
class DownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        synchronized(lock) { alive = true }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Going into the foreground is the first thing done and it is done unconditionally,
        // before the intent is so much as read. Calling startForegroundService puts the
        // process under a promise the system enforces by killing it, and a stop is not a
        // release from that promise: it is another reason to keep it, quickly.
        enterForeground(intent?.getStringExtra(EXTRA_TITLE).orEmpty())

        // Start and stop intents can arrive in a different order than they were sent, so
        // the current wish decides, not the intent's action. Otherwise a stop that lands
        // after a newer start leaves the service in the foreground with nobody left to
        // stop it, and its notification cannot be cleared until the app is force-stopped.
        if (!synchronized(lock) { wanted }) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }

        // Not restarted on its own if the system does kill it: the queue lives in the app
        // and a service that came back with nothing to do would post a notification for a
        // download that is not running.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val idle = synchronized(lock) {
            alive = false
            !wanted
        }
        // The foreground post made while stopping can land after its removal and stay behind.
        if (idle) {
            runCatching {
                getSystemService(android.app.NotificationManager::class.java)
                    ?.cancel(DownloadNotificationHelper.PROGRESS_NOTIFICATION_ID)
            }
        }
        super.onDestroy()
    }

    private fun enterForeground(title: String) {
        val notification = DownloadNotificationHelper.buildProgressNotification(
            context = this,
            // Negative until the engine reports its first line, which draws the bar as
            // indeterminate rather than as a download sitting at nought percent.
            progress = -1,
            statusLine = "Starting download",
            mediaTitle = title
        )

        // Failing to go foreground is worth surviving. The promise is then already broken
        // and there is nothing further this can do about it, but throwing here would take
        // the download down as well as the service.
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadNotificationHelper.PROGRESS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(DownloadNotificationHelper.PROGRESS_NOTIFICATION_ID, notification)
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "hazel.download.title"
        private const val ACTION_STOP = "hazel.download.stop"

        private val lock = Any()

        /** Whether a download currently wants the service; read by every intent it receives. */
        private var wanted = false

        /** Whether an instance exists, so [stop] reaches one even when [wanted] was already off. */
        private var alive = false

        /**
         * Asks the system to keep the process alive for a download.
         *
         * Failures are swallowed: a device that refuses the service still downloads
         * perfectly well while the app is open, and losing the download over the way the
         * system felt about a service call would be the worse outcome.
         */
        fun start(context: Context, title: String) {
            synchronized(lock) {
                wanted = true
                runCatching {
                    val intent = Intent(context, DownloadService::class.java)
                        .putExtra(EXTRA_TITLE, title)
                    ContextCompat.startForegroundService(context, intent)
                }.onFailure { wanted = false }
            }
        }

        /**
         * Stops the service by asking it to stop itself, rather than by calling stopService.
         *
         * stopService on a service the system has been told to start but has not yet
         * created leaves the start on the books with nothing left to satisfy it, and the
         * system kills the process for it a few seconds later
         * (ForegroundServiceDidNotStartInTimeException). Going through the service means
         * onStartCommand runs, goes foreground, and then stops. Nothing is sent when no
         * start is pending and no instance exists, so no notification flashes for nothing.
         */
        fun stop(context: Context) {
            synchronized(lock) {
                val needed = wanted || alive
                wanted = false
                if (!needed) return
                val intent = Intent(context, DownloadService::class.java)
                runCatching {
                    ContextCompat.startForegroundService(context, Intent(intent).setAction(ACTION_STOP))
                }.onFailure {
                    // Android 12+ can refuse a foreground start from the background; a live
                    // instance has no start pending to break, so it is stopped directly.
                    if (alive) runCatching { context.stopService(intent) }
                }
            }
        }
    }
}
