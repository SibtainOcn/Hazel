package com.hazel.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.hazel.android.util.AppIcon
import com.hazel.android.util.AppShortcuts
import kotlinx.coroutines.flow.first

/**
 * The Share Menu choice in backups. The system holds which share entries are on, so a copy is
 * written to settings right before a backup and put back into the system after a restore.
 */
internal object ShareMenuBackup {

    private val KEY = stringSetPreferencesKey("share_menu_shown")

    /** Copies the entries that show now into settings, where the backup picks them up. */
    suspend fun save(context: Context) {
        runCatching {
            val shown = AppIcon.shownTargets(context)
            context.dataStore.edit { it[KEY] = shown }
        }.onFailure { android.util.Log.w("HazelBackup", "Could not read the share menu", it) }
    }

    /** Shows the restored entries and hides the rest; a backup without them changes nothing. */
    suspend fun restore(context: Context) {
        runCatching {
            val wanted = context.dataStore.data.first()[KEY]?.filter { it in AppIcon.SHARE_TARGETS }?.toSet()
            if (wanted.isNullOrEmpty()) return
            // On first, then off, so the last-entry rule never refuses a step on the way.
            wanted.forEach { AppIcon.setShown(context, it, true) }
            (AppIcon.SHARE_TARGETS - wanted).forEach { AppIcon.setShown(context, it, false) }
            AppShortcuts.publish(context)
        }.onFailure { android.util.Log.w("HazelBackup", "Could not restore the share menu", it) }
    }
}
