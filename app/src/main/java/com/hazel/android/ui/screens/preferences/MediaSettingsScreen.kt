package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.hazel.android.R

/** Everything that shapes how yt-dlp reads links and builds files. */
@Composable
fun MediaSettingsScreen(
    onBack: () -> Unit,
    onNavigateToFetchSettings: () -> Unit,
    onNavigateToSearchPlayback: () -> Unit,
    onNavigateToAdvanced: () -> Unit,
    onNavigateToProcessing: () -> Unit
) {
    SettingsScreen(title = stringResource(R.string.preferences_media_settings), onBack = onBack) {
        ConnectedRows(listOf(
            { ActionSettingRow(Icons.Filled.Speed, stringResource(R.string.preferences_link_reading), onNavigateToFetchSettings, trailing = { PreferencesChevron() }) },
            { ActionSettingRow(Icons.Filled.TravelExplore, stringResource(R.string.preferences_search_playback), onNavigateToSearchPlayback, trailing = { PreferencesChevron() }) },
            { ActionSettingRow(Icons.Filled.Build, stringResource(R.string.preferences_advanced), onNavigateToAdvanced, trailing = { PreferencesChevron() }) },
            { ActionSettingRow(Icons.Filled.Tune, stringResource(R.string.preferences_processing), onNavigateToProcessing, trailing = { PreferencesChevron() }) }
        ))
    }
}
