package com.hazel.android.ui.screens.history

import androidx.compose.ui.res.vectorResource
import androidx.compose.material.icons.filled.CheckCircle
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.components.MenuTone
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import com.hazel.android.ui.components.backButtonShape
import androidx.compose.material.icons.filled.DeleteSweep
import com.hazel.android.ui.theme.tonalFill
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.screens.preferences.ChoiceRow
import com.hazel.android.ui.screens.preferences.groupShape
import com.hazel.android.ui.components.FlatIconButton
import com.hazel.android.ui.components.rememberScrollShrink
import com.hazel.android.ui.components.scrollShrink
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.hazel.android.util.HiddenFiles
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewAgenda
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.DropdownMenu
import com.hazel.android.ui.components.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.components.FastScrollbar
import com.hazel.android.ui.components.gridColumns
import com.hazel.android.ui.components.gridItems
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.data.HistorySort
import com.hazel.android.data.HistoryStatus
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.formatDuration
import com.hazel.android.download.formatFileSize
import com.hazel.android.ui.components.CardTag
import com.hazel.android.ui.components.formatDateTime
import com.hazel.android.ui.components.rememberPresence
import com.hazel.android.util.MediaPresence
import kotlinx.coroutines.launch
import android.app.Activity
import com.hazel.android.ui.screens.download.StatusToastHost
import com.hazel.android.ui.screens.download.rememberStatusToastState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.window.Dialog
import com.hazel.android.ui.theme.glassBackdrop
import com.hazel.android.util.MediaDeleter

