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
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** The tags are laid out in a way this cannot edit safely; the file can still lose all of them at once. */
internal class UneditableTagsException(why: String) : IOException(why)

internal fun uneditable(why: String): Nothing = throw UneditableTagsException(why)

/** Reads an open file by position, never more than [MAX_READ] at once whatever sizes the file claims. */
internal class TagSource(private val channel: FileChannel) {

    val size: Long = channel.size()

    fun bytes(at: Long, count: Int): ByteArray {
        if (count !in 0..MAX_READ || at < 0 || at > size - count) uneditable("a size does not fit the file")
        val buffer = ByteBuffer.allocate(count)
        while (buffer.hasRemaining()) if (channel.read(buffer, at + buffer.position()) < 0) throw EOFException()
        return buffer.array()
    }

    fun u8(at: Long): Int = bytes(at, 1)[0].toInt() and 0xFF
    fun u32(at: Long): Long = bytes(at, 4).u32(0)
    fun u64(at: Long): Long = (u32(at) shl 32) or u32(at + 4)
    fun ascii(at: Long, count: Int): String = String(bytes(at, count), Charsets.ISO_8859_1)

    fun copy(from: Long, length: Long, out: OutputStream) {
        var at = from
        while (at < from + length) {
            val n = minOf(COPY_BUFFER.toLong(), from + length - at).toInt()
            out.write(bytes(at, n))
            at += n
        }
    }

    companion object {
        const val MAX_READ = 1024 * 1024
        const val COPY_BUFFER = 256 * 1024
    }
}

internal fun ByteArray.u32(at: Int): Long =
    (this[at].toLong() and 0xFF shl 24) or (this[at + 1].toLong() and 0xFF shl 16) or (this[at + 2].toLong() and 0xFF shl 8) or (this[at + 3].toLong() and 0xFF)

internal fun ByteArray.u32le(at: Int): Long =
    (this[at + 3].toLong() and 0xFF shl 24) or (this[at + 2].toLong() and 0xFF shl 16) or (this[at + 1].toLong() and 0xFF shl 8) or (this[at].toLong() and 0xFF)

internal fun be32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
internal fun le32(v: Long) = be32(v).reversedArray()

internal sealed interface Piece {
    val length: Long

    class Raw(val bytes: ByteArray) : Piece { override val length get() = bytes.size.toLong() }
    class Copy(val from: Long, override val length: Long) : Piece
    class Zeros(override val length: Long) : Piece
    /** Bytes made only when they are written, so a long run of them is never held at once. */
    class Made(override val length: Long, val make: () -> ByteArray) : Piece
}

/** New contents for part of a file. It is always as long as what it replaces, so nothing else in the file moves. */
internal class Region(val at: Long, val pieces: List<Piece>) {
    val length: Long = pieces.sumOf { it.length }
}

internal fun zeros(at: Long, length: Long) = Region(at, listOf(Piece.Zeros(length)))

/** One tag, and what replaces it once its detail is removed. */
internal class Tag(val found: Found, val regions: List<Region> = emptyList())

/** The tags of one file, each one removable with the rest left byte for byte as they were. */
internal interface TagFile {
    val found: List<Found>
    fun edit(removed: Set<DetailKey>): List<Region>

    companion object {

        /** Null when the file's tags can only be removed all together. */
        fun read(source: TagSource, extension: String): TagFile? = try {
            val head = source.bytes(0, minOf(12L, source.size).toInt())
            fun starts(id: String, at: Int = 0) = head.size >= at + id.length && String(head, at, id.length, Charsets.ISO_8859_1) == id
            when {
                starts("fLaC") -> FlacTags(source)
                starts("OggS") -> OggTags(source)
                head.size >= 4 && head.u32(0) == 0x1A45DFA3L -> MatroskaTags(source)
                listOf("ftyp", "moov", "mdat", "wide", "free").any { starts(it, 4) } -> Mp4Tags(source)
                extension == "mp3" || extension == "aac" -> Id3Tags(source)
                else -> null
            }
        } catch (_: UneditableTagsException) {
            null
        }

        /** Copies [source] to [out] with [regions] in place of what is there. */
        fun write(source: TagSource, regions: List<Region>, out: OutputStream, onProgress: (Float) -> Unit) {
            var at = 0L
            fun keep(until: Long) {
                while (at < until) {
                    val n = minOf(TagSource.COPY_BUFFER * 4L, until - at)
                    source.copy(at, n, out)
                    at += n
                    onProgress(at.toFloat() / source.size)
                }
            }
            regions.filter { it.length > 0 }.sortedBy { it.at }.forEach { region ->
                if (region.at < at || region.at + region.length > source.size) uneditable("tags overlap")
                keep(region.at)
                region.pieces.forEach { piece ->
                    when (piece) {
                        is Piece.Raw -> out.write(piece.bytes)
                        is Piece.Made -> out.write(piece.make())
                        is Piece.Copy -> source.copy(piece.from, piece.length, out)
                        is Piece.Zeros -> {
                            val blank = ByteArray(minOf(piece.length, TagSource.COPY_BUFFER.toLong()).toInt())
                            var left = piece.length
                            while (left > 0) {
                                val n = minOf(left, blank.size.toLong()).toInt()
                                out.write(blank, 0, n)
                                left -= n
                            }
                        }
                    }
                }
                at = region.at + region.length
            }
            keep(source.size)
        }
    }
}

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
