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

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** The picture breaks its own format's rules, so no copy of it is made. */
class DamagedPictureException(message: String) : IOException(message)

/**
 * Writes a JPEG, PNG or WebP again without all or some of its metadata. The compressed picture is copied byte
 * for byte, never decoded; what the picture needs to look right (colour profile, transparency,
 * the turn of a rotated photo) stays.
 */
object PictureCleaner {

    enum class Kind { JPEG, PNG, WEBP }

    class Scan internal constructor(
        val kind: Kind,
        val orientation: Int,
        val found: List<Found>,
        /** WebP only: the bytes of all kept chunks and their flags, which its header states up front. */
        internal val keptBytes: Long = 0,
        internal val flags: Int = 0
    )

    private const val COPY_BUFFER = 64 * 1024
    /** Metadata past this is removed unread. */
    private const val READ_LIMIT = 4 * 1024 * 1024L
    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** What [head], a file's first 12 bytes or more, starts; null for anything this cannot clean. */
    fun kindOf(head: ByteArray): Kind? = when {
        head.size >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> Kind.JPEG
        head.size >= 8 && head.copyOf(8).contentEquals(PNG_SIGNATURE) -> Kind.PNG
        head.size >= 12 && ascii(head, 0) == "RIFF" && ascii(head, 8) == "WEBP" -> Kind.WEBP
        else -> null
    }

    private fun ascii(bytes: ByteArray, at: Int) = String(bytes, at, 4, Charsets.ISO_8859_1)

    /** Reads the whole picture and lists its metadata; throws [DamagedPictureException] when it is broken. */
    fun scan(open: () -> InputStream): Scan = open().use { walk(it, null, null) }

    /**
     * Writes the clean copy to [out] after a full check, so a broken picture writes nothing. [removed] is what
     * to leave out, as [Details.removed] gives it; null leaves out everything.
     */
    fun clean(open: () -> InputStream, out: OutputStream, removed: Set<DetailKey>? = null): Scan {
        val first = scan(open)
        val plan = if (removed != null && first.kind == Kind.WEBP) open().use { walk(it, null, first, removed) } else first
        open().use { walk(it, out, plan, removed) }
        out.flush()
        return first
    }

    private fun walk(input: InputStream, out: OutputStream?, first: Scan?, removed: Set<DetailKey>? = null): Scan {
        val source = Source(input)
        return try {
            when (source.peekKind()) {
                Kind.JPEG -> Jpeg(source, out, removed).walk()
                Kind.PNG -> Png(source, out, removed).walk(first)
                Kind.WEBP -> Webp(source, out, removed).walk(first)
                null -> throw DamagedPictureException("not a JPEG, PNG or WebP")
            }
        } catch (_: EOFException) {
            throw DamagedPictureException("ends too early")
        }
    }

    // ── JPEG ──

    private class Jpeg(private val source: Source, private val out: OutputStream?, private val removed: Set<DetailKey>?) {
        private val found = ArrayList<Found>()
        private var orientation = 1
        private var exifSeen = false
        private var frame = false
        private var scans = 0

        fun walk(): Scan {
            source.copy(2, out)
            var marker = nextMarker()
            while (marker != EOI) {
                marker = if (marker == SOS) {
                    if (!frame) damaged("no frame before the picture")
                    keep(marker)
                    scans++
                    entropy()
                } else {
                    when (marker) {
                        in 0xC0..0xCF, 0xDB, 0xDC, 0xDD, 0xDE, 0xDF -> {
                            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) frame = true
                            keep(marker)
                        }
                        in 0xE0..0xEF, 0xFE -> metadata(marker)
                        else -> damaged("unknown marker")
                    }
                    nextMarker()
                }
            }
            if (scans == 0) damaged("no picture data")
            out?.write(byteArrayOf(0xFF.toByte(), EOI.toByte()))
            found += extra(source, out, removed)
            return Scan(Kind.JPEG, orientation, FoundText.tidy(found))
        }

        private fun nextMarker(): Int {
            if (source.u8() != 0xFF) damaged("marker expected")
            var b = source.u8()
            while (b == 0xFF) b = source.u8()
            if (b == 0) damaged("marker expected")
            return b
        }

        private fun length(): Int = (source.u16() - 2).also { if (it < 0) damaged("bad segment length") }

        private fun keep(marker: Int) {
            val length = length()
            header(marker, length)
            source.copy(length.toLong(), out)
        }

