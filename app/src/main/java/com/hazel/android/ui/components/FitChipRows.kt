package com.hazel.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.theme.sheetButtonColor

data class FitChip(val key: String, val label: String, val selected: Boolean)

/**
 * Chips that can be picked, in connected rows of equal widths: three to a row while every
 * label fits, two when one needs half the row, and one alone when it needs more, cut short
 * only past a full row.
 */
@Composable
fun FitChipRows(
    chips: List<FitChip>,
    onToggle: (FitChip) -> Unit,
    modifier: Modifier = Modifier,
    selectedFill: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedInk: Color = MaterialTheme.colorScheme.primary
) {
    if (chips.isEmpty()) return
    val density = LocalDensity.current
    val base = MaterialTheme.typography.labelLarge
    val style = base.copy(
        fontSize = base.fontSize * (minOf(density.fontScale, MAX_FONT_SCALE) / density.fontScale),
        fontWeight = FontWeight.SemiBold
    )
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val total = constraints.maxWidth
        val labels = chips.map { it.label }
        val rows = remember(labels, total, style, density) {
            val gap = with(density) { Gap.roundToPx() }
            val extra = with(density) { (ChipPadding * 2 + TickSize + TickGap).roundToPx() }
            val widths = labels.map { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width + extra }
            packRows(widths, total, gap)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Gap), modifier = Modifier.fillMaxWidth()) {
                    row.forEachIndexed { place, index ->
                        val chip = chips[index]
                        val start = if (place == 0) OuterCorner else InnerCorner
                        val end = if (place == row.lastIndex) OuterCorner else InnerCorner
                        Surface(
                            checked = chip.selected,
                            onCheckedChange = { onToggle(chip) },
                            shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                            color = if (chip.selected) selectedFill else sheetButtonColor,
                            contentColor = if (chip.selected) selectedInk else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = ChipPadding)
                            ) {
                                if (chip.selected) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.padding(end = TickGap).size(TickSize)
                                    )
                                }
                                Text(chip.label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Indexes of [widths] in rows across [total], in order; a row holds as many as its widest allows. */
internal fun packRows(widths: List<Int>, total: Int, gap: Int): List<List<Int>> {
    fun fits(width: Int) = when {
        width <= (total - gap * 2) / 3 -> 3
        width <= (total - gap) / 2 -> 2
        else -> 1
    }
    val rows = mutableListOf<MutableList<Int>>()
    var room = 0
    widths.forEachIndexed { index, width ->
        val fit = fits(width)
        val last = rows.lastOrNull()
        if (last != null && last.size < minOf(room, fit)) {
            last += index
            room = minOf(room, fit)
        } else {
            rows += mutableListOf(index)
            room = fit
        }
    }
    return rows
}

private const val MAX_FONT_SCALE = 1.2f
private val Gap = 4.dp
private val ChipPadding = 10.dp
private val TickSize = 16.dp
private val TickGap = 4.dp
private val OuterCorner = 24.dp
private val InnerCorner = 8.dp
