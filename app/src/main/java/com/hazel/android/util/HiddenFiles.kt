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
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.hazel.android.data.DownloadHistoryRepository.HiddenMove
import com.hazel.android.data.HistoryEntry
import com.hazel.android.data.dataStore
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Moves finished downloads into a Hidden folder beside them that holds a `.nomedia` file, so
 * gallery apps skip them, and back out again. The folder is public storage, so hidden files
 * survive an uninstall or Clear data the way every other download does.
 *
 * Three kinds of address are moved, each the way it was saved: a media store row (Android 10+)
 * through its relative path, a plain file (Android 9 and older) by rename, and a file in a
 * picked folder through its document provider, with Hidden inside that picked folder.
 */
object HiddenFiles {

    const val DIR = "Hidden"
    const val RELATIVE_PATH = StoragePaths.DOWNLOAD_RELATIVE_PATH + "/" + DIR
    private const val NO_MEDIA = ".nomedia"
    private const val TAG = "HiddenFiles"
    internal const val STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    /** Where the folder picker opens when access to the Hidden folder is asked for again. */
    val pickerStart: Uri get() = DocumentsContract.buildDocumentUri(STORAGE_AUTHORITY, "primary:$RELATIVE_PATH")

    /** Whether a reinstall can leave hidden files out of Hazel's reach until the folder is granted again. */
    val needsAccessAfterReinstall: Boolean get() = Build.VERSION.SDK_INT >= 30

    private enum class Kind { MEDIA, FILE, TREE }

    /** Whether the file at [fileUri] can be hidden or shown; files kept inside Hazel are never in a gallery. */
    fun canMove(context: Context, fileUri: String): Boolean =
        fileUri.isNotBlank() && kindOf(context, Uri.parse(fileUri)) != null

    /** Hides each entry's file; returns where the moved ones are now, keyed by id. */
    suspend fun hide(context: Context, entries: Collection<HistoryEntry>): Map<Long, HiddenMove> =
        move(context, entries.filter { !it.hidden }, hide = true)

    /** Puts each hidden entry's file back where it was; returns where the moved ones are now. */
    suspend fun show(context: Context, entries: Collection<HistoryEntry>): Map<Long, HiddenMove> =
        move(context, entries.filter { it.hidden }, hide = false)

    private suspend fun move(context: Context, entries: List<HistoryEntry>, hide: Boolean): Map<Long, HiddenMove> =
        withContext(Dispatchers.IO) {
            val moved = HashMap<Long, HiddenMove>(entries.size)
            val made = HashSet<String>()
            for (entry in entries) {
                val uri = Uri.parse(entry.fileUri)
                val result = runCatching {
                    when (kindOf(context, uri)) {
                        Kind.MEDIA -> when {
                            Build.VERSION.SDK_INT < 29 -> null
                            hide -> hideMedia(context, uri, entry)
                            else -> showMedia(context, uri, entry)
                        }
                        Kind.FILE -> if (hide) hideFile(context, uri, entry) else showFile(context, uri, entry)
                        Kind.TREE -> if (hide) hideDocument(context, uri, entry, made) else showDocument(context, uri, entry)
                        null -> null
                    }
                }.onFailure { Log.w(TAG, "Could not ${if (hide) "hide" else "show"} ${entry.fileName}: ${it.javaClass.simpleName}") }
                    .getOrNull()
                if (result != null) moved[entry.id] = result
            }
            if (moved.isNotEmpty()) MediaPresence.forget()
            if (made.isNotEmpty()) runCatching { rememberFolders(context, made) }
                .onFailure { Log.w(TAG, "Hidden folders not recorded: ${it.javaClass.simpleName}") }
            moved
        }

    /** A Hidden folder that holds hidden files: the public one ([file]) or one inside a picked folder ([tree]). */
    class Place(val label: String, val file: File?, val tree: Uri?)

