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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.studio.BackKind
import com.hazel.android.studio.StudioBack
import com.hazel.android.studio.StudioPictures
import com.hazel.android.studio.StudioSource
import com.hazel.android.studio.StudioState
import com.hazel.android.studio.StudioViewModel
import com.hazel.android.ui.components.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val KINDS = listOf(
    Triple(BackKind.COLOR, R.string.studio_ink, Icons.Filled.Palette),
    Triple(BackKind.IMAGE, R.string.studio_add_picture, Icons.Filled.Image),
    Triple(BackKind.BLUR, R.string.studio_back_blur, Icons.Filled.BlurOn)
)

/** What is seen where the clips leave space. [onPick] asks for a picture. */
@Composable
internal fun StudioBackPanel(vm: StudioViewModel, state: StudioState, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val back = state.shown.back
    val image = state.sources[back.image]
    Panel(
        vm, stringResource(R.string.subtitles_background), stringResource(R.string.studio_whole_video), modifier,
        onReset = { vm.back { StudioBack() } }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            KINDS.forEachIndexed { i, (kind, label, icon) ->
                val chosen = back.kind == kind
                Half(stringResource(label), icon, chosen, first = i == 0, last = i == KINDS.lastIndex) { interaction ->
                    Modifier.selectable(selected = chosen, interactionSource = interaction, indication = ripple(), role = Role.RadioButton) {
                        if (kind == BackKind.IMAGE && image == null) return@selectable onPick()
                        if (!chosen) haptics.pick()
                        vm.back { it.copy(kind = kind) }
                    }
                }
            }
        }
        when (back.kind) {
            BackKind.COLOR -> Colors(back.color, colors = GROUNDS) { color -> if (color != null) vm.back { it.copy(color = color) } }
            BackKind.IMAGE -> if (image != null) Chosen(image, onPick)
            BackKind.BLUR -> Amount(stringResource(R.string.studio_back_strength), back.blur, 0..100, rest = StudioBack.BLUR) { v -> vm.back { it.copy(blur = v) } }
        }
        if (!state.roomy) Text(
            stringResource(R.string.studio_back_full), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 20.dp)
        )
    }
}

/** The picture in use. A tap asks for another. */
@Composable
private fun Chosen(source: StudioSource, onPick: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    var small by remember(source.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(source.uri) { small = withContext(Dispatchers.IO) { StudioPictures.load(context, source.uri, SMALL) }?.asImageBitmap() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.onSurface.copy(alpha = 0.08f))
            .clickable(interaction, ripple(), role = Role.Button, onClick = onPick)
            .padding(10.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(scheme.onSurface.copy(alpha = 0.1f))) {
            small?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
        }
        Text(source.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(StudioIcons.Replace, contentDescription = stringResource(R.string.studio_tool_replace), modifier = Modifier.padding(end = 6.dp).size(22.dp))
    }
}

/** Black as the file has it, then the colours of words. */
private val GROUNDS = listOf(StudioBack.BLACK) + COLORS.filter { it != 0xFF111111.toInt() }
private const val SMALL = 192

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