        private fun header(marker: Int, length: Int) {
            out?.write(byteArrayOf(0xFF.toByte(), marker.toByte(), (length + 2 shr 8).toByte(), (length + 2).toByte()))
        }

        private fun write(marker: Int, body: ByteArray) {
            header(marker, body.size)
            out?.write(body)
        }

        private fun metadata(marker: Int) {
            val body = source.bytes(length())
            fun starts(id: String) = body.size >= id.length && String(body, 0, id.length, Charsets.ISO_8859_1) == id
            fun after(id: String) = body.copyOfRange(id.length, body.size)
            when {
                marker == 0xE0 && starts("JFIF\u0000") && body.size >= 14 -> {
                    val preview = body[12].toInt() != 0 && body[13].toInt() != 0
                    if (preview) found += Found(Detail.PREVIEW)
                    if (preview && keeps(removed, Detail.PREVIEW)) write(marker, body)
                    else {
                        body[12] = 0
                        body[13] = 0
                        write(marker, body.copyOf(14))
                    }
                }
                marker == 0xE0 -> block(marker, body, if (starts("JFXX\u0000")) Found(Detail.PREVIEW) else other(marker, body))
                marker == 0xE1 && starts("Exif\u0000") && body.size > 6 -> {
                    val exif = PictureTags.exif(body.copyOfRange(6, body.size))
                    found += exif.found
                    val first = !exifSeen
                    exifSeen = true
                    if (first) orientation = exif.orientation
                    val left = if (removed != null) exifLeft(body.copyOfRange(6, body.size), exif, removed)
                    else PictureTags.orientationOnly(orientation).takeIf { first && orientation != 1 }
                    if (left != null) write(marker, "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + left)
                }
                marker == 0xE1 && starts(XMP) -> block(marker, body, *PictureTags.xmp(after(XMP)).toTypedArray())
                marker == 0xE1 && starts(XMP_MORE) -> block(marker, body, Found(Detail.OTHER, name = "Extended XMP", opaque = true))
                marker == 0xE2 && starts("ICC_PROFILE\u0000") -> write(marker, body)
                // The pictures these describe sit after the end marker and are listed there.
                marker == 0xE2 && (starts("MPF\u0000") || starts("urn:iso:std:iso:ts:21496")) -> if (keeps(removed, Detail.EXTRA)) write(marker, body)
                marker == 0xEB && body.size > 8 && "jumb" in String(body, 0, minOf(body.size, 32), Charsets.ISO_8859_1) ->
                    block(marker, body, Found(Detail.OTHER, name = "Content Credentials", opaque = true))
                marker == 0xED && starts("Photoshop 3.0\u0000") -> block(marker, body, *PictureTags.iptc(after("Photoshop 3.0\u0000")).toTypedArray())
                marker == 0xEE && starts("Adobe") && body.size >= 12 -> write(marker, body.copyOf(12))
                marker == 0xFE -> block(marker, body, Found(Detail.DESCRIPTION, String(body, Charsets.UTF_8)))
                else -> block(marker, body, other(marker, body))
            }
        }

        /** A segment that stays or goes as one; the last of its details stands for it. */
        private fun block(marker: Int, body: ByteArray, vararg details: Found) {
            found += details
            if (removed != null && details.last().key !in removed) write(marker, body)
        }

        private fun other(marker: Int, body: ByteArray): Found {
            val id = String(body, 0, minOf(body.size, 24), Charsets.ISO_8859_1).takeWhile { it in ' '..'~' }
            return Found(Detail.OTHER, FoundText.size(body.size.toLong()), id.takeIf { it.length >= 3 } ?: "APP${marker - 0xE0}", opaque = true)
        }

        /** Copies compressed data up to the next marker that ends it, and returns that marker. */
        private fun entropy(): Int {
            while (true) {
                source.copyUntilFF(out)
                var next = source.u8()
                while (next == 0xFF) next = source.u8()
                if (next != 0 && next !in 0xD0..0xD7) return next
                out?.write(byteArrayOf(0xFF.toByte(), next.toByte()))
            }
        }

        private companion object {
            const val SOS = 0xDA
            const val EOI = 0xD9
            const val XMP = "http://ns.adobe.com/xap/1.0/\u0000"
            const val XMP_MORE = "http://ns.adobe.com/xmp/extension/\u0000"
        }
    }

    // ── PNG ──

    private class Png(private val source: Source, private val out: OutputStream?, private val removed: Set<DetailKey>?) {
        private val found = ArrayList<Found>()
        private var orientation = 1

