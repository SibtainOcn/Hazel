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

/** [turns] for one that points the other way in languages read from right to left. */
private fun studioIcon(name: String, path: String, turns: Boolean = false): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = turns)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
        .build()

internal object StudioIcons {
    val Undo by lazy {
        studioIcon(
            "StudioUndo",
            "M7,19V17h7.1q1.57,0 2.74-1T18,13.5T16.84,11T14.1,10H7.8l2.6,2.6L9,14L4,9L9,4l1.4,1.4L7.8,8h6.3q2.43,0 4.16,1.57T20,13.5t-1.74,3.93Q16.53,19 14.1,19H7Z",
            turns = true
        )
    }

    val Redo by lazy {
        studioIcon(
            "StudioRedo",
            "M9.9,19q-2.42,0-4.16-1.57T4,13.5T5.74,9.57T9.9,8h6.3L13.6,5.4L15,4l5,5l-5,5l-1.4-1.4L16.2,10H9.9q-1.57,0-2.74,1T6,13.5T7.16,16T9.9,17H17v2H9.9Z",
            turns = true
        )
    }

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

    /** The shape of the whole video. */
    val Ratio by lazy {
        studioIcon(
            "StudioRatio",
            "M19 12h-2v3h-3v2h5v-5zM7 9h3V7H5v5h2V9zm14-6H3c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16.01H3V4.99h18v14.02z"
        )
    }

    val Crop by lazy {
        studioIcon(
            "StudioCrop",
            "M17 15h2V7c0-1.1-.9-2-2-2H9v2h8v8zM7 17V1H5v4H1v2h4v10c0 1.1.9 2 2 2h10v4h2v-4h4v-2H7z"
        )
    }

    /** Another file in the same place. */
    val Replace by lazy {
        studioIcon(
            "StudioReplace",
            "M12 6v3l4-4-4-4v3c-4.42 0-8 3.58-8 8 0 1.57.46 3.03 1.24 4.26L6.7 14.8c-.45-.83-.7-1.79-.7-2.8 0-3.31 2.69-6 6-6zm6.76 1.74L17.3 9.2c.44.84.7 1.79.7 2.8 0 3.31-2.69 6-6 6v-3l-4 4 4 4v-3c4.42 0 8-3.58 8-8 0-1.57-.46-3.03-1.24-4.26z"
        )
    }

    val Text by lazy { studioIcon("StudioText", "M5 4v3h5.5v12h3V7H19V4z") }

    val Lyrics by lazy { studioIcon("StudioLyrics", "M7 4h3v13h8v3H7z") }

    val Draw by lazy {
        studioIcon(
            "StudioDraw",
            "M18.85 10.39l1.06-1.06c.78-.78.78-2.05 0-2.83L18.5 5.09c-.78-.78-2.05-.78-2.83 0l-1.06 1.06 4.24 4.24zM13.19 7.56L4 16.76V21h4.24l9.2-9.19-4.25-4.25zM19 17.5c0 2.19-2.54 3.5-5 3.5-.55 0-1-.45-1-1s.45-1 1-1c1.54 0 3-.73 3-1.5 0-.47-.48-.87-1.23-1.2l1.48-1.48c1.07.63 1.75 1.47 1.75 2.68zM4.58 13.35C3.61 12.79 3 12.06 3 11c0-1.8 1.89-2.63 3.56-3.36C7.59 7.18 9 6.56 9 6c0-.41-.78-1-2-1-1.26 0-1.8.61-1.83.64-.35.41-.98.46-1.4.12-.41-.34-.49-.95-.15-1.38C3.73 4.24 4.76 3 7 3s4 1.32 4 3c0 1.87-1.93 2.72-3.64 3.47C6.42 9.88 5 10.5 5 11c0 .31.43.6 1.07.86l-1.49 1.49z"
        )
    }

    val Eraser by lazy {
        studioIcon(
            "StudioEraser",
            "M16.24 3.56l4.95 4.94c.78.79.78 2.05 0 2.84L12 20.53a4.008 4.008 0 0 1-5.66 0L2.81 17c-.78-.79-.78-2.05 0-2.84l10.6-10.6c.79-.78 2.05-.78 2.83 0zM4.22 15.58l3.54 3.53c.78.79 2.04.79 2.83 0l3.53-3.53-4.95-4.95-4.95 4.95z"
        )
    }

    /** A picture in the corner of another. */
    val Overlay by lazy {
        studioIcon(
            "StudioOverlay",
            "M19 11h-8v6h8v-6zm4 8V4.98C23 3.88 22.1 3 21 3H3c-1.1 0-2 .88-2 1.98V19c0 1.1.9 2 2 2h18c1.1 0 2-.9 2-2zm-2 .02H3V4.97h18v14.05z"
        )
    }

    val Adjust by lazy {
        studioIcon(
            "StudioAdjust",
            "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"
        )
    }

    /** One step up in a pile, and one down. */
    val Forward by lazy { studioIcon("StudioForward", "M12 3l5 5h-3.5v6h-3V8H7zM4 14h4v2H6v3h12v-3h-2v-2h4v7H4z") }
    val Backward by lazy { studioIcon("StudioBackward", "M12 21l-5-5h3.5v-6h3v6H17zM4 10h4V8H6V5h12v3h-2v2h4V3H4z") }

    val Rotate by lazy {
        studioIcon(
            "StudioRotate",
            "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02c-2.84-.48-5-2.94-5-5.91s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89l-1.42 1.42c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02c-.14.87-.48 1.72-1.02 2.48z"
        )
    }

    val Mirror by lazy {
        studioIcon(
            "StudioMirror",
            "M15 21h2v-2h-2v2zm4-12h2V7h-2v2zM3 5v14c0 1.1.9 2 2 2h4v-2H5V5h4V3H5c-1.1 0-2 .9-2 2zm16-2v2h2c0-1.1-.9-2-2-2zm-8 20h2V1h-2v22zm8-6h2v-2h-2v2zM15 5h2V3h-2v2zm4 8h2v-2h-2v2zm0 8c1.1 0 2-.9 2-2h-2v2z"
        )
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