/**
 * What has finished downloading.
 *
 * Only finished files live here; what is running, waiting or failed has the queue screen.
 * The row under the title holds the view settings a person changes while looking at the
 * list rather than in a menu: the layout, the order and its direction, and whether audio or
 * video is shown. Layout and order are remembered between visits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onOpenRunning: () -> Unit = {},
    onDownloadAgain: ((com.hazel.android.data.HistoryEntry) -> Unit)? = null,
    onFetchAgain: ((com.hazel.android.data.HistoryEntry) -> Unit)? = null,
    onOpenTempFiles: () -> Unit = {},
    onTrim: (com.hazel.android.data.HistoryEntry) -> Unit = {},
    onConvert: (com.hazel.android.data.HistoryEntry) -> Unit = {},
    view: HistoryView = HistoryView.ALL,
    onOpenView: (HistoryView) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val archived = view == HistoryView.ARCHIVED
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    val all by remember(context) { DownloadHistoryRepository.getHistory(context) }.collectAsState(initial = emptyList())
    val history = remember(all, view) { all.filter(view::lists) }
    val listLayout by remember(context) { SettingsRepository.getHistoryListLayout(context) }
        .collectAsState(initial = false)
    val sortSetting by remember(context) { SettingsRepository.getHistorySort(context) }
        .collectAsState(initial = HistorySort.NEWEST to false)
    val (sort, reversed) = sortSetting

    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showVideo by remember { mutableStateOf(false) }
    var showImages by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(HistoryStatus.ALL) }

    var sortMenuOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var statusDialogOpen by remember { mutableStateOf(false) }
    var confirmRemoveAll by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<List<HistoryEntry>?>(null) }
    var actionFor by remember { mutableStateOf<List<HistoryEntry>?>(null) }
    var held by remember { mutableStateOf<Pair<HistoryEntry, EntryActions>?>(null) }
    var properties by remember { mutableStateOf<HistoryEntry?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var consentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmHide by remember { mutableStateOf<List<HistoryEntry>?>(null) }
    var tagFilter by remember { mutableStateOf<String?>(null) }
    var editTagsFor by remember { mutableStateOf<List<HistoryEntry>?>(null) }
    var renamingTag by remember { mutableStateOf<String?>(null) }
    var deletingTag by remember { mutableStateOf<String?>(null) }
    val tags = remember(history) { DownloadHistoryRepository.tagCounts(history) }
    val groupByTag by remember(context) { SettingsRepository.getHistoryGroupByTag(context) }.collectAsState(initial = false)
    LaunchedEffect(tags) {
        if (tagFilter != null && tags.none { it.first.equals(tagFilter, ignoreCase = true) }) tagFilter = null
    }
    var accessDismissed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val hideHintSeen by remember(context) { SettingsRepository.getHideHintSeen(context) }.collectAsState(initial = false)

    val presence = rememberPresence(history)

    val dismissSearch = {
        query = ""
        keyboard?.hide()
        searchOpen = false
    }

    val visible = remember(history, sort, reversed, query, showAudio, showVideo, showImages, status, tagFilter, presence.toMap()) {
        history
            .asSequence()
            // Neither chip on, or both, is everything; one on narrows to that kind.
            .filter { entry ->
                val none = !showAudio && !showVideo && !showImages
                none || (showImages && entry.isImage) || (showVideo && entry.isVideo) ||
                    (showAudio && !entry.isVideo && !entry.isImage)
            }
            .filter { entry ->
                val present = presence[entry.id] ?: true
                when (status) {
                    HistoryStatus.ALL -> true
                    HistoryStatus.PRESENT -> present
                    HistoryStatus.DELETED -> !present
                }
            }
            .filter { entry -> tagFilter == null || entry.tags.any { it.equals(tagFilter, ignoreCase = true) } }
            .filter { entry ->
                query.isBlank() || entry.title.contains(query, ignoreCase = true) ||
                    entry.author.contains(query, ignoreCase = true) ||
                    entry.tags.any { it.contains(query, ignoreCase = true) }
            }
            .toList()
            .let { entries ->
                val ordered = when (sort) {
                    HistorySort.NEWEST -> entries.sortedByDescending { it.completedAt }
                    HistorySort.TITLE -> entries.sortedBy { it.title.lowercase() }
                    HistorySort.SIZE -> entries.sortedByDescending { it.sizeBytes }
                }
                if (reversed) ordered.reversed() else ordered
            }
    }

    LaunchedEffect(visible) {
        selected = HistorySelection.prune(selected, visible)
        if (visible.isEmpty()) selecting = false
    }
    val exitSelection = {
        selecting = false
        selected = emptySet()
    }
    BackHandler(enabled = selecting) { exitSelection() }
    BackHandler(enabled = !selecting && groupByTag && tagFilter != null) { tagFilter = null }

    val statusToast = rememberStatusToastState()
    fun toast(text: String, ok: Boolean = true) = statusToast.show(text, ok)

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val ids = consentIds
        consentIds = emptySet()
        if (result.resultCode == Activity.RESULT_OK && ids.isNotEmpty()) {
            scope.launch {
                DownloadHistoryRepository.removeAll(context, ids)
                MediaPresence.forget()
                toast(resources.getQuantityString(R.plurals.history_toast_files_deleted, ids.size, ids.size))
            }
        }
    }

    val deleteFiles: (List<HistoryEntry>) -> Unit = { entries ->
        scope.launch {
            val gone = entries.filter { presence[it.id] == false }.mapTo(HashSet()) { it.id }
            val outcome = DownloadHistoryRepository.deleteFiles(context, entries, gone)
            val request = MediaDeleter.consentRequest(context, outcome.consentUris)
            val asked = request != null && runCatching {
                consentIds = outcome.consentIds
                consentLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            }.onFailure { consentIds = emptySet() }.isSuccess
            val failed = outcome.failed + if (asked) 0 else outcome.consentIds.size
            when {
                failed > 0 -> toast(resources.getQuantityString(R.plurals.history_toast_files_delete_failed, failed, failed), ok = false)
                outcome.deleted > 0 -> toast(
                    resources.getQuantityString(R.plurals.history_toast_files_deleted, outcome.deleted, outcome.deleted)
                )
                outcome.removedIds.isNotEmpty() -> toast(
                    resources.getQuantityString(R.plurals.history_toast_removed, outcome.removedIds.size, outcome.removedIds.size)
                )
            }
        }
    }

    val archiveLabel = if (archived) R.string.history_card_unarchive else R.string.history_card_archive
    val archiveIcon = if (archived) Icons.Filled.Unarchive else Icons.Filled.Archive
    val archive: (Collection<HistoryEntry>) -> Unit = { entries ->
        val ids = entries.mapTo(HashSet()) { it.id }
        scope.launch {
            DownloadHistoryRepository.setArchived(context, ids, !archived)
            toast(
                resources.getQuantityString(
                    if (archived) R.plurals.history_toast_unarchived else R.plurals.history_toast_archived, ids.size, ids.size
                )
            )
        }
        exitSelection()
    }

    val moveHidden: (Collection<HistoryEntry>, Boolean) -> Unit = { entries, hide ->
        val targets = entries.filter {
            it.hidden != hide && presence[it.id] != false && HiddenFiles.canMove(context, it.fileUri)
        }
        exitSelection()
        if (targets.isEmpty()) {
            val count = entries.count { it.hidden != hide }.coerceAtLeast(1)
            toast(resources.getQuantityString(R.plurals.history_toast_hide_failed, count, count), ok = false)
        } else scope.launch {
            val moved = if (hide) HiddenFiles.hide(context, targets) else HiddenFiles.show(context, targets)
            val oldUri = targets.associate { it.id to it.fileUri }
            val sameFile = all.groupBy { it.fileUri }
            val everyEntry = HashMap(moved)
            moved.forEach { (id, to) -> sameFile[oldUri[id]]?.forEach { everyEntry.putIfAbsent(it.id, to) } }
            DownloadHistoryRepository.setHidden(context, everyEntry)
            val failed = entries.count { it.hidden != hide } - moved.size
            when {
                failed > 0 -> toast(resources.getQuantityString(R.plurals.history_toast_hide_failed, failed, failed), ok = false)
                else -> toast(
                    resources.getQuantityString(
                        if (hide) R.plurals.history_toast_hidden else R.plurals.history_toast_unhidden, moved.size, moved.size
                    )
                )
            }
        }
    }
    val hideOrShow: (Collection<HistoryEntry>) -> Unit = { entries ->
        when {
            entries.all { it.hidden } -> moveHidden(entries, false)
            hideHintSeen -> moveHidden(entries, true)
            else -> confirmHide = entries.toList()
        }
    }

    val unreachableHidden = remember(history, presence.toMap()) {
        if (!HiddenFiles.needsAccessAfterReinstall) emptyList()
        else history.filter {
            it.hidden && presence[it.id] == false && android.net.Uri.parse(it.fileUri).authority == android.provider.MediaStore.AUTHORITY
        }
    }
    val accessLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val found = runCatching { HiddenFiles.reattach(context, tree, unreachableHidden) }.getOrDefault(emptyMap())
            DownloadHistoryRepository.setHidden(context, found)
            if (found.isEmpty()) toast(resources.getString(R.string.history_hidden_access_none), ok = false)
            else toast(resources.getQuantityString(R.plurals.history_toast_access_back, found.size, found.size))
        }
    }

    fun actionsFor(entry: HistoryEntry): EntryActions {
        val present = presence[entry.id] ?: true
        val open: () -> Unit = {
            scope.launch {
                if (MediaPresence.refresh(context, entry.fileUri)) {
                    com.hazel.android.ui.components.player.OfflinePlayback.play(context, entry)
                } else {
                    presence[entry.id] = false
                    toast(resources.getString(R.string.history_toast_file_gone), ok = false)
                }
            }
        }
        val toggle = { selected = HistorySelection.toggle(selected, entry.id) }
        lateinit var actions: EntryActions
        actions = EntryActions(
            onOpen = if (selecting) toggle else open,
            onHold = if (selecting) toggle else { { held = entry to actions } },
            onProperties = { properties = entry },
            onShowFile = { com.hazel.android.util.MediaOpener.showFile(context, entry.fileUri, entry.isVideo, entry.isImage, entry.hidden) },
            onShare = { com.hazel.android.util.MediaOpener.share(context, entry.fileUri, entry.mimeType) },
            onMoveToDownloads = fun() {
                scope.launch {
                    val moved = com.hazel.android.util.TempStorage.moveKept(context, entry.fileUri)
                    toast(resources.getString(if (moved) R.string.cleanup_kept_moved else R.string.history_toast_move_failed), ok = moved)
                }
            }.takeIf { present && com.hazel.android.util.KeptDownloads.isKept(context, android.net.Uri.parse(entry.fileUri)) },
            onRemove = { scope.launch { DownloadHistoryRepository.remove(context, entry.id) } },
            onDeleteFile = { confirmDelete = listOf(entry) },
            onArchive = { archive(listOf(entry)) },
            inArchive = archived,
            onHide = { hideOrShow(listOf(entry)) }.takeIf { present && HiddenFiles.canMove(context, entry.fileUri) },
            hidden = entry.hidden,
            onTags = { editTagsFor = listOf(entry) },
            onTrim = { onTrim(entry) }.takeIf { canTrim(entry, present) },
            onConvert = { onConvert(entry) }.takeIf { canConvert(entry, present) }
        )
        return actions
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionHeader(
                count = selected.size,
                allChosen = HistorySelection.allChosen(selected, visible),
                onClose = exitSelection,
                onToggleAll = {
                    selected = if (HistorySelection.allChosen(selected, visible)) emptySet()
                    else HistorySelection.all(visible)
                },
                archiveIcon = archiveIcon,
                archiveLabel = archiveLabel,
                onArchive = { HistorySelection.targets(selected, visible).takeIf { it.isNotEmpty() }?.let(archive) },
                onAct = {
                    HistorySelection.targets(selected, visible).takeIf { it.isNotEmpty() }?.let { actionFor = it }
                }
            )
        } else Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (view != HistoryView.ALL) {
                IconButton(onClick = onBack, shape = backButtonShape()) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBackIos, contentDescription = stringResource(R.string.cleanup_back))
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
            Box(modifier = Modifier.weight(1f)) {
                ViewTitle(view, onPick = { if (it != view) onOpenView(it) })
            }
            val activeTint = MaterialTheme.colorScheme.primary
            com.hazel.android.ui.components.SoftIconPill {
                com.hazel.android.ui.components.SoftPillButton(onClick = { searchOpen = !searchOpen }) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = stringResource(R.string.history_search_action),
                        tint = if (searchOpen) activeTint else LocalContentColor.current,
                        modifier = Modifier.size(22.dp)
                    )
                }
                com.hazel.android.ui.components.SoftPillButton(onClick = { statusDialogOpen = true }) {
                    Icon(
                        Icons.Filled.FilterList,
                        contentDescription = stringResource(R.string.history_filter_action),
                        tint = if (status != HistoryStatus.ALL) activeTint else LocalContentColor.current,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (view == HistoryView.ALL) com.hazel.android.ui.components.SoftPillButton(onClick = onOpenTempFiles) {
                    Icon(
                        painterResource(R.drawable.ic_temp_files),
                        contentDescription = stringResource(R.string.cleanup_title),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box {
                    com.hazel.android.ui.components.SoftPillButton(onClick = { menuOpen = true }) {
                        Icon(
                            painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.history_menu_action),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_menu_select)) },
                            icon = Icons.Filled.Checklist,
                            tone = MenuTone.Accent,
                            enabled = visible.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                keyboard?.hide()
                                selected = emptySet()
                                selecting = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_menu_select_all)) },
                            icon = Icons.Filled.SelectAll,
                            tone = MenuTone.Accent,
                            enabled = visible.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                keyboard?.hide()
                                selected = HistorySelection.all(visible)
                                selecting = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_menu_remove_all)) },
                            icon = Icons.Filled.DeleteSweep,
                            tone = MenuTone.Danger,
                            enabled = history.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                confirmRemoveAll = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_menu_remove_deleted)) },
                            icon = Icons.Filled.RemoveCircleOutline,
                            tone = MenuTone.Neutral,
                            enabled = history.any { presence[it.id] == false && it !in unreachableHidden },
                            onClick = {
                                menuOpen = false
                                val gone = history.filter { presence[it.id] == false && it !in unreachableHidden }.mapTo(mutableSetOf()) { it.id }
                                scope.launch { DownloadHistoryRepository.removeAll(context, gone) }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_menu_remove_duplicates)) },
                            icon = ImageVector.vectorResource(R.drawable.ic_copy),
                            tone = MenuTone.Info,
                            enabled = history.size > 1,
                            onClick = {
                                menuOpen = false
                                val repeats = DownloadHistoryRepository.duplicatesIn(history)
                                scope.launch { DownloadHistoryRepository.removeAll(context, repeats) }
                            }
                        )
                    }
                }
            }
        }

        // ── Search ──
        AnimatedVisibility(
            visible = searchOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            com.hazel.android.ui.components.HeaderSearchField(
                query = query,
                onQueryChange = { query = it },
                onClose = { dismissSearch() }
            )
        }

        // ── View settings ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlatIconButton(
                icon = if (listLayout) Icons.Filled.ViewAgenda else Icons.AutoMirrored.Filled.ViewList,
                contentDescription = stringResource(R.string.history_layout_toggle),
                onClick = { scope.launch { SettingsRepository.setHistoryListLayout(context, !listLayout) } }
            )
            VerticalDivider(modifier = Modifier.height(24.dp))
            Box {
                FlatChip(
                    label = stringResource(sort.labelRes),
                    onClick = { sortMenuOpen = true },
                    leading = {
                        Icon(
                            Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.history_sort_reverse),
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(if (reversed) 180f else 0f)
                        )
                    }
                )
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    HistorySort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            selected = option == sort,
                            trailingIcon = if (option == sort) {
                                {
                                    Icon(
                                        Icons.Filled.ArrowUpward,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(if (reversed) 180f else 0f)
                                    )
                                }
                            } else null,
                            onClick = {
                                sortMenuOpen = false
                                // Picking the order already in use flips its direction.
                                val flip = if (option == sort) !reversed else false
                                scope.launch { SettingsRepository.setHistorySort(context, option, flip) }
                            }
                        )
                    }
                }
            }
            VerticalDivider(modifier = Modifier.height(24.dp))
            KindChip(
                label = stringResource(R.string.properties_kind_audio),
                icon = Icons.Filled.MusicNote,
                selected = showAudio,
                onClick = { showAudio = !showAudio }
            )
            KindChip(
                label = stringResource(R.string.properties_kind_video),
                icon = Icons.Filled.Videocam,
                selected = showVideo,
                onClick = { showVideo = !showVideo }
            )
            KindChip(
                label = stringResource(R.string.properties_kind_image),
                icon = Icons.Filled.Image,
                selected = showImages,
                onClick = { showImages = !showImages }
            )
            if (tags.isNotEmpty()) {
                VerticalDivider(modifier = Modifier.height(24.dp))
                KindChip(
                    label = stringResource(R.string.history_group_by_tag),
                    icon = Icons.Filled.Sell,
                    selected = groupByTag,
                    onClick = { scope.launch { SettingsRepository.setHistoryGroupByTag(context, !groupByTag) } }
                )
            }
        }
        if (tags.isNotEmpty()) {
            TagRow(
                tags = tags,
                picked = tagFilter,
                onPick = { tag -> tagFilter = if (tag.equals(tagFilter, ignoreCase = true)) null else tag },
                onRename = { renamingTag = it },
                onDelete = { deletingTag = it }
            )
        }

        if (!selecting) {
            ActiveDownloadCard(
                onClick = onOpenRunning,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp)
            )
        }

        // ── The list ──
        // While the search field is open, a tap anywhere on the list closes it again, the
        // way a tap outside any field hands the screen back.
        if (unreachableHidden.isNotEmpty() && !accessDismissed && !selecting) {
            HiddenAccessBanner(
                onAllow = { runCatching { accessLauncher.launch(HiddenFiles.pickerStart) } },
                onDismiss = { accessDismissed = true }
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        if (visible.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(
                        if (history.isEmpty()) view.emptyRes
                        else R.string.history_empty_filtered
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (groupByTag && tagFilter == null && !selecting && tags.isNotEmpty()) {
            val groups = remember(visible) { groupsOf(visible) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(groups, key = { it.tag?.lowercase() ?: UNTAGGED_KEY }) { group ->
                    HistoryGroupCard(
                        group = group,
                        present = { presence[it.id] ?: true },
                        onOpenGroup = group.tag?.let { tag -> { tagFilter = tag } },
                        onOpen = { actionsFor(it).onOpen() },
                        onHold = { actionsFor(it).onHold() }
                    )
                }
            }
        } else {
            val listState = rememberLazyListState()
            val newestId = history.maxOfOrNull { it.id }
            var seenNewest by remember { mutableStateOf(newestId) }
            LaunchedEffect(newestId) {
                val previous = seenNewest
                seenNewest = newestId
                // A download that lands on top of the list scrolls the list up to it.
                if (previous != null && newestId != null && newestId > previous && !selecting &&
                    visible.firstOrNull()?.id == newestId
                ) {
                    if (listState.firstVisibleItemIndex > 20) listState.scrollToItem(0)
                    else listState.animateScrollToItem(0)
                }
            }
            val shrink = rememberScrollShrink()
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val spacing = if (listLayout) 10.dp else 12.dp
                // A wide screen lays the entries out side by side, inside the list's padding.
                val columns = gridColumns(maxWidth - 40.dp)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().nestedScroll(shrink),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    gridItems(visible, columns, spacing, key = { it.id }) { entry ->
                        val present = presence[entry.id] ?: true
                        val actions = actionsFor(entry)
                        val mark = if (selecting) entry.id in selected else null
                        Box(modifier = Modifier.scrollShrink(shrink)) {
                            if (listLayout) HistoryRow(entry, present, mark, actions)
                            else HistoryCard(entry, present, mark, actions)
                        }
                    }
                }
                FastScrollbar(listState, Modifier.align(Alignment.TopEnd), PaddingValues(top = 8.dp, bottom = 24.dp))
            }
        }
        if (searchOpen && !selecting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { dismissSearch() }
            )
        }
        StatusToastHost(
            statusToast,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        )
        }
    }

    if (statusDialogOpen) {
        StatusFilterDialog(
            current = status,
            onPick = { status = it },
            onDismiss = { statusDialogOpen = false }
        )
    }

    if (confirmRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAll = false },
            title = { Text(stringResource(R.string.history_clear_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.history_clear_dialog_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveAll = false
                    scope.launch {
                        if (view == HistoryView.HIDDEN) DownloadHistoryRepository.removeAll(context, history.mapTo(HashSet()) { it.id })
                        else DownloadHistoryRepository.clear(context, archived)
                    }
                }) { Text(stringResource(R.string.history_clear_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveAll = false }) {
                    Text(stringResource(R.string.history_clear_dialog_cancel))
                }
            }
        )
    }

    properties?.let { entry ->
        DownloadPropertiesSheet(
            entry = entry,
            present = presence[entry.id] ?: true,
            onDismiss = { properties = null },
            onRemove = {
                properties = null
                scope.launch { DownloadHistoryRepository.remove(context, entry.id) }
            },
            onDelete = {
                properties = null
                confirmDelete = listOf(entry)
            },
            onDownloadAgain = onDownloadAgain?.let { again ->
                {
                    properties = null
                    again(entry)
                    toast(resources.getString(R.string.properties_queued))
                }
            },
            onFetchAgain = onFetchAgain?.let { again ->
                {
                    properties = null
                    again(entry)
                }
            }
        )
    }

    held?.let { (entry, actions) ->
        val present = presence[entry.id] != false
        HistoryActionDialog(
            title = entry.title,
            options = buildList {
                add(ActionOption(R.string.history_card_properties, Icons.Filled.Info, MenuTone.Info, actions.onProperties))
                add(ActionOption(R.string.history_menu_select, Icons.Filled.Checklist, MenuTone.Accent) {
                    keyboard?.hide()
                    selected = setOf(entry.id)
                    selecting = true
                })
                add(ActionOption(R.string.properties_show_file, Icons.Filled.FolderOpen, MenuTone.Neutral, actions.onShowFile))
                if (present) add(ActionOption(R.string.properties_share, Icons.Filled.Share, MenuTone.Neutral, actions.onShare))
                actions.onMoveToDownloads?.let { add(ActionOption(R.string.history_card_move_downloads, Icons.Filled.SaveAlt, MenuTone.Accent, it)) }
                actions.onTrim?.let { add(ActionOption(R.string.history_card_trim, Icons.Filled.ContentCut, MenuTone.Neutral, it)) }
                add(ActionOption(archiveLabel, archiveIcon, MenuTone.Accent, actions.onArchive))
                actions.onHide?.let { add(ActionOption(hideLabel(actions.hidden), hideIcon(actions.hidden), MenuTone.Accent, it)) }
                add(ActionOption(R.string.history_card_tags, Icons.Filled.Sell, MenuTone.Accent, actions.onTags))
                add(ActionOption(R.string.history_card_remove, Icons.Filled.RemoveCircleOutline, MenuTone.Neutral, actions.onRemove))
                if (present) add(ActionOption(R.string.history_card_delete, Icons.Filled.DeleteForever, MenuTone.Danger, actions.onDeleteFile))
                actions.onConvert?.let { add(ActionOption(R.string.history_card_convert, Icons.Filled.MusicNote, MenuTone.Neutral, it)) }
            },
            onDismiss = { held = null }
        )
    }

    actionFor?.let { entries ->
        val one = entries.singleOrNull()
        val onePresent = one != null && presence[one.id] != false
        HistoryActionDialog(
            title = one?.title ?: pluralStringResource(R.plurals.history_selected_count, entries.size, entries.size),
            options = buildList {
                one?.let { add(ActionOption(R.string.history_card_properties, Icons.Filled.Info, MenuTone.Info) { properties = it }) }
                one?.takeIf { canTrim(it, onePresent) }?.let { add(ActionOption(R.string.history_card_trim, Icons.Filled.ContentCut, MenuTone.Neutral) { onTrim(it) }) }
                add(ActionOption(archiveLabel, archiveIcon, MenuTone.Accent) { archive(entries) })
                if (entries.any { presence[it.id] != false && HiddenFiles.canMove(context, it.fileUri) }) {
                    val allHidden = entries.all { it.hidden }
                    add(ActionOption(hideLabel(allHidden), hideIcon(allHidden), MenuTone.Accent) { hideOrShow(entries) })
                }
                add(ActionOption(R.string.history_card_tags, Icons.Filled.Sell, MenuTone.Accent) { editTagsFor = entries })
                add(ActionOption(R.string.history_card_remove, Icons.Filled.RemoveCircleOutline, MenuTone.Neutral) {
                    val ids = entries.mapTo(HashSet()) { it.id }
                    scope.launch {
                        DownloadHistoryRepository.removeAll(context, ids)
                        toast(resources.getQuantityString(R.plurals.history_toast_removed, ids.size, ids.size))
                    }
                    exitSelection()
                })
                if (entries.any { presence[it.id] != false }) {
                    add(ActionOption(R.string.history_card_delete, Icons.Filled.DeleteForever, MenuTone.Danger) { confirmDelete = entries })
                }
                one?.takeIf { canConvert(it, onePresent) }?.let { add(ActionOption(R.string.history_card_convert, Icons.Filled.MusicNote, MenuTone.Neutral) { onConvert(it) }) }
            },
            onDismiss = { actionFor = null }
        )
    }

    editTagsFor?.let { entries ->
        TagsDialog(
            entries = entries,
            known = remember(all) { DownloadHistoryRepository.tagCounts(all).map { it.first } },
            onDismiss = { editTagsFor = null },
            onApply = { add, remove ->
                val ids = entries.mapTo(HashSet()) { it.id }
                scope.launch { DownloadHistoryRepository.editTags(context, ids, add, remove) }
                exitSelection()
            }
        )
    }

    renamingTag?.let { tag ->
        RenameTagDialog(
            tag = tag,
            onDismiss = { renamingTag = null },
            onRename = { name ->
                scope.launch {
                    if (DownloadHistoryRepository.renameTag(context, tag, name)) tagFilter = name
                }
            }
        )
    }

    deletingTag?.let { tag ->
        DeleteTagDialog(
            tag = tag,
            count = tags.firstOrNull { it.first.equals(tag, ignoreCase = true) }?.second ?: 0,
            onDismiss = { deletingTag = null },
            onDelete = {
                tagFilter = null
                scope.launch { DownloadHistoryRepository.deleteTag(context, tag) }
            }
        )
    }

    confirmHide?.let { entries ->
        AlertDialog(
            onDismissRequest = { confirmHide = null },
            title = { Text(stringResource(R.string.history_hide_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.history_hide_dialog_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmHide = null
                    scope.launch { SettingsRepository.setHideHintSeen(context) }
                    moveHidden(entries, true)
                }) { Text(stringResource(R.string.history_hide_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmHide = null }) {
                    Text(stringResource(R.string.history_clear_dialog_cancel))
                }
            }
        )
    }

    confirmDelete?.let { entries ->
        val goneCount = entries.count { presence[it.id] == false }
        val fileCount = entries.size - goneCount
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = {
                Text(
                    stringResource(
                        if (entries.size == 1) R.string.history_delete_dialog_title else R.string.history_delete_many_title
                    ),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (entries.size == 1) stringResource(R.string.history_delete_dialog_body, entries.single().fileName)
                    else listOfNotNull(
                        pluralStringResource(R.plurals.history_delete_many_body, fileCount, fileCount).takeIf { fileCount > 0 },
                        pluralStringResource(R.plurals.history_delete_many_gone, goneCount, goneCount).takeIf { goneCount > 0 }
                    ).joinToString("\n\n")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    deleteFiles(entries)
                    exitSelection()
                }) { Text(stringResource(R.string.history_delete_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text(stringResource(R.string.history_delete_dialog_cancel))
                }
            }
        )
    }
}

/** The top bar while picking rows: how many are picked, select all, and what to do with them. */
@Composable
private fun SelectionHeader(
    count: Int,
    allChosen: Boolean,
    onClose: () -> Unit,
    onToggleAll: () -> Unit,
    archiveIcon: ImageVector,
    @androidx.annotation.StringRes archiveLabel: Int,
    onArchive: () -> Unit,
    onAct: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.history_select_close))
        }
        Text(
            pluralStringResource(R.plurals.history_selected_count, count, count),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onToggleAll) {
            Icon(
                if (allChosen) Icons.Filled.Deselect else Icons.Filled.SelectAll,
                contentDescription = stringResource(
                    if (allChosen) R.string.history_select_none else R.string.history_menu_select_all
                ),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        IconButton(onClick = onArchive, enabled = count > 0) {
            Icon(archiveIcon, contentDescription = stringResource(archiveLabel))
        }
        IconButton(onClick = onAct, enabled = count > 0) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.history_select_act))
        }
    }
}

