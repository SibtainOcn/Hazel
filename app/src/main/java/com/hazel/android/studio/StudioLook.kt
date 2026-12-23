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

package com.hazel.android.studio

import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Changes to the colours, each from -100 to 100 but [fade], which starts at 0. */
data class StudioLook(
    val brightness: Int = 0, val contrast: Int = 0, val saturation: Int = 0, val warmth: Int = 0, val hue: Int = 0, val fade: Int = 0
) {
    val plain: Boolean get() = this == PLAIN

    /** All of it as one step: for red, green and blue the shares of each and what is added, of 255. The preview and the file both use this. */
    fun matrix(): FloatArray {
        val warm = warmth / 100f * 0.22f
        var all = scale((1 + warm) * light(brightness), (1 + warm * 0.12f) * light(brightness), (1 - warm) * light(brightness))
        val k = light(contrast)
        val mid = (1 - k) * 127.5f
        all = then(all, floatArrayOf(k, 0f, 0f, 0f, mid, 0f, k, 0f, 0f, mid, 0f, 0f, k, 0f, mid, 0f, 0f, 0f, 1f, 0f))
        all = then(all, towardsGrey(1 + saturation / 100f))
        all = then(all, turned(Math.toRadians(hue * 0.9)))
        val f = fade / 260f
        return then(all, floatArrayOf(1 - f, 0f, 0f, 0f, f * GREY, 0f, 1 - f, 0f, 0f, f * GREY, 0f, 0f, 1 - f, 0f, f * GREY, 0f, 0f, 0f, 1f, 0f))
    }

    companion object {
        private val PLAIN = StudioLook()
        private const val GREY = 154f
        private const val R = 0.2126f
        private const val G = 0.7152f
        private const val B = 0.0722f

        private fun light(value: Int) = 1 + value / 160f

        private fun scale(r: Float, g: Float, b: Float) =
            floatArrayOf(r, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        private fun towardsGrey(s: Float): FloatArray {
            val (r, g, b) = listOf(R * (1 - s), G * (1 - s), B * (1 - s))
            return floatArrayOf(r + s, g, b, 0f, 0f, r, g + s, b, 0f, 0f, r, g, b + s, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        }

        /** Every colour moved around the wheel, a grey staying as it is. */
        private fun turned(by: Double): FloatArray {
            val c = cos(by).toFloat()
            val s = sin(by).toFloat()
            return floatArrayOf(
                R + c * (1 - R) - s * R, G - c * G - s * G, B - c * B + s * (1 - B), 0f, 0f,
                R - c * R + s * 0.143f, G + c * (1 - G) + s * 0.140f, B - c * B - s * 0.283f, 0f, 0f,
                R - c * R - s * (1 - R), G - c * G + s * G, B + c * (1 - B) + s * B, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }

        /** [first], then [second]. */
        fun then(first: FloatArray, second: FloatArray): FloatArray = FloatArray(20) { i ->
            val row = i / 5 * 5
            val column = i % 5
            var sum = if (column == 4) second[row + 4] else 0f
            for (k in 0..3) sum += second[row + k] * first[k * 5 + column]
            sum
        }

        /** The [looks] one after another; null when they change nothing. */
        fun of(vararg looks: StudioLook): FloatArray? =
            looks.filterNot { it.plain }.map { it.matrix() }.reduceOrNull(::then)

        /** What [matrix] makes of the light [r], [g] and [b], from 0 to 1. */
        fun apply(matrix: FloatArray, r: Float, g: Float, b: Float): FloatArray = FloatArray(3) { i ->
            val at = i * 5
            (matrix[at] * r + matrix[at + 1] * g + matrix[at + 2] * b + matrix[at + 4] / 255f).coerceIn(0f, 1f)
        }

        /** [matrix] as a colour table that ffmpeg reads. */
        fun table(matrix: FloatArray): String = buildString {
            append("LUT_3D_SIZE ").append(TABLE).append('\n')
            val step = 1f / (TABLE - 1)
            for (b in 0 until TABLE) for (g in 0 until TABLE) for (r in 0 until TABLE) {
                val (x, y, z) = apply(matrix, r * step, g * step, b * step)
                append(String.format(Locale.ROOT, "%.5f %.5f %.5f\n", x, y, z))
            }
        }

        private const val TABLE = 33

        /** As dark as the blurred copy behind a clip. */
        val DIMMED: FloatArray = StudioVideoCommands.DIM.let { scale(it, it, it) }
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
