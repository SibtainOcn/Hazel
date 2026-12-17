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

package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.update.UpdateNotice
import com.hazel.android.util.NotificationSwitches.Kind
import kotlinx.coroutines.launch

/** One switch per notification Hazel sends. Update notices share their switches with the update screens. */
@Composable
fun NotificationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val off by remember(context) { SettingsRepository.getNotificationsOff(context) }.collectAsState(initial = emptySet())
    var confirmingReset by remember { mutableStateOf(false) }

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

    @Composable
    fun notice(notice: UpdateNotice, icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, summary: Int? = null) {
        val on by remember(context, notice) { notice.flow(context) }.collectAsState(initial = false)
        SwitchSettingRow(
            icon = icon,
            title = stringResource(title),
            summary = summary?.let { stringResource(it) },
            checked = on,
            onCheckedChange = { checked -> set { notice.set(context, checked) } }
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
            { notice(UpdateNotice.HAZEL_NEW, Icons.Filled.SystemUpdate, R.string.hazel_update_channel_name) },
            { notice(UpdateNotice.ENGINE_NEW, Icons.Filled.Memory, R.string.ytdlp_update_channel_name, R.string.upd_notify_engines_summary) },
            { notice(UpdateNotice.ENGINE_INSTALLED, Icons.Filled.CheckCircle, R.string.notifications_engine_installed) },
            { notice(UpdateNotice.ENGINE_FAILED, Icons.Filled.WarningAmber, R.string.notifications_engine_failed) }
        ))
        FlatSettingButton(
            icon = Icons.Filled.RestartAlt,
            text = stringResource(R.string.processing_reset),
            onClick = { confirmingReset = true }
        )
    }

    if (confirmingReset) {
        ConfirmSettingDialog(
            title = stringResource(R.string.notifications_reset_title),
            body = stringResource(R.string.notifications_reset_body),
            confirm = stringResource(R.string.format_sheet_reset),
            onConfirm = {
                confirmingReset = false
                set { SettingsRepository.resetNotifications(context) }
            },
            onDismiss = { confirmingReset = false }
        )
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
