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

package com.hazel.android.metadata

import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Reads what a picture's metadata blocks say, and edits the one that can be split: EXIF. A block that
 * makes no sense is reported by name and can only be removed whole.
 */
internal object PictureTags {

    class Exif(val orientation: Int, val found: List<Found>, val readable: Boolean = true)

    private const val MAX_ENTRIES = 1000
    private const val MAX_TEXT = 4096
    private val TYPE_SIZE = intArrayOf(0, 1, 1, 2, 4, 8, 1, 1, 2, 4, 8, 4, 8)

    private enum class Place { MAIN, PREVIEW, PHOTO, GPS, INTEROP }

    private class Entry(val place: Place, val at: Int, val tag: Int, val type: Int, val count: Int, val value: Int, val bytes: Int)

    private val LAYOUT = setOf(
        0x0100, 0x0101, 0x0102, 0x0103, 0x0106, 0x0111, 0x0112, 0x0115, 0x0116, 0x0117, 0x011A, 0x011B, 0x011C, 0x0128, 0x0153,
        0x0201, 0x0202, 0x0211, 0x0212, 0x0213, 0x0214, 0x8769, 0x8825, 0xA005, 0x9000, 0x9101, 0x9102, 0xA000, 0xA001, 0xA002, 0xA003, 0xEA1C
    )
    private val KINDS = mapOf(
        0x010D to Detail.TITLE, 0x010E to Detail.DESCRIPTION, 0x010F to Detail.CAMERA, 0x0110 to Detail.CAMERA, 0x011D to Detail.TITLE,
        0x0131 to Detail.SOFTWARE, 0x0132 to Detail.EDITED, 0x013B to Detail.AUTHOR, 0x013C to Detail.SOFTWARE,
        0x8298 to Detail.COPYRIGHT, 0x829A to Detail.CAMERA, 0x829D to Detail.CAMERA, 0x8827 to Detail.CAMERA,
        0x9003 to Detail.TAKEN, 0x9004 to Detail.TAKEN, 0x9010 to Detail.EDITED, 0x9011 to Detail.TAKEN, 0x9012 to Detail.TAKEN,
        0x9286 to Detail.DESCRIPTION, 0x9290 to Detail.EDITED, 0x9291 to Detail.TAKEN, 0x9292 to Detail.TAKEN,
        0x9C9B to Detail.TITLE, 0x9C9C to Detail.DESCRIPTION, 0x9C9D to Detail.AUTHOR, 0x9C9E to Detail.GENRE, 0x9C9F to Detail.TITLE,
        0xA430 to Detail.AUTHOR, 0xA431 to Detail.SERIAL, 0xA432 to Detail.LENS, 0xA433 to Detail.LENS, 0xA434 to Detail.LENS, 0xA435 to Detail.SERIAL,
        0xA436 to Detail.TITLE, 0xA437 to Detail.AUTHOR, 0xA438 to Detail.AUTHOR, 0xA439 to Detail.SOFTWARE, 0xA43A to Detail.SOFTWARE,
        0xA43B to Detail.SOFTWARE, 0xA43C to Detail.SOFTWARE, 0xC614 to Detail.CAMERA, 0xC62F to Detail.SERIAL
    )
    private val TEXTS = setOf(
        Detail.LENS, Detail.SERIAL, Detail.SOFTWARE, Detail.AUTHOR, Detail.COPYRIGHT, Detail.TITLE, Detail.DESCRIPTION, Detail.GENRE
    )
    /** Settings of the shot: numbers that name nobody and no place. */
    private val VALUES = setOf(0x4746, 0x4749, 0x8822, 0x8824, 0x8828, 0x9214, 0xA40A, 0xA40C, 0xA420, 0xA460, 0xA461, 0xA462, 0xA500) +
        (0x882A..0x8835) + (0x9201..0x920A) + (0x9400..0x9405) + (0xA20B..0xA217) + (0xA300..0xA302) + (0xA401..0xA409)

    private class Tiff(val data: ByteArray) {
        val b: ByteBuffer = ByteBuffer.wrap(data)
        val directories = LinkedHashMap<Place, Int>()
        val entries = ArrayList<Entry>()

