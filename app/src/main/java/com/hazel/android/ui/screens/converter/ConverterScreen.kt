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

package com.hazel.android.ui.screens.converter

import android.Manifest
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.hazel.android.R
import com.hazel.android.converter.ConverterViewModel
import com.hazel.android.data.ToolDir
import com.hazel.android.download.formatTimestamp
import com.hazel.android.download.playback.PlaybackController
import com.hazel.android.trimmer.AudioConvert
import com.hazel.android.trimmer.CoverArt
import com.hazel.android.trimmer.FileTrimmer
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.NoArtBackdrop
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.player.FullscreenPlayer
import com.hazel.android.ui.components.player.InlinePlayer
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.components.player.PlayerMenuWindows
import com.hazel.android.ui.components.player.rememberPlaybackController
import com.hazel.android.ui.components.player.rememberPlayerMenus
import com.hazel.android.ui.screens.download.DetailsStrip
import com.hazel.android.ui.screens.download.ExportProgress
import com.hazel.android.ui.screens.preferences.ActionSettingRow
import com.hazel.android.ui.screens.preferences.ConnectedRows
import com.hazel.android.ui.screens.preferences.MediaDetailsScreen
import com.hazel.android.ui.screens.preferences.PreferencesChevron
import com.hazel.android.ui.screens.preferences.SettingsScreen
import com.hazel.android.ui.screens.preferences.ToolLaunch
import com.hazel.android.ui.screens.preferences.ToolFolderRow
import com.hazel.android.ui.screens.preferences.ValueSettingRow
import com.hazel.android.ui.screens.preferences.coverShown
import com.hazel.android.util.PermissionHelper
import com.hazel.android.util.PickFile
import java.io.File

// A request for video/* alone goes to Android's photo picker, which hands over an id in place of the file's name.
private val PICK_TYPES = arrayOf("video/*", "application/vnd.rn-realmedia")

