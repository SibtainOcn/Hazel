package com.hazel.android.ui.screens.preferences

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hazel.android.R
import com.hazel.android.download.CutMode
import com.hazel.android.download.OneOffOptions
import com.hazel.android.trimmer.FileTrimmer
import com.hazel.android.trimmer.TrimmerViewModel
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.screens.download.CutExport
import com.hazel.android.ui.screens.download.CutSheet
import com.hazel.android.ui.screens.download.EditableField
import com.hazel.android.ui.screens.download.SheetDownloadPill

private val TRIM_TYPES = arrayOf("video/*", "audio/*")

/** A file handed to a tool from elsewhere in the app (All Downloads), taken once by the tool's screen. */
object ToolLaunch {
    @Volatile var trim: Uri? = null
    @Volatile var convert: Uri? = null
}

/** Trims any video or audio file on the phone; the picker opens as the screen does. */
@Composable
fun TrimmerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: TrimmerViewModel = viewModel()
    val state by vm.state.collectAsState()
    var asked by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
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
        ConnectedRows(listOf {
            ActionSettingRow(
                Icons.Filled.ContentCut,
                stringResource(R.string.trimmer_pick),
                onClick = { if (reading == null) pick() else vm.stop() },
                summary = if (reading != null) stringResource(R.string.trimmer_reading, (reading * 100).toInt().coerceIn(0, 100))
                else stringResource(R.string.trimmer_pick_summary),
                trailing = { PreferencesChevron() }
            )
        })
    }

    val prepared = state.prepared
    val uri = state.uri
    if (prepared != null && uri != null) {
        CutSheet(
            url = uri.toString(),
            thumbnail = null,
            durationSeconds = prepared.durationSeconds.toInt(),
            current = OneOffOptions(),
            mode = CutMode.QUICK,
            onModeChange = {},
            export = CutExport(
                progress = state.progress,
                onStop = vm::stop,
                title = state.details.title.ifBlank { prepared.name },
                subtitle = state.details.artist,
                onDetails = { if (state.progress == null) editing = true }.takeIf { prepared.fields.isNotEmpty() }
            ),
            onApply = { start, end -> vm.export(context, start, end) },
            onClear = {},
            onDismiss = vm::close
        )
        if (editing) DetailsSheet(state.details, prepared.fields, onDone = { vm.setDetails(it); editing = false }, onDismiss = { editing = false })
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

/** Every tag the file carries that can be edited; OK keeps the edits for the export. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(initial: FileTrimmer.Details, fields: Set<FileTrimmer.Field>, onDone: (FileTrimmer.Details) -> Unit, onDismiss: () -> Unit) {
    var details by remember { mutableStateOf(initial) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                stringResource(R.string.trimmer_details),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            if (FileTrimmer.Field.TITLE in fields) EditableField(stringResource(R.string.trimmer_field_title), details.title, { details = details.copy(title = it) })
            if (FileTrimmer.Field.ARTIST in fields) EditableField(stringResource(R.string.trimmer_field_artist), details.artist, { details = details.copy(artist = it) })
            if (FileTrimmer.Field.ALBUM in fields) EditableField(stringResource(R.string.trimmer_field_album), details.album, { details = details.copy(album = it) })
            if (FileTrimmer.Field.DATE in fields) EditableField(stringResource(R.string.trimmer_field_date), details.date, { details = details.copy(date = it) })
            if (FileTrimmer.Field.GENRE in fields) EditableField(stringResource(R.string.trimmer_field_genre), details.genre, { details = details.copy(genre = it) })
            if (FileTrimmer.Field.DESCRIPTION in fields) EditableField(
                stringResource(R.string.trimmer_field_description), details.description,
                { details = details.copy(description = it) }, singleLine = false
            )
            if (FileTrimmer.Field.LINK in fields) EditableField(
                stringResource(R.string.trimmer_field_link), details.link, { details = details.copy(link = it) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            SheetDownloadPill(
                label = stringResource(R.string.format_sheet_ok),
                icon = Icons.Filled.Check,
                enabled = true,
                onClick = { onDone(details) },
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
