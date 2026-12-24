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

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import com.hazel.android.download.DownloadToasts
import com.hazel.android.util.AppIcon
import com.hazel.android.util.AppShortcuts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Which Hazel entries show in the share menu, read from the system once and changed there.
 * Hazel saves nothing itself; the last entry that is on cannot be turned off.
 */
internal class ShareMenuState(private val context: Context, private val scope: CoroutineScope) {
    private var shown by mutableStateOf<Set<String>?>(null)

    suspend fun load() {
        shown = withContext(Dispatchers.IO) { AppIcon.shownTargets(context) }
    }

    fun isOn(target: String) = shown?.contains(target) == true

    /** Whether the state has been read. */
    val ready get() = shown != null

    /** The only entry still on, which stays on. */
    fun isLast(target: String) = shown?.let { it.size == 1 && target in it } == true

    fun set(target: String, on: Boolean) {
        scope.launch {
            shown = withContext(Dispatchers.IO) {
                AppIcon.setShown(context, target, on)
                AppShortcuts.publish(context)
                AppIcon.shownTargets(context)
            }
        }
    }
}

@Composable
internal fun rememberShareMenuState(): ShareMenuState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(context) { ShareMenuState(context.applicationContext, scope) }
    LaunchedEffect(state) { state.load() }
    return state
}

@Composable
fun ShareMenuScreen(onBack: () -> Unit) {
    val state = rememberShareMenuState()
    val context = LocalContext.current

    @Composable
    fun entry(target: String, icon: ImageVector, title: Int, summary: Int) {
        SwitchSettingRow(
            icon = icon,
            title = stringResource(title),
            summary = stringResource(summary),
            checked = state.isOn(target),
            onCheckedChange = { state.set(target, it) },
            enabled = state.ready,
            onRefused = if (state.isLast(target)) {
                { DownloadToasts.say(context, R.string.share_menu_last) }
            } else null
        )
    }

    SettingsScreen(
        title = stringResource(R.string.preferences_share_menu),
        description = stringResource(R.string.share_menu_description),
        onBack = onBack
    ) {
        SettingsSection(stringResource(R.string.share_menu_videos), listOf(
            { entry(AppIcon.VIDEO, Icons.Filled.VideoLibrary, R.string.share_label_video, R.string.guide_share_video) },
            { entry(AppIcon.INSTANT, Icons.Filled.Bolt, R.string.instant_label, R.string.guide_share_instant) },
            { entry(AppIcon.INSTANT_AUDIO, Icons.Filled.MusicNote, R.string.instant_audio_label, R.string.guide_share_instant_audio) }
        ))
        SettingsSection(stringResource(R.string.share_menu_images), listOf(
            { entry(AppIcon.GALLERY, Icons.Filled.PhotoLibrary, R.string.share_label_gallery, R.string.guide_share_gallery) },
            { entry(AppIcon.INSTANT_GALLERY, Icons.Filled.FlashOn, R.string.instant_gallery_label, R.string.guide_share_instant) }
        ))
        SettingsSection(stringResource(R.string.share_menu_any), listOf(
            { entry(AppIcon.ADAPTIVE, Icons.Filled.AutoAwesome, R.string.share_label_adaptive, R.string.guide_share_adaptive) },
            { entry(AppIcon.SAVE, Icons.Filled.BookmarkAdd, R.string.save_to_hazel, R.string.guide_share_save) }
        ))
    }
}
