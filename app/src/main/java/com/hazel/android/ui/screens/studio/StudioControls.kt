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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.components.pressCorner
import com.hazel.android.ui.components.pressScale
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.ui.theme.sheetButtonColor
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** Gives way under a finger: squeezed to [scale] and cut to [shape] at the [corner] of that moment. */
@Composable
internal fun Modifier.springy(
    interaction: InteractionSource, corner: State<Dp>, scale: Float = 0.94f, shape: (Dp) -> Shape = { RoundedCornerShape(it) }
): Modifier = pressScale(interaction, scale).graphicsLayer {
    this.shape = shape(corner.value)
    clip = true
}

/** Comes up a little as it opens. */
@Composable
internal fun Modifier.rising(): Modifier {
    val moving = rememberAnimationsOn()
    val shown = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(260)) }
    return graphicsLayer {
        translationY = (1f - shown.value) * 40.dp.toPx()
        alpha = shown.value
    }
}

@Composable
internal fun StudioRoundButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .springy(interaction, pressCorner(interaction, resting = 24.dp, pressed = 15.dp), scale = 0.9f)
            .background(sheetButtonColor)
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
    ) { Icon(icon, contentDescription = label, tint = ink.copy(alpha = if (enabled) 1f else 0.38f), modifier = Modifier.size(20.dp)) }
}

@Composable
internal fun StudioChip(label: String, chosen: Boolean, modifier: Modifier = Modifier, family: FontFamily? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val ground by animateColorAsState(if (chosen) scheme.primary else scheme.onSurface.copy(alpha = 0.1f), label = "chip")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .springy(interaction, pressCorner(interaction, resting = if (chosen) 16.dp else 12.dp, pressed = 8.dp))
            .background(ground)
            .selectable(selected = chosen, interactionSource = interaction, indication = ripple(), role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 16.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.let { if (family == null) it else it.copy(fontFamily = family) }, color = if (chosen) scheme.onPrimary else scheme.onSurface, maxLines = 1, softWrap = false)
    }
}

/**
 * Choices on one line that scrolls sideways when they do not fit, out to the panel's edges. The chosen
 * one is kept in sight. Each choice puts the modifier it is given on itself.
 */
@Composable
internal fun <T> StudioChoices(choices: List<T>, chosen: (T) -> Boolean, choice: @Composable RowScope.(T, Modifier) -> Unit) {
    val scroll = rememberScrollState()
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val places = remember { mutableStateMapOf<Int, Rect>() }
    val current = choices.indexOfFirst(chosen)
    val moving = rememberAnimationsOn()
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(current) {
        if (current < 0) return@LaunchedEffect
        val at = snapshotFlow { places[current]?.takeIf { scroll.viewportSize > 0 } }.filterNotNull().first()
        val whole = scroll.viewportSize + scroll.maxValue
        val middle = if (mirrored) whole - at.center.x else at.center.x
        val to = (middle - scroll.viewportSize / 2f).roundToInt()
        if (opened && moving) scroll.animateScrollTo(to) else scroll.scrollTo(to)
        opened = true
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp)
    ) {
        choices.forEachIndexed { i, it -> choice(it, Modifier.onPlaced { c -> places[i] = c.boundsInParent() }) }
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
