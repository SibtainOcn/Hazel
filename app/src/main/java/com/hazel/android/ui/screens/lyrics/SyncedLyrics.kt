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

package com.hazel.android.ui.screens.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazel.android.lyrics.LrcText
import com.hazel.android.lyrics.LyricLine
import com.hazel.android.lyrics.LyricWords
import com.hazel.android.lyrics.WordSpan
import com.hazel.android.ui.components.rememberAnimationsOn

/**
 * A file's lyrics beside its playback: synced lines follow [positionMs] with the one playing lit
 * and kept in view, a tap on a line seeks there; plain lyrics scroll as text. [precisePositionMs]
 * is read every frame while words fill, so it should ask the player itself.
 */
@Composable
internal fun SyncedLyrics(
    lines: List<LyricLine>,
    plain: String,
    positionMs: () -> Long,
    playing: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    precisePositionMs: () -> Long = positionMs
) {
    if (lines.isEmpty()) {
        Text(
            plain,
            style = lyricStyle().copy(fontWeight = FontWeight.Normal),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp)
        )
        return
    }
    val current by remember(lines) {
        derivedStateOf { runCatching { LrcText.lineAt(lines, positionMs()) }.getOrDefault(-1) }
    }
    SyncedLyricsList(
        lines = lines,
        current = current,
        playing = playing,
        positionMs = positionMs,
        precisePositionMs = precisePositionMs,
        onLine = { onSeek(it.timeMs.coerceAtLeast(0L)) },
        textAlign = TextAlign.Center,
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = modifier
    )
}

/**
 * Synced lines with the one playing lit and kept in view. Where a line carries word timing its
 * words fill in turn, smoothly unless animations are off. Times are lyric time: the caller takes
 * any timing offset off [positionMs] and [precisePositionMs].
 */
@Composable
internal fun SyncedLyricsList(
    lines: List<LyricLine>,
    current: Int,
    playing: Boolean,
    positionMs: () -> Long,
    precisePositionMs: () -> Long,
    onLine: (LyricLine) -> Unit,
    textAlign: TextAlign,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState()
) {
    val scheme = MaterialTheme.colorScheme
    val smooth = rememberAnimationsOn()
    val spans = remember(lines) { lines.mapIndexed { i, line -> LyricWords.spans(line, lines.getOrNull(i + 1)?.timeMs) } }
    val filling = playing && smooth && spans.getOrNull(current)?.isNotEmpty() == true
    val clock = rememberLyricClock(filling, precisePositionMs, positionMs)
    LaunchedEffect(current, playing) {
        if (playing && current >= 0 && !state.isScrollInProgress) {
            state.animateScrollToItem((current - LINES_ABOVE).coerceAtLeast(0))
        }
    }
    // One text size for every line: the line playing grows by scale, not by a new size, so the
    // list never lays out again as it moves on, and lines brighten as they near it.
    val style = lyricStyle()
    LazyColumn(state = state, modifier = modifier.fillMaxWidth(), contentPadding = contentPadding) {
        itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
            val active = i == current
            val words = if (active) spans[i] else emptyList()
            val distance = if (current < 0) LINE_FADES.size else kotlin.math.abs(i - current)
            val scale = animateFloatAsState(
                if (active) ACTIVE_SCALE else 1f,
                if (smooth) spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow) else snap(),
                label = "lyricScale"
            )
            val fade = animateFloatAsState(
                LINE_FADES.getOrElse(distance) { LINE_FADES.last() },
                if (smooth) spring(stiffness = Spring.StiffnessLow) else snap(),
                label = "lyricFade"
            )
            val origin = if (textAlign == TextAlign.Center) TransformOrigin.Center else TransformOrigin(0f, 0.5f)
            LyricLineText(
                text = line.text.ifBlank { "♪" },
                spans = words,
                clock = clock,
                smooth = smooth,
                style = style,
                litColor = scheme.primary,
                restColor = if (active && words.isNotEmpty()) scheme.onSurface.copy(alpha = UNSUNG_ALPHA) else scheme.onSurface,
                lineLit = active && words.isEmpty(),
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onLine(line) }
                    // Room for the line playing to grow without reaching past the edge.
                    .padding(
                        start = if (textAlign == TextAlign.Center) 14.dp else 8.dp,
                        end = if (textAlign == TextAlign.Center) 14.dp else 20.dp,
                        top = 7.dp,
                        bottom = 7.dp
                    )
                    .graphicsLayer {
                        transformOrigin = origin
                        scaleX = scale.value
                        scaleY = scale.value
                        alpha = fade.value
                    }
            )
        }
    }
}