/** Which downloads the list shows by whether their file is still there, as a short dialog. */
@Composable
internal fun StatusFilterDialog(
    current: HistoryStatus,
    onPick: (HistoryStatus) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.glassBackdrop(RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(top = 24.dp, bottom = 16.dp)) {
                Text(
                    stringResource(R.string.history_filter_status),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                )
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HistoryStatus.entries.forEachIndexed { index, option ->
                        val (icon, tone) = when (option) {
                            HistoryStatus.ALL -> Icons.Filled.SelectAll to MenuTone.Accent
                            HistoryStatus.PRESENT -> Icons.Filled.CheckCircle to MenuTone.Info
                            HistoryStatus.DELETED -> Icons.Filled.DeleteForever to MenuTone.Danger
                        }
                        ChoiceRow(
                            label = stringResource(option.labelRes),
                            description = null,
                            chosen = option == current,
                            role = Role.RadioButton,
                            shape = groupShape(index, HistoryStatus.entries.size),
                            leading = { ToneBadge(icon, tone) },
                            onClick = {
                                onPick(option)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

private class ActionOption(
    @param:androidx.annotation.StringRes val label: Int,
    val icon: ImageVector,
    val tone: MenuTone,
    val action: () -> Unit
)

/** What a held row, or the picked rows, can do. */
@Composable
private fun HistoryActionDialog(
    title: String,
    options: List<ActionOption>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.glassBackdrop(RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(top = 24.dp, bottom = 16.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
                )
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    options.forEachIndexed { index, option ->
                        ChoiceRow(
                            label = stringResource(option.label),
                            description = null,
                            chosen = false,
                            role = Role.Button,
                            shape = groupShape(index, options.size),
                            leading = { ToneBadge(option.icon, option.tone) },
                            onClick = {
                                onDismiss()
                                option.action()
                            }
                        )
                    }
                }
            }
        }
    }
}

/** A new instance per message, so the same text twice still shows twice. */

/** What can be done with one finished download, whichever layout draws it. */
private class EntryActions(
    val onOpen: () -> Unit,
    val onHold: () -> Unit,
    val onProperties: () -> Unit,
    val onShowFile: () -> Unit,
    val onShare: () -> Unit,
    /** Only for a file kept inside Hazel because Downloads refused it. */
    val onMoveToDownloads: (() -> Unit)?,
    val onRemove: () -> Unit,
    val onDeleteFile: () -> Unit,
    val onArchive: () -> Unit,
    /** True on the Archived screen, where the action is Unarchive. */
    val inArchive: Boolean,
    /** Hides or shows the file; null when it cannot be moved (kept inside Hazel, or gone). */
    val onHide: (() -> Unit)? = null,
    val hidden: Boolean = false,
    val onTags: () -> Unit = {},
    /** Null when the entry's file cannot be trimmed or converted (an image, or gone). */
    val onTrim: (() -> Unit)? = null,
    val onConvert: (() -> Unit)? = null
)

/** Which downloads the screen lists: the main list, the files hidden from gallery apps, or the archive. */
enum class HistoryView(
    @param:androidx.annotation.StringRes val titleRes: Int,
    @param:androidx.annotation.StringRes val emptyRes: Int,
    val icon: ImageVector
) {
    ALL(R.string.history_title, R.string.history_empty_initial, Icons.Filled.Download),
    HIDDEN(R.string.history_hidden_title, R.string.history_hidden_empty, Icons.Filled.VisibilityOff),
    ARCHIVED(R.string.history_archived_title, R.string.history_archived_empty, Icons.Filled.Archive);

    /** Hidden files stay in the main list too, since they are hidden from gallery apps, not from Hazel. */
    fun lists(entry: HistoryEntry): Boolean = when (this) {
        ALL -> !entry.archived
        HIDDEN -> !entry.archived && entry.hidden
        ARCHIVED -> entry.archived
    }
}

/** The screen's title, which opens the other views. */
@Composable
private fun ViewTitle(view: HistoryView, onPick: (HistoryView) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .offset(x = (-4).dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.DropdownList) { open = true }
                .padding(start = 4.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(view.titleRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(24.dp).rotate(if (open) 180f else 0f)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            HistoryView.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.titleRes)) },
                    icon = option.icon,
                    tone = MenuTone.Accent,
                    selected = option == view,
                    onClick = {
                        open = false
                        onPick(option)
                    }
                )
            }
        }
    }
}

