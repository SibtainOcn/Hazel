package com.hazel.android.download

/** Cut times typed as digits that fill from the right, like a timer: 1 → 0:01, 130 → 1:30, 12945 → 1:29:45. */
object CutTime {

    private const val MAX_DIGITS = 6

    /** The whole-second digits of [text], without leading zeros; a fraction is dropped. */
    fun digitsOf(text: String): String =
        text.substringBefore('.').filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)

    /** The digits after [old] became [new] in the field: typed digits are added at the end, a deleted character drops the last one. */
    fun edit(old: String, new: String): String {
        val digits = when {
            new.startsWith(old) -> digitsOf(old) + new.removePrefix(old).filter { it.isDigit() }
            old.length - new.length == 1 -> digitsOf(old).dropLast(1)
            else -> digitsOf(new)
        }
        return digits.trimStart('0').take(MAX_DIGITS)
    }

    /** [digits] as the field shows them; blank for none. */
    fun display(digits: String): String {
        if (digits.isEmpty()) return ""
        val padded = digits.padStart(3, '0')
        val seconds = padded.takeLast(2)
        val rest = padded.dropLast(2)
        val minutes = rest.takeLast(2)
        val hours = rest.dropLast(2)
        return if (hours.isEmpty()) "${minutes.toInt()}:$seconds" else "${hours.toInt()}:${minutes.padStart(2, '0')}:$seconds"
    }

    /** What the field holds once it is left: a valid time as it is, else its digits added up (94 s is 1:34), kept within [length] when known. */
    fun commit(text: String, length: Double): String {
        if (text.isBlank()) return text
        val seconds = parseTimestamp(text) ?: total(digitsOf(text))
        val kept = if (length > 0) seconds.coerceIn(0.0, length) else seconds.coerceAtLeast(0.0)
        return formatTimestamp(kept)
    }

    private fun total(digits: String): Double {
        val padded = digits.padStart(6, '0')
        val hours = padded.dropLast(4).toInt()
        val minutes = padded.takeLast(4).take(2).toInt()
        val seconds = padded.takeLast(2).toInt()
        return hours * 3600.0 + minutes * 60 + seconds
    }
}
