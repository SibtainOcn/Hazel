package com.hazel.android.ui.screens.history

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.util.KeptDownloads
import com.hazel.android.util.SdCards
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.HistoryEntry
import com.hazel.android.download.formatDuration
import com.hazel.android.download.formatFileSize
import com.hazel.android.ui.components.MenuTone
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.ToneBadge
import com.hazel.android.ui.components.keepFlingInSheet
import com.hazel.android.ui.screens.preferences.ChoiceRow
import com.hazel.android.ui.screens.preferences.groupShape
import kotlinx.coroutines.launch

private class SheetAction(@param:StringRes val label: Int, val icon: ImageVector, val run: () -> Unit, val tag: String? = null)

/**
 * Everything one download can do, opened by holding it or by its options button. The header
 * plays it (or views an image) the way a tap on the entry does.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryItemSheet(
    entry: HistoryEntry,
    present: Boolean,
    actions: EntryActions,
    onSelect: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        HistoryItemSheetBody(entry, present, actions, onSelect, close)
    }
}

/** The sheet's header and actions; [close] hides the sheet, then runs what was picked. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryItemSheetBody(
    entry: HistoryEntry,
    present: Boolean,
    actions: EntryActions,
    onSelect: () -> Unit,
    close: (() -> Unit) -> Unit
) {
    val context = LocalContext.current
    val placeRes = remember(entry.fileUri, entry.hidden) { placeOf(context, entry) }
    val place = placeRes?.let { stringResource(it) }
    val options = buildList {
        add(SheetAction(R.string.history_menu_select, Icons.Filled.Checklist, onSelect))
        add(SheetAction(R.string.properties_show_file, Icons.Filled.FolderOpen, actions.onShowFile, place))
        add(SheetAction(R.string.history_card_properties, Icons.Filled.Info, actions.onProperties))
        if (present) add(SheetAction(R.string.history_card_delete, Icons.Filled.DeleteForever, actions.onDeleteFile))
        add(SheetAction(R.string.history_card_remove, Icons.Filled.RemoveCircleOutline, actions.onRemove))
        add(SheetAction(R.string.history_card_tags, Icons.Filled.Sell, actions.onTags, entry.tags.size.takeIf { it > 0 }?.toString()))
        add(
            if (actions.inArchive) SheetAction(R.string.history_card_unarchive, Icons.Filled.Unarchive, actions.onArchive)
            else SheetAction(R.string.history_card_archive, Icons.Filled.Archive, actions.onArchive)
        )
        actions.onHide?.let { add(SheetAction(hideLabel(actions.hidden), hideIcon(actions.hidden), it)) }
        if (present) add(SheetAction(R.string.properties_share, Icons.Filled.Share, actions.onShare))
        actions.onMoveToDownloads?.let { add(SheetAction(R.string.history_card_move_downloads, Icons.Filled.SaveAlt, it)) }
        actions.onTrim?.let { add(SheetAction(R.string.history_card_trim, Icons.Filled.ContentCut, it)) }
        actions.onConvert?.let { add(SheetAction(R.string.history_card_convert, Icons.Filled.MusicNote, it)) }
    }
    val cookie = MaterialShapes.Cookie7Sided.toShape()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .keepFlingInSheet()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
        ) {
            val playLabel = stringResource(if (entry.isImage) R.string.gallery_view else R.string.format_sheet_play)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClickLabel = playLabel) { close(actions.onPlay) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(entry, present, Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)))
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val details = listOfNotNull(
                        formatDuration(entry.durationSeconds).takeIf { it.isNotBlank() },
                        formatFileSize(entry.sizeBytes).takeIf { entry.sizeBytes > 0 }
                    ).joinToString(" · ", prefix = "\u2066", postfix = "\u2069")
                    if (details.length > 2) {
                        Text(
                            details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEachIndexed { index, option ->
                    ChoiceRow(
                        label = stringResource(option.label),
                        description = null,
                        chosen = false,
                        role = Role.Button,
                        shape = groupShape(index, options.size),
                        container = MaterialTheme.colorScheme.surfaceContainerHigh,
                        leading = { ToneBadge(option.icon, MenuTone.Accent, size = 44.dp, shape = cookie) },
                        trailing = option.tag?.let { tag -> { RowTag(tag) } },
                        onClick = { close(option.run) }
                    )
                }
            }
        }
}

/** Where the file is, for the Show file row; null for a file kept inside Hazel. */
@StringRes
private fun placeOf(context: Context, entry: HistoryEntry): Int? = runCatching {
    when {
        entry.hidden -> R.string.history_tag_hidden
        KeptDownloads.isKept(context, Uri.parse(entry.fileUri)) -> null
        SdCards.cardOf(entry.fileUri, context) != null -> R.string.save_location_tag_card
        else -> R.string.save_location_tag_internal
    }
}.getOrNull()

/** A short fact at the end of a row, in the same pill the save location rows use. */
@Composable
private fun RowTag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = 96.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}
