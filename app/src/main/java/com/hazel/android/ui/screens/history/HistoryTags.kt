package com.hazel.android.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.DropdownMenu
import com.hazel.android.ui.components.DropdownMenuItem
import com.hazel.android.ui.components.ExpressiveTextField
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.components.FlatIconButton
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.screens.preferences.ChoiceRow
import com.hazel.android.ui.screens.preferences.groupShape
import com.hazel.android.ui.theme.glassBackdrop

/** The tags of the shown downloads as chips; one picked narrows the list to its group. */
@Composable
internal fun TagRow(
    tags: List<Pair<String, Int>>,
    picked: String?,
    onPick: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tags, key = { it.first.lowercase() }) { (tag, count) ->
                FlatChip(
                    label = "$tag · $count",
                    icon = Icons.Filled.Sell,
                    selected = tag.equals(picked, ignoreCase = true),
                    onClick = { onPick(tag) }
                )
            }
        }
        if (picked != null) {
            var open by remember { mutableStateOf(false) }
            Box {
                FlatIconButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.history_tag_manage),
                    onClick = { open = true }
                )
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_tag_rename)) },
                        icon = Icons.Filled.Edit,
                        tone = MenuTone.Accent,
                        onClick = {
                            open = false
                            onRename(picked)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_tag_delete)) },
                        icon = Icons.Filled.DeleteForever,
                        tone = MenuTone.Danger,
                        onClick = {
                            open = false
                            onDelete(picked)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Picks the tags of [entries]: a tag all of them carry starts ticked, and only the tags the user
 * changes are written, so a tag some of them carry stays as it is unless touched.
 */
@Composable
internal fun TagsDialog(
    entries: List<HistoryEntry>,
    known: List<String>,
    onDismiss: () -> Unit,
    onApply: (add: List<String>, remove: List<String>) -> Unit
) {
    val onAll = remember(entries) {
        known.filter { tag -> entries.all { e -> e.tags.any { it.equals(tag, ignoreCase = true) } } }.toSet()
    }
    val options = remember(known) { mutableStateListOf<String>().apply { addAll(known) } }
    val ticked = remember(entries) { mutableStateListOf<String>().apply { addAll(onAll) } }
    var typed by remember { mutableStateOf("") }

    fun addTyped() {
        val name = DownloadHistoryRepository.cleanTag(typed) ?: return
        val existing = options.firstOrNull { it.equals(name, ignoreCase = true) }
        if (existing == null) options.add(0, name)
        val tag = existing ?: name
        if (ticked.none { it.equals(tag, ignoreCase = true) }) ticked.add(tag)
        typed = ""
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.glassBackdrop(RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)) {
                Text(
                    stringResource(R.string.history_tags_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                )
                ExpressiveTextField(
                    value = typed,
                    onValueChange = { if (it.length <= DownloadHistoryRepository.TAG_MAX) typed = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text(stringResource(R.string.history_tags_new_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTyped() }),
                    trailingIcon = {
                        IconButton(onClick = { addTyped() }, enabled = DownloadHistoryRepository.cleanTag(typed) != null) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.history_tags_add))
                        }
                    }
                )
                if (options.isEmpty()) {
                    Text(
                        stringResource(R.string.history_tags_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp).padding(top = 12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(options, key = { _, tag -> tag.lowercase() }) { index, tag ->
                            val on = ticked.any { it.equals(tag, ignoreCase = true) }
                            ChoiceRow(
                                label = tag,
                                description = null,
                                chosen = on,
                                role = Role.Checkbox,
                                shape = groupShape(index, options.size),
                                leading = { ToneBadge(Icons.Filled.Sell, MenuTone.Accent) },
                                onClick = {
                                    if (on) ticked.removeAll { it.equals(tag, ignoreCase = true) } else ticked.add(tag)
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_clear_dialog_cancel)) }
                    TextButton(onClick = {
                        addTyped()
                        val add = ticked.filter { tag -> onAll.none { it.equals(tag, ignoreCase = true) } }
                        val remove = onAll.filter { tag -> ticked.none { it.equals(tag, ignoreCase = true) } }
                        onDismiss()
                        if (add.isNotEmpty() || remove.isNotEmpty()) onApply(add, remove)
                    }) { Text(stringResource(R.string.history_tags_done)) }
                }
            }
        }
    }
}

/** Asks for a tag's new name. */
@Composable
internal fun RenameTagDialog(tag: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember(tag) { mutableStateOf(tag) }
    val clean = DownloadHistoryRepository.cleanTag(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_tag_rename_title), fontWeight = FontWeight.Bold) },
        text = {
            ExpressiveTextField(
                value = name,
                onValueChange = { if (it.length <= DownloadHistoryRepository.TAG_MAX) name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { clean?.let { onDismiss(); onRename(it) } })
            )
        },
        confirmButton = {
            TextButton(onClick = { clean?.let { onDismiss(); onRename(it) } }, enabled = clean != null) {
                Text(stringResource(R.string.history_tags_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_clear_dialog_cancel)) }
        }
    )
}

/** Confirms taking a tag off every download that carries it. */
@Composable
internal fun DeleteTagDialog(tag: String, count: Int, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_tag_delete_title), fontWeight = FontWeight.Bold) },
        text = {
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.history_tag_delete_body, count, count, tag),
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onDelete() }) { Text(stringResource(R.string.history_tag_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_clear_dialog_cancel)) }
        }
    )
}
