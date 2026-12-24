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

package com.hazel.android.gallery

import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packs a download into one zip inside its own folder. gallery-dl writes its zip beside the
 * folder, where nothing looks for it, and packs before captions are written into the images.
 */
internal object GalleryZip {

    /** Packs the files of [folder] into [name].zip there, uncompressed, and removes them. False when there are none. */
    fun pack(folder: File, name: String): Boolean {
        val files = folder.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
        if (files.isEmpty()) return false
        val part = File(folder, ".zip.part")
        try {
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION)
                files.forEach { file ->
                    zip.putNextEntry(ZipEntry(file.name).apply { time = file.lastModified() })
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        } catch (e: Exception) {
            part.delete()
            throw e
        }
        // A post can hold a zip of that name itself.
        val taken = files.mapTo(HashSet()) { it.name }
        val packed = generateSequence(0) { it + 1 }.map { if (it == 0) "$name.zip" else "$name ($it).zip" }.first { it !in taken }
        if (!part.renameTo(File(folder, packed))) {
            part.delete()
            return false
        }
        files.forEach { it.delete() }
        return true
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
