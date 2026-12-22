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

import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun studioIcon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
        .build()

internal object StudioIcons {
    /** One clip parted at the line. */
    val Split by lazy { studioIcon("StudioSplit", "M11 3h2v18h-2zM4 6h5v2H6v8h3v2H4zM15 6h5v12h-5v-2h3V8h-3z") }

    /** The part left of the line fading away. */
    val SplitLeft by lazy {
        studioIcon(
            "StudioSplitLeft",
            "M9 3h2v18H9zM13 6h7v12h-7zM3 7h1.6v2H3zM3 11h1.6v2H3zM3 15h1.6v2H3zM6 6h1.6v2H6zM6 16h1.6v2H6z"
        )
    }

    /** The part right of the line fading away. */
    val SplitRight by lazy {
        studioIcon(
            "StudioSplitRight",
            "M13 3h2v18h-2zM4 6h7v12H4zM19.4 7H21v2h-1.6zM19.4 11H21v2h-1.6zM19.4 15H21v2h-1.6zM16.4 6H18v2h-1.6zM16.4 16H18v2h-1.6z"
        )
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
