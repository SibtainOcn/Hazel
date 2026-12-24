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

package com.hazel.android.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.hazel.android.util.HiddenFiles
import com.hazel.android.util.HistoryThumbnails
import com.hazel.android.util.LinkKey
import com.hazel.android.util.MediaDeleter
import com.hazel.android.util.MediaPresence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What was downloaded, as it was at the moment it finished. */
data class HistoryEntry(
    val id: Long,
    val url: String,
    val title: String,
    val author: String,
    val thumbnail: String?,
    val durationSeconds: Int,
    val fileName: String,
    /** Address the file was saved to, used to open it. Blank when it could not be resolved. */
    val fileUri: String,
    /** Where it landed, for display only. */
    val savedPath: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val completedAt: Long,
    /**
     * The quality that was asked for, as the sheet named it, with the stream's own codec
     * and bitrate behind it. Read off the download rather than off the file, because a
     * container reports what it holds and not what was chosen.
     */
    val formatLabel: String = "",
    val codec: String = "",
    val bitrateKbps: Double = 0.0,
    /**
     * What was written into the file besides the media: subtitles, chapters, cover art. A
     * comma separated list, empty for a download that carried none of it.
     *
     * Recorded at the time, because none of it can be recovered afterwards without opening
     * the file and reading its streams, and a record that was never written cannot be
     * filled in later. Entries made before this existed simply have nothing to say.
     */
    val embedded: String = "",
    /** A picture saved by the gallery engine; [isVideo] is false for it. */
    val isImage: Boolean = false,
    /** Saved by the gallery engine, as one of the files of the post at [url]. */
    val isGallery: Boolean = false,
    /** Hidden from All Downloads and listed under Archived; the file is not touched. */
    val archived: Boolean = false,
    /** The file sits in Hazel's Hidden folder, out of gallery apps. */
    val hidden: Boolean = false,
    /** Where a hidden file was before, so Show in gallery puts it back. */
    val hiddenFrom: String? = null,
    /** The user's tags; each tag is also a group of the downloads that carry it. */
    val tags: List<String> = emptyList(),
    /** [com.hazel.android.download.MediaKeys.of]; null on records made before it. */
    val mediaKey: String? = null,
    /** A cut or one chapter's file, so it never counts as the whole media. */
    val clip: Boolean = false,
    /**
     * Where the lyrics saved with it came from: a [com.hazel.android.lyrics.LyricsProvider] key, or
     * [com.hazel.android.lyrics.LyricsStage.SOURCE_OWN] for the user's own. Blank when none were saved or the record is older.
     */
    val lyricsSource: String = ""
) {
    /** A post packed into one zip: opened by other apps, never played or edited. */
    val isZip: Boolean get() = !isVideo && !isImage && fileName.endsWith(".zip", ignoreCase = true)

    val isAudio: Boolean get() = !isVideo && !isImage && !isZip

    /** The type other apps are asked to open or receive it as. */
    val mimeType: String
        get() = when {
            isZip -> "application/zip"
            isImage -> "image/*"
            isVideo -> "video/*"
            else -> "audio/*"
        }

    val site: String
        get() = runCatching {
            java.net.URL(url).host.removePrefix("www.")
        }.getOrNull().orEmpty()

    /** The output container, taken off the name it was saved under. */
    val container: String
        get() = fileName.substringAfterLast('.', "").uppercase()
}

/** What a delete did, entry by entry. */
data class DeleteOutcome(
    val deleted: Int,
    val failed: Int,
    val removedIds: Set<Long>,
    val consentIds: Set<Long>,
    val consentUris: List<Uri> = emptyList()
) {
    companion object {
        fun of(results: Map<Long, MediaDeleter.Result>): DeleteOutcome = DeleteOutcome(
            deleted = results.count { it.value == MediaDeleter.Result.DELETED },
            failed = results.count { it.value == MediaDeleter.Result.FAILED },
            removedIds = results.filterValues {
                it == MediaDeleter.Result.DELETED || it == MediaDeleter.Result.GONE
            }.keys,
            consentIds = results.filterValues { it == MediaDeleter.Result.NEEDS_CONSENT }.keys
        )
    }
}

