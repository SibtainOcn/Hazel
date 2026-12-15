package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalResources
import com.hazel.android.data.HistoryEntry
import com.hazel.android.ui.components.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.AutoTagRules
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.SettingsRepository
import com.hazel.android.ui.components.DropdownMenu
import com.hazel.android.ui.components.DropdownMenuItem
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.download.DownloadToasts
import com.hazel.android.ui.screens.history.DeleteTagDialog
import com.hazel.android.ui.screens.history.rememberFileDeleter
import com.hazel.android.ui.screens.history.RenameTagSheet
import kotlinx.coroutines.launch

/** Everything about tags in one place: how All Downloads shows them, auto tags, and the tags themselves. */
@Composable
fun TagsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val history by remember(context) { DownloadHistoryRepository.getHistory(context) }.collectAsState(initial = emptyList())
    val tagOrder by remember(context) { DownloadHistoryRepository.tagOrder(context) }.collectAsState(initial = emptyList())
    val tags = remember(history, tagOrder) { DownloadHistoryRepository.tagCounts(history, tagOrder) }
    val groupByTag by remember(context) { SettingsRepository.getHistoryGroupByTag(context) }.collectAsState(initial = false)
    val autoTags by remember(context) { SettingsRepository.getAutoTagRules(context) }.collectAsState(initial = AutoTagRules())
    val setAutoTags: (AutoTagRules) -> Unit = { rules -> scope.launch { SettingsRepository.setAutoTagRules(context, rules) } }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var askHide by remember { mutableStateOf<Pair<String, List<HistoryEntry>>?>(null) }
    val hiding by remember(context) { DownloadHistoryRepository.hidingTags(context) }.collectAsState(initial = emptySet())
    val resources = LocalResources.current
    val hideExisting: (List<HistoryEntry>) -> Unit = { entries ->
        scope.launch {
            val failed = DownloadHistoryRepository.hideFiles(context, entries)
            val moved = entries.size - failed
            DownloadToasts.say(
                context,
                if (failed > 0) resources.getQuantityString(R.plurals.history_toast_hide_failed, failed, failed)
                else resources.getQuantityString(R.plurals.history_toast_hidden, moved, moved)
            )
        }
    }
    val toggleHide: (String) -> Unit = { tag ->
        if (tag.lowercase() in hiding) {
            scope.launch { DownloadHistoryRepository.setTagHides(context, tag, false) }
        } else {
            val shown = history.filter { e -> !e.hidden && e.tags.any { it.equals(tag, ignoreCase = true) } }
            if (shown.isEmpty()) scope.launch { DownloadHistoryRepository.setTagHides(context, tag, true) }
            else askHide = tag to shown
        }
    }
    val deleteFiles = rememberFileDeleter(emptyMap()) { text, _ -> DownloadToasts.say(context, text) }

    SettingsScreen(title = stringResource(R.string.history_tags_title), onBack = onBack) {
        ConnectedRows(listOf {
            SwitchSettingRow(
                icon = Icons.Filled.ViewCarousel,
                title = stringResource(R.string.history_group_by_tag),
                summary = stringResource(R.string.tags_group_by_description),
                checked = groupByTag,
                onCheckedChange = { on -> scope.launch { SettingsRepository.setHistoryGroupByTag(context, on) } }
            )
        })

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSection(
            title = stringResource(R.string.auto_tag_title),
            rows = listOf(
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Person,
                        title = stringResource(R.string.auto_tag_author),
                        summary = stringResource(R.string.auto_tag_author_description),
                        checked = autoTags.author,
                        onCheckedChange = { setAutoTags(autoTags.copy(author = it)) }
                    )
                },
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Public,
                        title = stringResource(R.string.auto_tag_site),
                        summary = stringResource(R.string.auto_tag_site_description),
                        checked = autoTags.site,
                        onCheckedChange = { setAutoTags(autoTags.copy(site = it)) }
                    )
                },
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Category,
                        title = stringResource(R.string.auto_tag_type),
                        summary = stringResource(R.string.auto_tag_type_description),
                        checked = autoTags.type,
                        onCheckedChange = { setAutoTags(autoTags.copy(type = it)) }
                    )
                }
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (tags.isEmpty()) {
            Text(
                stringResource(R.string.tags_yours_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp, start = 4.dp)
            )
            Text(
                stringResource(R.string.tags_yours_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            SettingsSection(
                title = stringResource(R.string.tags_yours_title),
                rows = tags.map { (tag, count) ->
                    {
                        var open by remember { mutableStateOf(false) }
                        val hides = tag.lowercase() in hiding
                        val countText = pluralStringResource(R.plurals.history_group_count, count, count)
                        Box {
                            ActionSettingRow(
                                icon = if (hides) Icons.Filled.HideImage else Icons.Filled.Sell,
                                title = tag,
                                summary = if (hides) stringResource(R.string.tags_row_hides, countText) else countText,
                                onClick = { open = true }
                            )
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (hides) R.string.tags_hide_off else R.string.tags_hide_on)) },
                                    icon = if (hides) Icons.Filled.PhotoLibrary else Icons.Filled.HideImage,
                                    tone = MenuTone.Info,
                                    onClick = {
                                        open = false
                                        toggleHide(tag)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.history_tag_rename)) },
                                    icon = Icons.Filled.Edit,
                                    tone = MenuTone.Accent,
                                    onClick = {
                                        open = false
                                        renaming = tag
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.history_tag_delete)) },
                                    icon = Icons.Filled.DeleteForever,
                                    tone = MenuTone.Danger,
                                    onClick = {
                                        open = false
                                        deleting = tag to count
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    }

    renaming?.let { tag ->
        RenameTagSheet(
            tag = tag,
            onDismiss = { renaming = null },
            onRename = { name -> scope.launch { DownloadHistoryRepository.renameTag(context, tag, name) } }
        )
    }

    askHide?.let { (tag, shown) ->
        AlertDialog(
            onDismissRequest = { askHide = null },
            title = { Text(stringResource(R.string.tags_hide_dialog_title, tag), fontWeight = FontWeight.Bold) },
            text = { Text(pluralStringResource(R.plurals.tags_hide_dialog_body, shown.size, shown.size)) },
            confirmButton = {
                TextButton(onClick = {
                    askHide = null
                    scope.launch {
                        DownloadHistoryRepository.setTagHides(context, tag, true)
                        SettingsRepository.setHideHintSeen(context)
                    }
                    hideExisting(shown)
                }) { Text(stringResource(R.string.tags_hide_existing)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askHide = null
                    scope.launch {
                        DownloadHistoryRepository.setTagHides(context, tag, true)
                        SettingsRepository.setHideHintSeen(context)
                    }
                }) { Text(stringResource(R.string.tags_hide_new_only)) }
            }
        )
    }

    deleting?.let { (tag, count) ->
        DeleteTagDialog(
            tag = tag,
            count = count,
            onDismiss = { deleting = null },
            onDelete = { scope.launch { DownloadHistoryRepository.deleteTag(context, tag) } },
            onDeleteFiles = { deleteFiles(history.filter { e -> e.tags.any { it.equals(tag, ignoreCase = true) } }) }
        )
    }
}
