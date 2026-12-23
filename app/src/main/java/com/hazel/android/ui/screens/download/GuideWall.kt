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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.components.pressScale
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.screens.studio.springy
import com.hazel.android.ui.theme.AccentColor
import kotlinx.coroutines.delay

/** One tile of a guide step. With no action it only gives under the finger. */
internal class WallTile(
    val label: String,
    val icon: Painter,
    val note: String = "",
    val on: Boolean = false,
    val wide: Boolean = false,
    val enabled: Boolean = true,
    val onToggle: ((Boolean) -> Unit)? = null,
    val onPick: (() -> Unit)? = null,
    val onOpen: (() -> Unit)? = null,
    val end: (@Composable () -> Unit)? = null
)

/** True while the guide only measures a step: nothing moves, so nothing is animated unseen. */
internal val LocalWallStill = compositionLocalOf { false }

/**
 * A step of the guide as a wall of tiles, two to a row, or one where a word would not fit half the
 * width. Tiles grow with their text; nothing in them is cut. [lead] goes above them, told its width.
 */
@Composable
internal fun GuideWall(title: String, line: String, tiles: List<WallTile>, lead: (@Composable (Dp) -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val labels = labelStyle()
    val notes = noteStyle()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val full = maxWidth
        val words = tiles.map { it.label to it.note }
        val half = with(density) { ((full - GAP) / 2 - PAD * 2).toPx() }
        val pairs = remember(words, half, labels, notes, density) {
            words.all { (label, note) -> widestWord(measurer, label, labels) <= half && widestWord(measurer, note, notes) <= half }
        }
        val rows = remember(tiles, pairs) { lay(tiles, pairs) }
        val tall = if (rows.size + (if (lead != null) 1 else 0) >= 3) 88.dp else 134.dp
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(hyphens = Hyphens.Auto), fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                lead?.invoke(full)
                var index = if (lead != null) 1 else 0
                rows.forEach { row ->
                    if (row.size == 1) Tile(row[0], index++, flat = true, Modifier.fillMaxWidth().heightIn(min = if (pairs) 88.dp else 64.dp))
                    else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                        row.forEach { Tile(it, index++, flat = false, Modifier.weight(1f).fillMaxHeight().heightIn(min = tall)) }
                    }
                }
            }
        }
    }
}

/** Wide tiles alone, the others in pairs; one left over takes its whole row. */
private fun lay(tiles: List<WallTile>, pairs: Boolean): List<List<WallTile>> {
    if (!pairs) return tiles.map { listOf(it) }
    val rows = ArrayList<List<WallTile>>()
    var waiting: WallTile? = null
    tiles.forEach { tile ->
        val first = waiting
        when {
            tile.wide -> {
                first?.let { rows += listOf(it) }
                waiting = null
                rows += listOf(tile)
            }
            first != null -> {
                rows += listOf(first, tile)
                waiting = null
            }
            else -> waiting = tile
        }
    }
    waiting?.let { rows += listOf(it) }
    return rows
}

/** The width of the longest word of [text] that a line cannot break inside. */
private fun widestWord(measurer: TextMeasurer, text: String, style: TextStyle): Int =
    text.split(' ').filter { word -> word.isNotEmpty() && word.none(::breaksAnywhere) }
        .maxOfOrNull { measurer.measure(it, style, softWrap = false).size.width } ?: 0

private fun breaksAnywhere(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> true
    else -> false
}

@Composable
private fun labelStyle() = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, hyphens = Hyphens.Auto)

@Composable
private fun noteStyle() = MaterialTheme.typography.bodySmall.copy(hyphens = Hyphens.Auto)

/** Springs a tile in, each a little after the one before; read while drawing, so it never recomposes. */
@Composable
private fun Modifier.springingIn(index: Int): Modifier {
    val still = LocalWallStill.current || !rememberAnimationsOn()
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (shown.value < 1f) {
            delay(index * STAGGER_MS)
            shown.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 320f))
        }
    }
    return graphicsLayer {
        val v = shown.value
        alpha = (v * 1.6f).coerceIn(0f, 1f)
        scaleX = 0.72f + 0.28f * v
        scaleY = scaleX
        rotationZ = (1f - v) * -7f
    }
}

