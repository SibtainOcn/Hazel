package com.hazel.android.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.ui.screens.gallery.PageDots
import com.hazel.android.ui.theme.tonalFill

/** The downloads carrying one tag, or carrying none when [tag] is null. */
internal class HistoryGroup(val tag: String?, val entries: List<HistoryEntry>)

/** [entries] by tag, most used tag first, in the list's own order inside each; untagged ones last. */
internal fun groupsOf(entries: List<HistoryEntry>): List<HistoryGroup> {
    val byTag = HashMap<String, MutableList<HistoryEntry>>()
    val untagged = ArrayList<HistoryEntry>()
    for (entry in entries) {
        if (entry.tags.isEmpty()) untagged += entry
        else entry.tags.forEach { byTag.getOrPut(it.lowercase()) { ArrayList() } += entry }
    }
    val groups = DownloadHistoryRepository.tagCounts(entries).mapNotNull { (tag, _) ->
        byTag[tag.lowercase()]?.let { HistoryGroup(tag, it) }
    }
    return if (untagged.isEmpty()) groups else groups + HistoryGroup(null, untagged)
}

/**
 * One group as a card: its tag and size over its downloads in an M3 multi-browse carousel, as
 * the Gallery tab shows a post. Tapping the heading opens the whole group as a list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryGroupCard(
    group: HistoryGroup,
    present: (HistoryEntry) -> Boolean,
    onOpenGroup: (() -> Unit)?,
    onOpen: (HistoryEntry) -> Unit,
    onHold: (HistoryEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val count = group.entries.size
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = tonalFill(0.35f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            val heading: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Sell, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            group.tag ?: stringResource(R.string.history_group_untagged),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            pluralStringResource(R.plurals.history_group_count, count, count),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onOpenGroup != null) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.history_group_open),
                            tint = colors.onSurfaceVariant
                        )
                    }
                }
            }
            if (onOpenGroup != null) {
                Surface(onClick = onOpenGroup, shape = RoundedCornerShape(14.dp), color = Color.Transparent) { heading() }
            } else heading()
            Spacer(modifier = Modifier.height(12.dp))

            val state = rememberCarouselState { count }
            HorizontalMultiBrowseCarousel(
                state = state,
                preferredItemWidth = 186.dp,
                itemSpacing = 8.dp,
                modifier = Modifier.fillMaxWidth().height(200.dp)
            ) { i ->
                val entry = group.entries[i]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .maskClip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceVariant)
                        .combinedClickable(onLongClick = { onHold(entry) }) { onOpen(entry) }
                ) {
                    Artwork(entry, present(entry), Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)))
                    )
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    )
                }
            }
            if (count > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${state.currentItem + 1} / $count",
                        style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PageDots(count = count, current = state.currentItem)
                }
            }
        }
    }
}
