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

package com.hazel.android.ui.screens.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.hazel.android.R
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.ui.theme.accentInk
import com.hazel.android.ui.theme.accentTint
import kotlinx.coroutines.delay

internal enum class StudioTool { ADD, SPLIT, SPLIT_LEFT, SPLIT_RIGHT, DELETE, MUTE }

/** The tools as one floating pill. The one last tapped widens to show its name for a moment. */
@Composable
internal fun StudioBar(
    enabled: (StudioTool) -> Boolean,
    muted: Boolean,
    /** Says a tool's name elsewhere, where the bar has no room to widen for it. */
    onName: (Int) -> Unit,
    onTool: (StudioTool) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf<StudioTool?>(null) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) {
        delay(LABEL_MS)
        open = null
    }
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val room = min(maxWidth, WIDEST) - INSET * 2
        Row(
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .width(room + INSET * 2)
                .height(64.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHighest.compositeOver(scheme.surfaceContainer))
                .padding(horizontal = INSET)
        ) {
            StudioTool.entries.forEach { tool ->
                val name = nameOf(tool, muted)
                val label = stringResource(name)
                val wide = with(LocalDensity.current) { measurer.measure(label, style, maxLines = 1).size.width.toDp() } + LABEL_EXTRA
                val fits = wide + TOUCH * (StudioTool.entries.size - 1) <= room
                BarTool(
                    icon = when (tool) {
                        StudioTool.ADD -> Icons.Filled.Add
                        StudioTool.SPLIT -> StudioIcons.Split
                        StudioTool.SPLIT_LEFT -> StudioIcons.SplitLeft
                        StudioTool.SPLIT_RIGHT -> StudioIcons.SplitRight
                        StudioTool.DELETE -> Icons.Filled.Delete
                        StudioTool.MUTE -> if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
                    },
                    label = label,
                    style = style,
                    open = open == tool,
                    named = open == tool && fits,
                    lit = tool == StudioTool.MUTE && muted,
                    enabled = enabled(tool),
                    onClick = {
                        open = tool
                        taps++
                        if (!fits) onName(name)
                        onTool(tool)
                    }
                )
            }
        }
    }
}

private fun nameOf(tool: StudioTool, muted: Boolean): Int = when (tool) {
    StudioTool.ADD -> R.string.studio_tool_add
    StudioTool.SPLIT -> R.string.studio_tool_split
    StudioTool.SPLIT_LEFT -> R.string.studio_tool_split_left
    StudioTool.SPLIT_RIGHT -> R.string.studio_tool_split_right
    StudioTool.DELETE -> R.string.studio_tool_delete
    StudioTool.MUTE -> if (muted) R.string.studio_tool_muted else R.string.studio_tool_mute
}

@Composable
private fun BarTool(
    icon: ImageVector,
    label: String,
    style: TextStyle,
    open: Boolean,
    named: Boolean,
    lit: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val moving = rememberAnimationsOn()
    val tone by animateColorAsState(
        if (open || lit) accentInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.75f else 0.28f),
        label = "tool"
    )
    val ground by animateColorAsState(if (open) accentTint() else Color.Transparent, label = "toolGround")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(50.dp)
            .clip(CircleShape)
            .background(ground)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .then(if (moving) Modifier.animateContentSize(spring(dampingRatio = 0.85f, stiffness = 700f)) else Modifier)
            .padding(horizontal = 13.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(22.dp))
        if (named) {
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = style,
                color = tone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
    }
}

private const val LABEL_MS = 1500L
private val INSET = 4.dp
private val TOUCH = 48.dp
private val WIDEST = 560.dp
/** A tool's icon, its padding and the gap before its name. */
private val LABEL_EXTRA = 54.dp

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
