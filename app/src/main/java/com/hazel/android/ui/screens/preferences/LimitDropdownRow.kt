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

package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import com.hazel.android.ui.components.DropdownMenu
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.theme.tonalFill

/**
 * A limit picked from a short list: its name and what it does, and the current choice on a
 * flat chip that opens the list. A list rather than a field to type in, because each value
 * has a shape the engine expects and a typo would only show when a download misbehaves.
 *
 * The chip sits beside the title while every word of the title and description still fits
 * whole, and moves under it when one would not, as with a long translation or a large font
 * on a narrow phone. The chip's label wraps rather than being cut where even a row's width
 * is not enough.
 */
@Composable
internal fun <T> LimitDropdownRow(
    icon: ImageVector,
    title: String,
    description: String,
    choices: List<Pair<T, String>>,
    selected: T,
    selectedLabel: String,
    onSelect: (T) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingIcon(icon)
        Spacer(modifier = Modifier.width(16.dp))
        TextBesideOrAboveChip(modifier = Modifier.weight(1f)) {
            Column {
                Text(
                    title,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto)
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall.copy(hyphens = Hyphens.Auto),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
            Box {
                Surface(
                    onClick = { menuOpen = true },
                    shape = RoundedCornerShape(20.dp),
                    color = tonalFill(0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            selectedLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    choices.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            selected = value == selected,
                            onClick = {
                                menuOpen = false
                                if (value != selected) haptics.pick()
                                onSelect(value)
                            },
                            trailingIcon = if (value == selected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.

/** The narrowest the text beside a chip may get, however short its words. */
private val MinTextBesideChip = 80.dp
private val ChipGap = 12.dp
private val ChipGapBelow = 8.dp

/**
 * Two children, text then chip. The chip is measured at its own width first; if the room
 * left still holds the text's longest word (its min intrinsic width) and [MinTextBesideChip],
 * the two sit side by side, centred on each other, with the chip at the end. Otherwise the
 * text takes the full width and the chip goes under it, at the end, so no word is broken to
 * make room for the chip.
 */
@Composable
private fun TextBesideOrAboveChip(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier, measurePolicy = TextBesideOrAboveChipPolicy)
}

/**
 * One policy for every row, created once: it reads no state, so a recomposition of the row
 * hands Compose the same policy and leaves the layout as it was. Each child is measured once,
 * and the text's longest word comes from its min intrinsic width, which reuses the text's own
 * cached measurement.
 */
private val TextBesideOrAboveChipPolicy = MeasurePolicy { measurables, constraints ->
    val (textMeasurable, chipMeasurable) = measurables
    val width = constraints.maxWidth
    val chip = chipMeasurable.measure(Constraints(maxWidth = width))
    val gap = ChipGap.roundToPx()
    val besideWidth = width - chip.width - gap
    val longestWord = textMeasurable.minIntrinsicWidth(Constraints.Infinity)

    if (besideWidth >= maxOf(longestWord, MinTextBesideChip.roundToPx())) {
        val text = textMeasurable.measure(Constraints(maxWidth = besideWidth))
        val height = maxOf(text.height, chip.height)
        layout(width, height) {
            text.placeRelative(0, (height - text.height) / 2)
            chip.placeRelative(width - chip.width, (height - chip.height) / 2)
        }
    } else {
        val text = textMeasurable.measure(Constraints(maxWidth = width))
        val below = ChipGapBelow.roundToPx()
        layout(width, text.height + below + chip.height) {
            text.placeRelative(0, 0)
            chip.placeRelative(width - chip.width, text.height + below)
        }
    }
}
