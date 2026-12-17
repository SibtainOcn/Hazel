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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.theme.LocalDarkTheme

private class Blend(val paper: Color, val rose: Color, val peach: Color, val cookie: Color, val mark: Color)

private val Light = Blend(
    paper = Color(0xFFFCE0E6),
    rose = Color(0xD9FF6EAA),
    peach = Color(0xBFFFBE96),
    cookie = Color(0x99FFB3CF),
    mark = Color(0xFFC2185B)
)

private val Dark = Blend(
    paper = Color(0xFF2E121E),
    rose = Color(0xBFD63478),
    peach = Color(0x8CC86E50),
    cookie = Color(0x38FF7AAA),
    mark = Color(0xFFFF8AB8)
)

/** Where a file has no picture of its own: a rose and peach wash with Hazel's mark on a cookie. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NoArtBackdrop(modifier: Modifier = Modifier, markSize: Dp = 72.dp) {
    val blend = if (LocalDarkTheme.current) Dark else Light
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(blend.paper)
            val reach = maxOf(size.width, size.height)
            val rose = Offset(size.width * 0.18f, size.height * 0.24f)
            val peach = Offset(size.width * 0.82f, size.height * 0.80f)
            drawRect(Brush.radialGradient(listOf(blend.rose, Color.Transparent), rose, reach * 0.62f))
            drawRect(Brush.radialGradient(listOf(blend.peach, Color.Transparent), peach, reach * 0.60f))
        }
        Box(
            modifier = Modifier
                .size(markSize)
                .clip(MaterialShapes.Cookie7Sided.toShape())
                .background(blend.cookie),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.ic_hazel_bolt),
                contentDescription = null,
                tint = blend.mark,
                modifier = Modifier.size(markSize * 0.5f)
            )
        }
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
