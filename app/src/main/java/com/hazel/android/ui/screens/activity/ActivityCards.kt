package com.hazel.android.ui.screens.activity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.hazel.android.gallery.queue.GalleryDownloadRequest
import com.hazel.android.ui.theme.tonalFill
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.unit.Constraints
import com.hazel.android.ui.components.ActionsRow
import com.hazel.android.ui.components.EqualWidthActions
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.hazel.android.ui.components.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Download
import com.hazel.android.R
import com.hazel.android.data.FailedDownload
import com.hazel.android.data.QueuedDownload
import com.hazel.android.download.formatDuration
import com.hazel.android.download.formatFileSize
import com.hazel.android.ui.components.CardTag
import com.hazel.android.ui.components.formatDateTime
import com.hazel.android.util.UrlExtractor

/** Scrim over artwork, dark at the top for the title and at the bottom for the tags. */
private val ArtworkScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.65f),
    0.45f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.7f)
)

/** The home screen card's scrim, a little darker, as a failed card carries more text. */
private val FailedScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.78f),
    0.45f to Color.Black.copy(alpha = 0.15f),
    0.65f to Color.Black.copy(alpha = 0.15f),
    1f to Color.Black.copy(alpha = 0.8f)
)

/** What a saved link's card does, one entry per action. */
class SavedCardActions(
    val onOpen: () -> Unit,
    val onDownload: () -> Unit,
    val onCopyLink: () -> Unit,
    val onShareLink: () -> Unit,
    val onOpenInBrowser: () -> Unit,
    val onRemove: () -> Unit,
    val onLongPress: () -> Unit,
    /** Starts picking with this card picked. */
    val onSelect: () -> Unit = onLongPress
)

/**
 * A link saved to download later, drawn as the other queue cards: artwork with the title over it.
 * A tap opens its sheet with the saved choice, Download queues it as saved, and the menu holds
 * the rest. While picking, [selected] says whether this one is picked and a tap picks it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedCard(
    item: com.hazel.android.data.SavedItem,
    actions: SavedCardActions,
    selected: Boolean? = null
) {
    val picking = selected != null
    val title = item.title.ifBlank { item.url }
    val author = remember(item.author, item.url, item.savedAt) {
        listOf(item.author.ifBlank { hostOf(item.url) }, formatDateTime(item.savedAt))
            .filter { it.isNotBlank() }.joinToString(" · ")
    }
    val thumbnail = item.thumbnail ?: remember(item.url) { youtubeThumbnail(item.url) }
    var menuOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tonalFill(0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = if (picking) null else stringResource(R.string.saved_adjust),
                    onLongClick = if (picking) actions.onLongPress else { { menuOpen = true } },
                    onClick = actions.onOpen
                )
        ) {
            Box(modifier = Modifier.matchParentSize()) { Artwork(thumbnail) }
            Box(modifier = Modifier.matchParentSize().background(ArtworkScrim))
            if (selected == true) {
                val accent = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.White.copy(alpha = 0.06f))
                        .background(Brush.verticalGradient(0f to accent.copy(alpha = 0.34f), 1f to accent.copy(alpha = 0.16f)))
                )
            }
            CardFrame(
                top = {
                    Column(modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 50.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (author.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    author,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (item.gallery) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    CardTag(text = stringResource(R.string.engine_gallery_dl), background = Color.White.copy(alpha = 0.2f))
                                }
                            }
                        }
                    }
                },
                bottom = {
                    ActionsRow(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        spacing = 2.dp,
                        start = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                KindIcon(
                                    hasVideo = item.kind != com.hazel.android.data.SavedKind.AUDIO,
                                    image = item.gallery && item.kind != com.hazel.android.data.SavedKind.VIDEO
                                )
                                formatDuration(item.durationSeconds).takeIf { it.isNotBlank() }?.let { CardTag(it) }
                                if (item.count > 1) CardTag(androidx.compose.ui.res.pluralStringResource(R.plurals.saved_files, item.count, item.count))
                            }
                        }
                    ) {
                        if (!picking) {
                            CardPill(
                                icon = Icons.Filled.Download,
                                label = stringResource(R.string.format_sheet_download),
                                onClick = actions.onDownload,
                                background = MaterialTheme.colorScheme.primary,
                                foreground = MaterialTheme.colorScheme.onPrimary,
                                shape = groupShape(0, 2)
                            )
                            CardPill(
                                icon = Icons.Filled.MoreVert,
                                label = null,
                                description = stringResource(R.string.history_menu_action),
                                onClick = { menuOpen = true },
                                shape = groupShape(1, 2)
                            )
                        }
                    }
                }
            )
            if (selected != null) SelectMark(selected, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
    if (menuOpen && !picking) SavedCardDialog(title, author, thumbnail, actions) { menuOpen = false }
}

/** What a saved card offers, from its menu button or a long press, centred on the screen. */
@Composable
private fun SavedCardDialog(title: String, subtitle: String, thumbnail: String?, actions: SavedCardActions, onDismiss: () -> Unit) {
    fun item(label: Int, action: () -> Unit) = com.hazel.android.ui.screens.download.HoldItem(label) { onDismiss(); action() }
    com.hazel.android.ui.screens.download.HoldMenuDialog(
        title = title,
        subtitle = subtitle,
        thumbnail = thumbnail,
        onDismiss = onDismiss,
        main = item(R.string.saved_download_now, actions.onDownload),
        items = listOf(
            item(R.string.saved_adjust, actions.onOpen),
            item(R.string.history_menu_select, actions.onSelect),
            item(R.string.saved_copy_link, actions.onCopyLink),
            item(R.string.saved_share_link, actions.onShareLink),
            item(R.string.saved_open_link, actions.onOpenInBrowser),
            item(R.string.activity_failed_remove, actions.onRemove)
        )
    )
}

