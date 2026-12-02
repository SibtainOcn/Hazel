package com.hazel.android.util

import android.content.Context
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Which download notifications the user wants. All on by default. */
object NotificationSwitches {

    enum class Kind(val key: String) {
        PROGRESS("notify_progress"),
        FINISHED("notify_finished"),
        FAILED("notify_failed"),
        STOPPED("notify_stopped"),
        WAITING_WIFI("notify_waiting_wifi")
    }

    @Volatile private var off: Set<Kind> = emptySet()

    /** Keeps the switches in memory for the app's lifetime, so posting a notification never waits on a disk read. */
    fun watch(context: Context, scope: CoroutineScope) {
        scope.launch { SettingsRepository.getNotificationsOff(context).collect { off = it } }
    }

    fun on(kind: Kind): Boolean = kind !in off
}
