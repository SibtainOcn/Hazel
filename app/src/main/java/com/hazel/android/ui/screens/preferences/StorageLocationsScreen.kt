package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.LOCK_HIDDEN_AND_AUTO_TAGS
import com.hazel.android.data.SaveDirs
import com.hazel.android.data.SaveKind
import com.hazel.android.data.SettingsRepository
import com.hazel.android.ui.screens.download.SaveLocationScreen
import com.hazel.android.ui.screens.download.rememberSaveKindPicker
import com.hazel.android.util.FolderUtil
import com.hazel.android.util.HiddenFiles
import kotlinx.coroutines.launch
import android.os.Environment
import java.io.File

/**
 * Shows all Hazel storage locations with an option to open each in the system file manager.
 */
@Composable
fun StorageLocationsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val wifiOnly by remember(context) { SettingsRepository.getWifiOnly(context) }.collectAsState(initial = false)
    val saveDirs by remember(context) { SettingsRepository.getSaveDirs(context) }.collectAsState(initial = SaveDirs())
    val autoTags by remember(context) { SettingsRepository.getAutoTagRules(context) }
        .collectAsState(initial = com.hazel.android.data.AutoTagRules())
    val setAutoTags: (com.hazel.android.data.AutoTagRules) -> Unit = { rules ->
        scope.launch { SettingsRepository.setAutoTagRules(context, rules) }
    }
    // The kind whose folder is being looked at or chosen, or null when none is.
    var dirDialogFor by remember { mutableStateOf<SaveKind?>(null) }

    // The same picker the download sheet uses: any folder or an SD card, saved for the
    // kind it was made for until it is changed or reset.
    val pickSaveDir = rememberSaveKindPicker(saveDirs)

    SettingsScreen(
        title = stringResource(R.string.storage_locations_title),
        onBack = onBack
    ) {
        // Locations card
        ConnectedRows(listOf(
            {
                // One row per kind: each is saved on its own, the built-in folder until a
                // folder is picked for it.
                StorageLocationItem(
                    icon = Icons.Filled.MusicNote,
                    title = stringResource(R.string.format_sheet_tab_audio),
                    path = saveDirs.labelOf(SaveKind.AUDIO),
                    onClick = { dirDialogFor = SaveKind.AUDIO }
                )
            },
            {
                StorageLocationItem(
                    icon = Icons.Filled.Videocam,
                    title = stringResource(R.string.format_sheet_tab_video),
                    path = saveDirs.labelOf(SaveKind.VIDEO),
                    onClick = { dirDialogFor = SaveKind.VIDEO }
                )
            },
            {
                StorageLocationItem(
                    icon = Icons.Filled.PhotoLibrary,
                    title = stringResource(R.string.storage_locations_gallery),
                    path = saveDirs.labelOf(SaveKind.GALLERY),
                    onClick = { dirDialogFor = SaveKind.GALLERY }
                )
            },
            {
                StorageLocationItem(
                    icon = Icons.Filled.HideImage,
                    title = stringResource(R.string.history_hidden_title),
                    path = HiddenFiles.RELATIVE_PATH,
                    enabled = !LOCK_HIDDEN_AND_AUTO_TAGS,
                    onClick = {
                        FolderUtil.open(context, File(Environment.getExternalStorageDirectory(), HiddenFiles.RELATIVE_PATH))
                    }
                )
            }
        ))

        Spacer(modifier = Modifier.height(12.dp))

        ConnectedRows(listOf(
            {
                // Checked as a download starts, not while one runs: stopping a transfer
                // partway because the phone changed networks wastes the data it has
                // already spent.
                SwitchSettingRow(
                    icon = Icons.Filled.Wifi,
                    title = stringResource(R.string.storage_locations_wifi_only),
                    summary = stringResource(R.string.storage_locations_wifi_only_description),
                    checked = wifiOnly,
                    onCheckedChange = { enabled ->
                        scope.launch { SettingsRepository.setWifiOnly(context, enabled) }
                    }
                )
            }
        ))

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSection(
            title = stringResource(R.string.auto_tag_title),
            enabled = !LOCK_HIDDEN_AND_AUTO_TAGS,
            rows = listOf(
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Person,
                        title = stringResource(R.string.auto_tag_author),
                        summary = stringResource(R.string.auto_tag_author_description),
                        checked = autoTags.author,
                        enabled = !LOCK_HIDDEN_AND_AUTO_TAGS,
                        onCheckedChange = { setAutoTags(autoTags.copy(author = it)) }
                    )
                },
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Public,
                        title = stringResource(R.string.auto_tag_site),
                        summary = stringResource(R.string.auto_tag_site_description),
                        checked = autoTags.site,
                        enabled = !LOCK_HIDDEN_AND_AUTO_TAGS,
                        onCheckedChange = { setAutoTags(autoTags.copy(site = it)) }
                    )
                },
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Category,
                        title = stringResource(R.string.auto_tag_type),
                        summary = stringResource(R.string.auto_tag_type_description),
                        checked = autoTags.type,
                        enabled = !LOCK_HIDDEN_AND_AUTO_TAGS,
                        onCheckedChange = { setAutoTags(autoTags.copy(type = it)) }
                    )
                }
            )
        )
    }

    dirDialogFor?.let { kind ->
        SaveLocationScreen(
            isVideo = kind == SaveKind.VIDEO,
            saveDir = saveDirs.of(kind),
            label = saveDirs.labelOf(kind),
            onPick = { card ->
                dirDialogFor = null
                pickSaveDir(kind, card)
            },
            onReset = {
                dirDialogFor = null
                scope.launch { SettingsRepository.resetSaveDir(context, kind) }
            },
            onUseRecent = { SettingsRepository.setSaveDir(context, kind, it.uri, it.label) },
            onDismiss = { dirDialogFor = null },
            internalPath = kind.display,
            internalFolder = { kind.builtInFolder() },
            cardFolder = "Hazel/" + kind.folderName
        )
    }
}

@Composable
private fun StorageLocationItem(
    icon: ImageVector,
    title: String,
    path: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    // Same dimming as the other settings rows when they are off.
    val alpha = if (enabled) 1f else 0.38f
    ListItem(
        headlineContent = {
            Text(
                title,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
            )
        },
        supportingContent = {
            Text(
                path,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f * alpha)
            )
        },
        leadingContent = { SettingIcon(icon, alpha) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)
    )
}
