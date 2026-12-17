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

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.hazel.android.ui.components.Dialog
import com.hazel.android.ui.components.EqualWidthActions
import com.hazel.android.ui.screens.preferences.DialogButton
import com.hazel.android.ui.theme.glassBackdrop
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.hazel.android.ui.components.ExpressiveTextField
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.screens.preferences.ChoiceRow
import com.hazel.android.ui.screens.preferences.groupShape
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.ui.platform.LocalResources
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.DownloadToasts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.coerceIn
import com.hazel.android.HazelApp
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.filled.Check
import com.hazel.android.ui.screens.download.SheetDownloadPill

/** The tags of the shown downloads as chips: a tap narrows the list to one, a hold opens its actions. */
@Composable
internal fun TagChips(
    tags: List<Pair<String, Int>>,
    picked: String?,
    onPick: (String) -> Unit,
    onHold: (String) -> Unit
) {
    val haptics = rememberHaptics()
    tags.forEach { (tag, count) ->
        FlatChip(
            label = "$tag · $count",
            icon = Icons.Filled.Sell,
            selected = tag.equals(picked, ignoreCase = true),
            onClick = { onPick(tag); haptics.pick() },
            onLongClick = { onHold(tag) }
        )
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
                SheetDownloadPill(
                    label = stringResource(R.string.history_tags_done),
                    icon = Icons.Filled.Check,
                    enabled = canFinish,
                    onClick = finish
                )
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
    TagPickerSheet(onAll, known, known, hiding, onDismiss, onDone = { ticked ->
        val add = ticked.filter { tag -> onAll.none { it.equals(tag, ignoreCase = true) } }
        val remove = onAll.filter { tag -> ticked.none { it.equals(tag, ignoreCase = true) } }
        if (add.isNotEmpty() || remove.isNotEmpty()) onApply(add, remove)
    })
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
    TagPickerSheet(picked, all, loaded, hiding, onDismiss, onPick, keepPicks = true)
}

@Composable
private fun TagPickerSheet(
    initial: List<String>,
    known: List<String>,
    saved: List<String>,
    hiding: Set<String>,
    onDismiss: () -> Unit,
    onDone: (List<String>) -> Unit,
    keepPicks: Boolean = false
) {
    val context = LocalContext.current
    val options = remember(known) { mutableStateListOf<String>().apply { addAll(known) } }
    val ticked = remember(initial) { mutableStateListOf<String>().apply { addAll(initial) } }
    val stored = remember(saved) { mutableStateMapOf<String, String>().apply { saved.forEach { put(it.lowercase(), it) } } }
    var picksNow by remember(initial) { mutableStateOf(initial) }
    var typed by remember { mutableStateOf("") }
    var held by remember { mutableStateOf<String?>(null) }
    val deleteFiles = rememberFileDeleter(emptyMap()) { text, _ -> DownloadToasts.say(context, text) }
    val listHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp.coerceIn(160.dp, 360.dp)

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
        onDismiss = {
            if (keepPicks && picksNow != initial) onDone(picksNow)
            onDismiss()
        },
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
                modifier = Modifier.heightIn(max = listHeight).padding(top = 12.dp),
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
                        },
                        onLongClick = if (tag.lowercase() in stored) { { held = tag } } else null
                    )
                }
            }
        }
    }

    held?.let { shown ->
        val tag = stored[shown.lowercase()] ?: shown
        PickerTagActions(
            tag = tag,
            deleteFiles = deleteFiles,
            onDismiss = { held = null },
            onRenamed = { name ->
                val was = tag.lowercase()
                val i = options.indexOfFirst { it.lowercase() == was }
                if (i >= 0) options[i] = name
                options.removeAll { it.equals(name, ignoreCase = true) && it !== name }
                if (ticked.removeAll { it.lowercase() == was } && ticked.none { it.equals(name, ignoreCase = true) }) ticked.add(name)
                picksNow = picksNow.map { if (it.lowercase() == was) name else it }.distinctBy { it.lowercase() }
                stored.remove(was)
                stored[name.lowercase()] = name
            },
            onRemoved = {
                val was = tag.lowercase()
                options.removeAll { it.lowercase() == was }
                ticked.removeAll { it.lowercase() == was }
                picksNow = picksNow.filter { it.lowercase() != was }
                stored.remove(was)
            }
        )
    }
}