/** Takes the audio out of a video file on the phone; the picker opens when a file is to be chosen. */
@Composable
fun ConverterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: ConverterViewModel = viewModel()
    val state by vm.state.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(PickFile()) { uri: Uri? -> if (uri != null) vm.pick(context, uri) }
    fun pick() = runCatching { picker.launch(PICK_TYPES) }
        .onFailure { Toast.makeText(context, R.string.save_location_error_no_picker, Toast.LENGTH_SHORT).show() }

    // Up to Android 10 the save is a file write that needs this; a refusal still converts and the save says so.
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.convert(context) }
    fun convert() {
        if (PermissionHelper.needsLegacyStorageWrite() && !PermissionHelper.canWriteSharedStorage(context)) {
            storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else vm.convert(context)
    }

    LaunchedEffect(Unit) {
        val handed = ToolLaunch.convert
        ToolLaunch.convert = null
        if (handed != null) vm.pick(context, handed)
    }

    val prepared = state.prepared
    val busy = state.progress != null
    BackHandler(enabled = prepared != null, onBack = vm::close)
    SettingsScreen(title = stringResource(R.string.converter_title), onBack = if (prepared != null) vm::close else onBack) {
        val reading = state.reading
        if (prepared == null) {
            ConnectedRows(listOf(
                {
                    ActionSettingRow(
                        Icons.Filled.VideoFile,
                        stringResource(R.string.converter_choose_video),
                        onClick = { if (reading == null) pick() else vm.stop() },
                        summary = if (reading != null) stringResource(R.string.trimmer_reading, (reading * 100).toInt().coerceIn(0, 100))
                        else stringResource(R.string.converter_choose_video_hint),
                        trailing = { PreferencesChevron() }
                    )
                },
                { ToolFolderRow(ToolDir.CONVERTER, stringResource(R.string.converter_label_saved_to), Icons.Filled.MusicNote) }
            ))
            return@SettingsScreen
        }
        VideoPreview(
            file = prepared.input,
            cover = coverShown(state.cover, state.artwork?.toURI()?.toString()),
            paused = busy || editing
        )
        Spacer(modifier = Modifier.height(4.dp))
        DetailsStrip(
            title = state.details.title.ifBlank { prepared.name },
            subtitle = state.details.artist,
            onDetails = { if (!busy) editing = true }
        )
        Spacer(modifier = Modifier.height(8.dp))
        val target = state.target
        val copies = AudioConvert.copies(target, prepared)
        ConnectedRows(listOf(
            {
                ActionSettingRow(
                    if (prepared.hasVideo) Icons.Filled.VideoFile else Icons.Filled.AudioFile,
                    prepared.name,
                    onClick = { if (!busy) pick() },
                    summary = "${formatTimestamp(prepared.durationSeconds)} · ${Formatter.formatShortFileSize(context, state.sizeBytes)}",
                    enabled = !busy,
                    trailing = { Icon(Icons.Filled.SwapHoriz, contentDescription = stringResource(R.string.trimmer_cover_change)) }
                )
            },
            {
                ValueSettingRow(
                    Icons.Filled.GraphicEq,
                    stringResource(R.string.converter_label_convert_to),
                    listOf(targetName(target), "." + AudioConvert.extension(target, prepared),
                        if (copies) stringResource(R.string.converter_tag_no_reencode) else null).filterNotNull().joinToString(" · "),
                    onClick = { if (!busy) choosing = true },
                    enabled = !busy,
                    trailing = { PreferencesChevron() }
                )
            }
        ))
        Spacer(modifier = Modifier.height(16.dp))
        val progress = state.progress
        if (progress != null) {
            ExportProgress(progress, vm::stop, label = R.string.converter_progress, horizontalPadding = 4.dp)
        } else {
            Surface(
                onClick = ::convert,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.converter_convert), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (prepared != null && editing) {
        val ext = AudioConvert.extension(state.target, prepared)
        MediaDetailsScreen(
            initial = state.details,
            fields = FileTrimmer.fieldsFor(ext),
            artwork = state.artwork?.toURI()?.toString(),
            cover = state.cover,
            coverEditable = CoverArt.kind(ext) != CoverArt.Kind.NONE,
            keepLabel = stringResource(if (prepared.hasVideo) R.string.converter_cover_video else R.string.trimmer_cover_file),
            onDone = { details, cover -> vm.setDetails(details, cover); editing = false },
            onDismiss = { editing = false }
        )
    }

    if (prepared != null && choosing) FormatSheet(
        selected = state.target,
        copies = { AudioConvert.copies(it, prepared) },
        onPick = { vm.setTarget(it); choosing = false },
        onDismiss = { choosing = false }
    )

    state.saved?.let { entry ->
        AlertDialog(
            onDismissRequest = vm::dismissMessages,
            icon = { Icon(Icons.Filled.TaskAlt, null) },
            title = { Text(stringResource(R.string.trimmer_saved_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.trimmer_saved_body, entry.fileName, entry.savedPath)) },
            dismissButton = { TextButton(onClick = vm::dismissMessages) { Text(stringResource(R.string.batch_menu_done)) } },
            confirmButton = {
                TextButton(onClick = {
                    vm.dismissMessages()
                    if (entry.fileUri.isNotBlank()) OfflinePlayback.play(context, entry)
                }) { Text(stringResource(R.string.player_play)) }
            }
        )
    }

    if (state.failed || state.unreadable || state.notVideo) {
        AlertDialog(
            onDismissRequest = vm::dismissMessages,
            icon = { Icon(Icons.Filled.ErrorOutline, null) },
            title = {
                Text(
                    stringResource(when {
                        state.notVideo -> R.string.converter_not_video_title
                        state.unreadable -> R.string.trimmer_unreadable_title
                        else -> R.string.converter_error_title
                    }),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(stringResource(when {
                    state.notVideo -> R.string.converter_not_video_body
                    state.unreadable -> R.string.trimmer_unreadable_body
                    else -> R.string.converter_failed_body
                }))
            },
            confirmButton = { TextButton(onClick = vm::dismissMessages) { Text(stringResource(R.string.save_location_close)) } }
        )
    }
}

/** The picked video, waiting to be played; its cover when this phone cannot play it. */
@Composable
private fun VideoPreview(file: File, cover: String?, paused: Boolean) {
    val controller = rememberPlaybackController(Uri.fromFile(file).toString(), playWhenReady = false)
    val menus = rememberPlayerMenus()
    var fullscreen by remember(controller) { mutableStateOf(false) }
    LaunchedEffect(controller, paused) { if (paused) controller.pause() }

    val shape = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
    if (controller.phase == PlaybackController.Phase.FAILED) {
        Box(modifier = shape.background(Color.Black), contentAlignment = Alignment.Center) {
            if (cover != null) AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else NoArtBackdrop(Modifier.fillMaxSize(), markSize = 64.dp)
        }
        return
    }
    InlinePlayer(
        controller = controller,
        thumbnail = cover,
        fullscreen = fullscreen,
        onFullscreen = { fullscreen = true },
        menus = menus,
        onClose = null,
        modifier = shape
    )
    PlayerMenuWindows(controller, menus)
    if (fullscreen) FullscreenPlayer(controller = controller, thumbnail = cover, onExit = { fullscreen = false })
}

@Composable
private fun targetName(target: AudioConvert.Target): String = when (target) {
    AudioConvert.Target.ORIGINAL -> stringResource(R.string.converter_format_original)
    AudioConvert.Target.MP3 -> "MP3"
    AudioConvert.Target.AAC -> "AAC"
    AudioConvert.Target.OPUS -> "Opus"
    AudioConvert.Target.VORBIS -> "Vorbis"
    AudioConvert.Target.FLAC -> "FLAC"
    AudioConvert.Target.ALAC -> "ALAC"
    AudioConvert.Target.WAV -> "WAV"
}

private fun summaryOf(target: AudioConvert.Target): Int = when (target) {
    AudioConvert.Target.ORIGINAL -> R.string.converter_format_original_summary
    AudioConvert.Target.MP3 -> R.string.converter_format_mp3_summary
    AudioConvert.Target.AAC -> R.string.converter_format_aac_summary
    AudioConvert.Target.OPUS -> R.string.converter_format_opus_summary
    AudioConvert.Target.VORBIS -> R.string.converter_format_vorbis_summary
    AudioConvert.Target.FLAC -> R.string.converter_format_flac_summary
    AudioConvert.Target.ALAC -> R.string.converter_format_alac_summary
    AudioConvert.Target.WAV -> R.string.converter_format_wav_summary
}

private fun tagsOf(target: AudioConvert.Target): List<Int> = when (target) {
    AudioConvert.Target.ORIGINAL -> listOf(R.string.converter_tag_fastest)
    AudioConvert.Target.MP3 -> listOf(R.string.converter_tag_compatible)
    AudioConvert.Target.AAC -> listOf(R.string.converter_tag_recommended)
    AudioConvert.Target.OPUS -> listOf(R.string.converter_tag_best, R.string.converter_tag_small)
    AudioConvert.Target.VORBIS -> emptyList()
    AudioConvert.Target.FLAC, AudioConvert.Target.ALAC -> listOf(R.string.converter_tag_lossless, R.string.converter_tag_big)
    AudioConvert.Target.WAV -> listOf(R.string.converter_tag_lossless, R.string.converter_tag_biggest)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FormatSheet(
    selected: AudioConvert.Target,
    copies: (AudioConvert.Target) -> Boolean,
    onPick: (AudioConvert.Target) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                stringResource(R.string.converter_format_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
            )
            val targets = AudioConvert.Target.entries
            ConnectedRows(targets.map { target ->
                @Composable {
                    val on = target == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(target) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    targetName(target),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                val tags = tagsOf(target).map { stringResource(it) } +
                                    if (copies(target) && target != AudioConvert.Target.ORIGINAL) listOf(stringResource(R.string.converter_tag_no_reencode)) else emptyList()
                                tags.forEach { Tag(it) }
                            }
                            Text(
                                stringResource(summaryOf(target)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        if (on) Icon(
                            Icons.Filled.Check, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp).size(20.dp)
                        )
                    }
                }
            })
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
