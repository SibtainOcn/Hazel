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

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What is cut off each side, as shares of the whole picture. */
data class StudioCrop(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    val width: Float get() = 1f - left - right
    val height: Float get() = 1f - top - bottom

    /**
     * Moved by [dx] and [dy] shares of the picture, or only its [corner] (0 top left, 1 top right,
     * 2 bottom left, 3 bottom right; -1 for none). [shape] is the width for each height it is held to, in shares; 0 for any.
     */
    fun dragged(corner: Int, dx: Float, dy: Float, shape: Float): StudioCrop {
        if (corner < 0) {
            val x = dx.coerceIn(-left, right)
            val y = dy.coerceIn(-top, bottom)
            return StudioCrop(left + x, top + y, right - x, bottom - y)
        }
        val fromLeft = corner % 2 == 0
        val fromTop = corner < 2
        val mostW = if (fromLeft) 1 - right else 1 - left
        val mostH = if (fromTop) 1 - bottom else 1 - top
        var w = (width + if (fromLeft) -dx else dx).coerceIn(min(LEAST, mostW), mostW)
        var h = (height + if (fromTop) -dy else dy).coerceIn(min(LEAST, mostH), mostH)
        if (shape > 0f) {
            w = w.coerceAtLeast(LEAST * shape).coerceAtMost(min(mostW, mostH * shape))
            h = w / shape
        }
        return StudioCrop(
            if (fromLeft) 1 - right - w else left, if (fromTop) 1 - bottom - h else top,
            if (fromLeft) right else 1 - left - w, if (fromTop) bottom else 1 - top - h
        )
    }

    companion object {
        /** The smallest share of a side that is kept. */
        const val LEAST = 0.12f

        /** The largest middle part of a picture of [aspect] that has the shape [wanted]. */
        fun ofShape(wanted: Float, aspect: Float): StudioCrop {
            val share = wanted / aspect
            val w = min(1f, share)
            val h = min(1f, 1f / share)
            return StudioCrop((1 - w) / 2, (1 - h) / 2, (1 - w) / 2, (1 - h) / 2)
        }
    }
}

/**
 * How a clip sits in the video, in shares of it, so it means the same on the preview and in the file.
 * A picture is mirrored first, then cropped, then turned around its middle.
 */
data class StudioPlace(
    /** The middle's distance from the video's middle. */
    val x: Float = 0f,
    val y: Float = 0f,
    /** 1 fits the video. */
    val zoom: Float = 1f,
    /** Degrees, clockwise. */
    val turn: Float = 0f,
    val quarters: Int = 0,
    val mirrored: Boolean = false,
    val crop: StudioCrop = StudioCrop()
) {
    companion object {
        const val LEAST_ZOOM = 0.15f
        const val MOST_ZOOM = 6f
    }
}

