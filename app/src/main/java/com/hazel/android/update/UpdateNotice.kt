package com.hazel.android.update

import android.content.Context
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.flow.Flow

/**
 * The update notices Hazel can post, one switch each. The update screens, the Notifications
 * screen, Getting started and the notifiers all read and write them here, so a change made
 * in one place shows everywhere.
 */
enum class UpdateNotice {
    HAZEL_NEW,
    ENGINE_NEW,
    ENGINE_INSTALLED,
    ENGINE_FAILED;

    fun flow(context: Context): Flow<Boolean> = when (this) {
        HAZEL_NEW -> SettingsRepository.getHazelUpdateNotify(context)
        ENGINE_NEW -> SettingsRepository.getUpdateNotifyAvailable(context)
        ENGINE_INSTALLED -> SettingsRepository.getUpdateNotifyComplete(context)
        ENGINE_FAILED -> SettingsRepository.getUpdateNotifyFailed(context)
    }

    suspend fun set(context: Context, on: Boolean) = when (this) {
        HAZEL_NEW -> SettingsRepository.setHazelUpdateNotify(context, on)
        ENGINE_NEW -> SettingsRepository.setUpdateNotifyAvailable(context, on)
        ENGINE_INSTALLED -> SettingsRepository.setUpdateNotifyComplete(context, on)
        ENGINE_FAILED -> SettingsRepository.setUpdateNotifyFailed(context, on)
    }
}