/** The list key of the group of untagged downloads, which no tag can take. */
private const val UNTAGGED_KEY = "\u0000untagged"

private fun hideLabel(hidden: Boolean) = if (hidden) R.string.history_card_unhide else R.string.history_card_hide

private fun hideIcon(hidden: Boolean) = if (hidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff

/** Hidden files a reinstall put out of reach, until the Hidden folder is granted again. */
@Composable
private fun HiddenAccessBanner(onAllow: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(tonalFill(0.3f))
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToneBadge(Icons.Filled.VisibilityOff, MenuTone.Accent)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            stringResource(R.string.history_hidden_access_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAllow) { Text(stringResource(R.string.history_hidden_access_allow), maxLines = 1) }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.history_select_close))
        }
    }
}

/** Audio or video whose file is still there. */
private fun canTrim(entry: HistoryEntry, present: Boolean) = present && !entry.isImage && entry.fileUri.isNotBlank()

private fun canConvert(entry: HistoryEntry, present: Boolean) = canTrim(entry, present) && entry.isVideo

@Composable
private fun KindChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    FlatChip(label = label, onClick = onClick, icon = icon, selected = selected)
}

/** The entry's options, anchored to whatever opened them. */
@Composable
private fun EntryMenu(
    expanded: Boolean,
    present: Boolean,
    actions: EntryActions,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_card_properties)) },
            icon = Icons.Filled.Info,
            tone = MenuTone.Info,
            onClick = {
                onDismiss()
                actions.onProperties()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.properties_show_file)) },
            icon = Icons.Filled.FolderOpen,
            tone = MenuTone.Neutral,
            onClick = {
                onDismiss()
                actions.onShowFile()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.properties_share)) },
            icon = Icons.Filled.Share,
            tone = MenuTone.Neutral,
            enabled = present,
            onClick = {
                onDismiss()
                actions.onShare()
            }
        )
        actions.onMoveToDownloads?.let { move ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_card_move_downloads)) },
                icon = Icons.Filled.SaveAlt,
                tone = MenuTone.Accent,
                onClick = {
                    onDismiss()
                    move()
                }
            )
        }
        actions.onTrim?.let { trim ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_card_trim)) },
                icon = Icons.Filled.ContentCut,
                tone = MenuTone.Neutral,
                onClick = {
                    onDismiss()
                    trim()
                }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(if (actions.inArchive) R.string.history_card_unarchive else R.string.history_card_archive)) },
            icon = if (actions.inArchive) Icons.Filled.Unarchive else Icons.Filled.Archive,
            tone = MenuTone.Accent,
            onClick = {
                onDismiss()
                actions.onArchive()
            }
        )
        actions.onHide?.let { hide ->
            DropdownMenuItem(
                text = { Text(stringResource(hideLabel(actions.hidden))) },
                icon = hideIcon(actions.hidden),
                tone = MenuTone.Accent,
                onClick = {
                    onDismiss()
                    hide()
                }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_card_tags)) },
            icon = Icons.Filled.Sell,
            tone = MenuTone.Accent,
            onClick = {
                onDismiss()
                actions.onTags()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_card_remove)) },
            icon = Icons.Filled.RemoveCircleOutline,
            tone = MenuTone.Neutral,
            onClick = {
                onDismiss()
                actions.onRemove()
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history_card_delete)) },
            icon = Icons.Filled.DeleteForever,
            tone = MenuTone.Danger,
            enabled = present,
            onClick = {
                onDismiss()
                actions.onDeleteFile()
            }
        )
        actions.onConvert?.let { convert ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_card_convert)) },
                icon = Icons.Filled.MusicNote,
                tone = MenuTone.Neutral,
                onClick = {
                    onDismiss()
                    convert()
                }
            )
        }
    }
}

