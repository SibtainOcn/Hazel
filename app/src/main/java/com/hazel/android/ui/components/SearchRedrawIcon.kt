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
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

/** How long the tick and the redraw after it take together, in ms. */
private const val SEARCH_REDRAW_MS = 1200

/** Where the tick has faded and the search icon starts, as a share of [SEARCH_REDRAW_MS]. */
private const val ICON_FROM = 0.5f

/**
 * The progress of [SearchRedrawIcon], run once each time a read ends with results. A read that
 * failed or was cancelled leaves the icon whole.
 */
@Composable
internal fun rememberSearchRedraw(reading: Boolean, hasResults: Boolean): Animatable<Float, AnimationVector1D> {
    val wasReading = remember { booleanArrayOf(false) }
    // Starts at 0 in the very frame the results land, so the whole icon never flashes first.
    val redraw = remember(reading) { Animatable(if (wasReading[0] && !reading && hasResults) 0f else 1f) }
    SideEffect { wasReading[0] = reading }
    LaunchedEffect(redraw) {
        if (redraw.value < 1f) redraw.animateTo(1f, tween(SEARCH_REDRAW_MS, easing = LinearEasing))
    }
    return redraw
}

/** The scale of the mark behind the icon: it springs for each link [landed] and as [redraw] starts. */
@Composable
internal fun rememberLandingPop(redraw: Animatable<Float, AnimationVector1D>, landed: Int = 0): Animatable<Float, AnimationVector1D> {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(landed, redraw) {
        if (landed == 0 && redraw.value >= 1f) return@LaunchedEffect
        pop.snapTo(1f)
        pop.animateTo(1.18f, spring(stiffness = Spring.StiffnessHigh))
        pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
    }
    return pop
}

/**
 * The search icon, `ic_search` drawn stroke by stroke: a tick, then the ring, the handle and
 * the shine. [progress] runs from 0 to 1, where 1 is the resting icon; it is read only while
 * drawing.
 */
@Composable
internal fun SearchRedrawIcon(progress: () -> Float, color: Color, modifier: Modifier = Modifier) {
    val tick = remember { Path() }
    Canvas(modifier) {
        val p = progress()
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            if (p < ICON_FROM) {
                tick(tick, part(p, 0f, 0.2f), color, alpha = 1f - part(p, 0.42f, ICON_FROM))
            } else {
                ring(part(p, ICON_FROM, 0.8f), color)
                val handle = part(p, 0.76f, 0.9f)
                if (handle > 0f) {
                    val from = Offset(16.6588f, 16.6549f)
                    drawLine(color, from, lerp(from, Offset(21f, 21f), handle), 2f, StrokeCap.Round)
                }
                val shine = part(p, 0.86f, 1f)
                if (shine > 0f) drawArc(color, -90f, 90f * shine, false, Offset(6f, 6f), Size(10f, 10f), style = STROKE)
            }
        }
    }
}

private val STROKE = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** The eased share of [from]..[to] that [p] has covered. */
private fun part(p: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((p - from) / (to - from)).coerceIn(0f, 1f))

/** The ring, from where the handle meets it and round clockwise. */
private fun DrawScope.ring(drawn: Float, color: Color) {
    if (drawn > 0f) drawArc(color, 45f, 360f * drawn, false, Offset(3f, 3f), Size(16f, 16f), style = STROKE)
}

private fun DrawScope.tick(path: Path, drawn: Float, color: Color, alpha: Float) {
    if (drawn <= 0f || alpha <= 0f) return
    val start = Offset(5.5f, 12.5f)
    val corner = Offset(10f, 17f)
    val end = Offset(18.5f, 8f)
    val first = (corner - start).getDistance()
    val length = drawn * (first + (end - corner).getDistance())
    path.rewind()
    path.moveTo(start.x, start.y)
    val down = lerp(start, corner, (length / first).coerceAtMost(1f))
    path.lineTo(down.x, down.y)
    if (length > first) {
        val up = lerp(corner, end, (length - first) / (end - corner).getDistance())
        path.lineTo(up.x, up.y)
    }
    drawPath(path, color, alpha, STROKE)
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