/**
 * The Tags screen's actions for a tag held in a picker. Work runs in the app's scope, so a
 * rename or a hide that moves files finishes even if the picker closes first.
 */
@Composable
private fun PickerTagActions(
    tag: String,
    deleteFiles: (List<HistoryEntry>) -> Unit,
    onDismiss: () -> Unit,
    onRenamed: (String) -> Unit,
    onRemoved: () -> Unit
) {
    val context = LocalContext.current
    val history by remember(context) { DownloadHistoryRepository.getHistory(context) }
        .collectAsState(initial = null as List<HistoryEntry>?)
    val scope = remember { CoroutineScope(HazelApp.instance.applicationScope.coroutineContext + Dispatchers.Main.immediate) }
    TagActions(
        tag = tag,
        history = history ?: return,
        presence = emptyMap(),
        scope = scope,
        deleteFiles = deleteFiles,
        onDismiss = onDismiss,
        onRenamed = onRenamed,
        onRemoved = onRemoved
    )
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
 * Everything one tag can do, in one dialog, from a held chip or the Tags screen: rename, move
 * (chips only, when [place] gives its index and the number of chips), archive its downloads, hide
 * them, remove it, or delete it with its files after the usual confirmation. Archiving and deleting
 * files cover only the downloads [view] lists, or all of them without one. Work runs in the screen's
 * [scope] and files go through the screen's [deleteFiles], so both outlive this dialog.
 */
@Composable
internal fun TagActions(
    tag: String,
    history: List<HistoryEntry>,
    presence: Map<Long, Boolean>,
    scope: CoroutineScope,
    deleteFiles: (List<HistoryEntry>) -> Unit,
    onDismiss: () -> Unit,
    place: Pair<Int, Int>? = null,
    onMove: (Int) -> Unit = {},
    onRenamed: (String) -> Unit = {},
    onRemoved: () -> Unit = {},
    view: HistoryView? = null
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hiding by remember(context) { DownloadHistoryRepository.hidingTags(context) }.collectAsState(initial = emptySet())
    var step by remember(tag) { mutableStateOf<TagStep>(TagStep.Menu) }
    val tagged = remember(history, tag) { history.filter { e -> e.tags.any { it.equals(tag, ignoreCase = true) } } }
    val listed = remember(tagged, view) { if (view == null) tagged else tagged.filter(view::lists) }
    val unarchive = if (view == null) listed.isNotEmpty() && listed.all { it.archived } else view == HistoryView.ARCHIVED
    val toArchive = remember(listed, unarchive) { listed.filter { it.archived == unarchive } }
    val hides = tag.lowercase() in hiding
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val left = if (rtl) 1 else -1

    when (val now = step) {
        TagStep.Menu -> HistoryActionDialog(
            title = tag,
            options = buildList {
                add(ActionOption(R.string.history_tag_rename, Icons.Filled.Edit, MenuTone.Accent) { step = TagStep.Rename })
                place?.let { (index, size) ->
                    if (index + left in 0 until size) {
                        add(ActionOption(R.string.history_tag_move_left, Icons.Filled.KeyboardDoubleArrowLeft, MenuTone.Neutral) { onMove(left); onDismiss() })
                    }
                    if (index - left in 0 until size) {
                        add(ActionOption(R.string.history_tag_move_right, Icons.Filled.KeyboardDoubleArrowRight, MenuTone.Neutral) { onMove(-left); onDismiss() })
                    }
                }
                if (toArchive.isNotEmpty()) {
                    add(
                        ActionOption(
                            if (unarchive) R.string.history_card_unarchive else R.string.history_card_archive,
                            if (unarchive) Icons.Filled.Unarchive else Icons.Filled.Archive,
                            MenuTone.Accent
                        ) {
                            val ids = toArchive.mapTo(HashSet()) { it.id }
                            scope.launch {
                                DownloadHistoryRepository.setArchived(context, ids, !unarchive)
                                DownloadToasts.say(
                                    context,
                                    resources.getQuantityString(
                                        if (unarchive) R.plurals.history_toast_unarchived else R.plurals.history_toast_archived, ids.size, ids.size
                                    )
                                )
                            }
                            onDismiss()
                        }
                    )
                }
                add(
                    ActionOption(
                        if (hides) R.string.tags_hide_off else R.string.tags_hide_on,
                        if (hides) Icons.Filled.PhotoLibrary else Icons.Filled.HideImage,
                        MenuTone.Info
                    ) {
                        val shown = tagged.filter { !it.hidden }
                        when {
                            hides || shown.isEmpty() -> {
                                val on = !hides
                                scope.launch {
                                    DownloadHistoryRepository.setTagHides(context, tag, on)
                                    DownloadToasts.say(context, resources.getString(if (on) R.string.tags_hide_toast_on else R.string.tags_hide_toast_off, tag))
                                }
                                onDismiss()
                            }
                            else -> step = TagStep.AskHide(shown)
                        }
                    }
                )
                add(ActionOption(R.string.history_tag_delete_only, Icons.Filled.Sell, MenuTone.Neutral) {
                    onRemoved()
                    scope.launch { DownloadHistoryRepository.deleteTag(context, tag) }
                    onDismiss()
                })
                if (listed.isNotEmpty()) {
                    add(ActionOption(R.string.history_tag_delete_files, Icons.Filled.DeleteForever, MenuTone.Danger) {
                        step = TagStep.ConfirmDelete(listed)
                    })
                }
            },
            onDismiss = { if (step == TagStep.Menu) onDismiss() }
        )
        TagStep.Rename -> RenameTagSheet(
            tag = tag,
            onDismiss = onDismiss,
            onRename = { name ->
                scope.launch { DownloadHistoryRepository.renameTag(context, tag, name)?.let(onRenamed) }
            }
        )
        is TagStep.AskHide -> {
            val hideFrom: (Boolean) -> Unit = { existing ->
                onDismiss()
                scope.launch {
                    DownloadHistoryRepository.setTagHides(context, tag, true)
                    SettingsRepository.setHideHintSeen(context)
                    if (existing) {
                        val failed = DownloadHistoryRepository.hideFiles(context, now.shown)
                        val moved = now.shown.size - failed
                        DownloadToasts.say(
                            context,
                            if (failed > 0) resources.getQuantityString(R.plurals.history_toast_hide_failed, failed, failed)
                            else resources.getQuantityString(R.plurals.history_toast_hidden, moved, moved)
                        )
                    } else {
                        DownloadToasts.say(context, resources.getString(R.string.tags_hide_toast_on, tag))
                    }
                }
            }
            HideTagDialog(tag = tag, count = now.shown.size, onDismiss = onDismiss, onChoose = hideFrom)
        }
        is TagStep.ConfirmDelete -> DeleteFilesDialog(
            entries = now.entries,
            presence = presence,
            onDismiss = onDismiss,
            onConfirm = {
                onDismiss()
                onRemoved()
                deleteFiles(now.entries)
            }
        )
    }
}

private sealed interface TagStep {
    data object Menu : TagStep
    data object Rename : TagStep
    class AskHide(val shown: List<HistoryEntry>) : TagStep
    class ConfirmDelete(val entries: List<HistoryEntry>) : TagStep
}

/** Asks whether hiding [tag] covers only new downloads or also the [count] it already has. */
@Composable
private fun HideTagDialog(tag: String, count: Int, onDismiss: () -> Unit, onChoose: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismiss) {
        Surface(modifier = Modifier.glassBackdrop(shape), shape = shape, color = colors.surfaceContainerHigh) {
            Column(modifier = Modifier.padding(24.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.HideImage, contentDescription = null, tint = colors.primary, modifier = Modifier.size(26.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    stringResource(R.string.tags_hide_dialog_title, tag),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    pluralStringResource(R.plurals.tags_hide_dialog_body, count, count, tag),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                EqualWidthActions {
                    DialogButton(stringResource(R.string.tags_hide_new_only), filled = false, onClick = { onChoose(false) })
                    DialogButton(stringResource(R.string.tags_hide_existing), filled = true, onClick = { onChoose(true) })
                }
            }
        }
    }
}