        fun walk(first: Scan?): Scan {
            source.copy(8, out)
            var pictured = false
            var started = false
            while (true) {
                val length = source.u32()
                if (length > Int.MAX_VALUE) damaged("bad chunk length")
                val type = source.bytes(4)
                val name = String(type, Charsets.ISO_8859_1)
                if (!name.all { it in 'a'..'z' || it in 'A'..'Z' }) damaged("bad chunk name")
                if (started != (name != "IHDR")) damaged("bad chunk order")
                if (name == "IHDR" && length != 13L) damaged("bad header")
                started = true
                if (name[0] in 'A'..'Z' || name in KEPT) {
                    if (name[0] in 'A'..'Z' && name !in CRITICAL) damaged("unknown critical chunk")
                    pictured = pictured || name == "IDAT"
                    // The turn goes before the picture data, where every reader looks for it.
                    if (name == "IDAT" && removed == null && first != null && first.orientation != 1 && orientation != first.orientation) {
                        orientation = first.orientation
                        chunk("eXIf", PictureTags.orientationOnly(orientation))
                    }
                    copyChunk(name, length, type)
                    if (name == "IEND") break
                } else {
                    metadata(name, length, type)
                }
            }
            if (!pictured) damaged("no picture data")
            found += extra(source, out, removed)
            return Scan(Kind.PNG, orientation, FoundText.tidy(found))
        }

        private fun copyChunk(name: String, length: Long, type: ByteArray) {
            val crc = CRC32().apply { update(type) }
            out?.write(int(length))
            out?.write(type)
            source.copy(length, out, crc)
            val stated = source.u32()
            if (stated != crc.value && name in CRITICAL) damaged("checksum does not match")
            out?.write(int(crc.value))
        }

        private fun chunk(name: String, body: ByteArray) {
            val type = name.toByteArray(Charsets.ISO_8859_1)
            val crc = CRC32().apply { update(type); update(body) }
            out?.run { write(int(body.size.toLong())); write(type); write(body); write(int(crc.value)) }
        }

        private fun metadata(name: String, length: Long, type: ByteArray) {
            if (length > READ_LIMIT) {
                val large = Found(Detail.OTHER, FoundText.size(length), name, opaque = true)
                found += large
                if (removed != null && large.key !in removed) copyChunk(name, length, type) else source.copy(length + 4, null)
                return
            }
            val body = source.bytes(length.toInt())
            source.copy(4, null)
            val details = when (name) {
                "tEXt", "zTXt", "iTXt" -> text(name, body)
                "eXIf" -> {
                    val exif = PictureTags.exif(body)
                    if (out == null) orientation = exif.orientation
                    found += exif.found
                    if (removed != null) exifLeft(body, exif, removed)?.let { chunk(name, it) }
                    return
                }
                "tIME" -> if (body.size != 7) emptyList() else listOf(Found(Detail.EDITED, FoundText.exifDate("%04d:%02d:%02d %02d:%02d:%02d".format(
                    java.util.Locale.ROOT, (body[0].toInt() and 0xFF shl 8) or (body[1].toInt() and 0xFF), body[2], body[3], body[4], body[5], body[6]))))
                "caBX" -> listOf(Found(Detail.OTHER, name = "Content Credentials", opaque = true))
                else -> listOf(Found(Detail.OTHER, FoundText.size(length), name, opaque = true))
            }
            found += details
            if (removed != null && details.isNotEmpty() && details.last().key !in removed) chunk(name, body)
        }

        private fun text(name: String, body: ByteArray): List<Found> {
            val end = body.indexOf(0).takeIf { it > 0 } ?: return listOf(Found(Detail.OTHER, name = name, opaque = true))
            val key = String(body, 0, end, Charsets.ISO_8859_1)
            val value: ByteArray = when (name) {
                "tEXt" -> body.copyOfRange(end + 1, body.size)
                "zTXt" -> inflate(body, end + 2)
                else -> {
                    // iTXt: a compression flag and method, then a language and a translated key, each ended by a zero.
                    val packed = body.getOrNull(end + 1)?.toInt() == 1
                    var at = end + 3
                    repeat(2) { while (at < body.size && body[at].toInt() != 0) at++; at++ }
                    if (packed) inflate(body, at) else if (at < body.size) body.copyOfRange(at, body.size) else ByteArray(0)
                }
            }
            if (key == "XML:com.adobe.xmp") return PictureTags.xmp(value)
            if (key.startsWith("Raw profile type")) return listOf(Found(Detail.OTHER, FoundText.size(value.size.toLong()), key.removePrefix("Raw profile type ").uppercase(java.util.Locale.ROOT), opaque = true))
            return listOf(PictureTags.text(key, String(value, if (name == "iTXt") Charsets.UTF_8 else Charsets.ISO_8859_1)))
        }

