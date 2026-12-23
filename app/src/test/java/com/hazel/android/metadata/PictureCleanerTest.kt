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
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Permanent: guards that a removed location is really gone and that picture data is never changed. */
class PictureCleanerTest {

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun s(text: String) = text.toByteArray(Charsets.ISO_8859_1)
    private fun be(v: Int) = b(v shr 24, v shr 16, v shr 8, v)
    private fun le(v: Int) = be(v).reversedArray()

    private fun seg(marker: Int, body: ByteArray) = b(0xFF, marker, body.size + 2 shr 8, body.size + 2) + body
    private fun png(name: String, body: ByteArray) =
        be(body.size) + s(name) + body + be(CRC32().apply { update(s(name)); update(body) }.value.toInt())
    private fun riff(name: String, body: ByteArray) = s(name) + le(body.size) + body + if (body.size % 2 == 1) b(0) else b()
    private fun webp(chunks: ByteArray) = s("RIFF") + le(chunks.size + 4) + s("WEBP") + chunks

    private val turned = PictureTags.orientationOnly(6)

    /** Orientation 6 and a GPS block for 28.5 N, 77.25 E. */
    private val exif: ByteArray = s("MM") + b(0, 42) + be(8) +
        b(0, 2) + b(1, 0x12, 0, 3) + be(1) + b(0, 6, 0, 0) + b(0x88, 0x25, 0, 4) + be(1) + be(38) + be(0) +
        b(0, 4) + b(0, 1, 0, 2) + be(2) + s("N\u0000\u0000\u0000") + b(0, 2, 0, 5) + be(3) + be(92) +
        b(0, 3, 0, 2) + be(2) + s("E\u0000\u0000\u0000") + b(0, 4, 0, 5) + be(3) + be(116) + be(0) +
        be(28) + be(1) + be(30) + be(1) + be(0) + be(1) + be(77) + be(1) + be(15) + be(1) + be(0) + be(1)

    private fun clean(input: ByteArray): Pair<ByteArray, PictureCleaner.Scan> {
        val out = ByteArrayOutputStream()
        val scan = PictureCleaner.clean({ input.inputStream() }, out)
        assertTrue(PictureCleaner.scan { out.toByteArray().inputStream() }.found.isEmpty(), "the copy still holds metadata")
        return out.toByteArray() to scan
    }

    private fun assertDamaged(whole: ByteArray, cuts: Iterable<Int>) = cuts.forEach { cut ->
        val out = ByteArrayOutputStream()
        assertFailsWith<DamagedPictureException>("cut at $cut") { PictureCleaner.clean({ whole.copyOf(cut).inputStream() }, out) }
        assertEquals(0, out.size(), "a broken picture was written")
    }

