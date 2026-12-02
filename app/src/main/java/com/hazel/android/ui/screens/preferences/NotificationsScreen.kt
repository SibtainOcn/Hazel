package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.util.NotificationSwitches.Kind
import kotlinx.coroutines.launch

/** One switch per notification Hazel sends. Update notices share their switches with the update screens. */
@Composable
fun NotificationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val off by remember(context) { SettingsRepository.getNotificationsOff(context) }.collectAsState(initial = emptySet())
    val hazelUpdates by remember(context) { SettingsRepository.getHazelUpdateNotify(context) }.collectAsState(initial = false)
    val engineNew by remember(context) { SettingsRepository.getUpdateNotifyAvailable(context) }.collectAsState(initial = false)
    val engineInstalled by remember(context) { SettingsRepository.getUpdateNotifyComplete(context) }.collectAsState(initial = false)
    val engineFailed by remember(context) { SettingsRepository.getUpdateNotifyFailed(context) }.collectAsState(initial = false)

    fun set(save: suspend () -> Unit) {
        scope.launch { save() }
    }

    @Composable
    fun download(kind: Kind, icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, summary: Int? = null) {
        SwitchSettingRow(
            icon = icon,
            title = stringResource(title),
            summary = summary?.let { stringResource(it) },
            checked = kind !in off,
            onCheckedChange = { on -> set { SettingsRepository.setNotification(context, kind, on) } }
        )
    }

    SettingsScreen(title = stringResource(R.string.preferences_notifications), onBack = onBack) {
        SettingsSection(stringResource(R.string.notifications_section_downloads), listOf(
            { download(Kind.PROGRESS, Icons.Filled.Downloading, R.string.notifications_progress, R.string.notifications_progress_summary) },
            { download(Kind.FINISHED, Icons.Filled.TaskAlt, R.string.notifications_finished) },
            { download(Kind.FAILED, Icons.Filled.ErrorOutline, R.string.notifications_failed) },
            { download(Kind.STOPPED, Icons.Filled.StopCircle, R.string.notifications_stopped) },
            { download(Kind.WAITING_WIFI, Icons.Filled.Wifi, R.string.notifications_waiting_wifi) }
        ))
        SettingsSection(stringResource(R.string.notifications_section_updates), listOf(
            {
                SwitchSettingRow(
                    Icons.Filled.SystemUpdate, stringResource(R.string.hazel_update_channel_name), hazelUpdates,
                    { on -> set { SettingsRepository.setHazelUpdateNotify(context, on) } }
                )
            },
            {
                SwitchSettingRow(
                    Icons.Filled.Memory, stringResource(R.string.ytdlp_update_channel_name), engineNew,
                    { on -> set { SettingsRepository.setUpdateNotifyAvailable(context, on) } },
                    summary = stringResource(R.string.upd_notify_engines_summary)
                )
            },
            {
                SwitchSettingRow(
                    Icons.Filled.CheckCircle, stringResource(R.string.notifications_engine_installed), engineInstalled,
                    { on -> set { SettingsRepository.setUpdateNotifyComplete(context, on) } }
                )
            },
            {
                SwitchSettingRow(
                    Icons.Filled.WarningAmber, stringResource(R.string.notifications_engine_failed), engineFailed,
                    { on -> set { SettingsRepository.setUpdateNotifyFailed(context, on) } }
                )
            }
        ))
    }
}
