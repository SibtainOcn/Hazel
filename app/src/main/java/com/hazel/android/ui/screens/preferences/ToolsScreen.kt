package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import com.hazel.android.R

/** Standalone utilities that work on files already on the phone. */
@Composable
fun ToolsScreen(
    onBack: () -> Unit,
    onNavigateToConverter: () -> Unit,
    onNavigateToTrimmer: () -> Unit
) {
    SettingsScreen(title = stringResource(R.string.tools_title), onBack = onBack) {
        ConnectedRows(listOf(
            {
                ActionSettingRow(
                    ImageVector.vectorResource(R.drawable.music),
                    stringResource(R.string.preferences_converter),
                    onNavigateToConverter,
                    trailing = { PreferencesChevron() }
                )
            },
            {
                ActionSettingRow(
                    Icons.Filled.ContentCut,
                    stringResource(R.string.trimmer_title),
                    onNavigateToTrimmer,
                    summary = stringResource(R.string.trimmer_row_summary),
                    trailing = { PreferencesChevron() }
                )
            }
        ))
    }
}
