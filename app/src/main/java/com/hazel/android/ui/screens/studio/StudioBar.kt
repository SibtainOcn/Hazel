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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    Row(
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(64.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest.compositeOver(scheme.surfaceContainer))
            .padding(horizontal = 6.dp)
    ) {
        StudioTool.entries.forEach { tool ->
            BarTool(
                icon = when (tool) {
                    StudioTool.ADD -> Icons.Filled.Add
                    StudioTool.SPLIT -> StudioIcons.Split
                    StudioTool.SPLIT_LEFT -> StudioIcons.SplitLeft
                    StudioTool.SPLIT_RIGHT -> StudioIcons.SplitRight
                    StudioTool.DELETE -> Icons.Filled.Delete
                    StudioTool.MUTE -> if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
                },
                label = stringResource(
                    when (tool) {
                        StudioTool.ADD -> R.string.studio_tool_add
                        StudioTool.SPLIT -> R.string.studio_tool_split
                        StudioTool.SPLIT_LEFT -> R.string.studio_tool_split_left
                        StudioTool.SPLIT_RIGHT -> R.string.studio_tool_split_right
                        StudioTool.DELETE -> R.string.studio_tool_delete
                        StudioTool.MUTE -> if (muted) R.string.studio_tool_muted else R.string.studio_tool_mute
                    }
                ),
                open = open == tool,
                crowded = open != null,
                lit = tool == StudioTool.MUTE && muted,
                enabled = enabled(tool),
                onClick = {
                    open = tool
                    taps++
                    onTool(tool)
                },
                // Only the named tool gives way, so a long name never pushes the others out.
                modifier = if (open == tool) Modifier.weight(1f, fill = false) else Modifier
            )
        }
    }
}

@Composable
private fun BarTool(
    icon: ImageVector,
    label: String,
    open: Boolean,
    crowded: Boolean,
    lit: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moving = rememberAnimationsOn()
    val tone by animateColorAsState(
        if (open || lit) accentInk() else MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.75f else 0.28f),
        label = "tool"
    )
    val ground by animateColorAsState(if (open) accentTint() else Color.Transparent, label = "toolGround")
    val side by animateDpAsState(if (open) 12.dp else if (crowded) 7.dp else 11.dp, if (moving) spring(stiffness = 700f) else snap(), label = "toolSide")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(50.dp)
            .clip(CircleShape)
            .background(ground)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .then(if (moving) Modifier.animateContentSize(spring(dampingRatio = 0.85f, stiffness = 700f)) else Modifier)
            .padding(horizontal = side)
    ) {
        Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(22.dp))
        if (open) {
            Spacer(Modifier.width(6.dp))
            BasicText(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = tone),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
    }
}

private const val LABEL_MS = 1500L

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