        private fun inflate(body: ByteArray, from: Int): ByteArray {
            if (from >= body.size) return ByteArray(0)
            val inflater = Inflater()
            return try {
                inflater.setInput(body, from, body.size - from)
                val out = ByteArray(COPY_BUFFER)
                var size = 0
                while (size < out.size) {
                    val n = inflater.inflate(out, size, out.size - size)
                    if (n == 0) break
                    size += n
                }
                out.copyOf(size)
            } catch (_: DataFormatException) {
                ByteArray(0)
            } finally {
                inflater.end()
            }
        }

        private fun int(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

        private companion object {
            val CRITICAL = setOf("IHDR", "PLTE", "IDAT", "IEND")
            /** Colour, transparency, size and animation: all of it changes how the picture looks. */
            val KEPT = setOf(
                "tRNS", "cHRM", "gAMA", "iCCP", "sBIT", "sRGB", "cICP", "mDCV", "cLLI", "mDCv", "cLLi",
                "bKGD", "hIST", "pHYs", "sPLT", "acTL", "fcTL", "fdAT"
            )
        }
    }

    // ── WebP ──

    private class Webp(private val source: Source, private val out: OutputStream?, private val removed: Set<DetailKey>?) {
        private val found = ArrayList<Found>()
        private var orientation = 1
        private var kept = 0L
        private var flags = 0

        fun walk(first: Scan?): Scan {
            source.bytes(4)
            var left = source.u32le() - 4
            source.bytes(4)
            if (left < 8) damaged("bad file length")
            val turn = first?.orientation?.takeIf { it != 1 && removed == null }?.let(PictureTags::orientationOnly)
            out?.write("RIFF".toByteArray() + little((first?.keptBytes ?: 0) + 4) + "WEBP".toByteArray())
            var pictured = false
            var extended = false
            while (left > 0) {
                if (left < 8) damaged("bad chunk")
                val name = String(source.bytes(4), Charsets.ISO_8859_1)
                val length = source.u32le()
                val padded = length + (length and 1)
                left -= 8 + padded
                // Some writers leave the padding of the last chunk out of the file length.
                val unpadded = left == -1L && length and 1 == 1L
                if (left < 0 && !unpadded) damaged("a chunk is longer than the file")
                when (name) {
                    "VP8X" -> {
                        if (length != 10L || extended || pictured) damaged("bad header")
                        extended = true
                        val body = source.bytes(10)
                        body[0] = (body[0].toInt() and (EXIF_FLAG or XMP_FLAG).inv()).toByte()
                        if (turn != null) body[0] = (body[0].toInt() or EXIF_FLAG).toByte()
                        if (removed != null) body[0] = (body[0].toInt() or (first?.flags ?: 0)).toByte()
                        chunk(name, body)
                    }
                    "VP8 ", "VP8L", "ALPH", "ANIM", "ANMF", "ICCP" -> {
                        pictured = pictured || name == "VP8 " || name == "VP8L" || name == "ANMF"
                        out?.write(name.toByteArray() + little(length))
                        source.copy(length, out)
                        if (length and 1 == 1L) {
                            if (!unpadded) source.u8()
                            out?.write(0)
                        }
                        kept += 8 + padded
                    }
                    else -> {
                        val body = if (length <= READ_LIMIT) source.bytes(length.toInt()) else null.also { source.copy(length, null) }
                        if (length and 1 == 1L && !unpadded) source.u8()
                        when {
                            name == "EXIF" && body != null -> {
                                val tiff = if (body.size > 6 && String(body, 0, 4, Charsets.ISO_8859_1) == "Exif") body.copyOfRange(6, body.size) else body
                                val exif = PictureTags.exif(tiff)
                                found += exif.found
                                if (extended) orientation = exif.orientation
                                if (removed != null) exifLeft(tiff, exif, removed)?.let { keep(name, it, EXIF_FLAG) }
                            }
                            name == "XMP " && body != null -> {
                                val xmp = PictureTags.xmp(body)
                                found += xmp
                                if (removed != null && xmp.last().key !in removed) keep(name, body, XMP_FLAG)
                            }
                            else -> {
                                val other = Found(Detail.OTHER, FoundText.size(length), name.trim(), opaque = true)
                                found += other
                                if (removed != null && other.key !in removed) keep(name, body ?: damaged("too large to keep"), 0)
                            }
                        }
                    }
                }
            }
            if (!pictured) damaged("no picture data")
            if (turn != null) chunk("EXIF", turn) else if (first == null && orientation != 1) kept += 8 + PictureTags.orientationOnly(orientation).size
            found += extra(source, out, removed)
            return Scan(Kind.WEBP, orientation, FoundText.tidy(found), kept, flags)
        }

