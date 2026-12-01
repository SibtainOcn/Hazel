package com.hazel.android.runtime

import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipFile

/**
 * Unpacks a bundled runtime zip (Python, ffmpeg) into its folder.
 *
 * The zips keep shared libraries as Unix symlinks (`libz.so.1` -> `libz.so.1.3.1`), which
 * `java.util.zip` cannot see, so the zip's own directory is read for them. The folder is
 * written beside the target and swapped in only once complete: a run killed midway leaves the
 * previous folder (or none), never a half-written one.
 */
internal object PayloadZip {

    fun unpack(zip: File, target: File) {
        val parent = target.parentFile ?: throw IOException("no parent for ${target.name}")
        val staging = File(parent, "${target.name}.tmp")
        val old = File(parent, "${target.name}.old")
        staging.deleteRecursively()
        old.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("cannot create ${staging.name}")
        try {
            write(zip, staging)
            if (target.exists() && !target.renameTo(old)) throw IOException("cannot move old ${target.name}")
            if (!staging.renameTo(target)) {
                old.renameTo(target)
                throw IOException("cannot move new ${target.name} in place")
            }
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        } finally {
            old.deleteRecursively()
        }
    }

    private fun write(zip: File, root: File) {
        val links = symlinkEntries(zip)
        val rootPath = root.canonicalPath + File.separator
        ZipFile(zip).use { file ->
            for (entry in file.entries()) {
                val dest = File(root, entry.name)
                if (!dest.canonicalPath.startsWith(rootPath) && dest.canonicalPath != root.canonicalPath) {
                    throw IOException("entry outside its folder: ${entry.name}")
                }
                when {
                    entry.isDirectory -> dest.mkdirs()
                    entry.name in links -> {
                        val target = file.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                        if (target.startsWith("/") || ".." in target.split('/')) {
                            throw IOException("link leaves its folder: ${entry.name}")
                        }
                        dest.parentFile?.mkdirs()
                        Os.symlink(target, dest.path)
                    }
                    else -> {
                        dest.parentFile?.mkdirs()
                        file.getInputStream(entry).use { input ->
                            FileOutputStream(dest).use { input.copyTo(it, BUFFER) }
                        }
                    }
                }
            }
        }
    }

    /** Names of the entries a Unix zip tool stored as symlinks, read from the central directory. */
    internal fun symlinkEntries(zip: File): Set<String> = RandomAccessFile(zip, "r").use { file ->
        val length = file.length()
        val tailSize = minOf(length, END_SIZE + MAX_COMMENT).toInt()
        val tail = ByteArray(tailSize)
        file.seek(length - tailSize)
        file.readFully(tail)
        val end = (tailSize - END_SIZE.toInt() downTo 0).firstOrNull { le32(tail, it) == END_SIGNATURE }
            ?: throw IOException("not a zip: no directory")
        val count = le16(tail, end + 10)
        val size = le32(tail, end + 12).toLong() and 0xFFFFFFFFL
        val offset = le32(tail, end + 16).toLong() and 0xFFFFFFFFL
        if (count == 0xFFFF || size == 0xFFFFFFFFL || offset == 0xFFFFFFFFL || offset + size > length) {
            throw IOException("unsupported zip directory")
        }
        val directory = ByteArray(size.toInt())
        file.seek(offset)
        file.readFully(directory)
        val links = HashSet<String>()
        var at = 0
        repeat(count) {
            if (at + ENTRY_SIZE > directory.size || le32(directory, at) != ENTRY_SIGNATURE) {
                throw IOException("damaged zip directory")
            }
            val madeOnUnix = (le16(directory, at + 4) ushr 8) == UNIX
            val nameLength = le16(directory, at + 28)
            val skip = le16(directory, at + 30) + le16(directory, at + 32)
            val mode = le32(directory, at + 38) ushr 16
            if (madeOnUnix && mode and FILE_TYPE == SYMLINK) {
                links.add(String(directory, at + ENTRY_SIZE, nameLength, Charsets.UTF_8))
            }
            at += ENTRY_SIZE + nameLength + skip
        }
        links
    }

    private fun le16(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, at: Int) = le16(b, at) or (le16(b, at + 2) shl 16)

    private const val END_SIGNATURE = 0x06054B50
    private const val ENTRY_SIGNATURE = 0x02014B50
    private const val END_SIZE = 22L
    private const val MAX_COMMENT = 0xFFFFL
    private const val ENTRY_SIZE = 46
    private const val UNIX = 3
    private const val FILE_TYPE = 0xF000
    private const val SYMLINK = 0xA000
    private const val BUFFER = 64 * 1024
}
