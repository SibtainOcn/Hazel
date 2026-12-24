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

package com.hazel.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** How a download sheet moves: it lands a little past its place and settles, and leaves in one glide. */
internal object SoftSheetMotion : MotionScheme by MotionScheme.standard() {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 420f)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)
}

/** Asks the sheets under it to glide away; [onGone] is called once one has. */
@Stable
internal class SheetLeave(private val onGone: () -> Unit) {
    var leaving by mutableStateOf(false)

    /** How many sheets are open under it. */
    var sheets = 0

    fun gone() = onGone()
}

internal val LocalSheetLeave = compositionLocalOf<SheetLeave?> { null }

private class Held<T : Any> {
    var value: T? = null
    var left = false
}

/**
 * Shows [content] while [target] is set, and once it is cleared keeps it on its last value until
 * its sheet has glided out, so a sheet its host closes leaves as one that is swiped away does.
 */
@Composable
internal fun <T : Any> LeavingSheet(target: T?, content: @Composable (T) -> Unit) {
    val held = remember { Held<T>() }
    // Saved, so what is typed on an open sheet is found again after the screen is made anew.
    val rounds = rememberSaveable { intArrayOf(0) }
    var finished by remember { mutableIntStateOf(-1) }
    if (target != null) {
        if (held.left) rounds[0]++
        held.left = false
        held.value = target
    } else {
        held.left = true
    }
    val value = held.value ?: return
    val round = rounds[0]
    if (target == null && finished == round) return
    key(round) {
        val leave = remember { SheetLeave { finished = round } }
        leave.leaving = target == null
        CompositionLocalProvider(LocalSheetLeave provides leave) { content(value) }
        LaunchedEffect(target == null) {
            if (target == null && leave.sheets == 0) leave.gone()
        }
    }
}

/** [value], kept as it was while the sheet glides out, so what a download changes is not seen on it. */
@Composable
internal fun <T> heldWhileLeaving(value: T): T {
    val leaving = LocalSheetLeave.current?.leaving == true
    val held = remember { mutableListOf(value) }
    if (!leaving) held[0] = value
    return held[0]
}

/** Hides the sheet when its [LocalSheetLeave] asks. The modifier takes the touches meanwhile. */
@Composable
internal fun sheetLeaving(hide: suspend () -> Unit): Modifier {
    val leave = LocalSheetLeave.current ?: return Modifier
    DisposableEffect(leave) {
        leave.sheets++
        onDispose { leave.sheets-- }
    }
    LaunchedEffect(leave, leave.leaving) {
        if (!leave.leaving) return@LaunchedEffect
        try {
            hide()
        } catch (_: CancellationException) {
            // Another move of the sheet took over; only this effect's own end stops here.
            currentCoroutineContext().ensureActive()
        }
        leave.gone()
    }
    if (!leave.leaving) return Modifier
    return Modifier.pointerInput(leave) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** How far each row of a sheet still is below its place. */
@Stable
internal class SheetRows(count: Int, behind: Boolean) {
    val lags = List(count) { Animatable(if (behind) 16f + 13f * it else 0f) }
}

/** Rows that arrive just behind their sheet as it opens; with [play] off they stand in place. */
@Composable
internal fun rememberSheetRows(count: Int, play: Boolean = true): SheetRows {
    var played by rememberSaveable { mutableStateOf(!play) }
    val rows = remember { SheetRows(count, behind = !played) }
    LaunchedEffect(rows) {
        played = true
        rows.lags.forEachIndexed { index, lag ->
            launch { lag.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = (330f - 26f * index).coerceAtLeast(170f))) }
        }
    }
    return rows
}

internal fun Modifier.sheetRow(rows: SheetRows, index: Int): Modifier =
    graphicsLayer { translationY = rows.lags[index].value.dp.toPx() }

/** The line under a pair of tabs, stretching from one to the other as the bottom tabs' pill does. */
@Stable
internal class TabLine(private val lead: State<Float>, private val trail: State<Float>) {
    private val centres = List(2) { mutableFloatStateOf(Float.NaN) }

    fun tab(index: Int): Modifier = Modifier.onPlaced { centres[index].floatValue = it.boundsInParent().center.x }

    fun line(color: Color): Modifier = Modifier.drawBehind {
        val first = centres[0].floatValue
        val second = centres[1].floatValue
        if (first.isNaN() || second.isNaN()) return@drawBehind
        val a = lerp(first, second, lead.value)
        val b = lerp(first, second, trail.value)
        val reach = LINE_WIDTH.toPx() / 2f
        val height = LINE_HEIGHT.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(minOf(a, b) - reach, size.height - LINE_FOOT.toPx() - height),
            size = Size(abs(a - b) + reach * 2f, height),
            cornerRadius = CornerRadius(height / 2f)
        )
    }
}

@Composable
internal fun rememberTabLine(index: Int): TabLine {
    val lead = animateFloatAsState(index.toFloat(), LeadingEnd, LINE_STEP, label = "tabLineLead")
    val trail = animateFloatAsState(index.toFloat(), TrailingEnd, LINE_STEP, label = "tabLineTrail")
    return remember { TabLine(lead, trail) }
}

/** What a change of tab puts on a sheet slides in from the side the tab is on. */
@Composable
internal fun rememberTabSlide(index: Int): Modifier {
    val last = remember { intArrayOf(index) }
    val away = remember(index) { Animatable(index.compareTo(last[0]).toFloat()) }
    SideEffect { last[0] = index }
    LaunchedEffect(away) { away.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f)) }
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    return remember(away, side) {
        Modifier.graphicsLayer {
            translationX = side * away.value * SLIDE.toPx()
            alpha = 1f - abs(away.value).coerceAtMost(1f)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    }
}

private val LINE_WIDTH = 32.dp
private val LINE_HEIGHT = 3.dp
private val LINE_FOOT = 8.dp
private val SLIDE = 22.dp
private const val LINE_STEP = 0.001f

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