/** A placed clip in pixels of a video. [crop] is what of it is shown in the box of [width] by [height]. */
data class StudioSpot(
    val crop: StudioCrop,
    val mirrored: Boolean,
    val width: Float,
    val height: Float,
    val centerX: Float,
    val centerY: Float,
    val degrees: Float
) {
    private val cos = cos(Math.toRadians(degrees.toDouble())).toFloat()
    private val sin = sin(Math.toRadians(degrees.toDouble())).toFloat()

    /** Where the point at shares [u] and [v] of the whole picture lands. */
    fun at(u: Float, v: Float): Pair<Float, Float> {
        val x = (((if (mirrored) 1 - u else u) - crop.left) / crop.width - 0.5f) * width
        val y = ((v - crop.top) / crop.height - 0.5f) * height
        return out(x, y)
    }

    /** Where the point at shares [u] and [v] of the shown box lands, and [shares] back. */
    fun on(u: Float, v: Float): Pair<Float, Float> = out((u - 0.5f) * width, (v - 0.5f) * height)

    fun shares(x: Float, y: Float): Pair<Float, Float> = into(x, y).let { (inX, inY) -> inX / width + 0.5f to inY / height + 0.5f }

    fun holds(x: Float, y: Float): Boolean {
        val (inX, inY) = into(x, y)
        return abs(inX) <= width / 2 && abs(inY) <= height / 2
    }

    /** Leaves nothing of a video of [w] by [h] empty; a hair at the edge is no matter. */
    fun fills(w: Float, h: Float): Boolean {
        val near = 0.004f
        return listOf(near, 1 - near).all { u -> listOf(near, 1 - near).all { v -> holds(w * u, h * v) } }
    }

    /** From the box's own middle and direction to the video's pixels, and [into] back. */
    private fun out(x: Float, y: Float) = centerX + x * cos - y * sin to centerY + x * sin + y * cos

    private fun into(x: Float, y: Float): Pair<Float, Float> {
        val dx = x - centerX
        val dy = y - centerY
        return dx * cos + dy * sin to dy * cos - dx * sin
    }

    /**
     * The same spot without what falls outside a video of [w] by [h], so a clip zoomed far in is
     * never scaled up whole. Null when nothing of it shows.
     */
    fun visible(w: Int, h: Int): StudioSpot? {
        val corners = listOf(into(0f, 0f), into(w.toFloat(), 0f), into(0f, h.toFloat()), into(w.toFloat(), h.toFloat()))
        val left = max(-width / 2, corners.minOf { it.first } - SPARE)
        val right = min(width / 2, corners.maxOf { it.first } + SPARE)
        val top = max(-height / 2, corners.minOf { it.second } - SPARE)
        val bottom = min(height / 2, corners.maxOf { it.second } + SPARE)
        if (right - left < 1f || bottom - top < 1f) return null
        val (cx, cy) = out((left + right) / 2, (top + bottom) / 2)
        return copy(
            crop = StudioCrop(
                crop.left + (left / width + 0.5f) * crop.width,
                crop.top + (top / height + 0.5f) * crop.height,
                crop.right + (0.5f - right / width) * crop.width,
                crop.bottom + (0.5f - bottom / height) * crop.height
            ),
            width = right - left, height = bottom - top, centerX = cx, centerY = cy
        )
    }

    private companion object {
        const val SPARE = 2f
    }
}

/** The shape of the video and where its clips go. The preview and the export both ask here. */
object StudioFrame {

    /** The most pixels on the short and on the long side: the largest frame H.264 has a level for, which phones play. */
    const val SHORT_SIDE = 2160
    private const val LONG_SIDE = 4096
    private const val LEAST_SIDE = 240
    /** How much of the video a layer of zoom 1 fills. */
    const val OVER = 0.42f

    /** [place] for a picture of [aspect], in a video of [width] by [height]: the largest box that fits, then zoomed. */
    fun spot(place: StudioPlace, aspect: Float, width: Float, height: Float): StudioSpot {
        val shape = aspect * place.crop.width / place.crop.height
        // On its side the box has to fit the other way round.
        val w = if (place.quarters % 2 == 0) min(width, height * shape) else min(height, width * shape)
        return StudioSpot(
            place.crop, place.mirrored, w * place.zoom, w / shape * place.zoom,
            width * (0.5f + place.x), height * (0.5f + place.y), place.turn + 90f * place.quarters
        )
    }

    /** [spot] for a layer in front of the main row, which is smaller to begin with. */
    fun over(place: StudioPlace, aspect: Float, width: Float, height: Float): StudioSpot =
        spot(place, aspect, width * OVER, height * OVER).copy(centerX = width * (0.5f + place.x), centerY = height * (0.5f + place.y))

    /** The video's size for [aspect] and a short side, in even numbers. */
    fun size(aspect: Float, shortSide: Int): Pair<Int, Int> {
        val long = max(aspect, 1 / aspect)
        val short = shortSide.coerceIn(LEAST_SIDE, SHORT_SIDE).toFloat().coerceAtMost(LONG_SIDE / long)
        val a = even(short)
        val b = even(short * long)
        return if (aspect >= 1f) b to a else a to b
    }

    private fun even(side: Float) = (side / 2).roundToInt().coerceAtLeast(8) * 2
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
