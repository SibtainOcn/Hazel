/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 */
package com.hazel.android.ui.screens.studio

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.components.rememberAnimationsOn

/** Where a panel opens: over everything under the preview, which keeps its size and place. All in pixels. */
internal class StudioRoom(private val ime: WindowInsets, private val imeTarget: WindowInsets) {
    /** The height under the preview. */
    var under by mutableIntStateOf(0)
    /** How much of the preview's foot the open panel takes. */
    var covered by mutableIntStateOf(0)
    /** What of the window is below the editor, as the navigation bar is. */
    private var below by mutableIntStateOf(0)

    /** How far the keyboard reaches into the editor now, and where it is going. */
    fun keyboard(density: Density): Int = (ime.getBottom(density) - below).coerceAtLeast(0)
    fun keyboardTarget(density: Density): Int = (imeTarget.getBottom(density) - below).coerceAtLeast(0)

    /** For what holds the whole editor. */
    fun whole(modifier: Modifier): Modifier = modifier.onGloballyPositioned { at ->
        val root = at.findRootCoordinates()
        below = (root.size.height - root.localPositionOf(at).y.toInt() - at.size.height).coerceAtLeast(0)
    }

    /** For the preview, at the top of a page this [tall]. */
    fun preview(tall: Int, modifier: Modifier): Modifier = modifier.onSizeChanged { under = (tall - it.height).coerceAtLeast(0) }

    /** The preview down to where the panel begins. */
    val window = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            RoundedCornerShape(22.dp).createOutline(Size(size.width, (size.height - covered).coerceAtLeast(1f)), layoutDirection, density)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberStudioRoom(): StudioRoom {
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    return remember(ime, target) { StudioRoom(ime, target) }
}

/** Leaves it to the editor to make room for the keyboard. Android would else push the whole window up. */
@Composable
internal fun KeepWindowStill() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val before = window.attributes.softInputMode
        @Suppress("DEPRECATION")
        window.setSoftInputMode(before and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv() or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { window.setSoftInputMode(before) }
    }
}

/** Laid out all the same while a panel is over it, so nothing around it moves; only out of sight and reach. */
@Composable
internal fun Under(away: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val moving = rememberAnimationsOn()
    val shown = animateFloatAsState(if (away) 0f else 1f, if (moving) tween(180) else snap(), label = "under")
    Box(
        modifier
            .graphicsLayer { alpha = shown.value }
            .focusProperties { canFocus = !away }
            .then(if (away) Modifier.clearAndSetSemantics { } else Modifier),
        propagateMinConstraints = true
    ) { content() }
}

/** Exactly as tall as the room under the preview. */
internal fun Modifier.inRoom(room: StudioRoom): Modifier = layout { measurable, limits ->
    val placeable = measurable.measure(Constraints.fixed(limits.maxWidth, room.under.coerceAtMost(limits.maxHeight)))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Keeps touches from what is underneath. */
internal fun Modifier.blocking(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
