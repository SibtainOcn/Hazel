package com.hazel.android.ui.screens.preferences

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hazel.android.R
import com.hazel.android.download.CutMode
import com.hazel.android.download.OneOffOptions
import com.hazel.android.trimmer.TrimmerViewModel
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.screens.download.CutExport
import com.hazel.android.ui.screens.download.CutSheet

private val TRIM_TYPES = arrayOf("video/*", "audio/*")

/** Trims any video or audio file on the phone; the picker opens as the screen does. */
@Composable
fun TrimmerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: TrimmerViewModel = viewModel()
    val state by vm.state.collectAsState()
    var asked by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pick(context, uri)
    }
    fun pick() = runCatching { picker.launch(TRIM_TYPES) }
        .onFailure { Toast.makeText(context, R.string.save_location_error_no_picker, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            pick()
        }
    }

    SettingsScreen(
        title = stringResource(R.string.trimmer_title),
        description = stringResource(R.string.trimmer_description),
        onBack = onBack
    ) {
        ConnectedRows(listOf {
            ActionSettingRow(
                Icons.Filled.ContentCut,
                stringResource(R.string.trimmer_pick),
                onClick = { if (!state.reading) pick() },
                summary = stringResource(if (state.reading) R.string.trimmer_reading else R.string.trimmer_pick_summary),
                trailing = { PreferencesChevron() }
            )
        })
    }

    val picked = state.picked
    val uri = state.uri
    if (picked != null && uri != null) {
        CutSheet(
            url = uri.toString(),
            thumbnail = null,
            durationSeconds = picked.durationSeconds.toInt(),
            current = OneOffOptions(),
            mode = CutMode.QUICK,
            onModeChange = {},
            export = CutExport(state.progress, vm::stop),
            onApply = { start, end -> vm.export(context, start, end) },
            onClear = {},
            onDismiss = vm::close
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
