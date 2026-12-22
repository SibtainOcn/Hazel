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

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.IntRect
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.studio.StudioFont
import com.hazel.android.studio.StudioLook
import com.hazel.android.studio.StudioPen
import com.hazel.android.studio.StudioState
import com.hazel.android.studio.StudioViewModel
import com.hazel.android.studio.StudioWords
import com.hazel.android.ui.components.pressCorner
import com.hazel.android.ui.components.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

internal val COLORS = listOf(
    0xFFFFFFFF, 0xFF111111, 0xFFFFD54A, 0xFFFF8A4C, 0xFFEF5350, 0xFFF48FB1, 0xFF9575CD, 0xFF4FC3F7, 0xFF4FD1C4, 0xFF81C784
).map { it.toInt() }

/** Colours to choose from, with none at all in front where that [canBeNone]. */
@Composable
internal fun Colors(chosen: Int?, canBeNone: Boolean = false, colors: List<Int> = COLORS, onPick: (Int?) -> Unit) {
    val haptics = rememberHaptics()
    val scheme = MaterialTheme.colorScheme
    StudioChoices(if (canBeNone) listOf(null) + colors else colors, chosen = { it == chosen }) { color, placed ->
        val name = if (color == null) stringResource(R.string.processing_none) else stringResource(R.string.studio_color, colors.indexOf(color) + 1)
        val interaction = remember { MutableInteractionSource() }
        val on = color == chosen
        val corner = pressCorner(interaction, resting = if (on) 12.dp else 20.dp, pressed = 9.dp)
        Box(
            contentAlignment = Alignment.Center,
            modifier = placed
                .size(48.dp)
                .selectable(selected = on, interactionSource = interaction, indication = null, role = Role.RadioButton) {
                    if (!on) haptics.pick()
                    onPick(color)
                }
                .semantics { contentDescription = name }
        ) {
            // The ring keeps a colour like the panel's own in sight.
            Box(Modifier.size(42.dp).springy(interaction, corner).background(scheme.onSurface.copy(alpha = 0.22f)))
            val fill = color?.let(::Color) ?: scheme.surfaceContainerHighest
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp).springy(interaction, corner).background(fill)) {
                val ink = if (color == null) scheme.onSurface else if (fill.luminance() > 0.4f) Color.Black else Color.White
                if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                else if (color == null) Icon(Icons.Filled.Block, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A name with its value, and the slider under them. It catches on [rest]. */
@Composable
internal fun Amount(label: String, value: Int, range: IntRange, rest: Int?, shown: String = "$value", onChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(shown, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
        Slider(
            value = value.toFloat(),
            onValueChange = {
                val near = (range.last - range.first) / 50f
                val to = if (rest != null && abs(it - rest) < near) rest else it.roundToInt()
                if (to != value) {
                    if (to == rest) haptics.pick() else if (to == range.first || to == range.last) haptics.threshold()
                    onChange(to)
                }
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

/** What of the words is being changed under the field. */
private enum class TextPage(val label: Int) { FONT(R.string.studio_font), INK(R.string.studio_ink), GROUND(R.string.subtitles_background) }

/** The field sits on the keyboard, and the pages are where the keyboard was. */
@Composable
internal fun StudioTextPanel(vm: StudioViewModel, state: StudioState, room: StudioRoom, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val words = state.shown.clip(state.selected)?.words ?: return
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val focused = LocalFocusManager.current
    val density = LocalDensity.current
    // The keyboard comes by itself only for new words.
    var greeted by rememberSaveable { mutableStateOf(words.text.isNotEmpty()) }
    LaunchedEffect(Unit) {
        if (!greeted) runCatching { focus.requestFocus() }
        greeted = true
    }
    DisposableEffect(room) { onDispose { room.covered = 0 } }
    // Held here as well, since the field must have each letter back at once.
    var typed by remember { mutableStateOf(words.text) }
    var page by rememberSaveable { mutableStateOf(TextPage.FONT) }
    val typing by remember(room, density) { derivedStateOf { room.keyboardTarget(density) > 0 } }
    /** Where the title is, which gives way to the field where there is little height. */
    var slot by remember { mutableStateOf(IntRect.Zero) }
    var tight by remember { mutableStateOf(false) }
    /** The height the keyboard had, kept for the pages. */
    val kept = remember(room) { intArrayOf(0) }

    Layout(
        contents = listOf(
            // The preview above the panel is still for dragging the words.
            { Box(Modifier.blocking()) },
            {
                PanelHeader(
                    vm, stringResource(R.string.studio_tool_text), stringResource(R.string.studio_text_hint),
                    onReset = { vm.words { StudioWords(it.text) } },
                    names = Modifier
                        .onPlaced { at ->
                            val row = at.parentLayoutCoordinates?.parentLayoutCoordinates ?: return@onPlaced
                            slot = row.localBoundingBoxOf(at).roundToIntRect()
                        }
                        .then(if (tight) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)
                )
            },
            {
                BasicTextField(
                    value = typed,
                    onValueChange = { text ->
                        typed = text.take(LONGEST)
                        vm.words { it.copy(text = typed) }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { field ->
                        Box(Modifier.clip(RoundedCornerShape(18.dp)).background(scheme.onSurface.copy(alpha = 0.08f)).padding(horizontal = 16.dp, vertical = 14.dp)) {
                            if (typed.isEmpty()) Text(
                                stringResource(R.string.studio_text_type), style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            field()
                        }
                    }
                )
            },
            {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    TextPage.entries.forEachIndexed { i, it ->
                        val chosen = page == it && !typing
                        Half(stringResource(it.label), null, chosen, first = i == 0, last = i == TextPage.entries.lastIndex) { interaction ->
                            Modifier.selectable(selected = chosen, interactionSource = interaction, indication = ripple(), role = Role.Tab) {
                                if (!chosen) haptics.pick()
                                page = it
                                focused.clearFocus()
                            }
                        }
                    }
                }
            },
            {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 20.dp)
                ) {
                    when (page) {
                        TextPage.FONT -> StudioChoices(StudioFont.entries, chosen = { it == words.font }) { font, placed ->
                            val family = remember(font) { FontFamily(vm.art.typeface(font)) }
                            StudioChip(font.label, chosen = font == words.font, placed, family) {
                                if (font != words.font) haptics.pick()
                                vm.words { it.copy(font = font) }
                            }
                        }
                        TextPage.INK -> key(page) { Colors(words.ink) { color -> if (color != null) vm.words { it.copy(ink = color) } } }
                        TextPage.GROUND -> key(page) {
                            Colors(words.ground, canBeNone = true) { color -> vm.words { it.copy(ground = color) } }
                            if (words.ground != null) Amount(stringResource(R.string.studio_text_opacity), words.cover, 0..100, rest = null) { cover ->
                                vm.words { it.copy(cover = cover) }
                            }
                        }
                    }
                }
            }
        ),
        modifier = modifier.rising()
    ) { (grounds, heads, fields, tabs, pages), limits ->
        val wide = Constraints.fixedWidth(limits.maxWidth)
        val whole = limits.maxHeight
        val now = room.keyboard(this)
        val going = room.keyboardTarget(this)
        if (going > 0 && now == going) kept[0] = going
        val keys = maxOf(now, kept[0]).coerceAtMost(whole)

        val head = heads.first().measure(wide)
        val tab = tabs.first().measure(wide)
        val side = 16.dp.roundToPx()
        val small = whole - now < head.height + tab.height + LINE.roundToPx()
        tight = small
        val field = fields.first().measure(
            if (small) Constraints(maxWidth = slot.width.coerceAtLeast(1), maxHeight = head.height)
            else Constraints(maxWidth = limits.maxWidth - 2 * side, maxHeight = whole - now - head.height - tab.height)
        )
        val top = if (small) head.height else head.height + field.height + tab.height
        val tall = maxOf(room.under.coerceAtMost(whole), (top + keys).coerceAtMost(whole))
        val shown = pages.first().measure(Constraints.fixed(limits.maxWidth, (tall - top).coerceAtLeast(0)))
        val ground = grounds.first().measure(Constraints.fixed(limits.maxWidth, tall))
        layout(limits.maxWidth, whole) {
            room.covered = (tall - room.under).coerceAtLeast(0).takeIf { room.under > 0 } ?: 0
            val y = whole - tall
            ground.place(0, y)
            head.place(0, y)
            if (small) field.place(slot.left, y + (head.height - field.height) / 2)
            else {
                field.placeRelative(side, y + head.height)
                tab.place(0, y + head.height + field.height)
            }
            shown.place(0, y + top)
        }
    }
}

@Composable
internal fun StudioDrawPanel(vm: StudioViewModel, state: StudioState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val drawing = state.shown.clip(state.selected)?.drawing ?: return
    val pen = state.pen
    Panel(
        vm, stringResource(R.string.studio_tool_draw), stringResource(R.string.studio_draw_hint), modifier,
        onReset = { if (drawing.strokes.isNotEmpty()) vm.drawing { it.copy(strokes = it.strokes.dropLast(1)) } },
        resets = stringResource(R.string.studio_draw_undo)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            listOf(false to R.string.studio_draw_pencil, true to R.string.studio_draw_eraser).forEach { (erases, label) ->
                Half(stringResource(label), if (erases) StudioIcons.Eraser else StudioIcons.Draw, pen.erases == erases, first = !erases) { interaction ->
                    Modifier.selectable(selected = pen.erases == erases, interactionSource = interaction, indication = ripple(), role = Role.RadioButton) {
                        if (pen.erases != erases) haptics.pick()
                        vm.pen { it.copy(erases = erases) }
                    }
                }
            }
        }
        Colors(pen.color.takeUnless { pen.erases }) { color -> if (color != null) vm.pen { StudioPen(color, it.width) } }
        Amount(stringResource(R.string.studio_draw_size), pen.width, 2..30, rest = null) { width -> vm.pen { it.copy(width = width) } }
    }
}

private class Setting(val label: Int, val least: Int, val get: (StudioLook) -> Int, val set: (StudioLook, Int) -> StudioLook)

private val SETTINGS = listOf(
    Setting(R.string.studio_adjust_brightness, -100, { it.brightness }, { l, v -> l.copy(brightness = v) }),
    Setting(R.string.studio_adjust_contrast, -100, { it.contrast }, { l, v -> l.copy(contrast = v) }),
    Setting(R.string.studio_adjust_saturation, -100, { it.saturation }, { l, v -> l.copy(saturation = v) }),
    Setting(R.string.studio_adjust_warmth, -100, { it.warmth }, { l, v -> l.copy(warmth = v) }),
    Setting(R.string.studio_adjust_hue, -100, { it.hue }, { l, v -> l.copy(hue = v) }),
    Setting(R.string.studio_adjust_fade, 0, { it.fade }, { l, v -> l.copy(fade = v) })
)

@Composable
internal fun StudioAdjustPanel(vm: StudioViewModel, state: StudioState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val clip = state.shown.clip(state.selected)
    val look = clip?.look ?: state.shown.look
    var at by rememberSaveable { mutableStateOf(0) }
    val setting = SETTINGS[at]
    val value = setting.get(look)
    fun signed(v: Int) = if (v > 0 && setting.least < 0) "+$v" else "$v"
    Panel(
        vm, stringResource(R.string.studio_tool_adjust), clip?.let { state.sourceOf(it).title } ?: stringResource(R.string.studio_whole_video), modifier,
        onReset = { vm.look { StudioLook() } }
    ) {
        StudioChoices(SETTINGS, chosen = { it === setting }) { one, placed ->
            val label = stringResource(one.label)
            // Those that change something say so.
            StudioChip(if (one.get(look) != 0 && one !== setting) "$label •" else label, chosen = one === setting, placed) {
                if (one !== setting) haptics.pick()
                at = SETTINGS.indexOf(one)
            }
        }
        Amount(stringResource(setting.label), value, setting.least..100, rest = 0, shown = signed(value)) { v -> vm.look { setting.set(it, v) } }
    }
}

/** What the preview is shown at, in words. */
@Composable
internal fun previewName(side: Int, state: StudioState): String = when (side) {
    StudioState.AUTO -> stringResource(R.string.studio_auto)
    StudioState.SAME -> state.exportSide.let { nameOfSide(it) ?: "${it}p" }
    else -> nameOfSide(side)!!
}

@Composable
internal fun StudioPreviewPanel(vm: StudioViewModel, state: StudioState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val whole = previewName(StudioState.SAME, state)
    Panel(vm, stringResource(R.string.studio_preview), stringResource(R.string.studio_preview_hint), modifier, onReset = null) {
        StudioChoices(listOf(StudioState.AUTO, StudioState.SAME) + StudioState.lighter(state.exportSide), chosen = { it == state.previewSide }) { side, placed ->
            StudioChip(previewName(side, state), chosen = side == state.previewSide, placed) {
                if (side != state.previewSide) haptics.pick()
                vm.previewAt(side)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 20.dp)) {
            val faint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            Text(
                when (state.previewSide) {
                    StudioState.AUTO -> stringResource(R.string.studio_preview_auto, whole)
                    StudioState.SAME -> stringResource(R.string.studio_preview_same)
                    else -> stringResource(R.string.studio_preview_lower)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(stringResource(R.string.studio_preview_export, whole), style = MaterialTheme.typography.bodySmall, color = faint)
        }
    }
}

/** The field with one line in it. */
private val LINE = 56.dp
private const val LONGEST = 500

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