/** Three buttons share a row under the log, so each keeps its words rather than its margins. */
private val LogButtonPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)

/** A true red, bright enough to read on dark artwork in either theme. */
private val ErrorOnArtwork = Color(0xFFFF5A52)

/** A link waiting its turn, with the choice it will download as. Tapping it shows its details; its menu also offers Fetch. */
@Composable
fun WaitingCard(
    item: QueuedDownload,
    onRemove: () -> Unit,
    onOpen: () -> Unit = {},
    /** Wi-Fi only downloads are on: the card says it waits for Wi-Fi. */
    wifiOnly: Boolean = false,
    /** Opens the link's normal sheet for another download of it; null leaves the menu out. */
    onFetch: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tonalFill(0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clickable(
                    onClickLabel = stringResource(R.string.format_sheet_section_details),
                    onClick = onOpen
                )
        ) {
            Artwork(item.thumbnail)
            Box(modifier = Modifier.fillMaxSize().background(ArtworkScrim))

            TitleBlock(
                title = item.title,
                author = item.author,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = if (onFetch != null) 84.dp else 48.dp)
            )

            Row(modifier = Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically) {
                if (onFetch != null) WaitingMenu(onDetails = onOpen, onFetch = onFetch)
                DismissButton(
                    description = stringResource(R.string.download_remove_link),
                    onClick = onRemove
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KindIcon(item.hasVideo)
                formatDuration(item.durationSeconds).takeIf { it.isNotBlank() }?.let { CardTag(it) }
                item.formatLabel.takeIf { it.isNotBlank() }?.let { CardTag(it) }
                if (item.fileSizeBytes > 0) CardTag(formatFileSize(item.fileSizeBytes + item.mergeAudioSizeBytes))
                if (wifiOnly) CardTag(stringResource(R.string.wifi_tag))
            }
        }
    }
}

