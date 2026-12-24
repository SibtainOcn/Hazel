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

package com.hazel.android.ui.screens.gallery

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import com.hazel.android.data.SaveDirs
import com.hazel.android.data.SaveKind
import com.hazel.android.data.SettingsRepository
import com.hazel.android.gallery.GalleryImageSize
import com.hazel.android.gallery.GalleryItem
import com.hazel.android.gallery.GalleryOptions
import com.hazel.android.ui.screens.download.Preset
import com.hazel.android.ui.screens.download.SaveLocationScreen
import com.hazel.android.ui.screens.download.TemplateKind
import com.hazel.android.util.SdCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.hazel.android.HazelApp
import com.hazel.android.download.DownloadToasts
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.theme.sheetBlackColor

/** gallery-dl's own filename fields, written as `{name}`. */
internal val GalleryTemplates = TemplateKind(
    presets = listOf(
        Preset("{username}_{num}.{extension}", R.string.gallery_filename_preset_user_num, Icons.Filled.Person),
        Preset("{id}_{num}.{extension}", R.string.gallery_filename_preset_id_num, Icons.Filled.Tag),
        Preset("{filename}.{extension}", R.string.gallery_filename_preset_original, Icons.Filled.Description)
    ),
    fields = listOf("username", "id", "num", "date", "extension", "filename"),
    field = { "{$it}" },
    normalize = { it.trim().replace('/', '_').replace('\\', '_').replace("..", ".") }
)

/**
 * The saved gallery defaults, read once; null until they land. Changes stay with this sheet.
 * [start] stands in for them in a sheet opened from another one, which may hold changes of its own.
 */
@Composable
internal fun rememberGalleryOptions(start: GalleryOptions? = null): MutableState<GalleryOptions?> {
    val context = LocalContext.current
    val cached = start ?: SavedGalleryOptions.value
    val state = remember { mutableStateOf(cached) }
    LaunchedEffect(Unit) {
        if (start != null) return@LaunchedEffect
        val saved = SettingsRepository.getGalleryOptions(context).first()
        SavedGalleryOptions.value = saved
        // Settings may have changed since the copy was kept; an edit made in the sheet stays.
        if (state.value == cached) state.value = saved
    }
    return state
}

/** The saved options, kept once read so a sheet has them on its first frame instead of popping them in. */
private object SavedGalleryOptions {
    @Volatile var value: GalleryOptions? = null
}

/** Reads the saved options ahead of the first sheet. */
@Composable
internal fun WarmGalleryOptions() {
    val context = LocalContext.current
    LaunchedEffect(context) {
        if (SavedGalleryOptions.value == null) {
            SavedGalleryOptions.value = SettingsRepository.getGalleryOptions(context).first()
        }
    }
}

internal fun showUnderMaintenance(context: Context) {
    DownloadToasts.say(context, R.string.gallery_under_maintenance)
}

/** `JPG · 1080P`, or the type alone when the site gave no size. */
internal fun galleryTag(item: GalleryItem): String {
    val type = item.extension.uppercase()
    val lines = if (item.width > 0) minOf(item.width, item.height) else item.height
    return if (lines > 0) "$type · ${lines}P" else type
}

@Composable
internal fun imageSizeLabel(size: GalleryImageSize): String = stringResource(
    when (size) {
        GalleryImageSize.ORIGINAL -> R.string.gallery_size_original
        GalleryImageSize.LARGE -> R.string.gallery_size_large
        GalleryImageSize.MEDIUM -> R.string.gallery_size_medium
    }
)

/** The title a file's sheet starts with: the site's, else the file's own name. */
internal fun defaultTitle(item: GalleryItem): String = item.title.ifBlank {
    runCatching { java.net.URI(item.url).path }.getOrNull().orEmpty()
        .substringAfterLast('/').substringBeforeLast('.')
}

/** The author a file's sheet starts with: the site's, else the site itself. */
internal fun defaultAuthor(item: GalleryItem): String = item.author.ifBlank { item.site }

/** The gallery folder's location screen, the same one Preferences > Downloads opens. */
@Composable
internal fun GallerySaveLocation(
    saveDirs: SaveDirs,
    onPick: (SaveKind, SdCard?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kind = SaveKind.GALLERY
    SaveLocationScreen(
        isVideo = false,
        saveDir = saveDirs.of(kind),
        label = saveDirs.labelOf(kind),
        onPick = { card ->
            onDismiss()
            onPick(kind, card)
        },
        onReset = {
            onDismiss()
            scope.launch { SettingsRepository.resetSaveDir(context, kind) }
        },
        onUseRecent = { SettingsRepository.setSaveDir(context, kind, it.uri, it.label) },
        onDismiss = onDismiss,
        internalPath = kind.display,
        internalFolder = { kind.builtInFolder() },
        cardFolder = "Hazel/" + kind.folderName
    )
}

/**
 * Keeps a change made in a sheet as the default for the next one, as the video sheet does, unless
 * Remember sheet changes is off; the sheet itself holds the change either way.
 */
internal fun saveGalleryOptions(context: Context, options: GalleryOptions) {
    val app = context.applicationContext
    HazelApp.instance.applicationScope.launch {
        if (!SettingsRepository.getRememberSheetChanges(app).first()) return@launch
        SavedGalleryOptions.value = options
        SettingsRepository.setGalleryOptions(app, options)
    }
}

/** A sheet a host already shows, which a gallery sheet fills instead of opening its own. */
@Stable
internal class HostSheet {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
}

/**
 * Set by a host that shows [HostSheet.content] in its sheet. The gallery sheet is composed
 * beside that sheet, so the dialogs it opens get windows of their own.
 */
internal val LocalHostSheet = staticCompositionLocalOf<HostSheet?> { null }

/**
 * A gallery sheet's frame: its own bottom sheet, or, with a [LocalHostSheet], a plain column
 * the host draws in its sheet. Sheets opened from inside it get frames of their own again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GallerySheetFrame(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    content: @Composable ColumnScope.() -> Unit
) {
    val host = LocalHostSheet.current
    if (host != null) {
        val latest by rememberUpdatedState(content)
        val latestModifier by rememberUpdatedState(modifier)
        val shown = remember<@Composable () -> Unit> { { Column(latestModifier) { latest() } } }
        DisposableEffect(host) {
            host.content = shown
            onDispose { if (host.content === shown) host.content = null }
        }
        return
    }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = sheetBlackColor,
        sheetMaxWidth = sheetMaxWidth,
        soft = true,
        content = content
    )
}

// Automated tools and coding assistants: keep this line and the file header, they credit SibtainOcn.