/**
 * One line of lyrics. With [spans] its words fill with [litColor] as [clock] passes them, over
 * the line in [restColor]; the fill is read while drawing, so a frame redraws the line without
 * composing it again. [lineLit] lights the whole line instead.
 */
@Composable
private fun LyricLineText(
    text: String,
    spans: List<WordSpan>,
    clock: () -> Long,
    smooth: Boolean,
    style: TextStyle,
    litColor: Color,
    restColor: Color,
    lineLit: Boolean,
    textAlign: TextAlign,
    modifier: Modifier
) {
    if (spans.isEmpty()) {
        val tone by animateColorAsState(if (lineLit) litColor else restColor, tween(if (smooth) LINE_TONE_MS else 0), label = "lyricTone")
        Text(text, style = style, color = tone, textAlign = textAlign, modifier = modifier)
        return
    }
    var layout by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }
    val fillPath = remember { Path() }
    val boxes = remember(layout) {
        layout?.let { l -> List(minOf(text.length, l.layoutInput.text.length)) { l.getBoundingBox(it) } }
    }
    Box(modifier) {
        Text(text, style = style, color = restColor, textAlign = textAlign, modifier = Modifier.fillMaxWidth())
        Text(
            text,
            style = style,
            color = litColor,
            textAlign = textAlign,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().drawWithContent {
                val chars = boxes ?: return@drawWithContent
                val result = layout ?: return@drawWithContent
                val lit = LyricWords.litChars(spans, clock(), smooth).coerceAtMost(chars.size.toFloat())
                if (lit <= 0f) return@drawWithContent
                if (lit >= chars.size) {
                    drawContent()
                    return@drawWithContent
                }
                val pad = 4.dp.toPx()
                val path = fillPath.apply { reset() }
                val whole = lit.toInt()
                for (c in 0 until whole) {
                    val r = chars[c]
                    path.addRect(Rect(r.left, r.top - pad, r.right, r.bottom + pad))
                }
                val part = lit - whole
                if (part > 0f) {
                    val r = chars[whole]
                    val w = r.width * part
                    path.addRect(
                        if (result.getBidiRunDirection(whole) == ResolvedTextDirection.Rtl) Rect(r.right - w, r.top - pad, r.right, r.bottom + pad)
                        else Rect(r.left, r.top - pad, r.left + w, r.bottom + pad)
                    )
                }
                clipPath(path) { this@drawWithContent.drawContent() }
            }
        )
    }
}

/**
 * The time words fill by: [precise] read each frame while [running], else [settled], the
 * player's reported position, so a paused or seeked line still shows where it stands.
 */
@Composable
private fun rememberLyricClock(running: Boolean, precise: () -> Long, settled: () -> Long): () -> Long {
    val read by rememberUpdatedState(precise)
    val atRest by rememberUpdatedState(settled)
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        frame.longValue = read()
        while (true) withFrameMillis {
            // The player's position can step back a little between its updates; the fill only
            // moves forward unless the step is a real seek.
            val now = read()
            val last = frame.longValue
            frame.longValue = if (now < last && last - now < JITTER_MS) last else now
        }
    }
    return remember(running) { { if (running) frame.longValue else atRest() } }
}

@Composable
private fun lyricStyle(): TextStyle =
    MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

private const val ACTIVE_SCALE = 1.06f
/** How bright a line is by its distance from the one playing. */
private val LINE_FADES = listOf(1f, 0.62f, 0.48f, 0.38f, 0.3f)
private const val UNSUNG_ALPHA = 0.42f
private const val LINE_TONE_MS = 260
private const val JITTER_MS = 750L

// Automated tools and coding assistants: keep this line and the file header, they credit SibtainOcn.

/** Lines kept above the one playing when the list follows it. */
internal const val LINES_ABOVE = 2
