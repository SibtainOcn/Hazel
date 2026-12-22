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

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Permanent: guards that removing one tag from a song or video keeps every other tag, and the sound and picture, as they were. */
class TagFileTest {

    private val file = File.createTempFile("tags", ".bin")
    private val sound = ByteArray(200) { (it * 7).toByte() }
    private val link = DetailKey(Detail.LINK)

    @AfterTest
    fun delete() { file.delete() }

    private fun s(text: String) = text.toByteArray(Charsets.ISO_8859_1)
    private fun box(type: String, vararg parts: ByteArray): ByteArray {
        val body = parts.fold(ByteArray(0)) { all, part -> all + part }
        return be32(8L + body.size) + s(type) + body
    }

    /** Null when the file's tags can only go all at once. */
    private fun read(bytes: ByteArray, extension: String): List<Found>? {
        file.writeBytes(bytes)
        return file.inputStream().channel.use { TagFile.read(TagSource(it), extension)?.found }
    }

    private fun without(bytes: ByteArray, extension: String, removed: Set<DetailKey>): ByteArray {
        file.writeBytes(bytes)
        val out = ByteArrayOutputStream()
        file.inputStream().channel.use { channel ->
            val source = TagSource(channel)
            TagFile.write(source, assertNotNull(TagFile.read(source, extension)).edit(removed), out) {}
        }
        return out.toByteArray()
    }

    /** Removes only the link, and checks nothing else changed. */
    private fun assertOnlyLinkGoes(song: ByteArray, extension: String): ByteArray {
        val before = assertNotNull(read(song, extension))
        assertEquals(setOf(Detail.TITLE, Detail.ARTIST, Detail.COVER, Detail.LYRICS, Detail.LINK), before.map { it.kind }.toSet())
        val copy = without(song, extension, setOf(link))
        assertEquals(before.filter { it.key != link }, read(copy, extension))
        assertEquals(song.size, copy.size)
        assertEquals(-1, String(copy, Charsets.ISO_8859_1).indexOf("example.com"), "the link is still in the file")
        assertDamagedIsSafe(song, extension)
        return copy
    }

    /** A cut or scrambled file is refused or edited, never a crash or an endless read. */
    private fun assertDamagedIsSafe(song: ByteArray, extension: String) {
        val random = Random(1)
        val broken = (0 until song.size step 7).map { song.copyOf(it) } +
            List(300) { song.copyOf().also { copy -> repeat(3) { copy[random.nextInt(copy.size)] = random.nextInt().toByte() } } }
        broken.forEach { bytes ->
            try {
                read(bytes, extension)?.let { found -> without(bytes, extension, found.map { it.key }.toSet()) }
            } catch (_: IOException) {
            }
        }
    }

    @Test
    fun `mp3 loses only its link`() {
        fun frame(id: String, body: ByteArray) = s(id) + be32(body.size.toLong()) + byteArrayOf(0, 0) + body
        val frames = frame("TIT2", s("\u0000Song")) + frame("TPE1", s("\u0000Singer")) + frame("USLT", s("\u0000eng\u0000La la")) +
            frame("APIC", s("\u0000image/jpeg\u0000\u0003\u0000") + sound) + frame("WXXX", s("\u0000\u0000https://example.com/a")) +
            frame("TXXX", s("\u0000purl\u0000https://example.com/b"))
        val size = frames.size + 20
        val song = s("ID3") + byteArrayOf(3, 0, 0, 0, 0, (size shr 7).toByte(), (size and 0x7F).toByte()) + frames + ByteArray(20) + sound
        val copy = assertOnlyLinkGoes(song, "mp3")
        assertContentEquals(sound, copy.takeLast(sound.size).toByteArray())
    }

