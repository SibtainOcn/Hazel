package com.hazel.android.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.DropdownMenu
import com.hazel.android.ui.components.DropdownMenuItem
import com.hazel.android.ui.components.ExpressiveTextField
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.screens.preferences.ChoiceRow
import com.hazel.android.ui.screens.preferences.groupShape
import kotlinx.coroutines.launch

/** The tags of the shown downloads as chips: a tap narrows the list to one, a hold opens its menu. */
@Composable
internal fun TagChips(
    tags: List<Pair<String, Int>>,
    picked: String?,
    onPick: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Int) -> Unit
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val left = if (rtl) 1 else -1
    tags.forEachIndexed { index, (tag, count) ->
        var open by remember { mutableStateOf(false) }
        Box {
            FlatChip(
                label = "$tag · $count",
                icon = Icons.Filled.Sell,
                selected = tag.equals(picked, ignoreCase = true),
                onClick = { onPick(tag) },
                onLongClick = { open = true }
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.history_tag_rename)) },
                    icon = Icons.Filled.Edit,
                    tone = MenuTone.Accent,
                    onClick = {
                        open = false
                        onRename(tag)
                    }
                )
                if (index + left in tags.indices) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_tag_move_left)) },
                        icon = Icons.Filled.KeyboardDoubleArrowLeft,
                        tone = MenuTone.Neutral,
                        onClick = {
                            open = false
                            onMove(tag, left)
                        }
                    )
                }
                if (index - left in tags.indices) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.history_tag_move_right)) },
                        icon = Icons.Filled.KeyboardDoubleArrowRight,
                        tone = MenuTone.Neutral,
                        onClick = {
                            open = false
                            onMove(tag, -left)
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.history_tag_delete)) },
                    icon = Icons.Filled.DeleteForever,
                    tone = MenuTone.Danger,
                    onClick = {
                        open = false
                        onDelete(tag)
                    }
                )
            }
        }
    }
}

/** A short sheet with a title, a Done button beside it and [content] below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagSheetFrame(
    title: String,
    canFinish: Boolean,
    onDismiss: () -> Unit,
    onFinish: () -> Unit,
    content: @Composable () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val finish = {
        if (!closing) {
            closing = true
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                onDismiss()
                onFinish()
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Button(onClick = finish, enabled = canFinish, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(stringResource(R.string.history_tags_done), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

/**
 * Picks the tags of [entries]: a tag all of them carry starts ticked, and only the tags the user
 * changes are written, so a tag some of them carry stays as it is unless touched.
 */
@Composable
internal fun TagsSheet(
    entries: List<HistoryEntry>,
    known: List<String>,
    onDismiss: () -> Unit,
    hiding: Set<String> = emptySet(),
    onApply: (add: List<String>, remove: List<String>) -> Unit
) {
    val onAll = remember(entries) {
        known.filter { tag -> entries.all { e -> e.tags.any { it.equals(tag, ignoreCase = true) } } }
    }
    TagPickerSheet(onAll, known, hiding, onDismiss) { ticked ->
        val add = ticked.filter { tag -> onAll.none { it.equals(tag, ignoreCase = true) } }
        val remove = onAll.filter { tag -> ticked.none { it.equals(tag, ignoreCase = true) } }
        if (add.isNotEmpty() || remove.isNotEmpty()) onApply(add, remove)
    }
}

/**
 * Picks tags for a download a sheet is about to start: the tags already in use, plus new
 * ones typed in. Tags whose downloads are hidden show the hide icon.
 */
@Composable
internal fun DownloadTagsSheet(picked: List<String>, onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val context = LocalContext.current
    val known by produceState<List<String>?>(null) { value = DownloadHistoryRepository.tagNames(context) }
    val hiding by remember(context) { DownloadHistoryRepository.hidingTags(context) }.collectAsState(initial = emptySet())
    val loaded = known ?: return
    val all = remember(loaded, picked) { (picked + loaded).distinctBy { it.lowercase() } }
    TagPickerSheet(picked, all, hiding, onDismiss, onPick)
}

@Composable
private fun TagPickerSheet(
    initial: List<String>,
    known: List<String>,
    hiding: Set<String>,
    onDismiss: () -> Unit,
    onDone: (List<String>) -> Unit
) {
    val options = remember(known) { mutableStateListOf<String>().apply { addAll(known) } }
    val ticked = remember(initial) { mutableStateListOf<String>().apply { addAll(initial) } }
    var typed by remember { mutableStateOf("") }

    fun addTyped() {
        val name = DownloadHistoryRepository.cleanTag(typed) ?: return
        val existing = options.firstOrNull { it.equals(name, ignoreCase = true) }
        if (existing == null) options.add(0, name)
        val tag = existing ?: name
        if (ticked.none { it.equals(tag, ignoreCase = true) }) ticked.add(tag)
        typed = ""
    }

    TagSheetFrame(
        title = stringResource(R.string.history_tags_title),
        canFinish = true,
        onDismiss = onDismiss,
        onFinish = {
            addTyped()
            onDone(ticked.toList())
        }
    ) {
        ExpressiveTextField(
            value = typed,
            onValueChange = { if (it.length <= DownloadHistoryRepository.TAG_MAX) typed = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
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
                modifier = Modifier.heightIn(max = 360.dp).padding(top = 12.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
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
                        leading = {
                            ToneBadge(if (tag.lowercase() in hiding) Icons.Filled.HideImage else Icons.Filled.Sell, MenuTone.Accent)
                        },
                        onClick = {
                            if (on) ticked.removeAll { it.equals(tag, ignoreCase = true) } else ticked.add(tag)
                        }
                    )
                }
            }
        }
    }
}

/** Asks for a tag's new name. */
@Composable
internal fun RenameTagSheet(tag: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember(tag) { mutableStateOf(tag) }
    val clean = DownloadHistoryRepository.cleanTag(name)
    TagSheetFrame(
        title = stringResource(R.string.history_tag_rename_title),
        canFinish = clean != null,
        onDismiss = onDismiss,
        onFinish = { clean?.let(onRename) }
    ) {
        ExpressiveTextField(
            value = name,
            onValueChange = { if (it.length <= DownloadHistoryRepository.TAG_MAX) name = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { clean?.let { onDismiss(); onRename(it) } })
        )
    }
}

/**
 * Asks how a tag goes: off its downloads only, or with their files deleted too. [onDeleteFiles]
 * null leaves only the first choice.
 */
@Composable
internal fun DeleteTagDialog(
    tag: String,
    count: Int,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onDeleteFiles: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_tag_delete_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    pluralStringResource(R.plurals.history_tag_delete_choice, count, count, tag),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(20.dp))
                FilledTonalButton(
                    onClick = { onDismiss(); onDelete() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Sell, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.history_tag_delete_only), fontWeight = FontWeight.SemiBold)
                }
                if (onDeleteFiles != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { onDismiss(); onDeleteFiles() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.history_tag_delete_files), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_clear_dialog_cancel)) }
        }
    )
}