    @Test
    fun `metadata goes, picture data stays byte for byte, broken files write nothing`() {
        val soi = b(0xFF, 0xD8)
        val icc = seg(0xE2, s("ICC_PROFILE\u0000") + b(1, 1, 9, 9))
        val adobe = seg(0xEE, s("Adobe") + b(0, 100, 0, 0, 0, 0, 1))
        val picture = seg(0xDB, ByteArray(65)) + seg(0xC0, b(8, 0, 1, 0, 1, 1, 1, 0x11, 0)) +
            seg(0xDA, b(1, 1, 0, 0, 63, 0)) + b(1, 0xFF, 0, 2, 0xFF, 0xD0, 3) + seg(0xC4, b(1, 2)) + seg(0xDA, b(1, 1, 0, 0, 63, 0)) + b(4, 5) + b(0xFF, 0xD9)
        val jpeg = soi + seg(0xE1, s("Exif\u0000\u0000") + exif) + seg(0xE1, s("http://ns.adobe.com/xap/1.0/\u0000<x/>")) + icc +
            seg(0xED, s("Photoshop 3.0\u0000") + b(0x1C, 2, 90, 0, 5) + s("Delhi")) + adobe + seg(0xFE, s("hello")) + picture
        val (jpegCopy, jpegScan) = clean(jpeg + s("second picture"))
        assertContentEquals(soi + seg(0xE1, s("Exif\u0000\u0000") + turned) + icc + adobe + picture, jpegCopy)
        assertEquals(listOf("28.5000 N, 77.2500 E", "Delhi"), jpegScan.found.filter { it.kind == Detail.LOCATION }.map { it.value })
        assertTrue(jpegScan.found.any { it.kind == Detail.EXTRA } && jpegScan.found.any { it.value == "hello" })
        assertDamaged(jpeg, 0 until jpeg.size)

        val head = b(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + png("IHDR", ByteArray(13)) + png("iCCP", b(1))
        val data = png("IDAT", b(1, 2, 3)) + png("IEND", b())
        val pngFile = head + png("tEXt", s("Author\u0000Me")) + png("tIME", b(7, 234, 12, 1, 10, 0, 0)) + png("eXIf", exif) + data
        val (pngCopy, pngScan) = clean(pngFile)
        assertContentEquals(head + png("eXIf", turned) + data, pngCopy)
        assertTrue(Found(Detail.AUTHOR, "Me") in pngScan.found)
        assertDamaged(pngFile, 0 until pngFile.size)
        assertFailsWith<DamagedPictureException> { PictureCleaner.scan { (head + data).also { it[it.size - 17]++ }.inputStream() } }

        val image = riff("ICCP", b(1, 2, 3)) + riff("VP8L", b(1, 2, 3))
        fun vp8x(flags: Int) = riff("VP8X", b(flags) + ByteArray(9))
        val webpFile = webp(vp8x(0x3C) + image + riff("EXIF", exif) + riff("XMP ", s("<x/>")))
        assertContentEquals(webp(vp8x(0x38) + image + riff("EXIF", turned)), clean(webpFile).first)
        assertContentEquals(webp(vp8x(0x30) + image), clean(webp(vp8x(0x34) + image + riff("XMP ", s("<x/>")))).first)
        assertDamaged(webpFile, 0 until webpFile.size)
    }

    @Test
    fun `only the location goes, camera and picture stay`() {
        val exif = s("MM") + b(0, 42) + be(8) +
            b(0, 2) + b(1, 0x0F, 0, 2) + be(6) + be(38) + b(0x88, 0x25, 0, 4) + be(1) + be(44) + be(0) + s("Canon\u0000") +
            b(0, 4) + b(0, 1, 0, 2) + be(2) + s("N\u0000\u0000\u0000") + b(0, 2, 0, 5) + be(3) + be(98) +
            b(0, 3, 0, 2) + be(2) + s("E\u0000\u0000\u0000") + b(0, 4, 0, 5) + be(3) + be(122) + be(0) +
            be(28) + be(1) + be(30) + be(1) + be(0) + be(1) + be(77) + be(1) + be(15) + be(1) + be(0) + be(1)
        val picture = seg(0xDB, ByteArray(65)) + seg(0xC0, b(8, 0, 1, 0, 1, 1, 1, 0x11, 0)) + seg(0xDA, b(1, 1, 0, 0, 63, 0)) + b(1, 2, 3) + b(0xFF, 0xD9)
        val xmp = seg(0xE1, s("http://ns.adobe.com/xap/1.0/\u0000<x exif:GPSLatitude=\"28,30N\" exif:GPSLongitude=\"77,15E\"/>"))
        val jpeg = b(0xFF, 0xD8) + seg(0xE1, s("Exif\u0000\u0000") + exif) + xmp + picture

        val details = Details(PictureCleaner.scan { jpeg.inputStream() }.found)
        val removed = details.removed(setOf(DetailKey(Detail.LOCATION)))
        val out = ByteArrayOutputStream()
        PictureCleaner.clean({ jpeg.inputStream() }, out, removed)
        val copy = out.toByteArray()
        assertEquals(listOf(Found(Detail.CAMERA, "Canon")), PictureCleaner.scan { copy.inputStream() }.found)
        assertContentEquals(picture, copy.takeLast(picture.size).toByteArray())
        assertTrue("GPSLatitude" !in String(copy, Charsets.ISO_8859_1))
        assertEquals(-1, copy.toList().windowed(8).indexOf((be(28) + be(1)).toList()), "the coordinates are still in the file")
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