/** A finished download at full width, its artwork behind its details. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryCard(entry: HistoryEntry, present: Boolean, mark: Boolean?, actions: EntryActions) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = tonalFill(0.3f),
        border = if (mark == true) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .combinedClickable(
                    onClick = { if (mark != null || present) actions.onOpen() },
                    onLongClick = actions.onHold
                )
        ) {
            Artwork(entry, present, Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.65f),
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.7f)
                        )
                    )
            )

            Column(modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 56.dp)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.author.isNotBlank()) {
                    Text(
                        entry.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (mark == true) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)))
            }
            if (mark != null) {
                SelectMark(mark, Modifier.align(Alignment.TopEnd).padding(12.dp), onImage = true)
            } else Box(modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                CookieMenuButton(onClick = { menuOpen = true })
                EntryMenu(menuOpen, present, actions) { menuOpen = false }
            }

            // One row across the bottom, the date taking what the tags leave, so a long
            // date on a narrow screen is cut short instead of drawn over the tags.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CardKindMark(kindIcon(entry))
                if (entry.hidden) CardTag(stringResource(R.string.history_tag_hidden))
                formatDuration(entry.durationSeconds).takeIf { it.isNotBlank() }?.let { CardTag(it) }
                if (entry.sizeBytes > 0) CardTag(formatFileSize(entry.sizeBytes))
                if (!present) DeletedTag()
                Text(
                    formatDateTime(entry.completedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 2.dp)
                )
            }
        }
    }
}

/** A finished download as one compact row: artwork at the side, details beside it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(entry: HistoryEntry, present: Boolean, mark: Boolean?, actions: EntryActions) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (mark == true) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
                )
                .combinedClickable(
                    onClick = { if (mark != null || present) actions.onOpen() },
                    onLongClick = actions.onHold
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(128.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Artwork(entry, present, Modifier.fillMaxSize())
                formatDuration(entry.durationSeconds).takeIf { it.isNotBlank() }?.let {
                    CardTag(it, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                // The tags wrap rather than share one line: a long author in a Row took the
                // whole width and squeezed the date to a single character per line, which
                // stretched the row to many times its height.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val chipColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    val chipText = MaterialTheme.colorScheme.primary
                    if (entry.author.isNotBlank()) {
                        CardTag(entry.author, background = chipColor, foreground = chipText)
                    }
                    CardTag(formatDateTime(entry.completedAt), background = chipColor, foreground = chipText)
                    if (entry.hidden) CardTag(stringResource(R.string.history_tag_hidden), background = chipColor, foreground = chipText)
                    if (!present) DeletedTag()
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (mark != null) SelectMark(mark)
            else KindMark(entry)
        }
    }
}

/** The row's audio, video or picture mark on a six-sided cookie in a tint of the accent. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KindMark(entry: HistoryEntry) {
    val fill = com.hazel.android.ui.theme.accentTint()
    val tint = com.hazel.android.ui.theme.accentInk()
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(fill, MaterialShapes.Cookie6Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            kindIcon(entry),
            contentDescription = stringResource(
                when {
                    entry.isImage -> R.string.properties_kind_image
                    entry.isVideo -> R.string.properties_kind_video
                    else -> R.string.properties_kind_audio
                }
            ),
            modifier = Modifier.size(18.dp),
            tint = tint
        )
    }
}

/** The tick on a row while picking: filled when picked, an empty ring when not. */
@Composable
private fun SelectMark(chosen: Boolean, modifier: Modifier = Modifier, onImage: Boolean = false) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (chosen) MaterialTheme.colorScheme.primary else if (onImage) Color.Black.copy(alpha = 0.25f) else Color.Transparent)
            .border(
                2.dp,
                when {
                    chosen -> MaterialTheme.colorScheme.primary
                    onImage -> Color.White.copy(alpha = 0.85f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (chosen) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun Artwork(entry: HistoryEntry, present: Boolean, modifier: Modifier) {
    com.hazel.android.ui.components.ArtworkPlaceholder(modifier)
    HistoryArtworkImage(
        entry = entry,
        present = present,
        modifier = modifier,
        alpha = if (present) 1f else 0.7f,
        // A file that is gone keeps its row, drained of colour, so the record still says
        // what was downloaded without looking like something that will open.
        colorFilter = if (present) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    )
}

@Composable
private fun DeletedTag() {
    CardTag(
        stringResource(R.string.history_tag_deleted),
        background = MaterialTheme.colorScheme.error,
        foreground = MaterialTheme.colorScheme.onError
    )
}

/** Audio, video or picture, as the row and the card both mark it. */
private fun kindIcon(entry: HistoryEntry) = when {
    entry.isImage -> Icons.Filled.Image
    entry.isVideo -> Icons.Filled.Videocam
    else -> Icons.Filled.MusicNote
}
