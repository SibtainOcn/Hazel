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

package com.hazel.android.ui.screens.history

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.util.MediaPresence
import com.hazel.android.util.MediaDeleter
import kotlinx.coroutines.launch

/**
 * Deletes the files of the given downloads and takes them off the list, asking Android first
 * where it wants the user's consent. [presence] tells which files are already gone; [toast]
 * says how it went (text, whether it went well).
 */
@Composable
internal fun rememberFileDeleter(
    presence: Map<Long, Boolean>,
    noAccess: () -> Set<Long> = { emptySet() },
    toast: (String, Boolean) -> Unit
): (List<HistoryEntry>) -> Unit {
    val context = LocalContext.current
    val resources = context.resources
    val scope = rememberCoroutineScope()
    var consentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val ids = consentIds
        consentIds = emptySet()
        if (result.resultCode == Activity.RESULT_OK && ids.isNotEmpty()) {
            scope.launch {
                DownloadHistoryRepository.removeAll(context, ids)
                MediaPresence.forget()
                toast(resources.getQuantityString(R.plurals.history_toast_files_deleted, ids.size, ids.size), true)
            }
        }
    }

    return { entries ->
        scope.launch {
            val (locked, open) = noAccess().let { ids -> entries.partition { it.id in ids } }
            val gone = open.filter { presence[it.id] == false }.mapTo(HashSet()) { it.id }
            val outcome = DownloadHistoryRepository.deleteFiles(context, open, gone)
            val request = MediaDeleter.consentRequest(context, outcome.consentUris)
            val asked = request != null && runCatching {
                consentIds = outcome.consentIds
                consentLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure { consentIds = emptySet() }.isSuccess
            val failed = locked.size + outcome.failed + if (asked) 0 else outcome.consentIds.size
            when {
                failed > 0 -> toast(resources.getQuantityString(R.plurals.history_toast_files_delete_failed, failed, failed), false)
                outcome.deleted > 0 -> toast(
                    resources.getQuantityString(R.plurals.history_toast_files_deleted, outcome.deleted, outcome.deleted), true
                )
                outcome.removedIds.isNotEmpty() -> toast(
                    resources.getQuantityString(R.plurals.history_toast_removed, outcome.removedIds.size, outcome.removedIds.size), true
                )
            }
        }
    }
}

/** Asks before [entries]' files are deleted for good; [presence] tells which are already gone. */
@Composable
internal fun DeleteFilesDialog(
    entries: List<HistoryEntry>,
    presence: Map<Long, Boolean>,
    noAccess: Set<Long> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val goneCount = entries.count { presence[it.id] == false && it.id !in noAccess }
    val fileCount = entries.size - goneCount
    com.hazel.android.ui.components.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            androidx.compose.material3.Text(
                androidx.compose.ui.res.stringResource(
                    if (entries.size == 1) R.string.history_delete_dialog_title else R.string.history_delete_many_title
                ),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
        },
        text = {
            androidx.compose.material3.Text(
                if (entries.size == 1) androidx.compose.ui.res.stringResource(R.string.history_delete_dialog_body, entries.single().fileName)
                else listOfNotNull(
                    androidx.compose.ui.res.pluralStringResource(R.plurals.history_delete_many_body, fileCount, fileCount).takeIf { fileCount > 0 },
                    androidx.compose.ui.res.pluralStringResource(R.plurals.history_delete_many_gone, goneCount, goneCount).takeIf { goneCount > 0 }
                ).joinToString("\n\n")
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onConfirm) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.history_delete_dialog_confirm))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.history_delete_dialog_cancel))
            }
        }
    )
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
