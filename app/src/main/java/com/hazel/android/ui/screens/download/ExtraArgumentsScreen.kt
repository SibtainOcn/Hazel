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

package com.hazel.android.ui.screens.download

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.DownloadOptions
import com.hazel.android.download.ExtraArguments
import com.hazel.android.download.ExtraArguments.Problem
import com.hazel.android.download.HazelArguments
import com.hazel.android.download.MediaFormat
import com.hazel.android.download.TransferLimits
import com.hazel.android.download.YtDlpOptions
import com.hazel.android.ui.components.Dialog
import com.hazel.android.ui.components.DialogSystemBars
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.theme.glassScreen
import kotlinx.coroutines.flow.combine

private val HazelArguments.Kind.label: Int
    @StringRes get() = when (this) {
        HazelArguments.Kind.QUALITY -> R.string.properties_quality
        HazelArguments.Kind.NAME -> R.string.extra_args_group_name
        HazelArguments.Kind.COVER -> R.string.format_sheet_thumbnail
        HazelArguments.Kind.TAGS -> R.string.gallery_metadata
        HazelArguments.Kind.CHAPTERS -> R.string.format_sheet_chapters
        HazelArguments.Kind.SPONSORBLOCK -> R.string.format_sheet_sponsorblock
        HazelArguments.Kind.SUBTITLES -> R.string.format_sheet_subtitles
        HazelArguments.Kind.CUT -> R.string.options_cut_title
        HazelArguments.Kind.LIVE -> R.string.options_live_title
        HazelArguments.Kind.SPEED -> R.string.gallery_settings_network
    }

private val HazelArguments.Kind.icon: ImageVector
    get() = when (this) {
        HazelArguments.Kind.QUALITY -> Icons.Filled.HighQuality
        HazelArguments.Kind.NAME -> Icons.Filled.Edit
        HazelArguments.Kind.COVER -> Icons.Filled.Image
        HazelArguments.Kind.TAGS -> Icons.Outlined.Description
        HazelArguments.Kind.CHAPTERS -> Icons.Filled.Book
        HazelArguments.Kind.SPONSORBLOCK -> Icons.Filled.Paid
        HazelArguments.Kind.SUBTITLES -> Icons.Filled.ClosedCaption
        HazelArguments.Kind.CUT -> Icons.Filled.ContentCut
        HazelArguments.Kind.LIVE -> Icons.Filled.LiveTv
        HazelArguments.Kind.SPEED -> Icons.Filled.Bolt
    }

/** What the sheet already knows of a file's name, for the example under the list. */
internal fun sampleFields(title: String, author: String, options: DownloadOptions, isVideo: Boolean, format: MediaFormat?): Map<String, String> {
    val container = (if (isVideo) options.videoContainer else options.audioContainer).trim().lowercase()
    val ext = when {
        container.isNotEmpty() && container != "default" -> container
        isVideo -> "mp4"
        format?.acodec?.startsWith("opus") == true -> "opus"
        else -> format?.ext.orEmpty()
    }
    return mapOf("title" to title, "fulltitle" to title, "uploader" to author, "channel" to author, "ext" to ext)
        .filterValues { it.isNotBlank() }
        .mapValues { (_, text) -> text.trim().map { if (it in "/\\:*?\"<>|") '_' else it }.joinToString("") }
}

/** The app's own arguments for [options], with the Network settings a download reads. */
@Composable
internal fun rememberHazelArguments(options: DownloadOptions, isVideo: Boolean, format: MediaFormat?, tagged: Boolean): List<HazelArguments> {
    val context = LocalContext.current
    val limits by remember(context) {
        combine(
            SettingsRepository.getSpeedLimit(context), SettingsRepository.getConcurrentFragments(context),
            SettingsRepository.getThrottledRate(context), SettingsRepository.getForceIpv4(context)
        ) { speed, pieces, slow, ipv4 -> TransferLimits(speed, pieces, slow, ipv4) }
    }.collectAsState(initial = null)
    return remember(options, isVideo, format, tagged, limits) {
        limits?.let { HazelArguments.of(options, isVideo, format, tagged, it) }.orEmpty()
    }
}

