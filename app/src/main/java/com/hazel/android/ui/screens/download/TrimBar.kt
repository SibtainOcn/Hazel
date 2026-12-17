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

package com.hazel.android.ui.screens.download

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * The trim bar: the part kept between two handles, and a playhead inside it.
 *
 * One gesture decides at touch-down what the finger holds, so a tap meant for the playhead
 * never moves an edge: the strip above the bar is always the playhead; on the bar, left of the
 * start or right of the end (and a little inside each edge) is that handle, everything between
 * is the playhead. A handle follows the finger only once it has moved past the touch slop, so
 * a tap changes nothing; a tap between the edges plays from there. Letting go of a handle plays
 * from its new place, so the change can be heard at once.
 */
@Composable
internal fun TrimBar(
    range: ClosedFloatingPointRange<Float>,
    duration: Double,
    positionSeconds: Double,
    onRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onSeek: (Double) -> Unit,
    /** Where playback starts after the end handle is let go: a moment before the end. */
    endPreviewSeconds: Double,
    description: String
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val rest = MaterialTheme.colorScheme.surfaceContainerHighest
    val haptics = LocalHapticFeedback.current
    val currentRange by rememberUpdatedState(range)
    val currentChange by rememberUpdatedState(onRangeChange)
    val currentSeek by rememberUpdatedState(onSeek)
    // Where the finger holds the playhead, so it does not wait for the player to catch up.
    var scrubbing by remember { mutableStateOf<Double?>(null) }
    val gap = (duration * MIN_KEEP_FRACTION).coerceIn(MIN_KEEP_SECONDS.coerceAtMost(duration / 2), duration)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .semantics { contentDescription = description }
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                val slop = viewConfiguration.touchSlop
                val inset = TAB_WIDTH.toPx()
                val reach = REACH.toPx()
                val inner = INNER_REACH.toPx()
                val laneBottom = KNOB_LANE.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = (size.width - inset * 2).coerceAtLeast(1f)
                    fun xOf(seconds: Double) = inset + (seconds / duration).toFloat() * width
                    fun secondsAt(x: Float) = ((x - inset) / width).coerceIn(0f, 1f) * duration
                    val r = currentRange
                    val startX = xOf(r.start.toDouble())
                    val endX = xOf(r.endInclusive.toDouble())
                    val x = down.position.x
                    val onKnobLane = down.position.y < laneBottom
                    // 0 playhead, 1 start handle, 2 end handle
                    val grip = when {
                        onKnobLane -> 0
                        x <= startX + inner && x >= startX - inset - reach -> 1
                        x >= endX - inner && x <= endX + inset + reach -> 2
                        x < startX -> 1
                        x > endX -> 2
                        else -> 0
                    }
                    var start = r.start.toDouble()
                    var end = r.endInclusive.toDouble()
                    var moved = 0f
                    var dragging = false
                    var atLimit = false
                    if (grip == 0) scrubbing = secondsAt(x).coerceIn(start, end)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dx = change.positionChange().x
                        moved += abs(dx)
                        if (!dragging && moved > slop) {
                            dragging = true
                            if (grip != 0) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        }
                        if (dragging) {
                            val at = secondsAt(change.position.x)
                            when (grip) {
                                0 -> scrubbing = at.coerceIn(start, end)
                                1 -> {
                                    val next = at.coerceIn(0.0, end - gap)
                                    val limit = next == 0.0 || next == end - gap
                                    if (limit && !atLimit) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    atLimit = limit
                                    start = next
                                    currentChange(start.toFloat()..end.toFloat())
                                }
                                2 -> {
                                    val next = at.coerceIn(start + gap, duration)
                                    val limit = next == duration || next == start + gap
                                    if (limit && !atLimit) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    atLimit = limit
                                    end = next
                                    currentChange(start.toFloat()..end.toFloat())
                                }
                            }
                            change.consume()
                        }
                    }
                    when (grip) {
                        0 -> scrubbing?.let(currentSeek)
                        1 -> if (dragging) currentSeek(start)
                        2 -> if (dragging) currentSeek(maxOf(start, end - endPreviewSeconds))
                    }
                    scrubbing = null
                }
            }
    ) {
        val inset = TAB_WIDTH.toPx()
        val width = (size.width - inset * 2).coerceAtLeast(1f)
        fun xOf(seconds: Double) = inset + (if (duration > 0) (seconds / duration).toFloat() else 0f) * width
        val top = KNOB_LANE.toPx()
        val barHeight = size.height - top
        val radius = CornerRadius(TRACK_RADIUS.toPx())
        val startX = xOf(range.start.toDouble())
        val endX = xOf(range.endInclusive.toDouble())

        // The whole file, faint; the part kept, in the accent between solid rails.
        drawRoundRect(rest, Offset(inset, top), Size(width, barHeight), radius)
        drawRect(rest, Offset(startX, top), Size(endX - startX, barHeight))
        drawRect(accent.copy(alpha = 0.28f), Offset(startX, top), Size(endX - startX, barHeight))
        val rail = 2.dp.toPx()
        drawRect(accent, Offset(startX, top), Size(endX - startX, rail))
        drawRect(accent, Offset(startX, top + barHeight - rail), Size(endX - startX, rail))

        // Handles sit just outside the part kept, rounded only on their outer side so the
        // rails join them flush, each with a grip line.
        val grip = 3.dp.toPx()
        val gripHeight = barHeight * 0.4f
        val outer = CornerRadius(8.dp.toPx())
        for (left in listOf(startX - inset, endX)) {
            val isStart = left < startX
            val shape = RoundRect(
                left, top, left + inset, top + barHeight,
                topLeftCornerRadius = if (isStart) outer else CornerRadius.Zero,
                bottomLeftCornerRadius = if (isStart) outer else CornerRadius.Zero,
                topRightCornerRadius = if (isStart) CornerRadius.Zero else outer,
                bottomRightCornerRadius = if (isStart) CornerRadius.Zero else outer
            )
            drawPath(Path().apply { addRoundRect(shape) }, accent)
            drawRoundRect(
                ink.copy(alpha = 0.55f),
                Offset(left + inset / 2 - grip / 2, top + (barHeight - gripHeight) / 2),
                Size(grip, gripHeight),
                CornerRadius(grip / 2)
            )
        }

        // The playhead: a line through the bar and a knob above it.
        val shown = (scrubbing ?: positionSeconds).coerceIn(range.start.toDouble(), range.endInclusive.toDouble())
        val px = xOf(shown)
        val line = 2.dp.toPx()
        drawRect(ink, Offset(px - line / 2, top - 2.dp.toPx()), Size(line, barHeight + 2.dp.toPx()))
        val knob = KNOB.toPx()
        drawRoundRect(ink, Offset(px - knob / 2, top - knob - 2.dp.toPx()), Size(knob, knob + 2.dp.toPx()), CornerRadius(knob / 2))
    }
}

private val BAR_HEIGHT = 64.dp
private val KNOB_LANE = 20.dp
private val KNOB = 12.dp
private val TAB_WIDTH = 16.dp
private val REACH = 14.dp
private val INNER_REACH = 10.dp
private val TRACK_RADIUS = 10.dp
private const val MIN_KEEP_SECONDS = 0.5
private const val MIN_KEEP_FRACTION = 0.0
