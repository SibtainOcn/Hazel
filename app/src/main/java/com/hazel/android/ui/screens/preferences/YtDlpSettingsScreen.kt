package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hazel.android.R

/** Everything that shapes how yt-dlp reads links and builds files. */
@Composable
fun YtDlpSettingsScreen(
    onBack: () -> Unit,
    onNavigateToFetchSettings: () -> Unit,
    onNavigateToAdvanced: () -> Unit,
    onNavigateToProcessing: () -> Unit
) {
    SettingsScreen(title = stringResource(R.string.preferences_ytdlp_settings), onBack = onBack) {
        ConnectedRows(listOf(
            { PreferenceRow(stringResource(R.string.preferences_link_reading), Icons.Filled.Speed, onClick = onNavigateToFetchSettings) },
            { PreferenceRow(stringResource(R.string.preferences_advanced), Icons.Filled.Build, onClick = onNavigateToAdvanced) },
            { PreferenceRow(stringResource(R.string.preferences_processing), Icons.Filled.Tune, onClick = onNavigateToProcessing) }
        ))
    }
}