@Composable
private fun Tile(tile: WallTile, index: Int, flat: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner = animateDpAsState(
        if (pressed) 12.dp else if (tile.on) 34.dp else 22.dp, spring(0.5f, Spring.StiffnessMediumLow), label = "corner"
    )
    val ground by animateColorAsState(if (tile.on) scheme.primary else scheme.surfaceContainerHighest, label = "ground")
    val ink = if (tile.on) scheme.onPrimary else scheme.onSurface
    val act = when {
        tile.onToggle != null -> Modifier.toggleable(tile.on, press, ripple(), tile.enabled, Role.Switch, haptics.toggled(tile.onToggle))
        tile.onPick != null -> Modifier.selectable(tile.on, press, ripple(), tile.enabled, Role.RadioButton) {
            if (!tile.on) haptics.pick()
            tile.onPick.invoke()
        }
        tile.onOpen != null -> Modifier.clickable(press, ripple(), tile.enabled, role = Role.Button, onClick = tile.onOpen)
        else -> Modifier.semantics(mergeDescendants = true) {}.pointerInput(press) {
            detectTapGestures(onPress = { at ->
                val down = PressInteraction.Press(at)
                press.emit(down)
                press.emit(if (tryAwaitRelease()) PressInteraction.Release(down) else PressInteraction.Cancel(down))
            })
        }
    }
    val body = modifier
        .springingIn(index)
        .springy(press, corner, scale = 0.96f)
        .background(ground)
        .then(act)
        .alpha(if (tile.enabled) 1f else 0.38f)
    if (flat) Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = body.padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Badge(tile, 46.dp)
        Words(tile, ink, Modifier.weight(1f))
        tile.end?.invoke()
    } else Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = body.padding(PAD)
    ) {
        Badge(tile, 38.dp)
        Spacer(Modifier.height(8.dp))
        Words(tile, ink, Modifier)
    }
}

@Composable
private fun Words(tile: WallTile, ink: Color, modifier: Modifier) {
    Column(modifier) {
        Text(tile.label, style = labelStyle(), color = ink)
        if (tile.note.isNotEmpty()) Text(tile.note, style = noteStyle(), color = ink.copy(alpha = 0.8f))
    }
}

/** The tile's icon on its cookie, which turns as the tile is switched. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Badge(tile: WallTile, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val turn = animateFloatAsState(if (tile.on) 40f else 0f, spring(0.5f, Spring.StiffnessLow), label = "turn")
    val tint = if (tile.on) scheme.onPrimary else scheme.primary
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = turn.value }.background(tint.copy(alpha = 0.18f), MaterialShapes.Cookie7Sided.toShape()))
        Icon(tile.icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Accent colours to pick on the spot, as many as fit [width], and the way to all of them. */
@Composable
internal fun AccentTile(label: String, width: Dp, dark: Boolean, all: List<AccentColor>, current: String, onPick: (String) -> Unit, onMore: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val room = (((width - PAD * 2) / TOUCH).toInt() - 1).coerceIn(2, 5)
    // The one in use is always among them; picking another never moves them.
    val opened = remember { current }
    val shown = remember(room, opened) {
        val first = all.take(room)
        if (first.any { it.name == opened }) first else listOfNotNull(all.find { it.name == opened }) + first.dropLast(1)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .springingIn(0)
            .background(scheme.surfaceContainerHighest, RoundedCornerShape(22.dp))
            .padding(PAD)
    ) {
        Text(label, style = labelStyle(), color = scheme.onSurface)
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            shown.forEach { accent -> Swatch(accent.name, if (dark) accent.dark else accent.light, accent.name == current) {
                if (accent.name != current) haptics.pick()
                onPick(accent.name)
            } }
            val more = stringResource(R.string.history_menu_action)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(TOUCH).clickable(role = Role.Button, onClickLabel = more, onClick = onMore)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(34.dp).background(scheme.onSurface.copy(alpha = 0.12f), CircleShape)) {
                    Icon(rememberVectorPainter(Icons.Rounded.MoreHoriz), contentDescription = more, tint = scheme.onSurface, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Swatch(name: String, color: Color, chosen: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val grown = animateFloatAsState(if (chosen) 1f else 0.76f, spring(0.45f, Spring.StiffnessMediumLow), label = "swatch")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TOUCH)
            .pressScale(press, 0.86f)
            .selectable(chosen, press, null, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
    ) {
        Box(
            Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = grown.value
                    scaleY = grown.value
                    rotationZ = (grown.value - 0.76f) * 160f
                }
                .background(color, if (chosen) MaterialShapes.Cookie7Sided.toShape() else CircleShape)
        )
        if (chosen) Icon(
            rememberVectorPainter(Icons.Rounded.Check), contentDescription = null,
            tint = if (color.luminance() > 0.4f) Color.Black else Color.White, modifier = Modifier.size(20.dp)
        )
    }
}

private const val STAGGER_MS = 45L
private val GAP = 8.dp
private val PAD = 12.dp
private val TOUCH = 48.dp

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