    const val FOLDERS_KEY_NAME = "download_tree_hidden_folders"
    private val FOLDERS_KEY = stringSetPreferencesKey(FOLDERS_KEY_NAME)

    private suspend fun rememberFolders(context: Context, folders: Set<String>) {
        context.dataStore.edit { prefs -> prefs[FOLDERS_KEY] = prefs[FOLDERS_KEY].orEmpty() + folders }
    }

    /**
     * Every Hidden folder that still holds a hidden file, from the folders Hazel hid files into and
     * the hidden [entries]; a folder that is gone is forgotten, an empty one is left on disk.
     */
    suspend fun places(context: Context, entries: List<HistoryEntry>): List<Place> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val saved = runCatching { context.dataStore.data.first()[FOLDERS_KEY].orEmpty() }.getOrDefault(emptySet())
        val folders = LinkedHashMap<String, Uri>()
        val listed = HashMap<String, MutableList<HistoryEntry>>()
        val public = ArrayList<HistoryEntry>()
        saved.forEach { runCatching { Uri.parse(it) }.getOrNull()?.let { uri -> folders.putIfAbsent(folderKey(uri), uri) } }
        for (entry in entries) {
            if (!entry.hidden || entry.fileUri.isBlank()) continue
            val uri = Uri.parse(entry.fileUri)
            if (!MediaStoreHelper.isDocumentInTree(uri.pathSegments)) {
                public += entry
                continue
            }
            val folder = runCatching {
                val id = DocumentsContract.getDocumentId(uri).substringBeforeLast('/', "").takeIf { it.isNotEmpty() }
                id?.let { DocumentsContract.buildDocumentUriUsingTree(treeOf(uri), it) }
            }.getOrNull() ?: continue
            val key = folderKey(folder)
            folders.putIfAbsent(key, folder)
            listed.getOrPut(key) { ArrayList() } += entry
        }
        val places = ArrayList<Place>()
        val publicDir = publicHiddenDir()
        val publicFiles = runCatching { publicDir.list()?.any { it != NO_MEDIA } == true }.getOrDefault(false)
        if (publicFiles || public.any { MediaPresence.exists(context, it.fileUri) }) {
            places += Place(RELATIVE_PATH, publicDir, null)
        }
        val gone = HashSet<String>()
        for ((key, folder) in folders) {
            val files = runCatching { hiddenFilesIn(resolver, folder) }.getOrNull()
            val holds = files ?: listed[key].orEmpty().any { MediaPresence.exists(context, it.fileUri) }
            if (files == null && listed[key].isNullOrEmpty()) gone += folder.toString()
            if (holds) {
                val label = runCatching { MediaStoreHelper.describeDocumentId(DocumentsContract.getDocumentId(folder), SdCards::nameOf) }
                    .getOrDefault(DIR)
                places += Place(label, null, folder)
            }
        }
        val keep = folders.values.map { it.toString() }.filter { it !in gone }.toSet()
        if (keep != saved) runCatching { context.dataStore.edit { it[FOLDERS_KEY] = keep } }
        places
    }

    private fun folderKey(folder: Uri): String =
        "${folder.authority}:${runCatching { DocumentsContract.getDocumentId(folder) }.getOrDefault(folder.toString())}"

    /** Whether [folder] holds a file besides its `.nomedia`; null when it cannot be read or is gone. */
    private fun hiddenFilesIn(resolver: ContentResolver, folder: Uri): Boolean? {
        val tree = treeOf(folder)
        val id = DocumentsContract.getDocumentId(folder)
        return resolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            var found = false
            while (!found && c.moveToNext()) found = c.getString(0)?.let { it != NO_MEDIA } == true
            found
        }
    }

    /**
     * After a reinstall Android no longer counts hidden files as Hazel's own, so they cannot be
     * opened until the user grants the Hidden folder again. Points each unreachable hidden entry
     * at its file in the granted [treeUri], matched by name; returns the entries found.
     */
    suspend fun reattach(context: Context, treeUri: Uri, entries: Collection<HistoryEntry>): Map<Long, HiddenMove> =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            var folderId = rootId
            var names = children(resolver, treeUri, folderId)
            names[DIR.lowercase()]?.takeIf { it.isDir }?.let { hidden ->
                folderId = hidden.id
                names = children(resolver, treeUri, folderId)
            }
            val place = MediaStoreHelper.describeDocumentId(folderId, SdCards::nameOf)
            entries.filter { it.hidden }.mapNotNull { entry ->
                val child = names[entry.fileName.lowercase()]?.takeIf { !it.isDir } ?: return@mapNotNull null
                entry.id to HiddenMove(
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, child.id).toString(),
                    place,
                    entry.fileName,
                    entry.hiddenFrom ?: defaultRelativePath(entry.fileName)
                )
            }.toMap().also { if (it.isNotEmpty()) MediaPresence.forget() }
        }

    private fun kindOf(context: Context, uri: Uri): Kind? = when {
        uri.authority == MediaStore.AUTHORITY -> if (Build.VERSION.SDK_INT >= 29) Kind.MEDIA else Kind.FILE
        uri.scheme == ContentResolver.SCHEME_FILE || uri.authority == "${context.packageName}.fileprovider" ->
            if (publicFileOf(context, uri, resolve = false) != null) Kind.FILE else null
        MediaStoreHelper.isDocumentInTree(uri.pathSegments) -> Kind.TREE
        else -> null
    }

    private val externalRoot: File get() = Environment.getExternalStorageDirectory()

    private fun publicHiddenDir(): File = File(externalRoot, RELATIVE_PATH)

    private fun defaultRelativePath(name: String): String = KeptDownloads.relativePathFor(name) + "/"

    /** The public file behind [uri], never one inside an app's own folder; null for anything else. */
    private fun publicFileOf(context: Context, uri: Uri, resolve: Boolean = true): File? {
        val file = when {
            uri.scheme == ContentResolver.SCHEME_FILE -> uri.path?.let(::File)
            uri.authority == "${context.packageName}.fileprovider" -> {
                val rest = uri.pathSegments.drop(1).joinToString("/")
                when (uri.pathSegments.firstOrNull()) {
                    "public_downloads" -> File(externalRoot, "Download/Hazel/$rest")
                    "public_music" -> File(externalRoot, "Music/Hazel/$rest")
                    else -> null
                }
            }
            resolve && uri.authority == MediaStore.AUTHORITY -> runCatching {
                @Suppress("DEPRECATION")
                context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()?.let(::File)
            else -> null
        }?.normalize() ?: return null
        val root = externalRoot.normalize().invariantSeparatorsPath.trimEnd('/') + "/"
        val path = file.invariantSeparatorsPath
        if (!path.startsWith(root) || path.startsWith(root + "Android/")) return null
        return file
    }

    /** Makes [dir] with a `.nomedia` file in it; false when that could not be made, so nothing is moved. */
    private fun withNoMedia(dir: File): Boolean {
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return false
        val marker = File(dir, NO_MEDIA)
        if (marker.exists()) return true
        // A marker left by an earlier install is out of sight on Android 11+, and making it again is refused.
        return try {
            marker.createNewFile() || marker.exists() || Build.VERSION.SDK_INT >= 30
        } catch (e: java.io.IOException) {
            Log.i(TAG, "Hidden folder marker not made: ${e.javaClass.simpleName}")
            Build.VERSION.SDK_INT >= 30
        }
    }

    private fun scan(context: Context, vararg files: File) {
        runCatching {
            MediaScannerConnection.scanFile(context, files.map { it.absolutePath }.toTypedArray(), null, null)
        }.onFailure { Log.w(TAG, "Media scan failed: ${it.javaClass.simpleName}") }
    }

    // ── Media store rows (Android 10+) ──

    @androidx.annotation.RequiresApi(29)
    private fun hideMedia(context: Context, uri: Uri, entry: HistoryEntry): HiddenMove? {
        if (!withNoMedia(publicHiddenDir())) return null
        val resolver = context.contentResolver
        val from = column(resolver, uri, MediaStore.MediaColumns.RELATIVE_PATH) ?: return null
        val target = "$RELATIVE_PATH/"
        if (from == target) return null
        val name = moveRow(resolver, uri, target, entry.fileName) ?: return null
        return HiddenMove(storedUri(context, uri, target).toString(), RELATIVE_PATH, name, from)
    }

    @androidx.annotation.RequiresApi(29)
    private fun showMedia(context: Context, uri: Uri, entry: HistoryEntry): HiddenMove? {
        val target = entry.hiddenFrom?.takeIf { isRelativePath(it) } ?: defaultRelativePath(entry.fileName)
        val name = moveRow(context.contentResolver, uri, target, entry.fileName) ?: return null
        return HiddenMove(storedUri(context, uri, target).toString(), target.trimEnd('/'), name, null)
    }

    private fun isRelativePath(value: String): Boolean =
        value.isNotBlank() && !value.startsWith("/") && !value.contains("://")

    /** The same row as a file-wide address, which may change folders whatever collection it was saved in. */
    private fun filesUri(uri: Uri): Uri? = runCatching {
        MediaStore.Files.getContentUri(uri.pathSegments.first(), ContentUris.parseId(uri))
    }.getOrNull()

    /** Moves the row to [target], under a free name when its own is taken there; returns the name it has now. */
    @androidx.annotation.RequiresApi(29)
    private fun moveRow(resolver: ContentResolver, uri: Uri, target: String, name: String): String? {
        val addresses = listOfNotNull(uri, filesUri(uri)).distinct()
        fun moved(rename: String?): Boolean {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, target)
                if (rename != null) put(MediaStore.MediaColumns.DISPLAY_NAME, rename)
            }
            for (address in addresses) {
                runCatching { resolver.update(address, values, null, null) }
                if (column(resolver, address, MediaStore.MediaColumns.RELATIVE_PATH) == target) return true
            }
            return false
        }
        val current = column(resolver, uri, MediaStore.MediaColumns.DISPLAY_NAME) ?: name
        val ok = moved(null) ||
            freeRowName(resolver, uri, target, current)?.let { moved(it) } == true ||
            moved(MediaStoreHelper.stampedName(current))
        if (!ok) return null
        return addresses.firstNotNullOfOrNull { column(resolver, it, MediaStore.MediaColumns.DISPLAY_NAME) } ?: current
    }

    @androidx.annotation.RequiresApi(29)
    private fun freeRowName(resolver: ContentResolver, uri: Uri, target: String, name: String): String? {
        val collection = runCatching { MediaStore.Files.getContentUri(uri.pathSegments.first()) }.getOrNull() ?: return null
        val taken = HashSet<String>()
        runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(target),
                null
            )?.use { c -> while (c.moveToNext()) c.getString(0)?.let { taken += it.lowercase() } }
        }
        return MediaStoreHelper.freeName(name) { it.lowercase() in taken }.takeIf { it != name }
    }

    /** The address recorded for a row now in [target]: the collection Hazel saves such files in, when it opens. */
    @androidx.annotation.RequiresApi(29)
    private fun storedUri(context: Context, uri: Uri, target: String): Uri {
        val volume = uri.pathSegments.firstOrNull() ?: return uri
        val id = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: return uri
        val preferred = when {
            target.startsWith("Download/") -> ContentUris.withAppendedId(MediaStore.Downloads.getContentUri(volume), id)
            target.startsWith("Music/") -> ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(volume), id)
            else -> null
        }
        return listOfNotNull(preferred, MediaStore.Files.getContentUri(volume, id), uri).firstOrNull { opens(context, it) } ?: uri
    }

    private fun opens(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

    private fun column(resolver: ContentResolver, uri: Uri, name: String): String? = runCatching {
        resolver.query(uri, arrayOf(name), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    // ── Plain files (Android 9 and older, and legacy storage on 10) ──

    private fun hideFile(context: Context, uri: Uri, entry: HistoryEntry): HiddenMove? {
        val file = publicFileOf(context, uri)?.takeIf { it.isFile } ?: return null
        val dir = publicHiddenDir()
        if (file.parentFile?.normalize() == dir.normalize() || !withNoMedia(dir)) return null
        val moved = KeptDownloads.keep(file, dir) ?: return null
        scan(context, file, moved)
        return HiddenMove(addressOf(context, moved, uri), StoragePaths.displayOf(dir.absolutePath), moved.name, file.parentFile?.absolutePath)
    }

    private fun showFile(context: Context, uri: Uri, entry: HistoryEntry): HiddenMove? {
        val file = publicFileOf(context, uri)?.takeIf { it.isFile } ?: return null
        val dir = entry.hiddenFrom?.takeIf { it.startsWith("/") }?.let(::File)
            ?: File(externalRoot, KeptDownloads.relativePathFor(file.name))
        val moved = KeptDownloads.keep(file, dir) ?: return null
        scan(context, file, moved)
        return HiddenMove(addressOf(context, moved, uri), StoragePaths.displayOf(dir.absolutePath), moved.name, null)
    }

    /** A moved file's address, in the same form the old one had. */
    private fun addressOf(context: Context, file: File, old: Uri): String =
        if (old.scheme == ContentResolver.SCHEME_FILE) Uri.fromFile(file).toString()
        else KeptDownloads.uriOf(context, file).toString()

    // ── Files in a picked folder ──

    internal class Child(val id: String, val isDir: Boolean, val size: Long = -1)

    /** Children of [folderId] by lowercased name. */
    internal fun children(resolver: ContentResolver, treeUri: Uri, folderId: String): Map<String, Child> {
        val result = HashMap<String, Child>()
        runCatching {
            resolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId),
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    result[name.lowercase()] = Child(
                        id,
                        c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                        if (c.isNull(3)) -1 else c.getLong(3)
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Could not list a picked folder: ${it.javaClass.simpleName}") }
        return result
    }

    private fun treeOf(uri: Uri): Uri =
        DocumentsContract.buildTreeDocumentUri(uri.authority, DocumentsContract.getTreeDocumentId(uri))

    /** The Hidden folder inside the picked folder [treeUri], made with its `.nomedia` when missing. */
    private fun hiddenFolder(resolver: ContentResolver, treeUri: Uri): Uri? {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val root = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val folder = children(resolver, treeUri, rootId)[DIR.lowercase()]
            ?.let { if (it.isDir) DocumentsContract.buildDocumentUriUsingTree(treeUri, it.id) else return null }
            ?: DocumentsContract.createDocument(resolver, root, DocumentsContract.Document.MIME_TYPE_DIR, DIR)
            ?: return null
        val folderId = DocumentsContract.getDocumentId(folder)
        if (NO_MEDIA !in children(resolver, treeUri, folderId)) {
            DocumentsContract.createDocument(resolver, folder, "application/octet-stream", NO_MEDIA) ?: return null
        }
        return folder
    }

    /** The folder [document] is in, inside its picked folder; the picked folder itself when that cannot be told. */
    private fun parentOf(resolver: ContentResolver, treeUri: Uri, document: Uri): Uri {
        if (Build.VERSION.SDK_INT >= 26) {
            runCatching { DocumentsContract.findDocumentPath(resolver, document)?.path }.getOrNull()
                ?.takeIf { it.size >= 2 }
                ?.let { return DocumentsContract.buildDocumentUriUsingTree(treeUri, it[it.size - 2]) }
        }
        val id = DocumentsContract.getDocumentId(document)
        val parentId = if (id.contains(':') && id.contains('/')) id.substringBeforeLast('/') else DocumentsContract.getTreeDocumentId(treeUri)
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
    }

    /** Moves [document] from [from] into [to], copying when the provider cannot move or the name is taken. */
    private fun moveDocument(resolver: ContentResolver, document: Uri, from: Uri, to: Uri, name: String): Uri? {
        runCatching { DocumentsContract.moveDocument(resolver, document, from, to) }.getOrNull()?.let { return it }
        val copy = runCatching {
            DocumentsContract.createDocument(resolver, to, MediaStoreHelper.mimeTypeOf(name), name)
        }.getOrNull() ?: return null
        val copied = runCatching {
            resolver.openInputStream(document)?.use { input -> resolver.openOutputStream(copy)?.use { input.copyTo(it); true } } == true
        }.getOrDefault(false)
        if (copied && runCatching { DocumentsContract.deleteDocument(resolver, document) }.getOrDefault(false)) return copy
        runCatching { DocumentsContract.deleteDocument(resolver, copy) }
        return null
    }

    private fun documentName(resolver: ContentResolver, document: Uri): String? =
        column(resolver, document, DocumentsContract.Document.COLUMN_DISPLAY_NAME)

    private fun hideDocument(context: Context, uri: Uri, entry: HistoryEntry, made: MutableSet<String>): HiddenMove? {
        val resolver = context.contentResolver
        val tree = treeOf(uri)
        val hidden = hiddenFolder(resolver, tree) ?: return null
        made += hidden.toString()
        val parent = parentOf(resolver, tree, uri)
        if (DocumentsContract.getDocumentId(parent) == DocumentsContract.getDocumentId(hidden)) return null
        val before = MediaStoreHelper.treeFilePath(uri)
        val name = documentName(resolver, uri) ?: entry.fileName
        val moved = moveDocument(resolver, uri, parent, hidden, name) ?: return null
        listOfNotNull(before, MediaStoreHelper.treeFilePath(moved)).takeIf { it.isNotEmpty() }?.let { scan(context, *it.toTypedArray()) }
        return HiddenMove(
            moved.toString(),
            MediaStoreHelper.describeDocumentId(DocumentsContract.getDocumentId(hidden), SdCards::nameOf),
            documentName(resolver, moved) ?: name,
            parent.toString()
        )
    }

    private fun showDocument(context: Context, uri: Uri, entry: HistoryEntry): HiddenMove? {
        val resolver = context.contentResolver
        val tree = treeOf(uri)
        val name = documentName(resolver, uri) ?: entry.fileName
        val before = MediaStoreHelper.treeFilePath(uri)
        val from = entry.hiddenFrom
        // Reached through a folder granted after a reinstall: the file goes back through the media store.
        if (from == null || !from.startsWith("content://")) {
            val target = from?.takeIf { isRelativePath(it) } ?: defaultRelativePath(name)
            val saved = MediaStoreHelper.publishStream(context, name, target) { resolver.openInputStream(uri) } ?: return null
            if (!runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)) {
                runCatching { resolver.delete(saved, null, null) }
                return null
            }
            before?.let { scan(context, it) }
            val savedName = column(resolver, saved, MediaStore.MediaColumns.DISPLAY_NAME) ?: name
            return HiddenMove(saved.toString(), target.trimEnd('/'), savedName, null)
        }
        val back = Uri.parse(from)
        val moved = moveDocument(resolver, uri, parentOf(resolver, tree, uri), back, name) ?: return null
        listOfNotNull(before, MediaStoreHelper.treeFilePath(moved)).takeIf { it.isNotEmpty() }?.let { scan(context, *it.toTypedArray()) }
        return HiddenMove(
            moved.toString(),
            MediaStoreHelper.describeDocumentId(DocumentsContract.getDocumentId(back), SdCards::nameOf),
            documentName(resolver, moved) ?: name,
            null
        )
    }
}
