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

package com.hazel.android.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.components.pressCorner
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.ui.screens.studio.springy

/** The shades of the Caramel accent, the same under every accent and glass style; solid, so what is behind never shows. */
private class CoffeeTones(val ground: Color, val ink: Color, val cookie: Color, val cup: Color)

private val DarkCoffee = CoffeeTones(Color(0xFFC68E5A), Color(0xFF301F0F), Color(0xFFF7E6D3), Color(0xFF8A5A2B))
private val LightCoffee = CoffeeTones(Color(0xFFE6BC90), Color(0xFF301F0F), Color(0xFF8A5A2B), Color(0xFFF7E6D3))

/** The way to support Hazel, last in the tools: a cookie with a cup that rolls in as they open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CoffeeCard(dark: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tones = if (dark) DarkCoffee else LightCoffee
    val moving = rememberAnimationsOn()
    val rolled = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { rolled.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 160f)) }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val turn = animateFloatAsState(if (pressed) 40f else 0f, spring(0.5f, Spring.StiffnessLow), label = "cookie")
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .springy(press, pressCorner(press, resting = 20.dp, pressed = 12.dp), scale = 0.97f)
            .background(tones.ground)
            .clickable(press, ripple(color = tones.ink), role = Role.Button, onClick = onClick)
            .heightIn(min = 84.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(start = 18.dp, end = 114.dp, top = 14.dp, bottom = 14.dp)
        ) {
            Text(
                stringResource(R.string.nav_enjoying), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, color = tones.ink
            )
            Text(stringResource(R.string.sponsor_bmac_title), style = MaterialTheme.typography.bodySmall, color = tones.ink.copy(alpha = 0.85f))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.matchParentSize()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 14.dp)
                    .requiredSize(116.dp)
                    .graphicsLayer {
                        val left = 1f - rolled.value
                        translationX = side * left * 80.dp.toPx()
                        rotationZ = side * left * 110f
                        scaleX = 1f - left * 0.4f
                        scaleY = scaleX
                    }
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { rotationZ = turn.value }
                        .background(tones.cookie, MaterialShapes.Cookie9Sided.toShape())
                )
                Icon(Icons.Filled.Coffee, contentDescription = null, tint = tones.cup, modifier = Modifier.offset(x = (-3).dp).size(48.dp))
            }
        }
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
