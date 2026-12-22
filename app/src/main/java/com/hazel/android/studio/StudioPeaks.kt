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

import com.hazel.android.util.Processes
import java.io.File
import java.io.InputStream

/**
 * A song's loudness over time, one byte per [bucketUs], with coarser levels on top (each the louder
 * of two below it), so the loudest point of any stretch is found in a step or two at any zoom.
 */
class StudioPeaks private constructor(val bucketUs: Long, private val levels: List<ByteArray>, val complete: Boolean) {

    private val count = levels[0].size

    /** The loudest point (0..255) from [fromUs] to [toUs]; -1 where the song is not read yet. */
    fun peak(fromUs: Long, toUs: Long): Int {
        val first = (fromUs.coerceAtLeast(0) / bucketUs).toInt()
        if (first >= count) return if (complete) 0 else -1
        val end = ((toUs + bucketUs - 1) / bucketUs).coerceIn(first + 1L, count.toLong()).toInt()
        val level = (31 - Integer.numberOfLeadingZeros(end - first)).coerceAtMost(levels.size - 1)
        val bytes = levels[level]
        var max = 0
        for (i in (first shr level)..((end - 1) shr level)) max = maxOf(max, bytes[i].toInt() and 0xFF)
        return max
    }

    companion object {
        /** Buckets kept for one song at most, so an hour costs no more memory than a few minutes. */
        private const val MAX_BUCKETS = 60_000
        private const val EMIT_EVERY_NS = 400_000_000L

        fun of(base: ByteArray, count: Int, bucketUs: Long, complete: Boolean): StudioPeaks {
            val levels = mutableListOf(base.copyOf(count))
            while (levels.last().size > 1) {
                val below = levels.last()
                levels += ByteArray((below.size + 1) / 2) { i ->
                    maxOf(below[2 * i].toInt() and 0xFF, below.getOrElse(2 * i + 1) { 0 }.toInt() and 0xFF).toByte()
                }
            }
            return StudioPeaks(bucketUs, levels, complete)
        }

        private fun bucketFor(durationUs: Long): Long = maxOf(10_000L, durationUs / MAX_BUCKETS / 1000 * 1000 + 1000)

        /**
         * Growing pictures of [sound] (16-bit samples at [StudioCommands.PEAK_RATE]), the last one
         * complete, for as long as [wanted].
         */
        fun read(
            sound: InputStream, durationUs: Long, wanted: () -> Boolean = { true }, bucketUs: Long = bucketFor(durationUs), onPeaks: (StudioPeaks) -> Unit
        ) {
            val perBucket = (bucketUs * StudioCommands.PEAK_RATE / 1_000_000).toInt()
            var buckets = ByteArray((durationUs / bucketUs + 64).toInt())
            var count = 0
            var open = 0
            var inBucket = 0
            fun close() {
                if (count == buckets.size) buckets = buckets.copyOf(buckets.size * 2)
                buckets[count++] = (open * 255 / 32768).toByte()
                open = 0
                inBucket = 0
            }
            val buffer = ByteArray(32 * 1024)
            var held = 0
            var emitted = System.nanoTime()
            while (true) {
                if (!wanted()) return
                val read = sound.read(buffer, held, buffer.size - held)
                if (read < 0) break
                val filled = held + read
                var i = 0
                while (i + 1 < filled) {
                    val sample = (buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)
                    open = maxOf(open, if (sample < 0) -sample else sample)
                    if (++inBucket == perBucket) close()
                    i += 2
                }
                held = filled - i
                if (held > 0) buffer[0] = buffer[i]
                val now = System.nanoTime()
                if (now - emitted >= EMIT_EVERY_NS) {
                    emitted = now
                    onPeaks(of(buckets, count, bucketUs, complete = false))
                }
            }
            if (inBucket > 0 || count == 0) close()
            onPeaks(of(buckets, count, bucketUs, complete = true))
        }

        /** Reads [source]'s waveform from [input], or only that of a [stretch] of it. */
        internal fun of(
            source: StudioSource, ffmpeg: String, libraries: String, input: StudioInput, stretch: StudioStretch? = null,
            wanted: () -> Boolean, onPeaks: (StudioPeaks) -> Unit
        ) {
            val audio = source.audio ?: return
            val process = Processes.startWithErrorTo(
                StudioEngine.builder(StudioCommands.peaks(ffmpeg, input.args, audio, stretch), libraries), File("/dev/null"), input.start
            )
            try {
                process.inputStream.use { sound ->
                    if (stretch == null) read(sound, source.durationUs, wanted, onPeaks = onPeaks)
                    else read(sound, stretch.toUs - stretch.fromUs, wanted, stretch.bucketUs, onPeaks)
                }
            } finally {
                Processes.kill(process)
            }
        }
    }
}

// Hazel by SibtainOcn · https://github.com/SibtainOcn/Hazel