        init {
            b.order(when (data[0].toInt().toChar()) {
                'I' -> ByteOrder.LITTLE_ENDIAN
                'M' -> ByteOrder.BIG_ENDIAN
                else -> throw IllegalArgumentException()
            })
            require(b.getShort(2).toInt() == 42)
            val next = directory(Place.MAIN, b.getInt(4))
            pointer(Place.MAIN, 0x8769)?.let { directory(Place.PHOTO, it) }
            pointer(Place.MAIN, 0x8825)?.let { directory(Place.GPS, it) }
            pointer(Place.PHOTO, 0xA005)?.let { directory(Place.INTEROP, it) }
            if (next != 0) directory(Place.PREVIEW, next)
            require(Place.MAIN in directories)
        }

        private fun pointer(place: Place, tag: Int) = of(place, tag)?.let(::number)?.toInt()

        private fun directory(place: Place, at: Int): Int {
            if (at < 8 || at + 2 > data.size) return 0
            val count = b.getShort(at).toInt() and 0xFFFF
            if (count > MAX_ENTRIES || at + 2 + count * 12 > data.size) return 0
            directories[place] = at
            for (i in 0 until count) {
                val e = at + 2 + i * 12
                val type = b.getShort(e + 2).toInt() and 0xFFFF
                val n = b.getInt(e + 4)
                val unit = TYPE_SIZE.getOrElse(type) { 0 }
                if (unit == 0 || n < 0) continue
                val bytes = n.toLong() * unit
                val value = if (bytes <= 4) (e + 8).toLong() else b.getInt(e + 8).toLong() and 0xFFFFFFFFL
                if (value + bytes <= data.size) entries += Entry(place, e, b.getShort(e).toInt() and 0xFFFF, type, n, value.toInt(), bytes.toInt())
            }
            val next = at + 2 + count * 12
            return if (next + 4 <= data.size) b.getInt(next) else 0
        }

        fun of(place: Place, tag: Int): Entry? = entries.firstOrNull { it.place == place && it.tag == tag }

        fun number(e: Entry): Long? = if (e.count == 0) null else when (e.type) {
            3 -> (b.getShort(e.value).toInt() and 0xFFFF).toLong()
            4 -> b.getInt(e.value).toLong() and 0xFFFFFFFFL
            1 -> (b.get(e.value).toInt() and 0xFF).toLong()
            else -> null
        }

        fun ratio(e: Entry, i: Int = 0): Double? {
            if (e.type != 5 && e.type != 10 || i >= e.count) return null
            val over = b.getInt(e.value + i * 8).toLong() and 0xFFFFFFFFL
            val under = b.getInt(e.value + i * 8 + 4).toLong() and 0xFFFFFFFFL
            return if (under == 0L) null else over.toDouble() / under
        }

        fun text(place: Place, tag: Int): String? {
            val e = of(place, tag) ?: return null
            val text = when {
                tag in 0x9C9B..0x9C9F -> String(data, e.value, minOf(e.bytes, MAX_TEXT), Charsets.UTF_16LE)
                tag == 0x9286 -> {
                    if (e.bytes <= 8) return null
                    val wide = String(data, e.value, 8, Charsets.ISO_8859_1).startsWith("UNICODE")
                    val charset = if (!wide) Charsets.UTF_8 else if (b.order() == ByteOrder.LITTLE_ENDIAN) Charsets.UTF_16LE else Charsets.UTF_16BE
                    String(data, e.value + 8, minOf(e.bytes - 8, MAX_TEXT), charset)
                }
                e.type == 2 -> String(data, e.value, minOf(e.bytes, MAX_TEXT), Charsets.UTF_8)
                else -> return null
            }
            return text.trim('\u0000', ' ').takeIf { it.isNotBlank() }
        }

        val taken: String? get() = text(Place.PHOTO, 0x9003) ?: text(Place.PHOTO, 0x9004)

        /** Null for what only describes how the picture is stored. */
        fun kindOf(e: Entry): Detail? = when {
            e.place == Place.INTEROP -> null
            // The satellites' own date and time.
            e.place == Place.GPS -> if (e.tag == 0x07 || e.tag == 0x1D) Detail.TAKEN else Detail.LOCATION
            e.tag in LAYOUT -> null
            e.tag in VALUES -> Detail.CAMERA_VALUES
            else -> KINDS[e.tag] ?: Detail.HIDDEN
        }

