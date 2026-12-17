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

package com.hazel.android.download

import java.util.Locale

/** Text colours a burned subtitle can take, as RGB. */
enum class SubColor(val rgb: Int) {
    WHITE(0xFFFFFF), CYAN(0x00E5FF), YELLOW(0xFFEB3B), GREEN(0x69F0AE), PINK(0xFF80AB);

    companion object {
        fun of(name: String): SubColor = entries.firstOrNull { it.name == name } ?: CYAN
    }
}

/** What sits behind burned text: an outline only, or a box of a colour and opacity (0-255). */
enum class SubBox(val rgb: Int, val alpha: Int) {
    NONE(0x000000, 0), DARK(0x000000, 0xA6), BLACK(0x000000, 0xFF), NAVY(0x0D1B4C, 0xD9), TEAL(0x00606B, 0xD9);

    companion object {
        fun of(name: String): SubBox = entries.firstOrNull { it.name == name } ?: DARK
    }
}

enum class SubSize(val scale: Double) {
    SMALL(0.8), MEDIUM(1.0), LARGE(1.25);

    companion object {
        fun of(name: String): SubSize = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

/** Ready-made colour and box pairs; [CUSTOM] is any other pair. */
enum class SubLook(val color: SubColor?, val box: SubBox?) {
    CYAN_BOX(SubColor.CYAN, SubBox.DARK),
    WHITE_BOX(SubColor.WHITE, SubBox.DARK),
    CLASSIC(SubColor.WHITE, SubBox.NONE),
    YELLOW(SubColor.YELLOW, SubBox.NONE),
    CUSTOM(null, null);

    // Hazel (com.hazel.android), created and maintained by SibtainOcn.

    companion object {
        fun of(color: SubColor, box: SubBox): SubLook = entries.firstOrNull { it.color == color && it.box == box } ?: CUSTOM
    }
}

/** The libass style a plain (SRT) track is burned with. */
internal object SubtitleStyle {

    private const val BASE_FONT_SIZE = 16.0
    private const val MIN_FONT_SIZE = 8.0

    /**
     * `force_style` for the subtitles filter. libass sizes text by the video's height, so a
     * portrait video gets a smaller font. A box is libass's opaque box, drawn in the outline colour.
     */
    fun forceStyle(color: SubColor, box: SubBox, size: SubSize, portraitRatio: Double?): String {
        val fontSize = (BASE_FONT_SIZE * size.scale * (portraitRatio?.let { Math.sqrt(it) } ?: 1.0)).coerceAtLeast(MIN_FONT_SIZE)
        val parts = mutableListOf(
            "Fontsize=" + "%.1f".format(Locale.ROOT, fontSize),
            "PrimaryColour=" + assColor(color.rgb, 0xFF)
        )
        if (box == SubBox.NONE) {
            parts += listOf("BorderStyle=1", "Outline=1", "Shadow=0", "OutlineColour=" + assColor(0x000000, 0xFF))
        } else {
            val fill = assColor(box.rgb, box.alpha)
            parts += listOf("BorderStyle=3", "Outline=1", "Shadow=0", "OutlineColour=$fill", "BackColour=$fill")
        }
        return parts.joinToString(",")
    }

    /** ASS's &HAABBGGRR, where alpha counts transparency: 00 is solid. */
    internal fun assColor(rgb: Int, opacity: Int): String {
        val r = rgb shr 16 and 0xFF
        val g = rgb shr 8 and 0xFF
        val b = rgb and 0xFF
        return "&H%02X%02X%02X%02X".format(Locale.ROOT, 0xFF - opacity.coerceIn(0, 0xFF), b, g, r)
    }
}
