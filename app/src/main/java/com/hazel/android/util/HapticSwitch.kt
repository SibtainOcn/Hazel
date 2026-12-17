package com.hazel.android.util

import android.content.Context
import android.os.Vibrator
import androidx.core.content.ContextCompat
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Whether the user wants haptic feedback in the app. On by default. */
object HapticSwitch {

    @Volatile var on: Boolean = true
        private set

    @Volatile private var read = false

    /** Applies a change at once, ahead of the saved value coming back. */
    fun set(on: Boolean) {
        this.on = on
    }

    /** Keeps the switch in memory for the app's lifetime, so a haptic never waits on a disk read. */
    fun watch(context: Context, scope: CoroutineScope) {
        scope.launch {
            SettingsRepository.isHapticFeedbackOn(context).collect {
                on = it
                read = true
            }
        }
    }

    /** Waits for the saved value, for a haptic that can come before the first read, as at a cold start. */
    suspend fun settle(context: Context) {
        if (!read) on = runCatching { SettingsRepository.isHapticFeedbackOn(context).first() }.getOrDefault(on)
    }

    fun deviceCanVibrate(context: Context): Boolean =
        runCatching { ContextCompat.getSystemService(context, Vibrator::class.java)?.hasVibrator() == true }
            .getOrDefault(false)
}
