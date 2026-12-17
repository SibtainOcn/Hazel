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

package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.download.SubBox
import com.hazel.android.download.SubColor
import com.hazel.android.download.SubLook
import com.hazel.android.download.SubSize
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.components.rememberHaptics

// The subtitle style pieces shared by the Subtitles screen (burned subtitles) and the
// Player captions screen, each with its own settings.

/** Which style picker is open. */
internal enum class StyleDialog { NONE, COLOR, BOX, SIZE }

/**
 * A caption line's height for a picture [height] tall: libass's own size for a burn, which
 * the player draws at too, so the preview, a burned video and the player all match.
 */
internal fun captionHeight(height: Dp, size: SubSize): Dp = height * (16f * size.scale.toFloat() / 288f) * 0.82f

/** The style rows: preview, ready-made looks, then text colour, background and size, each opening [onOpen]. */
internal fun styleRows(
    color: SubColor,
    box: SubBox,
    size: SubSize,
    onLook: (SubColor, SubBox) -> Unit,
    onOpen: (StyleDialog) -> Unit
): List<@Composable () -> Unit> = listOf(
    { StylePreview(color, box, size) },
    { LookPicker(SubLook.of(color, box)) { look -> onLook(look.color!!, look.box!!) } },
    {
        ValueSettingRow(
            icon = Icons.Filled.FormatColorText,
            title = stringResource(R.string.subtitles_text_color),
            value = colorLabel(color),
            onClick = { onOpen(StyleDialog.COLOR) },
            trailing = { Swatch(textColor(color)) }
        )
    },
    {
        ValueSettingRow(
            icon = Icons.Filled.FormatColorFill,
            title = stringResource(R.string.subtitles_background),
            value = boxLabel(box),
            onClick = { onOpen(StyleDialog.BOX) },
            trailing = { Swatch(boxSwatch(box)) }
        )
    },
    {
        ValueSettingRow(
            icon = Icons.Filled.FormatSize,
            title = stringResource(R.string.subtitles_text_size),
            value = sizeLabel(size),
            onClick = { onOpen(StyleDialog.SIZE) }
        )
    }
)

/** The picker [open] asks for, each choice shown as it will look. */
@Composable
internal fun StyleDialogs(
    open: StyleDialog,
    color: SubColor,
    box: SubBox,
    size: SubSize,
    onColor: (SubColor) -> Unit,
    onBox: (SubBox) -> Unit,
    onSize: (SubSize) -> Unit,
    onClose: () -> Unit
) {
    when (open) {
        StyleDialog.NONE -> Unit
        StyleDialog.COLOR -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_text_color),
            choices = SubColor.entries.map { it to colorLabel(it) },
            selected = color,
            onSelect = { onColor(it); onClose() },
            onDismiss = onClose,
            leading = { Swatch(textColor(it)) }
        )
        StyleDialog.BOX -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_background),
            choices = SubBox.entries.map { it to boxLabel(it) },
            selected = box,
            onSelect = { onBox(it); onClose() },
            onDismiss = onClose,
            leading = { Swatch(boxSwatch(it)) }
        )
        StyleDialog.SIZE -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_text_size),
            choices = SubSize.entries.map { it to sizeLabel(it) },
            selected = size,
            onSelect = { onSize(it); onClose() },
            onDismiss = onClose
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SubtitleScreenHeader(title: String, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        SoftIconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBackIos,
                contentDescription = stringResource(R.string.settings_back),
                modifier = Modifier.size(20.dp).padding(start = 4.dp)
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie7Sided.toShape())
                    .background(MaterialTheme.colorScheme.onSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** A frame with a line drawn the way a burn draws it, and the player too: sized by the frame's height. */
@Composable
private fun StylePreview(color: SubColor, box: SubBox, size: SubSize) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3A6073), Color(0xFF16222A), Color(0xFF0B0F14)))),
        contentAlignment = Alignment.BottomCenter
    ) {
        val fontSize = with(LocalDensity.current) { captionHeight(maxHeight, size).toSp() }
        SubtitleSample(
            text = stringResource(R.string.subtitles_preview_text),
            color = color,
            box = box,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize, lineHeight = fontSize * 1.15f),
            modifier = Modifier.padding(bottom = maxHeight * 0.06f, start = 12.dp, end = 12.dp)
        )
    }
}