/** How the history list is ordered. */
/** [descendingFirst]: the way round the order starts, before it is reversed. */
enum class HistorySort(@param:androidx.annotation.StringRes val labelRes: Int, val descendingFirst: Boolean) {
    NEWEST(com.hazel.android.R.string.history_sort_date, true),
    TITLE(com.hazel.android.R.string.history_sort_title, false),
    SIZE(com.hazel.android.R.string.history_sort_size, true)
}

/** How the downloads list draws its entries: artwork cards, compact rows, or a photo grid. */
enum class HistoryLayout { CARDS, ROWS, GRID }

/** Which of the downloads list's files it shows, by whether they are still on the device. */
enum class HistoryStatus(@param:androidx.annotation.StringRes val labelRes: Int) {
    ALL(com.hazel.android.R.string.history_status_all),
    PRESENT(com.hazel.android.R.string.history_status_present),
    DELETED(com.hazel.android.R.string.history_status_deleted)
}

/**
 * Everything that has finished downloading.
 *
 * Exposed as a flow, so the list updates the moment a download completes rather than when
 * the screen is next opened. Entries are records of what happened and are kept even if the
 * file is later moved or deleted elsewhere on the device; the screen checks whether each
 * file is still there and says so, which is more useful than silently dropping the row.
 */
object DownloadHistoryRepository {

    private const val TAG = "DownloadHistory"

    internal const val LIMIT = 5000

    /** Where the list was kept before it had its own database; read once to move it over, and the key backups use. */
    const val BACKUP_KEY = "download_history"
    private val HISTORY_KEY = stringPreferencesKey(BACKUP_KEY)
    /** Set when a file is saved, cleared once the Downloads screen is opened: its tab's dot. */
    private val UNSEEN_KEY = booleanPreferencesKey("history_unseen")

    fun hasUnseen(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[UNSEEN_KEY] == true }.distinctUntilChanged()

    suspend fun markSeen(context: Context) {
        context.dataStore.edit { it.remove(UNSEEN_KEY) }
    }

    @Volatile
    private var database: HistoryDatabase? = null
    private val opening = Mutex()
    private val version = MutableStateFlow(0L)
    @Volatile
    private var lastRead: Pair<Long, List<HistoryEntry>>? = null

    /** The database, after moving any list left in settings by an older version into it. */
    private suspend fun ready(context: Context): HistoryDatabase {
        database?.let { return it }
        return opening.withLock {
            database ?: withContext(Dispatchers.IO) {
                HistoryDatabase(context).also { db ->
                    runCatching { moveFromSettings(context, db) }
                        .onFailure { Log.w(TAG, "History move postponed: ${it.javaClass.simpleName}") }
                    database = db
                }
            }
        }
    }

    /** Copies the old list in, and drops it from settings only once every entry is in the database. */
    private suspend fun moveFromSettings(context: Context, db: HistoryDatabase) {
        val raw = context.dataStore.data.first()[HISTORY_KEY] ?: return
        val old = decode(raw)
        if (old.isEmpty() && raw.isNotBlank() && raw.trim() != "[]") return
        db.addMissing(old, LIMIT)
        if (db.ids().containsAll(old.map { it.id })) context.dataStore.edit { it.remove(HISTORY_KEY) }
    }

    private fun changed() {
        version.update { it + 1 }
    }

