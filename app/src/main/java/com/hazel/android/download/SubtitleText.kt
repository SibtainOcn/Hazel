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

/** A caption line and when it shows, in milliseconds. */
data class TimedLine(val startMs: Long, val endMs: Long, val text: String)

/** Subtitle text rewritten in Kotlin, where the bundled ffmpeg would read it wrong or not at all. */
internal object SubtitleText {

    private val CUE_TIME = Regex("""((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})\s*-->\s*((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})""")
    private val INLINE_TIME = Regex("""<(?:\d+:)?\d{1,2}:\d{2}\.\d{3}>""")
    private val TAG = Regex("""</?([a-zA-Z]+)[^>]*>""")
    private val KEPT_TAGS = setOf("i", "b", "u")
    private val TTML_PARAGRAPH = Regex("""<(?:[\w-]+:)?p\b([^>]*)>(.*?)</(?:[\w-]+:)?p\s*>""", RegexOption.DOT_MATCHES_ALL)
    private val TTML_BREAK = Regex("""<(?:[\w-]+:)?br\b[^>]*>""")
    private val WHITESPACE = Regex("""\s+""")
    private val TTML_TICK_RATE = Regex("""tickRate\s*=\s*"(\d+)"""")
    private val TTML_FRAME_RATE = Regex("""frameRate\s*=\s*"(\d+(?:\.\d+)?)"""")
    private val TTML_OFFSET = Regex("""(\d+(?:\.\d+)?)(h|ms|m|s|f|t)""")
    private val NUMERIC_ENTITY = Regex("""&#(x[0-9a-fA-F]+|\d+);""")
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

    /** TTML or DFXP as SRT: each timed paragraph one cue, line breaks kept, styling dropped. */
    fun ttmlToSrt(text: String): String {
        val tickRate = TTML_TICK_RATE.find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        val frameRate = TTML_FRAME_RATE.find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 } ?: 30.0
        val out = StringBuilder()
        var index = 0
        for (p in TTML_PARAGRAPH.findAll(text)) {
            val attrs = p.groupValues[1]
            fun attr(name: String) = Regex("""\b$name\s*=\s*"([^"]*)"""").find(attrs)?.groupValues?.get(1)
            val from = attr("begin")?.let { ttmlSeconds(it, tickRate, frameRate) } ?: continue
            val to = attr("end")?.let { ttmlSeconds(it, tickRate, frameRate) }
                ?: attr("dur")?.let { ttmlSeconds(it, tickRate, frameRate) }?.let { from + it }
                ?: continue
            if (to <= from) continue
            val body = TTML_BREAK.replace(WHITESPACE.replace(p.groupValues[2], " "), "\n").let { TAG.replace(it, "") }
                .lines().map { decodeEntities(it).trim() }.filter { it.isNotEmpty() }
            if (body.isEmpty()) continue
            out.append(++index).append('\n')
                .append(stamp(from, ',')).append(" --> ").append(stamp(to, ',')).append('\n')
            body.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString()
    }

    /** A TTML time: clock ("00:01:02.5", "00:01:02:12" frames) or offset ("62.5s", "1500ms", "625000t"). */
    internal fun ttmlSeconds(value: String, tickRate: Double, frameRate: Double): Double? {
        val v = value.trim()
        TTML_OFFSET.matchEntire(v)?.let { m ->
            val n = m.groupValues[1].toDoubleOrNull() ?: return null
            return when (m.groupValues[2]) {
                "h" -> n * 3600
                "m" -> n * 60
                "s" -> n
                "ms" -> n / 1000
                "f" -> n / frameRate
                else -> n / tickRate
            }
        }
        val parts = v.split(':')
        return try {
            when (parts.size) {
                3 -> parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toDouble()
                4 -> parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toLong() + parts[3].toDouble() / frameRate
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun decodeEntities(line: String): String =
        NUMERIC_ENTITY.replace(line) { m ->
            val raw = m.groupValues[1]
            val cp = if (raw.startsWith("x", ignoreCase = true)) raw.drop(1).toIntOrNull(16) else raw.toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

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

    /**
     * SRT whose cues show one after another: a cue still on screen when the next one starts
     * ends there. Burned overlapping lines stack newest on top, so rolling auto captions read
     * upside down. Cues that start together stay together.
     */
    fun inOrder(srt: String): String {
        data class Cue(val from: Double, var to: Double, val body: List<String>)
        val cues = srt.replace("\r\n", "\n").trim().split(Regex("\n{2,}")).mapNotNull { block ->
            val lines = block.lines()
            val timing = lines.indexOfFirst { CUE_TIME.containsMatchIn(it) }
            if (timing < 0) return@mapNotNull null
            val match = CUE_TIME.find(lines[timing]) ?: return@mapNotNull null
            val from = seconds(match.groupValues[1]) ?: return@mapNotNull null
            val to = seconds(match.groupValues[2]) ?: return@mapNotNull null
            Cue(from, to, lines.drop(timing + 1).filter { it.isNotBlank() })
        }.sortedBy { it.from }
        for (i in 0 until cues.size - 1) {
            val next = cues.subList(i + 1, cues.size).firstOrNull { it.from > cues[i].from } ?: continue
            if (next.from < cues[i].to) cues[i].to = next.from
        }
        val out = StringBuilder()
        cues.filter { it.body.isNotEmpty() && it.to > it.from }.forEachIndexed { index, cue ->
            out.append(index + 1).append('\n')
                .append(stamp(cue.from, ',')).append(" --> ").append(stamp(cue.to, ',')).append('\n')
            cue.body.forEach { out.append(it).append('\n') }
            out.append('\n')
        }
        return out.toString()
    }

    /** SRT as timed lines, in milliseconds, with the kept tags taken out for plain drawing. */
    fun srtLines(srt: String): List<TimedLine> =
        srt.replace("\r\n", "\n").trim().split(Regex("\n{2,}")).mapNotNull { block ->
            val lines = block.lines()
            val timing = lines.indexOfFirst { CUE_TIME.containsMatchIn(it) }
            if (timing < 0) return@mapNotNull null
            val match = CUE_TIME.find(lines[timing]) ?: return@mapNotNull null
            val from = seconds(match.groupValues[1]) ?: return@mapNotNull null
            val to = seconds(match.groupValues[2]) ?: return@mapNotNull null
            val text = lines.drop(timing + 1).map { TAG.replace(it, "").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            TimedLine(Math.round(from * 1000), Math.round(to * 1000), text).takeIf { text.isNotEmpty() && it.endMs > it.startMs }
        }.sortedBy { it.startMs }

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

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