@Composable
internal fun SubtitleSample(text: String, color: SubColor, box: SubBox, style: TextStyle, modifier: Modifier = Modifier) {
    val fill = textColor(color)
    Box(
        modifier = modifier.then(
            if (box == SubBox.NONE) Modifier else Modifier.background(boxColor(box), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp)
        )
    ) {
        if (box == SubBox.NONE) {
            Text(text, style = style.copy(drawStyle = Stroke(width = 4f)), color = Color.Black, textAlign = TextAlign.Center)
        }
        Text(text, style = style, color = fill, textAlign = TextAlign.Center)
    }
}

/** The ready-made looks as small tiles, the one in use marked by the accent. */
@Composable
private fun LookPicker(current: SubLook, onPick: (SubLook) -> Unit) {
    val looks = remember { SubLook.entries.filter { it != SubLook.CUSTOM } }
    val haptics = rememberHaptics()
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
        val columns = if ((maxWidth - 24.dp) / looks.size >= 76.dp * fontScale.coerceAtLeast(1f)) looks.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            looks.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { look ->
                        LookTile(look, look == current, { if (look != current) haptics.pick(); onPick(look) }, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun LookTile(look: SubLook, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF263238))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            SubtitleSample("Aa", look.color!!, look.box!!, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            lookLabel(look),
            style = MaterialTheme.typography.labelMedium,
            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Swatch(fill: Color) {
    Box(modifier = Modifier.size(22.dp).background(fill, CircleShape))
}

@Composable
private fun boxSwatch(box: SubBox): Color =
    if (box == SubBox.NONE) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else boxColor(box).compositeOver(VIDEO_TONE)

private val VIDEO_TONE = Color(0xFF6E7F8F)

internal fun textColor(color: SubColor): Color = Color(0xFF000000 or color.rgb.toLong())

internal fun boxColor(box: SubBox): Color =
    if (box == SubBox.NONE) Color.Transparent else Color((box.alpha.toLong() shl 24) or box.rgb.toLong())

@Composable
internal fun lookLabel(look: SubLook): String = stringResource(
    when (look) {
        SubLook.CYAN_BOX -> R.string.subtitles_color_cyan
        SubLook.WHITE_BOX -> R.string.subtitles_color_white
        SubLook.CLASSIC -> R.string.subtitles_look_classic
        SubLook.YELLOW -> R.string.subtitles_color_yellow
        SubLook.CUSTOM -> R.string.subtitles_look_custom
    }
)

@Composable
private fun colorLabel(color: SubColor): String = stringResource(
    when (color) {
        SubColor.WHITE -> R.string.subtitles_color_white
        SubColor.CYAN -> R.string.subtitles_color_cyan
        SubColor.YELLOW -> R.string.subtitles_color_yellow
        SubColor.GREEN -> R.string.subtitles_color_green
        SubColor.PINK -> R.string.subtitles_color_pink
    }
)

@Composable
private fun boxLabel(box: SubBox): String = stringResource(
    when (box) {
        SubBox.NONE -> R.string.subtitles_box_none
        SubBox.DARK -> R.string.subtitles_box_dark
        SubBox.BLACK -> R.string.subtitles_box_black
        SubBox.NAVY -> R.string.subtitles_box_navy
        SubBox.TEAL -> R.string.subtitles_box_teal
    }
)

@Composable
private fun sizeLabel(size: SubSize): String = stringResource(
    when (size) {
        SubSize.SMALL -> R.string.subtitles_size_small
        SubSize.MEDIUM -> R.string.subtitles_size_medium
        SubSize.LARGE -> R.string.subtitles_size_large
    }
)

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
