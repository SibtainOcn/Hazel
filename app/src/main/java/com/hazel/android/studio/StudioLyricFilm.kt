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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/** The lyrics of a video as its pictures, drawn as they are asked for and only as large as they are shown. */
class StudioLyricFilm private constructor(
    private val art: StudioArt, private val clips: List<StudioClip>, private val canvas: StudioCanvas, private val look: FloatArray?,
    override val x: Int, override val y: Int, override val width: Int, override val height: Int
) : StudioMoving {

    override fun shows(from: Int, until: Int): Boolean = clips.any { canvas.frames(it.startUs) < until && canvas.frames(it.endUs) > from }

    override fun write(from: Int, until: Int, to: OutputStream) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val sheet = Canvas(bitmap)
            sheet.translate(-x.toFloat(), -y.toFloat())
            val pixels = IntArray(width * height)
            val bytes = ByteArray(pixels.size * 4)
            val ints = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
            var last: List<Any?> = clips.map { null }
            for (frame in from until until) {
                val us = (frame * 1_000_000L + canvas.rate - 1) / canvas.rate
                val now = clips.map { art.lyrics.look(it, us) }
                if (now != last) {
                    last = now
                    bitmap.eraseColor(Color.TRANSPARENT)
                    clips.forEach { art.draw(sheet, it, it.place, us, canvas.width.toFloat(), canvas.height.toFloat(), look) }
                    // Colours as they are, not dimmed by how clear they are: ffmpeg takes both only this way.
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    ints.rewind()
                    ints.put(pixels)
                }
                to.write(bytes)
            }
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        fun of(art: StudioArt, project: StudioProject, canvas: StudioCanvas): StudioLyricFilm? {
            val clips = project.lyrics
            if (clips.isEmpty()) return null
            val (w, h) = canvas.width.toFloat() to canvas.height.toFloat()
            val (left, top, right, bottom) = StudioArt.reach(clips.map { art.spot(it, it.place, 1f, w, h) }, min(w, h) * 0.03f * clips.maxOf { it.place.zoom }.coerceAtLeast(1f) + 2, canvas.width, canvas.height) ?: return null
            return StudioLyricFilm(art, clips, canvas, StudioLook.of(project.look), left, top, right - left, bottom - top)
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