    fun getHistory(context: Context): Flow<List<HistoryEntry>> =
        version
            .map { v -> lastRead?.takeIf { it.first == v }?.second ?: ready(context).readAll().also { lastRead = v to it } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    suspend fun record(context: Context, entry: HistoryEntry, picks: SheetPicks = SheetPicks.NONE, download: Boolean = false) =
        recordAll(context, listOf(entry), picks, download)

    /**
     * One or several finished files in one write, such as the files of one gallery post. [picks]
     * are the tags and Hide chosen on the download sheet; files whose tags hide them, or that
     * were picked to hide, move into the Hidden folder once saved. A [download] (not a file the
     * converter or trimmer made) also moves there when Hide new downloads is on.
     */
    suspend fun recordAll(context: Context, entries: List<HistoryEntry>, picks: SheetPicks = SheetPicks.NONE, download: Boolean = false) =
        withContext(Dispatchers.IO) {
            if (entries.isEmpty()) return@withContext
            val db = ready(context)
            val rules = runCatching { SettingsRepository.getAutoTagRules(context).first() }.getOrDefault(AutoTagRules())
            val tagged = entries.map { entry ->
                val withPicks = if (picks.tags.isEmpty()) entry else entry.copy(tags = withTags(entry.tags, picks.tags))
                if (rules.any) withPicks.copy(tags = withAutoTags(withPicks, rules)) else withPicks
            }
            val (saved, dropped) = db.record(tagged, LIMIT)
            changed()
            context.dataStore.edit { it[UNSEEN_KEY] = true }
            // Runs after the rows are saved and survives the caller being cancelled.
            withContext(NonCancellable) {
                HistoryThumbnails.delete(context, dropped)
                val hideAll = hidesAll(picks, download) {
                    runCatching { SettingsRepository.getHideNewDownloads(context).first() }.getOrDefault(false)
                }
                val hiding = if (hideAll) emptySet() else hidingTags(context).first()
                val toHide = saved.filter { entry -> hideAll || entry.tags.any { it.lowercase() in hiding } }
                // Hidden before anything reads the file, so gallery apps see it no longer than the move takes.
                val moved = if (toHide.isEmpty()) emptyMap()
                else runCatching { hideMoving(context, toHide) }.getOrDefault(emptyMap())
                val failed = toHide.size - moved.size
                if (failed > 0) {
                    com.hazel.android.download.DownloadToasts.say(
                        context,
                        context.resources.getQuantityString(com.hazel.android.R.plurals.history_toast_hide_failed, failed, failed)
                    )
                }
                saved.forEach {
                    HistoryThumbnails.store(context, it.id, it.thumbnail, moved[it.id]?.fileUri ?: it.fileUri, it.isVideo)
                }
            }
            Unit
        }

    /**
     * Whether every saved file hides: as ticked or unticked on the sheet, otherwise for a
     * download while Hide new downloads is on.
     */
    internal inline fun hidesAll(picks: SheetPicks, download: Boolean, hideNewDownloads: () -> Boolean): Boolean =
        picks.hide ?: (download && hideNewDownloads())

    /**
     * Tags and Hide picked on a download sheet for the files it saves, and a batch's burn
     * subtitles choice (null follows the setting); one-off, never remembered.
     */
    data class SheetPicks(val tags: List<String> = emptyList(), val hide: Boolean? = null, val burn: Boolean? = null) {
        /** Whether there is anything for the history entries. */
        val any: Boolean get() = tags.isNotEmpty() || hide != null

        companion object {
            val NONE = SheetPicks()
        }
    }

    private fun withTags(tags: List<String>, add: List<String>): List<String> =
        (tags + add.mapNotNull(::cleanTag)).distinctBy { it.lowercase() }

    /**
     * Moves [entries]' files into the Hidden folder and marks every download of the same file
     * hidden; returns how many could not be hidden (kept inside Hazel, gone, or refused).
     */
    suspend fun hideFiles(context: Context, entries: Collection<HistoryEntry>): Int = withContext(Dispatchers.IO) {
        entries.count { !it.hidden } - hideMoving(context, entries).size
    }

    /** [hideFiles], answering where each moved file is now, keyed by id. */
    private suspend fun hideMoving(context: Context, entries: Collection<HistoryEntry>): Map<Long, HiddenMove> {
        val targets = entries.filter { !it.hidden }
        if (targets.isEmpty()) return emptyMap()
        val moved = HiddenFiles.hide(context, targets)
        if (moved.isNotEmpty()) {
            val oldUri = targets.associate { it.id to it.fileUri }
            val sameFile = ready(context).readAll().groupBy { it.fileUri }
            val everyEntry = HashMap(moved)
            moved.forEach { (id, to) -> sameFile[oldUri[id]]?.forEach { everyEntry.putIfAbsent(it.id, to) } }
            setHidden(context, everyEntry)
        }
        return moved
    }

    private val HIDING_TAGS_KEY = stringSetPreferencesKey(HIDING_TAGS_NAME)
    const val HIDING_TAGS_NAME = "history_hiding_tags"

    /** Tags whose new downloads move into the Hidden folder, lowercase. */
    fun hidingTags(context: Context): Flow<Set<String>> =
        context.dataStore.data.map { it[HIDING_TAGS_KEY].orEmpty() }.distinctUntilChanged()

    suspend fun setTagHides(context: Context, tag: String, hides: Boolean) {
        val key = tag.lowercase()
        context.dataStore.edit { prefs ->
            val now = prefs[HIDING_TAGS_KEY].orEmpty()
            prefs[HIDING_TAGS_KEY] = if (hides) now + key else now - key
        }
    }

    private val TAG_ORDER_KEY = stringPreferencesKey(TAG_ORDER_NAME)
    const val TAG_ORDER_NAME = "history_tag_order"
    private const val TAG_ORDER_MAX = 500

    /** Tags the user moved, lowercase, in the order they chose. */
    fun tagOrder(context: Context): Flow<List<String>> =
        context.dataStore.data.map { decodeOrder(it[TAG_ORDER_KEY]) }.distinctUntilChanged()

    /** Moves [tag] one place along [shown] (the chips as listed) by [step], keeping other saved places. */
    suspend fun moveTag(context: Context, shown: List<String>, tag: String, step: Int) {
        context.dataStore.edit { prefs ->
            val moved = movedOrder(shown, decodeOrder(prefs[TAG_ORDER_KEY]), tag, step) ?: return@edit
            prefs[TAG_ORDER_KEY] = moved.joinToString("\n")
        }
    }

    private suspend fun editOrder(context: Context, change: (MutableList<String>) -> Unit) {
        context.dataStore.edit { prefs ->
            val now = decodeOrder(prefs[TAG_ORDER_KEY])
            if (now.isEmpty()) return@edit
            val next = now.toMutableList().also(change).distinct()
            if (next.isEmpty()) prefs.remove(TAG_ORDER_KEY) else prefs[TAG_ORDER_KEY] = next.joinToString("\n")
        }
    }

    private fun decodeOrder(stored: String?): List<String> =
        stored?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    // Hazel by SibtainOcn · https://github.com/SibtainOcn/Hazel

    internal fun movedOrder(shown: List<String>, saved: List<String>, tag: String, step: Int): List<String>? {
        val keys = shown.map { it.lowercase() }.distinct()
        val at = keys.indexOf(tag.lowercase())
        val to = at + step
        if (at < 0 || to !in keys.indices) return null
        val listed = keys.toHashSet()
        val merged = ArrayList<String>(keys.size + saved.size)
        var next = 0
        for (key in saved.distinct()) {
            if (key in listed) {
                while (next < keys.size) {
                    merged += keys[next]
                    if (keys[next++] == key) break
                }
            } else merged += key
        }
        while (next < keys.size) merged += keys[next++]
        val a = merged.indexOf(keys[at])
        val b = merged.indexOf(keys[to])
        merged[a] = merged[b].also { merged[b] = merged[a] }
        return merged.take(TAG_ORDER_MAX)
    }

    /** The whole list in the backup format older versions wrote and read. */
    suspend fun backupJson(context: Context): String = withContext(Dispatchers.IO) {
        val db = ready(context)
        encode(db.readAll(), db.sizes())
    }

    /** Adds a backup's entries the device does not have yet and their tags; the device's own entries otherwise stay as they are. */
    suspend fun restoreBackup(context: Context, raw: String) = withContext(Dispatchers.IO) {
        val incoming = decode(raw)
        if (incoming.isEmpty()) return@withContext
        val db = ready(context)
        val dropped = db.addMissing(incoming, LIMIT)
        // Shapes the grid would otherwise re-measure from every file on first open.
        val measured = db.sizes().keys
        db.putSizes(decodeSizes(raw).filterKeys { it !in measured })
        changed()
        HistoryThumbnails.prune(context, db.ids())
        if (dropped.isNotEmpty()) HistoryThumbnails.delete(context, dropped)
        // A file that gave nothing before the restore gets a fresh try.
        HistoryThumbnails.forgetNothingFound(context)
    }

    /** Where a file recorded under an old address now is. */
    data class Relocation(val fileUri: String, val savedPath: String, val fileName: String)

    /** Points the entries of files that moved, keyed by their old address, at where they are now. */
    suspend fun relocate(context: Context, moves: Map<String, Relocation>) = withContext(Dispatchers.IO) {
        if (moves.isEmpty()) return@withContext
        if (ready(context).relocate(moves) > 0) changed()
    }

    suspend fun remove(context: Context, id: Long) = removeAll(context, setOf(id))

    /** Drops several entries in one write, leaving their files where they are. */
    suspend fun removeAll(context: Context, ids: Set<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        if (ready(context).remove(ids) > 0) changed()
        HistoryThumbnails.delete(context, ids)
    }

    /**
     * The entries that repeat an earlier download: the same media, saved as the same kind.
     * The newest record of each is the one kept.
     */
    fun duplicatesIn(entries: List<HistoryEntry>): Set<Long> {
        val kept = HashMap<Triple<String, Boolean, String>, MutableList<HistoryEntry>>()
        val repeats = mutableSetOf<Long>()
        entries.sortedByDescending { it.completedAt }.forEach { entry ->
            // A post's files share its link, so for them the file is what repeats. Entries with
            // no link (trimmed files) and clips are never duplicates of each other. A record from
            // before media ids matches by link, as Already downloaded does.
            val key = entry.mediaKey?.takeIf { it.isNotBlank() }
            val names = if (entry.clip) emptyList() else listOfNotNull(key, LinkKey.canonical(entry.url).takeIf { it.isNotBlank() })
            val slots = names.ifEmpty { listOf("#${entry.id}") }.map { Triple(it, entry.isVideo, if (entry.isGallery) entry.fileName else "") }
            val earlier = slots.flatMap { kept[it].orEmpty() }
            if (earlier.any { it.mediaKey.isNullOrBlank() || key == null || it.mediaKey == key }) repeats += entry.id
            else slots.forEach { kept.getOrPut(it) { ArrayList(1) }.add(entry) }
        }
        return repeats
    }

    /** Empties All Downloads, or the archive when [archived]; the other list stays. */
    suspend fun clear(context: Context, archived: Boolean = false) = withContext(Dispatchers.IO) {
        val removed = ready(context).clear(archived)
        changed()
        HistoryThumbnails.delete(context, removed)
    }

    suspend fun setArchived(context: Context, ids: Set<Long>, archived: Boolean) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        if (ready(context).setArchived(ids, archived) > 0) changed()
    }