/**
 * A download that stopped with an error, drawn as the home screen draws a link: artwork
 * with the title over it. The reason sits under the title, and the log and a retry are
 * pills in the corner, so the whole card is the artwork rather than artwork and a form.
 * A tap on the artwork opens the link's sheet again, to download it some other way, and a
 * long press starts picking failures to remove. While picking, [selected] is whether this
 * one is picked, a tap picks it, and the card's own actions step aside.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FailedCard(
    item: FailedDownload,
    onOpen: () -> Unit,
    onViewLog: () -> Unit,
    onRetry: () -> Unit,
    /** Offers the failed link's address to copy or open, as every link in the app does. */
    onLink: () -> Unit = {},
    onDismiss: () -> Unit,
    onLongPress: () -> Unit = {},
    selected: Boolean? = null,
    /** Its link is being read or downloaded again; the outcome settles the entry. */
    retrying: Boolean = false
) {
    val picking = selected != null
    val reason = remember(item.errorLog) { shortReason(item.errorLog) }
    val host = remember(item.url) { hostOf(item.url) }
    // A link that failed before it was read has a title of its own address and nothing
    // else; its site stands in as the author, and a YouTube link still finds its artwork.
    val title = item.title.takeUnless { it.isBlank() || it == item.url } ?: item.url
    // When it failed rides with the source, so the corner keeps room for the actions.
    val author = remember(item.author, host, item.failedAt) {
        listOf(item.author.ifBlank { host }, formatDateTime(item.failedAt))
            .filter { it.isNotBlank() }.joinToString(" · ")
    }
    val thumbnail = item.thumbnail ?: remember(item.url) { youtubeThumbnail(item.url) }
    val gallery = remember(item.queuedPayload) { GalleryDownloadRequest.isGallery(item.queuedPayload) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tonalFill(0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .combinedClickable(
                    onClickLabel = if (picking) null else stringResource(R.string.activity_failed_choose_again),
                    onLongClick = onLongPress,
                    onClick = onOpen
                )
        ) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp).align(Alignment.Center),
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                )
            }
            Box(modifier = Modifier.matchParentSize().background(FailedScrim))

            // Picked: a frosted wash of the accent over the whole card, rather than a frame
            // around it, so the card reads as lit up and stays the same size.
            if (selected == true) {
                val accent = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.White.copy(alpha = 0.06f))
                        .background(
                            Brush.verticalGradient(
                                0f to accent.copy(alpha = 0.34f),
                                1f to accent.copy(alpha = 0.16f)
                            )
                        )
                )
            }

            // The title block at the top and the bar at the bottom of a frame that is 16:9 at
            // least, and grows where a large font or a long translation needs more room,
            // rather than drawing one over the other.
            CardFrame(
                top = {
                    Column(
                        modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 50.dp)
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (author.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    author,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                // Only gallery-dl's failures are marked; a video's engine goes without saying.
                                if (gallery) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    CardTag(
                                        text = stringResource(R.string.engine_gallery_dl),
                                        background = Color.White.copy(alpha = 0.2f)
                                    )
                                }
                            }
                        }
                        if (reason.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = ErrorOnArtwork,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                bottom = {
                    // The state, left; what can be done about it, right.
                    // Kind and status at the start, the card's actions at the end. Where they do not
                    // all fit one line (a long translation, a large font) the actions move to a line
                    // under the status rather than squeezing it to nothing.
                    ActionsRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        spacing = 2.dp,
                        start = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                KindIcon(item.isVideo, image = gallery)
                                if (retrying) CardTag(
                                    text = stringResource(R.string.activity_failed_retrying),
                                    background = MaterialTheme.colorScheme.primary,
                                    foreground = MaterialTheme.colorScheme.onPrimary
                                ) else CardTag(
                                    text = stringResource(R.string.download_failed),
                                    background = MaterialTheme.colorScheme.error,
                                    foreground = MaterialTheme.colorScheme.onError
                                )
                            }
                        }
                    ) {
                        // One connected group: round at its ends, tight where the buttons meet.
                        // Left in the flow row, so a narrow card wraps them rather than cutting them.
                        if (!picking) {
                            val count = if (retrying) 2 else 3
                            CardPill(
                                icon = Icons.Filled.Link,
                                label = null,
                                description = stringResource(R.string.sheet_link_options),
                                onClick = onLink,
                                shape = groupShape(0, count)
                            )
                            CardPill(
                                icon = Icons.Filled.Description,
                                label = stringResource(R.string.history_failed_logs),
                                onClick = onViewLog,
                                shape = groupShape(1, count)
                            )
                            if (!retrying) CardPill(
                                icon = Icons.Filled.Refresh,
                                label = stringResource(R.string.history_failed_retry),
                                onClick = onRetry,
                                background = MaterialTheme.colorScheme.primary,
                                foreground = MaterialTheme.colorScheme.onPrimary,
                                shape = groupShape(2, count)
                            )
                        }
                    }
                }
            )

            if (selected != null) {
                SelectMark(selected, modifier = Modifier.align(Alignment.TopEnd))
            } else {
                DismissButton(
                    description = stringResource(R.string.history_failed_dismiss),
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}

/**
 * A failure's whole log, on a sheet tall enough to read it: the link it belongs to, the
 * log with its error and warning lines picked out, and copy and retry under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FailureLogSheet(
    item: FailedDownload,
    onCopy: () -> Unit,
    onCopyUrl: () -> Unit,
    /** Null where the sheet the log was opened from is itself the retry. */
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSignIn: (() -> Unit)? = null,
    onCookies: () -> Unit = {}
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = MaterialTheme.colorScheme.tertiary
    val emptyText = stringResource(R.string.history_empty_failed)
    val log = remember(item.errorLog, errorColor, warningColor) {
        buildAnnotatedString {
            val lines = item.errorLog.trim().ifBlank { emptyText }.lines()
            lines.forEachIndexed { index, line ->
                val trimmed = line.trimStart()
                when {
                    trimmed.startsWith("ERROR:") || "][error]" in trimmed ->
                        withStyle(SpanStyle(color = errorColor, fontWeight = FontWeight.SemiBold)) { append(line) }
                    trimmed.startsWith("WARNING:") || "][warning]" in trimmed ->
                        withStyle(SpanStyle(color = warningColor)) { append(line) }
                    else -> append(line)
                }
                if (index < lines.lastIndex) append('\n')
            }
        }
    }

    // The app's accent tint, as on the queue tabs, rather than Material's stock secondary.
    val tonal = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
        containerColor = com.hazel.android.ui.theme.accentTint(),
        contentColor = com.hazel.android.ui.theme.accentInk()
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Text(
                stringResource(R.string.history_failed_error_log),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                item.title.takeUnless { it.isBlank() || it == item.url } ?: item.url,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.title.isNotBlank() && item.title != item.url) {
                Text(
                    item.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                formatDateTime(item.failedAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
            item.stoppedAt?.let { stage ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    stage,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // As tall as the log, up to most of the screen, after which it scrolls. Lines wrap,
            // so the whole of an error reads without scrolling sideways on a phone.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                SelectionContainer {
                    Text(
                        text = log,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            onSignIn?.let { signIn ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Button(onClick = signIn, shape = groupShape(0, 2), modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.no_results_sign_in), maxLines = 1)
                    }
                    FilledTonalButton(onClick = onCookies, shape = groupShape(1, 2), colors = tonal, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.cookies_title), maxLines = 1)
                    }
                }
            }

            // A third of the width each while every label fits; one per line when not.
            EqualWidthActions(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                spacing = 2.dp
            ) {
                val count = if (onRetry != null) 3 else 2
                FilledTonalButton(onClick = onCopy, contentPadding = LogButtonPadding, shape = groupShape(0, count), colors = tonal) {
                    Text(stringResource(R.string.history_failed_copy_log), maxLines = 1)
                }
                FilledTonalButton(onClick = onCopyUrl, contentPadding = LogButtonPadding, shape = groupShape(1, count), colors = tonal) {
                    Text(stringResource(R.string.failed_copy_url), maxLines = 1)
                }
                if (onRetry != null) Button(onClick = onRetry, contentPadding = LogButtonPadding, shape = groupShape(2, count)) {
                    Text(stringResource(R.string.history_failed_retry), maxLines = 1)
                }
            }
        }
    }
}

