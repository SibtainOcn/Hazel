package com.hazel.android.trimmer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** What happens to an audio file's cover on export. */
sealed interface CoverChoice {
    data object Keep : CoverChoice
    data object Remove : CoverChoice
    data class Replace(val uri: Uri) : CoverChoice
}

/** Covers for audio files: picked pictures made into JPEG, then attached the way each container takes them. */
internal object CoverArt {

    enum class Kind { STREAM, BLOCK, NONE }

    private const val MAX_SIDE = 1200
    private const val BLOCK_SIDE = 600
    // One argument may not pass 128 KiB on Linux.
    private const val BLOCK_CHARS = 120_000

    fun kind(extension: String): Kind = when (extension.lowercase()) {
        "mp3", "m4a", "m4b", "mp4", "mov", "flac" -> Kind.STREAM
        "ogg", "oga", "opus" -> Kind.BLOCK
        else -> Kind.NONE
    }

    /** [uri]'s picture as a JPEG in [out], at most [MAX_SIDE] (or [BLOCK_SIDE] for Ogg) on its longer side. */
    fun importPicture(context: Context, uri: Uri, out: File, kind: Kind): Boolean =
        save({ context.contentResolver.openInputStream(uri) }, out, side(kind))

    fun importPicture(source: File, out: File, kind: Kind): Boolean =
        save({ source.inputStream() }, out, side(kind))

    private fun side(kind: Kind) = if (kind == Kind.BLOCK) BLOCK_SIDE else MAX_SIDE

    private fun save(open: () -> InputStream?, out: File, maxSide: Int): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return false
        val scale = maxSide.toFloat() / maxOf(decoded.width, decoded.height)
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded
        try {
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        } finally {
            bitmap.recycle()
        }
        out.length() > 0
    }.getOrDefault(false)

    /** [jpeg] as a Vorbis comment picture block (front cover), for Ogg and Opus; null when unreadable or too big. */
    fun pictureBlock(jpeg: File): String? = runCatching {
        val bytes = jpeg.readBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val mime = "image/jpeg".toByteArray()
        val block = ByteArrayOutputStream(bytes.size + 64).apply {
            fun int(v: Int) = write(byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()))
            int(3)
            int(mime.size); write(mime)
            int(0)
            int(bounds.outWidth.coerceAtLeast(0)); int(bounds.outHeight.coerceAtLeast(0)); int(24); int(0)
            int(bytes.size); write(bytes)
        }.toByteArray()
        Base64.encodeToString(block, Base64.NO_WRAP)
    }.getOrNull()?.takeIf { it.length <= BLOCK_CHARS }

    fun blockArgs(block: String) = listOf("-metadata:s:a:0", "METADATA_BLOCK_PICTURE=$block")

    /** A lossless pass that adds [picture] to [input] as its cover. */
    fun attachCommand(ffmpeg: String, input: String, picture: String, output: String): List<String> = buildList {
        addAll(listOf(ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-i", input, "-i", picture))
        addAll(listOf("-map", "0", "-map", "-0:v", "-map", "-0:d", "-map", "1:0", "-map_metadata", "0", "-map_chapters", "0", "-c", "copy"))
        addAll(listOf("-disposition:v:0", "attached_pic"))
        if (output.endsWith(".mp3", ignoreCase = true)) addAll(listOf("-id3v2_version", "3"))
        add(output)
    }
}
