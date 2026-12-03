package com.hazel.android.ui.screens.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.data.SaveDir
import com.hazel.android.data.SettingsRepository
import com.hazel.android.data.ToolDir
import com.hazel.android.ui.screens.download.SaveLocationScreen
import com.hazel.android.ui.screens.download.rememberToolDirPicker
import kotlinx.coroutines.launch

/** Where [tool] saves: its own folder, the built-in Hazel one of its kind until another is picked here. */
@Composable
internal fun ToolFolderRow(tool: ToolDir, title: String, icon: ImageVector = Icons.Filled.FolderOpen, enabled: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dir by remember(context, tool) { SettingsRepository.getToolDir(context, tool) }.collectAsState(initial = SaveDir())
    var open by rememberSaveable { mutableStateOf(false) }
    val pick = rememberToolDirPicker { dir.uri }
    val label = tool.labelOf(dir)

    ValueSettingRow(icon, title, label, onClick = { open = true }, enabled = enabled, trailing = { PreferencesChevron() })

    if (open) {
        SaveLocationScreen(
            isVideo = tool.isVideo,
            saveDir = dir,
            label = label,
            onPick = { card ->
                open = false
                pick(tool, card)
            },
            onReset = {
                open = false
                scope.launch { SettingsRepository.setToolDir(context, tool, "", "") }
            },
            onUseRecent = { SettingsRepository.setToolDir(context, tool, it.uri, it.label) },
            onDismiss = { open = false }
        )
    }
}