// Compiled once: every failed card drawn would otherwise compile both again.
private val EXTRACTOR_AND_ID = Regex("""^\[[^\]]+]\s*[^\s:]+:\s*""")
private val EXTRACTOR = Regex("""^\[[^\]]+]\s*""")

/**
 * The line that says why, without the engine's framing: "ERROR: [youtube] abc123: This
 * video is unavailable" reads "This video is unavailable". Warnings print before the error
 * that stopped the run, so the last error is the one.
 */
private fun shortReason(log: String): String {
    // Walked line by line without copying the log, which can run to thousands of lines.
    var first: String? = null
    var lastError: String? = null
    log.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@forEach
        if (first == null) first = line
        if (line.startsWith("ERROR:")) lastError = line
    }
    val line = lastError ?: first ?: return ""
    return line.removePrefix("ERROR:").trim()
        .replace(EXTRACTOR_AND_ID, "")
        .replace(EXTRACTOR, "")
        .ifBlank { line }
}

private fun hostOf(url: String): String =
    runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.").removePrefix("m.") }.getOrDefault("")

private fun youtubeThumbnail(url: String): String? =
    UrlExtractor.extractYouTubeId(url)?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

/**
 * A small action on the artwork, in the shape of the tags beside it. Without a [label] it is
 * the icon alone, named for screen readers by [description].
 */
