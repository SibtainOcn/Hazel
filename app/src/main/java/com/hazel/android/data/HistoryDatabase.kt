package com.hazel.android.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** The downloads list, one row per finished file, kept apart from settings so a save writes one row. */
internal class HistoryDatabase(context: Context, name: String? = NAME) :
    SQLiteOpenHelper(context.applicationContext, name, null, VERSION) {

    init {
        setWriteAheadLoggingEnabled(false)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE (
                id INTEGER PRIMARY KEY,
                url TEXT NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                thumbnail TEXT,
                duration INTEGER NOT NULL,
                file_name TEXT NOT NULL,
                file_uri TEXT NOT NULL,
                saved_path TEXT NOT NULL,
                is_video INTEGER NOT NULL,
                size INTEGER NOT NULL,
                completed_at INTEGER NOT NULL,
                format_label TEXT NOT NULL,
                codec TEXT NOT NULL,
                bitrate REAL NOT NULL,
                embedded TEXT NOT NULL,
                is_image INTEGER NOT NULL,
                is_gallery INTEGER NOT NULL,
                archived INTEGER NOT NULL DEFAULT 0,
                hidden INTEGER NOT NULL DEFAULT 0,
                hidden_from TEXT
            )"""
        )
        db.execSQL("CREATE INDEX ${TABLE}_completed ON $TABLE(completed_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE $TABLE ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN hidden_from TEXT")
        }
    }

    fun readAll(): List<HistoryEntry> =
        readableDatabase.query(TABLE, null, null, null, null, null, ORDER).use { cursor ->
            val columns = Columns(cursor)
            ArrayList<HistoryEntry>(cursor.count).apply {
                while (cursor.moveToNext()) add(columns.entry(cursor))
            }
        }

    fun ids(): Set<Long> =
        readableDatabase.rawQuery("SELECT id FROM $TABLE", null).use { cursor ->
            HashSet<Long>(cursor.count).apply { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        }

    /** Adds [entries] under free ids, then drops the oldest rows neither archived nor hidden past [limit]; returns the saved entries and the dropped ids. */
    fun record(entries: List<HistoryEntry>, limit: Int): Pair<List<HistoryEntry>, List<Long>> = write { db ->
        var top = maxId(db)
        val saved = entries.map { entry ->
            val free = if (exists(db, entry.id)) entry.copy(id = maxOf(entry.id, top) + 1) else entry
            db.insertOrThrow(TABLE, null, values(free))
            top = maxOf(top, free.id)
            free
        }
        saved to trim(db, limit)
    }

    /** Adds the entries whose id is not stored yet, keeping the stored ones; returns the dropped ids past [limit]. */
    fun addMissing(entries: List<HistoryEntry>, limit: Int): List<Long> = write { db ->
        entries.forEach { db.insertWithOnConflict(TABLE, null, values(it), SQLiteDatabase.CONFLICT_IGNORE) }
        trim(db, limit)
    }

    fun relocate(moves: Map<String, DownloadHistoryRepository.Relocation>): Int = write { db ->
        moves.entries.sumOf { (old, to) ->
            db.update(
                TABLE,
                ContentValues().apply {
                    put("file_uri", to.fileUri)
                    put("saved_path", to.savedPath)
                    put("file_name", to.fileName)
                },
                "file_uri = ?",
                arrayOf(old)
            )
        }
    }

    /** Points each entry at where hiding or showing moved its file. */
    fun setHidden(moves: Map<Long, DownloadHistoryRepository.HiddenMove>): Int = write { db ->
        moves.entries.sumOf { (id, to) ->
            db.update(
                TABLE,
                ContentValues().apply {
                    put("file_uri", to.fileUri)
                    put("saved_path", to.savedPath)
                    put("file_name", to.fileName)
                    put("hidden", to.hiddenFrom != null)
                    put("hidden_from", to.hiddenFrom)
                },
                "id = ?",
                arrayOf(id.toString())
            )
        }
    }

    fun remove(ids: Collection<Long>): Int = write { db ->
        ids.chunked(CHUNK).sumOf { chunk ->
            db.delete(TABLE, "id IN (${chunk.joinToString(",") { "?" }})", chunk.map { it.toString() }.toTypedArray())
        }
    }

    fun setArchived(ids: Collection<Long>, archived: Boolean): Int = write { db ->
        val value = ContentValues().apply { put("archived", archived) }
        ids.chunked(CHUNK).sumOf { chunk ->
            db.update(TABLE, value, "id IN (${chunk.joinToString(",") { "?" }})", chunk.map { it.toString() }.toTypedArray())
        }
    }

    /** Empties the list or the archive, leaving the other; returns the removed ids. */
    fun clear(archived: Boolean): List<Long> = write { db ->
        val flag = arrayOf(if (archived) "1" else "0")
        val ids = db.rawQuery("SELECT id FROM $TABLE WHERE archived = ?", flag).use { cursor ->
            ArrayList<Long>(cursor.count).apply { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        }
        db.delete(TABLE, "archived = ?", flag)
        ids
    }

    private inline fun <T> write(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            return block(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }

    private fun trim(db: SQLiteDatabase, limit: Int): List<Long> {
        val dropped = db.rawQuery("SELECT id FROM $TABLE WHERE archived = 0 AND hidden = 0 ORDER BY $ORDER LIMIT -1 OFFSET $limit", null).use { cursor ->
            ArrayList<Long>(cursor.count).apply { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        }
        dropped.chunked(CHUNK).forEach { chunk ->
            db.delete(TABLE, "id IN (${chunk.joinToString(",") { "?" }})", chunk.map { it.toString() }.toTypedArray())
        }
        return dropped
    }

    private fun maxId(db: SQLiteDatabase): Long =
        db.rawQuery("SELECT MAX(id) FROM $TABLE", null).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L }

    private fun exists(db: SQLiteDatabase, id: Long): Boolean =
        db.rawQuery("SELECT 1 FROM $TABLE WHERE id = ? LIMIT 1", arrayOf(id.toString())).use { it.moveToFirst() }

    private fun values(entry: HistoryEntry) = ContentValues().apply {
        put("id", entry.id)
        put("url", entry.url)
        put("title", entry.title)
        put("author", entry.author)
        put("thumbnail", entry.thumbnail)
        put("duration", entry.durationSeconds)
        put("file_name", entry.fileName)
        put("file_uri", entry.fileUri)
        put("saved_path", entry.savedPath)
        put("is_video", entry.isVideo)
        put("size", entry.sizeBytes)
        put("completed_at", entry.completedAt)
        put("format_label", entry.formatLabel)
        put("codec", entry.codec)
        put("bitrate", entry.bitrateKbps)
        put("embedded", entry.embedded)
        put("is_image", entry.isImage)
        put("is_gallery", entry.isGallery)
        put("archived", entry.archived)
        put("hidden", entry.hidden)
        put("hidden_from", entry.hiddenFrom)
    }

    private class Columns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow("id")
        val url = cursor.getColumnIndexOrThrow("url")
        val title = cursor.getColumnIndexOrThrow("title")
        val author = cursor.getColumnIndexOrThrow("author")
        val thumbnail = cursor.getColumnIndexOrThrow("thumbnail")
        val duration = cursor.getColumnIndexOrThrow("duration")
        val fileName = cursor.getColumnIndexOrThrow("file_name")
        val fileUri = cursor.getColumnIndexOrThrow("file_uri")
        val savedPath = cursor.getColumnIndexOrThrow("saved_path")
        val isVideo = cursor.getColumnIndexOrThrow("is_video")
        val size = cursor.getColumnIndexOrThrow("size")
        val completedAt = cursor.getColumnIndexOrThrow("completed_at")
        val formatLabel = cursor.getColumnIndexOrThrow("format_label")
        val codec = cursor.getColumnIndexOrThrow("codec")
        val bitrate = cursor.getColumnIndexOrThrow("bitrate")
        val embedded = cursor.getColumnIndexOrThrow("embedded")
        val isImage = cursor.getColumnIndexOrThrow("is_image")
        val isGallery = cursor.getColumnIndexOrThrow("is_gallery")
        val archived = cursor.getColumnIndexOrThrow("archived")
        val hidden = cursor.getColumnIndexOrThrow("hidden")
        val hiddenFrom = cursor.getColumnIndexOrThrow("hidden_from")

        fun entry(c: Cursor) = HistoryEntry(
            id = c.getLong(id),
            url = c.getString(url),
            title = c.getString(title),
            author = c.getString(author),
            thumbnail = if (c.isNull(thumbnail)) null else c.getString(thumbnail),
            durationSeconds = c.getInt(duration),
            fileName = c.getString(fileName),
            fileUri = c.getString(fileUri),
            savedPath = c.getString(savedPath),
            isVideo = c.getInt(isVideo) != 0,
            sizeBytes = c.getLong(size),
            completedAt = c.getLong(completedAt),
            formatLabel = c.getString(formatLabel),
            codec = c.getString(codec),
            bitrateKbps = c.getDouble(bitrate),
            embedded = c.getString(embedded),
            isImage = c.getInt(isImage) != 0,
            isGallery = c.getInt(isGallery) != 0,
            archived = c.getInt(archived) != 0,
            hidden = c.getInt(hidden) != 0,
            hiddenFrom = if (c.isNull(hiddenFrom)) null else c.getString(hiddenFrom)
        )
    }

    companion object {
        const val NAME = "history.db"
        private const val VERSION = 3
        private const val TABLE = "entries"
        private const val ORDER = "completed_at DESC, id DESC"
        private const val CHUNK = 500
    }
}
