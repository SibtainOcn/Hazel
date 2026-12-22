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

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** What a found detail is; the order is the order the screen lists them in. */
enum class Detail {
    LOCATION, SENSOR, TAKEN, EDITED, CAMERA, LENS, SERIAL, AUTHOR,
    TITLE, ARTIST, ALBUM, DATE, GENRE, DESCRIPTION, LINK, COPYRIGHT, LYRICS, COVER, CHAPTERS,
    SOFTWARE, PREVIEW, EXTRA, DATA_TRACK, CAMERA_VALUES, HIDDEN, OTHER
}

/**
 * One detail in a file. [name] is the file's own word for an [Detail.OTHER]; a blank [value] means it is there but not readable.
 * An [opaque] one is a block that cannot be split and may repeat any other detail. [holder] names the block this was read out of.
 */
data class Found(val kind: Detail, val value: String = "", val name: String = "", val opaque: Boolean = false, val holder: String = "") {
    val key: DetailKey get() = DetailKey(kind, if (kind == Detail.OTHER) name else "")
}

/** What the user removes in one go: every copy of one kind of detail. */
data class DetailKey(val kind: Detail, val name: String = "")

/** A file's details and which of them have to go together. [whole] files can only lose all of them. */
class Details(val found: List<Found>, val whole: Boolean = false) {

    val keys: List<DetailKey> = found.map { it.key }.distinct()
    private val opaque = found.filter { it.opaque }.mapTo(HashSet()) { it.key }

    /**
     * Everything a save removes when the user marks [marked]. A block that cannot be split may hold another
     * copy of a marked detail, so it goes too, and with it the details that were only written there.
     */
    fun removed(marked: Set<DetailKey>): Set<DetailKey> {
        val out = keys.filterTo(LinkedHashSet()) { it in marked }
        if (out.isEmpty()) return out
        if (whole) return keys.toSet()
        if (out.any { it !in opaque && it.kind != Detail.PREVIEW }) out += opaque
        // Extra pictures are found through offsets that hold only while no other block leaves the file.
        if (out.any { it.kind != Detail.PREVIEW && it.kind != Detail.HIDDEN }) keys.filterTo(out) { it.kind == Detail.EXTRA }
        val left = left(out).mapTo(HashSet()) { it.key }
        keys.filterTo(out) { it !in left }
        return out
    }

    fun left(removed: Set<DetailKey>): List<Found> =
        found.filter { it.key !in removed && (it.holder.isEmpty() || DetailKey(Detail.OTHER, it.holder) !in removed) }
}

internal object FoundText {

    private const val MAX_VALUE = 300

    fun tidy(found: List<Found>): List<Found> = found
        .map { it.copy(value = clip(it.value)) }
        .distinct()
        .sortedBy { it.kind.ordinal }

    private fun clip(text: String): String {
        val clean = text.filter { it == '\n' || !it.isISOControl() }.trim()
        return if (clean.length <= MAX_VALUE) clean else clean.take(MAX_VALUE).trimEnd() + "\u2026"
    }

    fun place(latitude: Double, longitude: Double): String? {
        if (latitude.isNaN() || longitude.isNaN() || abs(latitude) > 90 || abs(longitude) > 180) return null
        return "%.4f %s, %.4f %s".format(
            Locale.ROOT, abs(latitude), if (latitude < 0) "S" else "N", abs(longitude), if (longitude < 0) "W" else "E"
        )
    }

    private val ISO_6709 = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

    /** "+28.6139+077.2090/" as video files write it. */
    fun placeOfIso6709(text: String): String? =
        ISO_6709.find(text.trim())?.destructured?.let { (lat, lon) -> place(lat.toDouble(), lon.toDouble()) }

    /** An EXIF "2026:12:01 10:00:00", which has no time zone. */
    fun exifDate(text: String): String = date(text, "yyyy:MM:dd HH:mm:ss", TimeZone.getDefault())

    /** An ISO time as containers write it; one in UTC is shown in the phone's own zone. */
    fun isoDate(text: String): String =
        if (text.trim().endsWith("Z")) date(text.trim().take(19), "yyyy-MM-dd'T'HH:mm:ss", TimeZone.getTimeZone("UTC")) else text

    private fun date(text: String, pattern: String, zone: TimeZone): String = runCatching {
        val read: Date = SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = zone; isLenient = false }.parse(text.trim())!!
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(read)
    }.getOrDefault(text)

    fun size(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
        bytes >= 1_000 -> "${bytes / 1_000} KB"
        else -> "$bytes B"
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