    /** Where a hidden or shown file is now; [hiddenFrom] is null once it is back in view. */
    /** Adds [add] to and takes [remove] off the entries [ids]; tag names are cleaned first. */
    suspend fun editTags(context: Context, ids: Collection<Long>, add: Collection<String>, remove: Collection<String>) =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext
            val adding = add.mapNotNull(::cleanTag).distinctBy { it.lowercase() }
            val removing = remove.mapNotNull(::cleanTag)
            if (ready(context).editTags(ids, adding, removing)) changed()
        }

    /** Renames a tag on every download; false when the new name is empty. */
    suspend fun renameTag(context: Context, from: String, to: String): String? = withContext(Dispatchers.IO) {
        val name = ready(context).renameTag(from, cleanTag(to) ?: return@withContext null)
        changed()
        context.dataStore.edit { prefs ->
            val now = prefs[HIDING_TAGS_KEY].orEmpty()
            if (from.lowercase() in now) prefs[HIDING_TAGS_KEY] = now - from.lowercase() + name.lowercase()
        }
        editOrder(context) { order -> order.replaceAll { if (it == from.lowercase()) name.lowercase() else it } }
        name
    }

    /** Every tag in use, most used first, for a download sheet's tag picker. */
    suspend fun tagNames(context: Context): List<String> = withContext(Dispatchers.IO) {
        runCatching { ready(context).tagNames() }.getOrDefault(emptyList())
    }

    /** Takes a tag off every download, which ends its group; the downloads stay. */
    suspend fun deleteTag(context: Context, tag: String) = withContext(Dispatchers.IO) {
        if (ready(context).deleteTag(tag)) changed()
        setTagHides(context, tag, false)
        editOrder(context) { order -> order.remove(tag.lowercase()) }
    }

    suspend fun mediaRatios(context: Context): Map<Long, Float> = withContext(Dispatchers.IO) { ready(context).ratios() }

    suspend fun saveMediaSizes(context: Context, sizes: Map<Long, Pair<Int, Int>>) = withContext(Dispatchers.IO) {
        if (sizes.isNotEmpty()) ready(context).putSizes(sizes)
    }

    /** [entry]'s tags with the ones the user's rules give it: its author and its site. */
    internal fun withAutoTags(entry: HistoryEntry, rules: AutoTagRules): List<String> {
        val site = entry.site
        val auto = listOfNotNull(
            entry.author.takeIf { rules.tagsAuthor(it) },
            site.takeIf { rules.tagsSite(it) }
        ).mapNotNull(::cleanTag)
        return (entry.tags + auto).distinctBy { it.lowercase() }
    }

    /** The auto tags each of [entries] lacks under [rules], keyed by id; entries that lack none are left out. */
    internal fun missingAutoTags(entries: List<HistoryEntry>, rules: AutoTagRules): Map<Long, List<String>> {
        if (!rules.any) return emptyMap()
        val missing = HashMap<Long, List<String>>()
        for (entry in entries) {
            val have = entry.tags.mapTo(HashSet()) { it.lowercase() }
            val add = withAutoTags(entry, rules).filter { it.lowercase() !in have }
            if (add.isNotEmpty()) missing[entry.id] = add
        }
        return missing
    }

    /** What [applyAutoTags] did: downloads tagged, files moved to Hidden, and files that could not be moved. */
    data class AutoTagRun(val tagged: Int, val hidden: Int, val failed: Int)

    /**
     * Gives every download already listed, archived and hidden ones included, the tags [rules]
     * give new downloads, then hides the files a new tag hides. Finishes even if the caller is cancelled.
     */
    suspend fun applyAutoTags(context: Context, rules: AutoTagRules): AutoTagRun = withContext(Dispatchers.IO + NonCancellable) {
        val db = ready(context)
        val entries = db.readAll()
        val adds = missingAutoTags(entries, rules)
        if (adds.isEmpty()) return@withContext AutoTagRun(0, 0, 0)
        db.addTags(adds)
        changed()
        val hiding = hidingTags(context).first()
        val toHide = if (hiding.isEmpty()) emptyList()
        else entries.filter { entry -> !entry.hidden && adds[entry.id]?.any { it.lowercase() in hiding } == true }
        val moved = if (toHide.isEmpty()) 0 else runCatching { hideMoving(context, toHide).size }.getOrDefault(0)
        AutoTagRun(adds.size, moved, toHide.size - moved)
    }

    const val TAG_MAX = 40

    /** A tag as stored: trimmed, single spaces, at most [TAG_MAX] characters; null when nothing is left. */
    fun cleanTag(name: String): String? =
        name.trim().replace(Regex("\\s+"), " ").take(TAG_MAX)
            .let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
            .trim().takeIf { it.isNotEmpty() }

    /** Every tag in [entries] with how many carry it: the ones in [order] first, then most used first. */
    fun tagCounts(entries: List<HistoryEntry>, order: List<String> = emptyList()): List<Pair<String, Int>> {
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        for (entry in entries) for (tag in entry.tags) {
            val key = tag.lowercase()
            counts[key] = (counts[key]?.first ?: tag) to ((counts[key]?.second ?: 0) + 1)
        }
        val place = HashMap<String, Int>(order.size * 2)
        order.forEachIndexed { i, key -> place.putIfAbsent(key, i) }
        return counts.values.sortedWith(
            compareBy<Pair<String, Int>> { place[it.first.lowercase()] ?: Int.MAX_VALUE }
                .thenByDescending { it.second }
                .thenBy { it.first.lowercase() }
        )
    }

    data class HiddenMove(val fileUri: String, val savedPath: String, val fileName: String, val hiddenFrom: String?)

    suspend fun setHidden(context: Context, moves: Map<Long, HiddenMove>) = withContext(Dispatchers.IO) {
        if (moves.isEmpty()) return@withContext
        if (ready(context).setHidden(moves) > 0) changed()
    }

    /**
     * Whether the file behind an entry is still on the device.
     *
     * A download can be deleted from a file manager or a gallery app long after it was
     * made, so the record on its own says nothing about what is there now. The reading
     * itself lives in [MediaPresence], which is also what the screens ask, so a row on the
     * downloads list and the marker on a link that was fetched again cannot disagree.
     */
    suspend fun fileExists(context: Context, entry: HistoryEntry): Boolean =
        MediaPresence.refresh(context, entry.fileUri)

    /**
     * Deletes the files behind [entries] and drops the records of those that are now gone.
     * A file that could not be deleted keeps its record, so nothing disappears silently.
     * Entries in [knownGone] are already off the device and only lose their record.
     */
    suspend fun deleteFiles(
        context: Context,
        entries: List<HistoryEntry>,
        knownGone: Set<Long> = emptySet()
    ): DeleteOutcome =
        withContext(Dispatchers.IO + NonCancellable) {
            val unique = entries.distinctBy { it.id }
            val outcome = DeleteOutcome.of(unique.associate {
                it.id to if (it.id in knownGone) MediaDeleter.Result.GONE else MediaDeleter.delete(context, it.fileUri)
            })
            removeAll(context, outcome.removedIds)
            MediaPresence.forget()
            outcome.copy(consentUris = unique.filter { it.id in outcome.consentIds }.map { Uri.parse(it.fileUri) })
        }

    internal fun encode(entries: List<HistoryEntry>, sizes: Map<Long, Pair<Int, Int>> = emptyMap()): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("url", entry.url)
                    put("title", entry.title)
                    put("author", entry.author)
                    put("thumbnail", entry.thumbnail ?: "")
                    put("duration", entry.durationSeconds)
                    put("fileName", entry.fileName)
                    put("fileUri", entry.fileUri)
                    put("savedPath", entry.savedPath)
                    put("isVideo", entry.isVideo)
                    put("size", entry.sizeBytes)
                    put("completedAt", entry.completedAt)
                    put("formatLabel", entry.formatLabel)
                    put("codec", entry.codec)
                    put("bitrate", entry.bitrateKbps)
                    put("embedded", entry.embedded)
                    if (entry.isImage) put("isImage", true)
                    if (entry.isGallery) put("isGallery", true)
                    if (entry.archived) put("archived", true)
                    if (entry.hidden) put("hidden", true)
                    entry.hiddenFrom?.let { put("hiddenFrom", it) }
                    entry.mediaKey?.let { put("mediaKey", it) }
                    if (entry.clip) put("clip", true)
                    if (entry.lyricsSource.isNotBlank()) put("lyricsSource", entry.lyricsSource)
                    if (entry.tags.isNotEmpty()) put("tags", JSONArray(entry.tags))
                    sizes[entry.id]?.let { (w, h) ->
                        put("w", w)
                        put("h", h)
                    }
                }
            )
        }
        return array.toString()
    }

    internal fun decode(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { json ->
                    HistoryEntry(
                        id = json.optLong("id"),
                        url = json.optString("url"),
                        title = json.optString("title"),
                        author = json.optString("author"),
                        thumbnail = json.optString("thumbnail").takeIf { it.isNotBlank() },
                        durationSeconds = json.optInt("duration"),
                        fileName = json.optString("fileName"),
                        fileUri = json.optString("fileUri"),
                        savedPath = json.optString("savedPath"),
                        isVideo = json.optBoolean("isVideo", true),
                        sizeBytes = json.optLong("size"),
                        completedAt = json.optLong("completedAt"),
                        formatLabel = json.optString("formatLabel"),
                        codec = json.optString("codec"),
                        bitrateKbps = json.optDouble("bitrate", 0.0),
                        embedded = json.optString("embedded"),
                        isImage = json.optBoolean("isImage"),
                        isGallery = json.optBoolean("isGallery"),
                        archived = json.optBoolean("archived"),
                        hidden = json.optBoolean("hidden"),
                        hiddenFrom = json.optString("hiddenFrom").takeIf { it.isNotBlank() },
                        mediaKey = json.optString("mediaKey").takeIf { it.isNotBlank() },
                        clip = json.optBoolean("clip"),
                        lyricsSource = json.optString("lyricsSource"),
                        tags = json.optJSONArray("tags")?.let { list ->
                            (0 until list.length()).mapNotNull { cleanTag(list.optString(it)) }.distinctBy { it.lowercase() }
                        }.orEmpty()
                    )
                }
            }.let(::uniqueIds)
        }.getOrDefault(emptyList())
    }

    /** Width and height by id, for entries whose backup carries them. */
    internal fun decodeSizes(raw: String?): Map<Long, Pair<Int, Int>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            val out = HashMap<Long, Pair<Int, Int>>()
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val w = json.optInt("w")
                val h = json.optInt("h")
                if (w > 0 && h > 0) out.putIfAbsent(json.optLong("id"), w to h)
            }
            out
        }.getOrDefault(emptyMap())
    }

    /** Gives a repeated id in older records the next free one, the same way on every read. */
    internal fun uniqueIds(entries: List<HistoryEntry>): List<HistoryEntry> {
        val seen = HashSet<Long>(entries.size)
        if (entries.all { seen.add(it.id) }) return entries
        seen.clear()
        var next = entries.maxOf { it.id } + 1
        return entries.map { entry ->
            if (seen.add(entry.id)) entry
            else entry.copy(id = next++).also { seen.add(it.id) }
        }
    }
}
