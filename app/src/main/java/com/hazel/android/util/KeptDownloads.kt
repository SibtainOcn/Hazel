package com.hazel.android.util

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File

/**
 * Finished downloads that could not be saved to the user's folders, kept in Hazel's own
 * storage until they can be. The folder sits beside the download work folders on the same
 * storage, so keeping a file is a rename, and no cleanup of work folders reaches it.
 */
object KeptDownloads {

    const val DIR = "Kept"
    private const val TAG = "KeptDownloads"

    /** The kept folder on the same storage as [workRoot]. */
    fun dirBeside(workRoot: File): File = File(workRoot.parentFile ?: workRoot, DIR)

    /** Every kept folder that exists, on internal storage and on each card. */
    fun dirs(context: Context): List<File> =
        runCatching { context.getExternalFilesDirs(null).filterNotNull() }.getOrDefault(emptyList())
            .map { File(it, DIR) }
            .filter { it.isDirectory }

    /** Whether [uri] is a kept file's address, as [uriOf] gives it. */
    fun isKept(context: Context, uri: Uri): Boolean = when (uri.scheme) {
        android.content.ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).parentFile?.name } == DIR
        else -> uri.authority == "${context.packageName}.fileprovider" && uri.pathSegments.firstOrNull() == PROVIDER_PATH
    }

    /** The kept folder a kept file's [uri] is in, as the History shows it. */
    fun displayPath(uri: Uri): String {
        val dir = uri.path?.takeIf { uri.scheme == android.content.ContentResolver.SCHEME_FILE }?.let { File(it).parentFile }
            ?: dirBeside(StoragePaths.tempDownloads)
        return StoragePaths.displayOf(dir.absolutePath)
    }

    /** The name file_paths.xml gives the kept folder. */
    private const val PROVIDER_PATH = "hazel_kept"

    fun files(context: Context): List<File> =
        dirs(context).flatMap { dir -> dir.listFiles()?.filter { it.isFile }.orEmpty() }

    /** Moves [file] into [dir] under a name not taken there; null when it could not be moved. */
    fun keep(file: File, dir: File): File? {
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val target = File(dir, MediaStoreHelper.freeName(file.name) { File(dir, it).exists() })
        if (file.renameTo(target)) return target
        return try {
            file.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            if (target.length() != file.length()) throw java.io.IOException("short copy")
            file.delete()
            target
        } catch (e: Exception) {
            Log.w(TAG, "Could not keep ${file.name}: ${e.javaClass.simpleName}")
            target.delete()
            null
        }
    }

    /**
     * The address a kept file is recorded under: a content address where the provider can
     * give one (internal storage), the file itself otherwise (a card).
     */
    fun uriOf(context: Context, file: File): Uri = runCatching {
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrElse { Uri.fromFile(file) }

    /** The name the system gave a published file, which a clash may have numbered. */
    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        if (uri.scheme == android.content.ContentResolver.SCHEME_FILE) return@runCatching uri.lastPathSegment
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** Where a kept file goes in Downloads, by its type. */
    internal fun relativePathFor(name: String): String {
        val mime = MediaStoreHelper.mimeTypeOf(name)
        return when {
            mime.startsWith("video/") -> StoragePaths.DOWNLOAD_VIDEO_RELATIVE_PATH
            mime.startsWith("audio/") -> StoragePaths.DOWNLOAD_AUDIO_RELATIVE_PATH
            else -> StoragePaths.DOWNLOAD_GALLERY_RELATIVE_PATH
        }
    }

    /** One kept file now in Downloads: its old and new address and the folder it went to. */
    data class Moved(val oldUri: String, val newUri: String, val relativePath: String, val name: String)

    /**
     * Moves every kept file into Downloads. Returns what moved and how many could not; a file
     * that could not be moved stays kept.
     */
    fun publishAll(context: Context): Pair<List<Moved>, Int> {
        val moved = ArrayList<Moved>()
        var failed = 0
        for (file in files(context)) {
            publish(context, file)?.let(moved::add) ?: failed++
        }
        dirs(context).forEach { dir -> if (dir.listFiles().isNullOrEmpty()) dir.delete() }
        return moved to failed
    }

    /** Moves one kept [file] into Downloads; null when it could not be, and it stays kept. */
    fun publish(context: Context, file: File): Moved? {
        val oldUri = uriOf(context, file).toString()
        val path = relativePathFor(file.name)
        val uri = MediaStoreHelper.publishFile(context, file, path) ?: return null
        return Moved(oldUri, uri.toString(), path, displayName(context, uri) ?: file.name)
    }

    /** The kept file [uri] points at, or null when it is not a kept file that exists. */
    fun keptFileOf(context: Context, uri: Uri): File? {
        if (!isKept(context, uri)) return null
        val file = if (uri.scheme == android.content.ContentResolver.SCHEME_FILE) uri.path?.let(::File)
        else File(dirBeside(StoragePaths.tempDownloads), uri.pathSegments.drop(1).joinToString("/"))
        return file?.normalize()?.takeIf { it.parentFile?.name == DIR && it.isFile }
    }
}