        private fun chunk(name: String, body: ByteArray) {
            out?.write(name.toByteArray() + little(body.size.toLong()) + body)
            if (body.size % 2 == 1) out?.write(0)
            kept += 8 + body.size + body.size % 2
        }

        private fun keep(name: String, body: ByteArray, flag: Int) {
            chunk(name, body)
            flags = flags or flag
        }

        private fun little(v: Long) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

        private companion object {
            const val EXIF_FLAG = 0x08
            const val XMP_FLAG = 0x04
        }
    }

    private fun keeps(removed: Set<DetailKey>?, kind: Detail) = removed != null && DetailKey(kind) !in removed

    /** What stays of an EXIF block; one that could not be read stays or goes as it is. */
    private fun exifLeft(tiff: ByteArray, exif: PictureTags.Exif, removed: Set<DetailKey>): ByteArray? =
        if (exif.readable) PictureTags.edit(tiff, removed.mapTo(HashSet()) { it.kind }) else tiff.takeIf { exif.found.single().key !in removed }

    /** What follows the picture's own end. */
    private fun extra(source: Source, out: OutputStream?, removed: Set<DetailKey>?): List<Found> {
        val size = source.rest(out.takeIf { keeps(removed, Detail.EXTRA) })
        return if (size > 0) listOf(Found(Detail.EXTRA, FoundText.size(size), opaque = true)) else emptyList()
    }

    private fun damaged(why: String): Nothing = throw DamagedPictureException(why)

    /** A buffered reader that never holds more than one block of the picture. */
    private class Source(private val input: InputStream) {
        private val buffer = ByteArray(COPY_BUFFER)
        private var at = 0
        private var end = 0

        private fun fill(): Boolean {
            if (at < end) return true
            at = 0
            end = 0
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return false
                if (n > 0) { end = n; return true }
            }
        }

        fun peekKind(): Kind? {
            while (end < 12) {
                val n = input.read(buffer, end, buffer.size - end)
                if (n < 0) break
                end += n
            }
            return kindOf(buffer.copyOf(minOf(end, 12)))
        }

        fun u8(): Int {
            if (!fill()) throw EOFException()
            return buffer[at++].toInt() and 0xFF
        }

        fun u16(): Int = (u8() shl 8) or u8()

        fun u32(): Long = (u16().toLong() shl 16) or u16().toLong()

        fun u32le(): Long = u8().toLong() or (u8().toLong() shl 8) or (u8().toLong() shl 16) or (u8().toLong() shl 24)

        fun bytes(count: Int): ByteArray {
            // Grown as it is read, so a false length in a broken file cannot ask for gigabytes.
            val out = java.io.ByteArrayOutputStream(minOf(count, COPY_BUFFER))
            copy(count.toLong(), out)
            return out.toByteArray()
        }

        fun copy(count: Long, out: OutputStream?, crc: CRC32? = null) {
            var left = count
            while (left > 0) {
                if (!fill()) throw EOFException()
                val n = minOf(left, (end - at).toLong()).toInt()
                out?.write(buffer, at, n)
                crc?.update(buffer, at, n)
                at += n
                left -= n
            }
        }

        /** Copies up to the next FF and steps past it, without copying it. */
        fun copyUntilFF(out: OutputStream?) {
            while (true) {
                if (!fill()) throw EOFException()
                var i = at
                while (i < end && buffer[i] != 0xFF.toByte()) i++
                out?.write(buffer, at, i - at)
                at = i
                if (i < end) { at++; return }
            }
        }

        /** The bytes left after the picture's end, 0 when they are only padding. */
        fun rest(out: OutputStream?): Long {
            var count = 0L
            var any = false
            while (fill()) {
                if (!any) for (i in at until end) if (buffer[i].toInt() != 0) { any = true; break }
                out?.write(buffer, at, end - at)
                count += end - at
                at = end
            }
            return if (any) count else 0
        }
    }
}

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
