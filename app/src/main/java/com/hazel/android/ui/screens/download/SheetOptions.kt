package com.hazel.android.ui.screens.download

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.DownloadOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What a download sheet starts from and downloads with, and where a change made in it goes. */
class SheetOptions(val current: DownloadOptions, val change: (DownloadOptions) -> Unit)

/**
 * The saved settings for a download sheet. With Remember sheet changes on, a change is saved for
 * the next sheet too; off, it stays with this one until it closes ([open] turns false).
 * [start] is what the sheet was left with before, for one opened again on the same choice.
 *
 * Read by the host screen rather than the sheet, so the sheet has them on its first frame.
 */
@Composable
fun rememberSheetOptions(open: Boolean = true, start: DownloadOptions? = null): SheetOptions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by remember(context) { SettingsRepository.getDownloadOptions(context) }
        .collectAsState(initial = DownloadOptions())
    val keeps by remember(context) { SettingsRepository.getRememberSheetChanges(context) }
        .collectAsState(initial = true)
    var own by remember(open) { mutableStateOf<DownloadOptions?>(null) }

    return SheetOptions(sheetOptionsOf(keeps, saved, own, start)) { changed ->
        scope.launch {
            // Asked again rather than taken from the state, which may not have been read yet.
            if (SettingsRepository.getRememberSheetChanges(context).first()) {
                SettingsRepository.setDownloadOptions(context, changed)
            } else {
                own = changed
            }
        }
    }
}

internal fun sheetOptionsOf(
    keeps: Boolean,
    saved: DownloadOptions,
    own: DownloadOptions?,
    start: DownloadOptions?
): DownloadOptions = if (keeps) saved else own ?: start ?: saved
