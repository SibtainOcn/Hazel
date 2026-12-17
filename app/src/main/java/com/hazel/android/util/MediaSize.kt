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

package com.hazel.android.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

object MediaSize {

    /**
     * The upright size of [fileUri], a stand-in size when the file opens but says nothing
     * readable (so it is not read again), or null when it cannot be opened at all.
     */
    fun measure(context: Context, fileUri: String, isVideo: Boolean): Pair<Int, Int>? {
        val uri = runCatching { Uri.parse(fileUri) }.getOrNull() ?: return null
        return try {
            (if (isVideo) video(context, uri) else image(context, uri))
                ?: if (isVideo) 16 to 9 else 1 to 1
        } catch (_: FileNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            if (isVideo) 16 to 9 else 1 to 1
        }
    }

    private fun open(context: Context, uri: Uri): InputStream? =
        if (uri.scheme == ContentResolver.SCHEME_FILE) File(uri.path ?: return null).inputStream()
        else context.contentResolver.openInputStream(uri)

    private fun image(context: Context, uri: Uri): Pair<Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open(context, uri) ?: throw FileNotFoundException()).use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        val turned = bounds.outMimeType in EXIF_TYPES && runCatching {
            open(context, uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_ROTATE_270,
                    ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE -> true
                    else -> false
                }
            } == true
        }.getOrDefault(false)
        return if (turned) h to w else w to h
    }

    private fun video(context: Context, uri: Uri): Pair<Int, Int>? {
        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val path = uri.path ?: return null
                if (!File(path).exists()) throw FileNotFoundException()
                retriever.setDataSource(path)
            } else {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: throw FileNotFoundException()
                pfd.use { retriever.setDataSource(it.fileDescriptor) }
            }
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (w <= 0 || h <= 0) return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            return if (rotation % 180 != 0) h to w else w to h
        } finally {
            runCatching { retriever.release() }
        }
    }

    private val EXIF_TYPES = setOf("image/jpeg", "image/heif", "image/heic", "image/webp")
}