        fun preview(): IntRange? {
            val at = of(Place.PREVIEW, 0x0201)?.let(::number) ?: return null
            val length = of(Place.PREVIEW, 0x0202)?.let(::number) ?: return null
            return if (length > 0 && at + length <= data.size) at.toInt() until (at + length).toInt() else null
        }
    }

    private fun parse(tiff: ByteArray): Tiff? = try {
        Tiff(tiff)
    } catch (_: BufferUnderflowException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** An EXIF block starting at its TIFF header. */
    fun exif(tiff: ByteArray): Exif {
        val t = parse(tiff) ?: return Exif(1, listOf(Found(Detail.OTHER, name = "EXIF", opaque = true)), readable = false)
        val found = buildList {
            fun add(kind: Detail, value: String?) { if (value != null) add(Found(kind, value)) }

            if (t.entries.any { it.place == Place.GPS && it.tag != 0 && t.kindOf(it) == Detail.LOCATION }) {
                fun degrees(tag: Int, ref: Int, negative: Char): Double? {
                    val e = t.of(Place.GPS, tag) ?: return null
                    val d = t.ratio(e, 0) ?: return null
                    val value = d + (t.ratio(e, 1) ?: 0.0) / 60 + (t.ratio(e, 2) ?: 0.0) / 3600
                    return if (t.text(Place.GPS, ref)?.firstOrNull()?.uppercaseChar() == negative) -value else value
                }
                val lat = degrees(2, 1, 'S')
                val lon = degrees(4, 3, 'W')
                val place = if (lat != null && lon != null) FoundText.place(lat, lon) else null
                // Android leaves the entries in place and blanks their values when it hides a location.
                val stated = t.of(Place.GPS, 2) != null || t.of(Place.GPS, 4) != null
                add(Found(Detail.LOCATION, place ?: if (stated) "" else "GPS"))
            }
            val taken = t.taken
            val edited = t.text(Place.MAIN, 0x0132)
            add(Detail.TAKEN, taken?.let(FoundText::exifDate) ?: t.text(Place.GPS, 0x1D))
            if (edited != taken) add(Detail.EDITED, edited?.let(FoundText::exifDate))

            val make = t.text(Place.MAIN, 0x010F)
            val model = t.text(Place.MAIN, 0x0110) ?: t.text(Place.MAIN, 0xC614)
            val body = when {
                make == null || model != null && model.startsWith(make, ignoreCase = true) -> model
                else -> listOfNotNull(make, model).joinToString(" ")
            }
            val shot = listOfNotNull(
                body,
                t.of(Place.PHOTO, 0x829D)?.let { t.ratio(it) }?.let { "f/%.1f".format(Locale.ROOT, it) },
                t.of(Place.PHOTO, 0x829A)?.let { t.ratio(it) }?.takeIf { it > 0 }
                    ?.let { if (it < 1) "1/${Math.round(1 / it)} s" else "%.1f s".format(Locale.ROOT, it) },
                t.of(Place.PHOTO, 0x8827)?.let(t::number)?.let { "ISO $it" }
            )
            if (shot.isNotEmpty()) add(Found(Detail.CAMERA, shot.joinToString(", ")))
            t.entries.forEach { e ->
                val kind = t.kindOf(e)
                if (kind in TEXTS && (e.place == Place.MAIN || e.place == Place.PHOTO)) add(kind!!, t.text(e.place, e.tag))
            }
            if (t.entries.any { it.place == Place.PREVIEW }) {
                val inside = t.preview()?.let { String(t.data, it.first, it.last - it.first + 1, Charsets.ISO_8859_1) }.orEmpty()
                add(Found(Detail.PREVIEW, opaque = "Exif\u0000" in inside || "ns.adobe.com" in inside))
            }
            val own = t.entries.filter { it.place != Place.PREVIEW }
            val values = own.count { t.kindOf(it) == Detail.CAMERA_VALUES }
            if (values > 0) add(Found(Detail.CAMERA_VALUES, values.toString()))
            val hidden = own.filter { t.kindOf(it) == Detail.HIDDEN }.sumOf { it.bytes.toLong() }
            if (hidden > 0) add(Found(Detail.HIDDEN, FoundText.size(hidden), opaque = true))
        }
        return Exif(t.of(Place.MAIN, 0x0112)?.let(t::number)?.toInt()?.takeIf { it in 1..8 } ?: 1, found)
    }

    /**
     * [tiff] without the [removed] kinds, at the same length, so the offsets maker notes rely on still fit.
     * Null when nothing is left to keep.
     */
    fun edit(tiff: ByteArray, removed: Set<Detail>): ByteArray? {
        val t = parse(tiff.copyOf()) ?: return null
        val sameDates = t.text(Place.MAIN, 0x0132) == t.taken
        fun gone(e: Entry): Boolean {
            if (e.place == Place.PREVIEW && Detail.PREVIEW in removed) return true
            val kind = t.kindOf(e) ?: return false
            return kind in removed || kind == Detail.EDITED && sameDates && Detail.TAKEN in removed
        }
        val left = t.entries.filterNotTo(ArrayList(), ::gone)
        fun empty(place: Place) = left.none { it.place == place && !(place == Place.GPS && it.tag == 0) }
        if (empty(Place.INTEROP)) left.removeAll { it.place == Place.PHOTO && it.tag == 0xA005 }
        for ((place, pointer) in listOf(Place.PHOTO to 0x8769, Place.GPS to 0x8825)) if (empty(place)) {
            left.removeAll { it.place == place || it.place == Place.MAIN && it.tag == pointer }
        }
        if (left.isEmpty()) return null

        val kept = t.directories.filterKeys { it == Place.MAIN || !empty(it) }
        val rows = kept.mapValues { (place, _) -> left.filter { it.place == place }.map { tiff.copyOfRange(it.at, it.at + 12) } }
        val used = BooleanArray(tiff.size)
        fun use(from: Int, length: Int) = used.fill(true, from, minOf(from + length, used.size))
        use(0, 8)
        left.forEach { use(it.value, it.bytes) }
        kept.forEach { (place, at) -> use(at, 2 + rows.getValue(place).size * 12 + 4) }
        if (Place.PREVIEW in kept) t.preview()?.let { use(it.first, it.last - it.first + 1) }

        val out = t.data
        fun blank(range: IntRange) = range.forEach { if (it < out.size && !used[it]) out[it] = 0 }
        // Maker notes point at bytes this cannot see, so while they stay only what was removed is blanked.
        if (left.none { t.kindOf(it) == Detail.HIDDEN }) blank(out.indices) else {
            t.entries.filter(::gone).forEach { blank(it.value until it.value + it.bytes) }
            if (Place.PREVIEW !in kept) t.preview()?.let(::blank)
        }
        val b = ByteBuffer.wrap(out).order(t.b.order())
        kept.forEach { (place, at) ->
            val entries = rows.getValue(place)
            val before = ByteBuffer.wrap(tiff).order(t.b.order()).getShort(at).toInt() and 0xFFFF
            val end = at + 2 + entries.size * 12
            blank(end + 4 until at + 2 + before * 12 + 4)
            b.putShort(at, entries.size.toShort())
            entries.forEachIndexed { i, entry -> entry.copyInto(out, at + 2 + i * 12) }
            if (end + 4 <= out.size) b.putInt(end, if (place == Place.MAIN) kept[Place.PREVIEW] ?: 0 else 0)
        }
        return out
    }

    // ── XMP ──

    private const val XMP = "XMP"

    private fun xmpValue(text: String, name: String): String? =
        (Regex("""\b$name\s*=\s*["']([^"']*)["']""").find(text) ?: Regex("""<$name>\s*(?:<[^>]+>\s*)*([^<]+)""").find(text))
            ?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

    fun xmp(bytes: ByteArray): List<Found> {
        val text = String(bytes, Charsets.UTF_8)
        return buildList<Found> {
            if ("exif:GPSLatitude" in text || "exif:GPSLongitude" in text) {
                val lat = xmpValue(text, "exif:GPSLatitude")?.let(::xmpDegrees)
                val lon = xmpValue(text, "exif:GPSLongitude")?.let(::xmpDegrees)
                add(Found(Detail.LOCATION, if (lat != null && lon != null) FoundText.place(lat, lon).orEmpty() else ""))
            }
            val place = listOf("photoshop:City", "photoshop:State", "photoshop:Country").mapNotNull { xmpValue(text, it) }
            if (place.isNotEmpty()) add(Found(Detail.LOCATION, place.joinToString(", ")))
            xmpValue(text, "dc:creator")?.let { add(Found(Detail.AUTHOR, it)) }
            xmpValue(text, "dc:title")?.let { add(Found(Detail.TITLE, it)) }
            xmpValue(text, "dc:description")?.let { add(Found(Detail.DESCRIPTION, it)) }
            xmpValue(text, "dc:rights")?.let { add(Found(Detail.COPYRIGHT, it)) }
            xmpValue(text, "xmp:CreatorTool")?.let { add(Found(Detail.SOFTWARE, it)) }
        }.map { it.copy(holder = XMP) } + Found(Detail.OTHER, FoundText.size(bytes.size.toLong()), XMP, opaque = true)
    }

    /** "28,36.834N" or "28,36,50N". */
    private fun xmpDegrees(text: String): Double? {
        val parts = text.dropLast(1).split(',').map { it.trim().toDoubleOrNull() ?: return null }
        val value = parts.foldIndexed(0.0) { i, sum, part -> sum + part / Math.pow(60.0, i.toDouble()) }
        return if (text.last() in "SWsw") -value else value
    }

    // ── IPTC, inside a Photoshop block ──

    fun iptc(block: ByteArray): List<Found> {
        val values = HashMap<Int, MutableList<String>>()
        var i = 0
        while (i + 5 <= block.size) {
            // A dataset: 1C, record, number, length; only record 2 holds text for people.
            if (block[i].toInt() == 0x1C && block[i + 1].toInt() == 2) {
                val length = (block[i + 3].toInt() and 0xFF shl 8) or (block[i + 4].toInt() and 0xFF)
                if (length < 0x8000 && i + 5 + length <= block.size) {
                    val text = String(block, i + 5, length, Charsets.UTF_8).trim()
                    if (text.isNotBlank()) values.getOrPut(block[i + 2].toInt() and 0xFF) { mutableListOf() } += text
                    i += 5 + length
                    continue
                }
            }
            i++
        }
        fun of(vararg tags: Int) = tags.flatMap { values[it].orEmpty() }.joinToString(", ").takeIf { it.isNotBlank() }
        val name = if (values.isEmpty()) "Photoshop" else "IPTC"
        return buildList<Found> {
            of(92, 90, 95, 101)?.let { add(Found(Detail.LOCATION, it)) }
            of(80)?.let { add(Found(Detail.AUTHOR, it)) }
            of(5, 105)?.let { add(Found(Detail.TITLE, it)) }
            of(120)?.let { add(Found(Detail.DESCRIPTION, it)) }
            of(116)?.let { add(Found(Detail.COPYRIGHT, it)) }
        }.map { it.copy(holder = name) } + Found(Detail.OTHER, FoundText.size(block.size.toLong()), name, opaque = true)
    }

    // ── PNG text ──

    fun text(key: String, value: String): Found = when (key.lowercase(Locale.ROOT)) {
        "title" -> Found(Detail.TITLE, value)
        "author", "artist" -> Found(Detail.AUTHOR, value)
        "description", "comment" -> Found(Detail.DESCRIPTION, value)
        "copyright" -> Found(Detail.COPYRIGHT, value)
        "software" -> Found(Detail.SOFTWARE, value)
        "source" -> Found(Detail.CAMERA, value)
        "creation time" -> Found(Detail.TAKEN, value)
        else -> Found(Detail.OTHER, value, key)
    }

    /** The smallest EXIF block that still turns the picture upright. */
    fun orientationOnly(orientation: Int): ByteArray = ByteBuffer.allocate(26).apply {
        put('M'.code.toByte()); put('M'.code.toByte()); putShort(42); putInt(8)
        putShort(1); putShort(0x0112); putShort(3); putInt(1); putShort(orientation.toShort()); putShort(0)
        putInt(0)
    }.array()
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
