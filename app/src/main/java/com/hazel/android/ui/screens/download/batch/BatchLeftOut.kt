package com.hazel.android.ui.screens.download.batch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hazel.android.R
import com.hazel.android.data.HistoryEntry
import com.hazel.android.download.MediaInfo
import com.hazel.android.download.formatFileSize
import com.hazel.android.ui.components.keepFlingInSheet
import com.hazel.android.ui.screens.history.SplitButton
import com.hazel.android.ui.screens.history.rowShape
import com.hazel.android.ui.screens.history.splitShape
import com.hazel.android.ui.theme.sheetButtonColor
import com.hazel.android.ui.theme.sheetRaisedColor

/** The lines over the list saying what Download all leaves out, as one joined group. */
@Composable
internal fun LeftOutLines(
    leftOut: Int,
    inQueue: Int,
    otherKind: Int,
    otherIsVideo: Boolean,
    onShow: () -> Unit,
    onOpenQueue: (() -> Unit)?,
    onLeaveOutOther: () -> Unit
) {
    val count = listOf(leftOut, inQueue, otherKind).count { it > 0 }
    if (count == 0) return
    var index = 0
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (leftOut > 0) {
            LeftOutLine(
                icon = Icons.Filled.CheckCircle,
                text = pluralStringResource(R.plurals.batch_left_out, leftOut, leftOut),
                shape = rowShape(index++, count),
                action = stringResource(R.string.batch_left_out_show),
                onClick = onShow
            )
        }
        if (otherKind > 0) {
            LeftOutLine(
                icon = if (otherIsVideo) Icons.Filled.Videocam else Icons.Filled.MusicNote,
                text = pluralStringResource(
                    if (otherIsVideo) R.plurals.batch_saved_as_video else R.plurals.batch_saved_as_audio,
                    otherKind, otherKind
                ),
                shape = rowShape(index++, count),
                action = stringResource(R.string.batch_leave_out),
                onClick = onLeaveOutOther
            )
        }
        if (inQueue > 0) {
            LeftOutLine(
                icon = Icons.Filled.Schedule,
                text = pluralStringResource(R.plurals.batch_in_queue, inQueue, inQueue),
                shape = rowShape(index, count),
                action = onOpenQueue?.let { stringResource(R.string.batch_open_queue) },
                onClick = onOpenQueue
            )
        }
    }
}

@Composable
private fun LeftOutLine(
    icon: ImageVector,
    text: String,
    shape: androidx.compose.ui.graphics.Shape,
    action: String? = null,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (action != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    action,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = sheetRaisedColor, modifier = Modifier.fillMaxWidth(), content = content)
    } else {
        Surface(shape = shape, color = sheetRaisedColor, modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/** Shown in place of the list when every link is already downloaded as the set's kind. */
@Composable
internal fun AllDownloadedCard(count: Int, onShow: () -> Unit, onDownloadAgain: () -> Unit) {
    Surface(shape = rowShape(0, 1), color = sheetRaisedColor, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    pluralStringResource(R.plurals.batch_all_downloaded, count, count),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SplitButton(
                    R.string.batch_left_out_show, splitShape(start = true), sheetButtonColor,
                    MaterialTheme.colorScheme.onSurface, Modifier.weight(1f), onShow
                )
                SplitButton(
                    R.string.already_downloaded_download_again, splitShape(start = false), MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary, Modifier.weight(1f), onDownloadAgain
                )
            }
        }
    }
}

/** The links Download all leaves out, each with the copy already on the device; any can be added back. */
@Composable
internal fun LeftOutSheet(
    leftOut: List<MediaInfo>,
    copies: Map<String, List<HistoryEntry>>,
    isVideo: (MediaInfo) -> Boolean,
    onAddBack: (MediaInfo) -> Unit,
    onAddAllBack: () -> Unit,
    onDismiss: () -> Unit
) {
    ChoiceSheet(
        title = "${stringResource(R.string.already_downloaded_title)} · ${leftOut.size}",
        subtitle = stringResource(R.string.batch_left_out_subtitle),
        onDismiss = onDismiss
    ) { close ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = minOf(LEFT_OUT_LIST_MAX, (LocalConfiguration.current.screenHeightDp * 0.5f).dp))
                .keepFlingInSheet(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(leftOut, key = { _, info -> info.url }) { index, info ->
                val copy = copies[info.url]?.let { list -> list.firstOrNull { it.isVideo == isVideo(info) } ?: list.firstOrNull() }
                LeftOutRow(info, copy, rowShape(index, leftOut.size)) { onAddBack(info) }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SplitButton(
                R.string.batch_add_all_back, splitShape(start = true), sheetButtonColor,
                MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)
            ) { close(onAddAllBack) }
            SplitButton(
                R.string.batch_menu_done, splitShape(start = false), MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.onPrimary, Modifier.weight(1f)
            ) { close(onDismiss) }
        }
    }
}

@Composable
private fun LeftOutRow(info: MediaInfo, copy: HistoryEntry?, shape: androidx.compose.ui.graphics.Shape, onAddBack: () -> Unit) {
    Surface(shape = shape, color = sheetRaisedColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(sheetButtonColor)
            ) {
                val thumbnail = info.thumbnail ?: copy?.thumbnail
                if (thumbnail != null) {
                    AsyncImage(model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    info.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (copy != null) {
                    Text(
                        listOfNotNull(
                            stringResource(if (copy.isVideo) R.string.already_downloaded_video else R.string.already_downloaded_audio),
                            copy.sizeBytes.takeIf { it > 0 }?.let(::formatFileSize)
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onAddBack,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Text(stringResource(R.string.batch_add_back), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

private val LEFT_OUT_LIST_MAX = 420.dp
