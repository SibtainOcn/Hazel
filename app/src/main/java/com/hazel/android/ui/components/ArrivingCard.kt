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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.hazel.android.ui.motion.M3Motion

/**
 * A result card that arrives rather than appears: it fades up from slightly below where it
 * belongs, once, the first time it is composed, and shrinks with the list's scroll. A long list
 * scrolls past as cards settling into place instead of a wall that redraws under the finger.
 */
@Composable
fun ArrivingCard(key: Any, shrink: ScrollShrink, animate: Boolean = true, content: @Composable () -> Unit) {
    var shown by remember(key) { mutableStateOf(!animate) }
    LaunchedEffect(key) { shown = true }
    val entrance by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = M3Motion.emphasized(320),
        label = "cardEntrance"
    )
    Box(
        modifier = Modifier
            .scrollShrink(shrink)
            .graphicsLayer {
                alpha = entrance
                translationY = (1f - entrance) * 28f
            }
    ) {
        content()
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
