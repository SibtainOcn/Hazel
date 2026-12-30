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

import kotlin.math.abs

/** Cut times typed as digits that fill from the right, like a timer: 1 → 0:01, 130 → 1:30, 12945 → 1:29:45; past six digits more are ignored. */
object CutTime {

    private const val MAX_DIGITS = 6
    private const val REST_SLACK_MS = 50L

    /** Whether [positionMs] is where the preview rests, [lead] seconds before [end], so an end set there only creeps back. */
    fun restsBeforeEnd(positionMs: Long, start: Double, end: Double, lead: Double): Boolean =
        abs(positionMs - (maxOf(start, end - lead) * 1000).toLong()) <= REST_SLACK_MS

    /** The whole-second digits of [text], without leading zeros; a fraction is dropped. */
    fun digitsOf(text: String): String =
        text.substringBefore('.').filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)

    /**
     * The digits after [old] became [new] in the field: typed digits are added at the end, a backspace drops a fraction,
     * else the last digit. A backspace on a time that was not [typed] there clears it.
     */
    fun edit(old: String, new: String, typed: Boolean = true): String {
        val digits = when {
            !typed && new == old.dropLast(1) -> ""
            new.startsWith(old) -> digitsOf(old) + new.removePrefix(old).filter { it.isDigit() }
            new == old.dropLast(1) -> if ('.' in old) digitsOf(old) else digitsOf(old).dropLast(1)
            else -> digitsOf(new)
        }
        return digits.trimStart('0').take(MAX_DIGITS)
    }

    /** Whether [new] adds a digit to a field that already holds all it can take. */
    fun isFull(old: String, new: String): Boolean =
        new.startsWith(old) && new.length > old.length && new.removePrefix(old).any { it.isDigit() } &&
            digitsOf(old).length >= MAX_DIGITS

    /** Whether [text] reaches past [length], so leaving the field brings it back to the length. */
    fun pastLength(text: String, length: Double): Boolean =
        length > 0 && text.isNotBlank() && (parseTimestamp(text) ?: total(digitsOf(text))) > length + 0.0005

    /** [digits] as the field shows them, in the shape of [length] when known so typing never reshapes the time; blank for none. */
    fun display(digits: String, length: Double = 0.0): String {
        if (digits.isEmpty()) return ""
        val shape = TimeShape.of(length)
        val padded = digits.padStart(6, '0')
        val seconds = padded.takeLast(2)
        val minutes = padded.takeLast(4).take(2)
        val hours = padded.dropLast(4).trimStart('0')
        return if (hours.isNotEmpty() || shape.hourDigits > 0) {
            "${hours.padStart(shape.hourDigits.coerceAtLeast(1), '0')}:$minutes:$seconds"
        } else {
            "${minutes.trimStart('0').padStart(shape.minuteDigits, '0')}:$seconds"
        }
    }

    /**
     * What the field holds once it is left: a valid time as it is, else its digits added up (94 s is 1:34), kept
     * within [length] when known; an empty field takes [blank] when given.
     */
    fun commit(text: String, length: Double, blank: Double? = null): String {
        if (text.isBlank()) return blank?.let { commit(formatTimestamp(it), length) } ?: text
        val seconds = parseTimestamp(text) ?: total(digitsOf(text))
        val kept = if (length > 0) seconds.coerceIn(0.0, length) else seconds.coerceAtLeast(0.0)
        return formatTimestamp(kept, length)
    }

    private fun total(digits: String): Double {
        val padded = digits.padStart(6, '0')
        val hours = padded.dropLast(4).toInt()
        val minutes = padded.takeLast(4).take(2).toInt()
        val seconds = padded.takeLast(2).toInt()
        return hours * 3600.0 + minutes * 60 + seconds
    }
}