@Composable
private fun CardPill(
    icon: ImageVector,
    label: String?,
    onClick: () -> Unit,
    description: String? = null,
    background: Color = Color.Black.copy(alpha = 0.6f),
    foreground: Color = Color.White,
    shape: Shape = RoundedCornerShape(50)
) {
    Row(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(15.dp), tint = foreground)
        if (label != null) {
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = foreground,
                maxLines = 1
            )
        }
    }
}

/** A button's shape at [position] of a connected group of [count]. */
private fun groupShape(position: Int, count: Int): Shape {
    val start = if (position == 0) 50 else 18
    val end = if (position == count - 1) 50 else 18
    return RoundedCornerShape(topStartPercent = start, bottomStartPercent = start, topEndPercent = end, bottomEndPercent = end)
}

@Composable
private fun Artwork(thumbnail: String?) {
    com.hazel.android.ui.components.ArtworkPlaceholder()
    if (thumbnail != null) {
        AsyncImage(
            model = thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun TitleBlock(title: String, author: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (author.isNotBlank()) {
            Text(
                author,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Whether a card is picked, where its dismiss button sits otherwise. */
@Composable
private fun SelectMark(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(8.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f))
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

/** The waiting card's corner menu: Details and Fetch. */
@Composable
private fun WaitingMenu(onDetails: () -> Unit, onFetch: () -> Unit) {
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .padding(top = 8.dp, bottom = 8.dp, start = 8.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable { open = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                androidx.compose.ui.res.painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.download_options),
                modifier = Modifier.size(16.dp),
                tint = Color.White
            )
        }
        com.hazel.android.ui.components.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            com.hazel.android.ui.components.DropdownMenuItem(
                text = { Text(stringResource(R.string.format_sheet_section_details)) },
                icon = Icons.Filled.Info,
                tone = com.hazel.android.ui.components.MenuTone.Info,
                onClick = {
                    open = false
                    onDetails()
                }
            )
            com.hazel.android.ui.components.DropdownMenuItem(
                text = { Text(stringResource(R.string.history_card_fetch)) },
                icon = Icons.Filled.Refresh,
                tone = com.hazel.android.ui.components.MenuTone.Accent,
                onClick = {
                    open = false
                    onFetch()
                }
            )
        }
    }
}

@Composable
private fun DismissButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(8.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = description,
            modifier = Modifier.size(16.dp),
            tint = Color.White
        )
    }
}

/** What the card holds, video, audio or gallery, on the same shape as the tab counts. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KindIcon(hasVideo: Boolean, image: Boolean = false) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .background(Color.Black.copy(alpha = 0.6f), androidx.compose.material3.MaterialShapes.Cookie6Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            androidx.compose.ui.res.painterResource(
                when {
                    image -> R.drawable.gallery_tab
                    hasVideo -> R.drawable.ic_video
                    else -> R.drawable.music
                }
            ),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = Color.White
        )
    }
}

/**
 * [top] at the top and [bottom] at the bottom of a frame as wide as the card and 16:9 at
 * least. Only [bottom] (the buttons) can make it taller; [top] gets the height left above
 * it and its texts shorten with an ellipsis, so cards keep one height.
 */
@Composable
private fun CardFrame(top: @Composable () -> Unit, bottom: @Composable () -> Unit) {
    Layout(contents = listOf(top, bottom), measurePolicy = CardFramePolicy)
}

/** Made once; reads no state. Each child is measured once. */
private val CardFramePolicy = MultiContentMeasurePolicy { (tops, bottoms), constraints ->
    val width = constraints.maxWidth
    val bottom = bottoms.map { it.measure(Constraints(maxWidth = width)) }
    val bottomHeight = bottom.maxOfOrNull { it.height } ?: 0
    val height = maxOf(width * 9 / 16, bottomHeight)
    val top = tops.map { it.measure(Constraints(maxWidth = width, maxHeight = height - bottomHeight)) }
    layout(width, height) {
        top.forEach { it.placeRelative(0, 0) }
        bottom.forEach { it.placeRelative(0, height - it.height) }
    }
}