private class Entry(val id: Int, val item: ExtraArguments.Item)

private class Suggestion(@param:StringRes val label: Int, val argument: String) {
    /** Ends open, for a value only the user knows. */
    val asks: Boolean get() = argument.endsWith(' ')
}

private enum class SuggestionGroup(@param:StringRes val label: Int, val list: List<Suggestion>) {
    NAME(
        R.string.extra_args_group_name, listOf(
            Suggestion(R.string.extra_args_author_folder, """-o "%(uploader)s/%(title)s""""),
            Suggestion(R.string.extra_args_site_folder, """-o "%(extractor_key)s/%(title)s""""),
            Suggestion(R.string.extra_args_date_first, """-o "%(upload_date>%Y-%m-%d)s %(title)s""""),
            Suggestion(R.string.extra_args_title_id, """-o "%(title)s [%(id)s]"""")
        )
    ),
    NETWORK(
        R.string.gallery_settings_network, listOf(
            Suggestion(R.string.extra_args_retry_more, "--retries 20"),
            Suggestion(R.string.extra_args_retry_pieces, "--fragment-retries 20"),
            Suggestion(R.string.extra_args_wait_longer, "--socket-timeout 30"),
            Suggestion(R.string.extra_args_old_servers, "--legacy-server-connect")
        )
    ),
    SITE(
        R.string.extra_args_group_site, listOf(
            Suggestion(R.string.extra_args_referer, "--referer "),
            Suggestion(R.string.extra_args_user_agent, "--user-agent "),
            Suggestion(R.string.extra_args_country, "--xff "),
            Suggestion(R.string.extra_args_live_files, "--hls-use-mpegts")
        )
    )
}

private val Outer = 20.dp
private val Inner = 6.dp
private val Gap = 2.dp
private val Side = 20.dp

private val RowPlacement = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
/** Arguments read left to right in every language, and sit on the side the language starts from. */
private val CodeStyle: TextStyle
    @Composable get() = TextStyle(
        fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, textDirection = TextDirection.Ltr,
        textAlign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
    )

/**
 * The user's own yt-dlp arguments, one row each, under the ones Hazel writes itself.
 * Nothing is kept until OK; [fields] fill in the example of a file name.
 */
@Composable
internal fun ExtraArgumentsScreen(
    value: String,
    hint: String,
    hazel: List<HazelArguments>,
    fields: Map<String, String>,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    var leave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val close: (() -> Unit) -> Unit = { then ->
        if (leave == null) {
            leave = then
            shown.targetState = false
        }
    }
    LaunchedEffect(shown.currentState, shown.isIdle) {
        if (shown.isIdle && !shown.currentState) leave?.invoke()
    }
    Dialog(
        onDismissRequest = { close(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        DialogSystemBars()
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 10 },
            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) + slideOutVertically(spring(stiffness = Spring.StiffnessMedium)) { it / 14 }
        ) {
            Surface(modifier = Modifier.fillMaxSize().glassScreen(), color = MaterialTheme.colorScheme.background) {
                ExtraArgumentsBody(value, hint, hazel, fields, onConfirm = { line -> close { onConfirm(line) } }, onBack = { close(onDismiss) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExtraArgumentsBody(
    value: String,
    hint: String,
    hazel: List<HazelArguments>,
    fields: Map<String, String>,
    onConfirm: (String) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    var nextId by rememberSaveable { mutableIntStateOf(1000) }
    var entries by rememberSaveable(stateSaver = EntriesSaver) {
        mutableStateOf(ExtraArguments.split(value).mapIndexed { i, item -> Entry(i, item) })
    }
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    // The row whose argument is in the field to be changed.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var refused by remember { mutableStateOf<ExtraArguments.Item?>(null) }
    var group by rememberSaveable { mutableStateOf(SuggestionGroup.NAME) }

    val columns = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2
    val line = ExtraArguments.join(entries.map { it.item })
    val name = remember(entries) { entries.lastOrNull { it.item.isName && ExtraArguments.problemOf(it.item) == Problem.NONE }?.item?.value }
    // A name that is not taken leaves Hazel's own in force.
    val own = remember(entries) {
        entries.filter { !it.item.isName || ExtraArguments.problemOf(it.item) == Problem.NONE }.mapTo(HashSet()) { ExtraArguments.fullName(it.item.name) }
    }
    val broken = remember(entries) { entries.any { ExtraArguments.problemOf(it.item).blocks } }

    fun put(items: List<ExtraArguments.Item>, at: Int?) {
        var list = entries
        items.forEachIndexed { i, item ->
            val spot = list.indexOfFirst { it.id == at }.takeIf { i == 0 && it >= 0 }
                ?: list.indexOfFirst { ExtraArguments.replaces(item, it.item) }.takeIf { it >= 0 }
            // The row changes where it stands; anything else it takes over from leaves.
            val entry = Entry(spot?.let { list[it].id } ?: nextId++, item)
            list = (if (spot != null) list.mapIndexed { at, old -> if (at == spot) entry else old } else list + entry)
                .filter { it.id == entry.id || !ExtraArguments.replaces(item, it.item) }
        }
        entries = list
    }

    /** Takes what is typed into the list. False when it cannot be used, and says why. */
    fun add(): Boolean {
        if (text.text.isBlank()) return true
        val items = ExtraArguments.split(text.text.trim())
        val wrong = items.firstOrNull { ExtraArguments.problemOf(it).blocks }
        if (wrong != null || items.isEmpty()) {
            refused = wrong
            haptics.reject()
            return false
        }
        put(items, editing)
        text = TextFieldValue()
        editing = null
        haptics.toggle(true)
        return true
    }

    fun remove(entry: Entry) {
        entries = entries.filter { it.id != entry.id }
        if (editing == entry.id) {
            editing = null
            text = TextFieldValue()
        }
        haptics.toggle(false)
    }

    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftIconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = stringResource(R.string.settings_back),
                    modifier = Modifier.size(20.dp).padding(start = 4.dp)
                )
            }
            Text(
                stringResource(R.string.format_sheet_extra_args),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
            )
            SheetDownloadPill(
                label = stringResource(R.string.format_sheet_ok),
                icon = Icons.Filled.Check,
                enabled = !broken && (line != value.trim() || text.text.isNotBlank()),
                onClick = {
                    if (add()) {
                        focus.clearFocus()
                        onConfirm(ExtraArguments.join(entries.map { it.item }))
                    }
                }
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = Side, end = Side, bottom = 28.dp)) {
            item(key = "hazel") { Heading(R.string.extra_args_by_hazel) }
            itemsIndexed(hazel, key = { _, part -> part.kind.name }) { i, part -> HazelRow(part, part.beside(own), i, hazel.size) }

            item(key = "yours") {
                Heading(R.string.extra_args_yours) {
                    AnimatedVisibility(entries.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                        TextButton(onClick = {
                            entries = emptyList()
                            editing = null
                            haptics.toggle(false)
                        }) { Text(stringResource(R.string.options_filename_clear)) }
                    }
                }
            }
            itemsIndexed(entries, key = { _, entry -> entry.id }) { i, entry ->
                ArgumentRow(
                    entry = entry,
                    index = i,
                    count = entries.size + 1,
                    editing = editing == entry.id,
                    onEdit = {
                        editing = entry.id
                        refused = null
                        text = TextFieldValue(entry.item.raw, TextRange(entry.item.raw.length))
                        runCatching { field.requestFocus() }
                    },
                    onRemove = { remove(entry) }
                )
            }
            item(key = "field") {
                RowCard(index = entries.size, count = entries.size + 1, modifier = Modifier.animateItem(placementSpec = RowPlacement)) {
                    Column(modifier = Modifier.fillMaxWidth().animateContentSize(spring(stiffness = Spring.StiffnessMedium))) {
                        Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f).heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                                if (text.text.isEmpty()) {
                                    Text("--option value", style = CodeStyle.copy(fontSize = 15.sp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                                BasicTextField(
                                    value = text,
                                    onValueChange = {
                                        // Pasted lines are read as one.
                                        text = if ('\n' in it.text) it.copy(text = it.text.replace('\n', ' ')) else it
                                        refused = null
                                        if (it.text.isEmpty()) editing = null
                                    },
                                    textStyle = CodeStyle.copy(fontSize = 15.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { if (add()) focus.clearFocus() }),
                                    modifier = Modifier.fillMaxWidth().focusRequester(field)
                                )
                            }
                            val ready = text.text.isNotBlank()
                            IconButton(onClick = { add() }, enabled = ready) {
                                AnimatedContent(editing != null, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "add") { change ->
                                    Icon(
                                        if (change) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.studio_tool_add),
                                        tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    )
                                }
                            }
                        }
                        refused?.let {
                            Text(
                                problemText(it).orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }
                }
            }
            item(key = "note") {
                AnimatedContent(
                    name?.let { ExtraArguments.sampleName(it, fields) },
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "note",
                    modifier = Modifier.animateItem(placementSpec = RowPlacement).padding(start = 4.dp, end = 4.dp, top = 10.dp)
                ) { sample ->
                    Text(
                        if (sample != null) stringResource(R.string.extra_args_saves_as, sample.ltr()) else hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (sample != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }

            item(key = "groups") {
                Column(modifier = Modifier.animateItem(placementSpec = RowPlacement)) {
                    Heading(R.string.extra_args_suggestions)
                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        SuggestionGroup.entries.forEachIndexed { i, one ->
                            GroupButton(stringResource(one.label), one == group, i, SuggestionGroup.entries.size, Modifier.weight(1f).fillMaxHeight()) {
                                if (one != group) haptics.pick()
                                group = one
                            }
                        }
                    }
                    AnimatedContent(group, transitionSpec = { fadeIn(spring(stiffness = Spring.StiffnessMedium)) togetherWith fadeOut(spring(stiffness = Spring.StiffnessHigh)) }, label = "group") { open ->
                        Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            open.list.chunked(columns).forEach { pair ->
                                Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { one ->
                                        val own = remember(one) { ExtraArguments.split(one.argument).single() }
                                        val on = entries.any { if (one.asks) it.item.name == own.name else it.item.words == own.words }
                                        SuggestionChip(stringResource(one.label), on, Modifier.weight(1f).fillMaxHeight()) {
                                            refused = null
                                            when {
                                                on -> entries.last { it.item.name == own.name }.let(::remove)
                                                one.asks -> {
                                                    editing = null
                                                    text = TextFieldValue(one.argument, TextRange(one.argument.length))
                                                    runCatching { field.requestFocus() }
                                                }
                                                else -> {
                                                    put(listOf(own), null)
                                                    haptics.toggle(true)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val EntriesSaver = listSaver<List<Entry>, String>(
    save = { list -> list.map { "${it.id} ${it.item.raw}" } },
    restore = { rows -> rows.mapNotNull { row -> ExtraArguments.split(row.substringAfter(' ')).firstOrNull()?.let { Entry(row.substringBefore(' ').toInt(), it) } } }
)

private val ExtraArguments.Item.isName: Boolean get() = name == "-o" || name == "--output"

/** Keeps an option's dashes in front of it inside a right-to-left sentence. */
private fun String.ltr() = "\u2066$this\u2069"

@Composable
private fun problemText(item: ExtraArguments.Item): String? = when (ExtraArguments.problemOf(item)) {
    Problem.NONE -> null
    Problem.SKIPPED -> stringResource(R.string.extra_args_skipped)
    Problem.UNSAFE_NAME -> stringResource(R.string.extra_args_unsafe_name)
    Problem.UNKNOWN -> remember(item.name) { YtDlpOptions.nearest(item.name) }
        ?.let { stringResource(R.string.extra_args_unknown_near, item.name.ltr(), it.ltr()) } ?: stringResource(R.string.extra_args_unknown, item.name.ltr())
    Problem.NEEDS_VALUE -> stringResource(R.string.extra_args_needs_value, item.name.ltr())
    Problem.PRINTS_ONLY -> stringResource(R.string.extra_args_prints_only)
    Problem.NOT_AN_OPTION -> stringResource(R.string.extra_args_not_option)
    Problem.OPEN_QUOTE -> stringResource(R.string.extra_args_open_quote)
}

@Composable
private fun Heading(@StringRes text: Int, trailing: @Composable () -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
        trailing()
    }
}

/** One card of a connected group; its corners follow when a row joins or leaves beside it. */
@Composable
private fun RowCard(index: Int, count: Int, modifier: Modifier = Modifier, lit: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val spec = spring<Dp>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val top by animateDpAsState(if (index == 0) Outer else Inner, spec, label = "top")
    val bottom by animateDpAsState(if (index == count - 1) Outer else Inner, spec, label = "bottom")
    val color by animateColorAsState(
        MaterialTheme.colorScheme.surfaceContainerHigh.let { if (lit) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).compositeOver(it) else it }, label = "card"
    )
    // A bouncing corner may pass zero, which a shape refuses.
    val shape = RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp))
    Box(
        modifier = modifier
            .padding(bottom = Gap)
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
    ) { content() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LazyItemScope.HazelRow(part: HazelArguments, inForce: String?, index: Int, count: Int) {
    RowCard(index, count, Modifier.animateItem(placementSpec = RowPlacement)) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            ToneBadge(part.kind.icon, MenuTone.Accent, size = 36.dp, shape = MaterialShapes.Cookie7Sided.toShape())
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(stringResource(part.kind.label), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    inForce ?: stringResource(R.string.extra_args_yours_used),
                    style = if (inForce == null) MaterialTheme.typography.bodySmall else CodeStyle,
                    color = if (inForce == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LazyItemScope.ArgumentRow(entry: Entry, index: Int, count: Int, editing: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) {
    val item = entry.item
    val problem = ExtraArguments.problemOf(item)
    val label = remember(item) { SuggestionGroup.entries.flatMap { it.list }.firstOrNull { !it.asks && ExtraArguments.split(it.argument).single().words == item.words }?.label }
    RowCard(
        index, count, lit = editing, onClick = onEdit,
        modifier = Modifier.animateItem(
            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
            placementSpec = RowPlacement,
            fadeOutSpec = spring(stiffness = Spring.StiffnessMedium)
        )
    ) {
        Row(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ToneBadge(
                Icons.Filled.Code, if (problem == Problem.NONE) MenuTone.Accent else MenuTone.Danger,
                modifier = Modifier.alpha(if (problem == Problem.SKIPPED) 0.5f else 1f),
                size = 36.dp, shape = MaterialShapes.Cookie7Sided.toShape()
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    label?.let { stringResource(it) } ?: item.name.ltr(),
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium
                )
                Text(item.raw, style = CodeStyle, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                AnimatedVisibility(problem != Problem.NONE, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Text(problemText(item).orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 2.dp))
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_remove), modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GroupButton(label: String, on: Boolean, index: Int, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val round = 20.dp
    val start by animateDpAsState(if (on || index == 0) round else 8.dp, spring(stiffness = Spring.StiffnessMedium), label = "start")
    val end by animateDpAsState(if (on || index == count - 1) round else 8.dp, spring(stiffness = Spring.StiffnessMedium), label = "end")
    ChoiceButton(label, on, RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end), modifier, strong = true, onClick = onClick)
}

@Composable
private fun SuggestionChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val corner by animateDpAsState(if (on) 12.dp else 20.dp, spring(stiffness = Spring.StiffnessMedium), label = "chip")
    ChoiceButton(label, on, RoundedCornerShape(corner), modifier, strong = false, onClick = onClick)
}

@Composable
private fun ChoiceButton(label: String, on: Boolean, shape: RoundedCornerShape, modifier: Modifier, strong: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (!on) colors.surfaceContainerHigh else if (strong) colors.primary else colors.primary.copy(alpha = 0.2f).compositeOver(colors.surfaceContainerHigh), label = "fill")
    val ink by animateColorAsState(if (!on) colors.onSurface else if (strong) colors.onPrimary else colors.primary, label = "ink")
    Surface(selected = on, onClick = onClick, shape = shape, color = fill, contentColor = ink, modifier = modifier) {
        Box(modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
