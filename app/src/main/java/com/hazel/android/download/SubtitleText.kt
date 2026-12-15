package com.hazel.android.download

import java.util.Locale

/** Subtitle text rewritten in Kotlin, where the bundled ffmpeg would read it wrong or not at all. */
internal object SubtitleText {

    private val CUE_TIME = Regex("""((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})\s*-->\s*((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})""")
    private val INLINE_TIME = Regex("""<(?:\d+:)?\d{1,2}:\d{2}\.\d{3}>""")
    private val TAG = Regex("""</?([a-zA-Z]+)[^>]*>""")
    private val KEPT_TAGS = setOf("i", "b", "u")
    private const val FLASH_SECONDS = 0.05
    private const val EMOJI_STYLE = '\uFE0F'
    private val EMOJI = 0x1F000..0x1FAFF

    /**
     * WebVTT as SRT, tags other than italic, bold and underline dropped. Rolling auto captions
     * (inline word times) repeat the line before in every cue and add near-zero cues between
     * them; those are dropped so each line shows once.
     */
    fun vttToSrt(text: String): String {
        val blocks = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').trim().split(Regex("\n{2,}"))
        val rolling = INLINE_TIME.containsMatchIn(text)
        val out = StringBuilder()
        var index = 0
        var shown = emptySet<String>()
        for (block in blocks) {
            val lines = block.lines()
            val timing = lines.indexOfFirst { CUE_TIME.containsMatchIn(it) }
            if (timing < 0) continue
            val match = CUE_TIME.find(lines[timing]) ?: continue
            val from = seconds(match.groupValues[1]) ?: continue
            val to = seconds(match.groupValues[2]) ?: continue
            var body = lines.drop(timing + 1).map(::cleanLine).filter { it.isNotBlank() }
            if (rolling) {
                if (to - from < FLASH_SECONDS) continue
                val previous = shown
                shown = body.toSet()
                body = body.filterNot { it in previous }
            }
            if (body.isEmpty()) continue
            out.append(++index).append('\n')
                .append(stamp(from, ',')).append(" --> ").append(stamp(to, ',')).append('\n')
            body.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString()
    }

    /**
     * ASS or SSA [text] cut to [start]..[end] seconds: events outside are dropped, the rest
     * clipped and shifted to begin at zero. Every other line stays as it is.
     */
    fun cutAss(text: String, start: Double, end: Double): String =
        text.removePrefix("﻿").replace("\r\n", "\n").lines().mapNotNull { line ->
            if (!line.startsWith("Dialogue:")) return@mapNotNull line
            val fields = line.removePrefix("Dialogue:").split(',', limit = 4)
            if (fields.size < 4) return@mapNotNull line
            val from = seconds(fields[1].trim()) ?: return@mapNotNull line
            val to = seconds(fields[2].trim()) ?: return@mapNotNull line
            if (to <= start || from >= end) return@mapNotNull null
            "Dialogue:" + fields[0] + "," + assStamp(maxOf(from, start) - start) + "," +
                assStamp(minOf(to, end) - start) + "," + fields[3]
        }.joinToString("\n")

    private fun cleanLine(line: String): String =
        TAG.replace(INLINE_TIME.replace(line, "")) { m -> if (m.groupValues[1].lowercase(Locale.ROOT) in KEPT_TAGS) m.value.lowercase(Locale.ROOT) else "" }
            .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .trim()

    /** [text] without pictographic emoji and their colour selector; music notes and joiners stay. */
    fun withoutEmoji(text: String): String {
        if (text.none { it.isSurrogate() || it == EMOJI_STYLE }) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp != EMOJI_STYLE.code && cp !in EMOJI) out.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    /** Whether SRT, or ASS when [ass], has a line to show. */
    fun hasCues(text: String, ass: Boolean): Boolean =
        if (ass) text.lineSequence().any { it.startsWith("Dialogue:") && it.split(',', limit = 10).getOrNull(9)?.isNotBlank() == true }
        else text.lineSequence().any { CUE_TIME.containsMatchIn(it) }

    /** "1:02:03.250", "02:03,250" or ASS's "1:02:03.25" in seconds. */
    internal fun seconds(stamp: String): Double? {
        val parts = stamp.replace(',', '.').split(':')
        return try {
            when (parts.size) {
                3 -> parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toDouble()
                2 -> parts[0].toLong() * 60 + parts[1].toDouble()
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun stamp(value: Double, separator: Char): String {
        val millis = Math.round(value.coerceAtLeast(0.0) * 1000)
        return "%02d:%02d:%02d%c%03d".format(
            Locale.ROOT, millis / 3_600_000, millis / 60_000 % 60, millis / 1000 % 60, separator, millis % 1000
        )
    }

    private fun assStamp(value: Double): String {
        val centis = Math.round(value.coerceAtLeast(0.0) * 100)
        return "%d:%02d:%02d.%02d".format(Locale.ROOT, centis / 360_000, centis / 6000 % 60, centis / 100 % 60, centis % 100)
    }
}
