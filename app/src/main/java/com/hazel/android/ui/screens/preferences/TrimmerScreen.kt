package com.hazel.android.ui.screens.preferences

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hazel.android.R
import com.hazel.android.util.PickFile
import com.hazel.android.download.CutMode
import com.hazel.android.download.OneOffOptions
import com.hazel.android.trimmer.CoverArt
import com.hazel.android.trimmer.FileTrimmer
import com.hazel.android.trimmer.TrimmerViewModel
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.screens.download.CutExport
import com.hazel.android.ui.screens.download.CutSheet

private val TRIM_TYPES = arrayOf("video/*", "audio/*")

/** A file handed to a tool from elsewhere in the app (All Downloads), taken once by the tool's screen. */
object ToolLaunch {
    @Volatile var trim: Uri? = null
    @Volatile var convert: Uri? = null
}

/** Trims any video or audio file on the phone; the picker opens as the screen does. */
@Composable
fun TrimmerScreen(onBack: () -> Unit, onOpenStorage: () -> Unit) {
    val context = LocalContext.current
    val vm: TrimmerViewModel = viewModel()
    val state by vm.state.collectAsState()
    var asked by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(PickFile()) { uri ->
        if (uri != null) vm.pick(context, uri)
    }
    fun pick() = runCatching { picker.launch(TRIM_TYPES) }
        .onFailure { Toast.makeText(context, R.string.save_location_error_no_picker, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(Unit) {
        val handed = ToolLaunch.trim
        ToolLaunch.trim = null
        when {
            handed != null -> {
                asked = true
                vm.pick(context, handed)
            }
            !asked -> {
                asked = true
                pick()
            }
        }
    }

    SettingsScreen(
        title = stringResource(R.string.trimmer_title),
        description = stringResource(R.string.trimmer_description),
        onBack = onBack
    ) {
        val reading = state.reading
        val videoDir by rememberSaveDirLabel(audio = false, folder = FileTrimmer.TRIMMED)
        val audioDir by rememberSaveDirLabel(audio = true, folder = FileTrimmer.TRIMMED)
        ConnectedRows(listOf(
            {
                ActionSettingRow(
                    Icons.Filled.ContentCut,
                    stringResource(R.string.trimmer_pick),
                    onClick = { if (reading == null) pick() else vm.stop() },
                    summary = if (reading != null) stringResource(R.string.trimmer_reading, (reading * 100).toInt().coerceIn(0, 100))
                    else stringResource(R.string.trimmer_pick_summary),
                    trailing = { PreferencesChevron() }
                )
            },
            { ValueSettingRow(Icons.Filled.Movie, stringResource(R.string.trimmer_saved_video), videoDir, onClick = onOpenStorage, trailing = { PreferencesChevron() }) },
            { ValueSettingRow(Icons.Filled.MusicNote, stringResource(R.string.trimmer_saved_audio), audioDir, onClick = onOpenStorage, trailing = { PreferencesChevron() }) }
        ))
        ToolsSaveHint()
    }

    val prepared = state.prepared
    val uri = state.uri
    if (prepared != null && uri != null) {
        CutSheet(
            url = uri.toString(),
            thumbnail = coverShown(state.cover, state.artwork),
            durationSeconds = prepared.durationSeconds.toInt(),
            current = OneOffOptions(),
            mode = CutMode.QUICK,
            onModeChange = {},
            export = CutExport(
                progress = state.progress,
                onStop = vm::stop,
                title = state.details.title.ifBlank { prepared.name },
                subtitle = state.details.artist,
                onDetails = { if (state.progress == null) editing = true }
                    .takeIf { prepared.fields.isNotEmpty() || prepared.coverKind != CoverArt.Kind.NONE }
            ),
            onApply = { start, end -> vm.export(context, start, end) },
            onClear = {},
            onDismiss = vm::close
        )
        if (editing) MediaDetailsScreen(
            initial = state.details,
            fields = prepared.fields,
            artwork = state.artwork,
            cover = state.cover,
            coverEditable = prepared.coverKind != CoverArt.Kind.NONE,
            keepLabel = stringResource(R.string.trimmer_cover_file),
            onDone = { details, cover -> vm.setDetails(details, cover); editing = false },
            onDismiss = { editing = false }
        )
    }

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

    if (state.failed || state.unreadable) {
        AlertDialog(
            onDismissRequest = vm::dismissMessages,
            icon = { Icon(Icons.Filled.ErrorOutline, null) },
            title = {
                Text(
                    stringResource(if (state.unreadable) R.string.trimmer_unreadable_title else R.string.trimmer_failed_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = { Text(stringResource(if (state.unreadable) R.string.trimmer_unreadable_body else R.string.trimmer_failed_body)) },
            confirmButton = { TextButton(onClick = vm::dismissMessages) { Text(stringResource(R.string.save_location_close)) } }
        )
    }
}