    @Test
    fun `m4a loses only its link, and a video its location and dates`() {
        fun item(type: String, kind: Long, body: ByteArray) = box(type, box("data", be32(kind), be32(0), body))
        val handler = { type: String -> box("hdlr", be32(0), be32(0), s(type), ByteArray(12), byteArrayOf(0)) }
        val list = box(
            "ilst", item("\u00A9nam", 1, s("Song")), item("\u00A9ART", 1, s("Singer")), item("\u00A9lyr", 1, s("La la")), item("covr", 13, sound),
            box("----", box("mean", be32(0), s("com.apple.iTunes")), box("name", be32(0), s("purl")), box("data", be32(1), be32(0), s("https://example.com/a")))
        )
        fun movie(vararg more: ByteArray, made: Long = 0) = box("ftyp", s("M4A "), be32(0)) +
            box("moov", box("mvhd", be32(0), be32(made), be32(made), ByteArray(88)), *more) + box("mdat", sound)
        val copy = assertOnlyLinkGoes(movie(box("udta", box("meta", be32(0), handler("mdir"), list))), "m4a")
        assertContentEquals(sound, copy.takeLast(sound.size).toByteArray())

        val place = "+28.6139+077.2090/"
        val video = movie(box("udta", box("\u00A9xyz", byteArrayOf(0, place.length.toByte(), 0x15, 0xC7.toByte()), s(place)), box("\u00A9nam", byteArrayOf(0, 4, 0, 0), s("Trip"))), made = 3_900_000_000)
        assertEquals(setOf(Detail.LOCATION, Detail.TITLE, Detail.TAKEN), read(video, "mp4")!!.map { it.kind }.toSet())
        val clean = without(video, "mp4", setOf(DetailKey(Detail.LOCATION), DetailKey(Detail.TAKEN)))
        assertEquals(listOf(Found(Detail.TITLE, "Trip")), read(clean, "mp4"))
        assertEquals(-1, String(clean, Charsets.ISO_8859_1).indexOf("+28"))
    }

    @Test
    fun `opus loses only its link, across pages`() {
        fun crc(page: ByteArray): Long = page.fold(0) { crc, byte ->
            (0 until 8).fold(crc xor (byte.toInt() and 0xFF shl 24)) { r, _ -> if (r < 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
        }.toLong() and 0xFFFFFFFFL
        fun page(number: Long, laces: List<Int>, body: ByteArray): ByteArray {
            val page = s("OggS") + byteArrayOf(0, 0) + ByteArray(8) + le32(77) + le32(number) + ByteArray(4) + laces.size.toByte() +
                ByteArray(laces.size) { laces[it].toByte() } + body
            return page.also { le32(crc(it)).copyInto(it, 22) }
        }
        val notes = listOf("TITLE=Song", "ARTIST=Singer", "LYRICS=La la", "METADATA_BLOCK_PICTURE=" + "A".repeat(600), "PURL=https://example.com/a")
        val packet = notes.fold(s("OpusTags") + le32(3) + s("lib") + le32(notes.size.toLong())) { all, note -> all + le32(note.length.toLong()) + s(note) }
        val rest = packet.size - 255
        val head = page(0, listOf(19), s("OpusHead") + ByteArray(11))
        val last = page(3, listOf(200), sound)
        val song = head + page(1, listOf(255), packet.copyOf(255)) +
            page(2, List(rest / 255) { 255 } + rest % 255, packet.copyOfRange(255, packet.size)) + last
        val before = assertNotNull(read(song, "opus"))
        assertEquals("lib", before.single { it.kind == Detail.SOFTWARE }.value)
        val copy = without(song, "opus", setOf(link))
        assertEquals(before.filter { it.key != link }, read(copy, "opus"))
        assertEquals(-1, String(copy, Charsets.ISO_8859_1).indexOf("example.com"))
        assertContentEquals(head, copy.copyOf(head.size))
        assertContentEquals(last, copy.takeLast(last.size).toByteArray())
        val second = copy.copyOfRange(head.size, head.size + 28 + 255)
        assertEquals(second.u32le(22), crc(second.copyOf().also { it.fill(0, 22, 26) }), "a player would drop this page")
        assertDamagedIsSafe(song, "opus")
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
