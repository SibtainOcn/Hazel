package com.hazel.android.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryDatabaseTest {

    private val db = HistoryDatabase(ApplicationProvider.getApplicationContext(), name = null)

    @After
    fun close() = db.close()

    private fun entry(id: Long, at: Long = id) = HistoryEntry(
        id = id, url = "https://example.com/$id", title = "t$id", author = "", thumbnail = null,
        durationSeconds = 0, fileName = "f$id.mp4", fileUri = "content://media/$id", savedPath = "", isVideo = true,
        sizeBytes = 0, completedAt = at
    )

    @Test
    fun `newest first, oldest dropped past the limit, a taken id moves to a free one`() {
        db.record(listOf(entry(1), entry(2), entry(3)), limit = 3)
        val (saved, dropped) = db.record(listOf(entry(3, at = 4)), limit = 3)
        assertEquals(listOf(4L), saved.map { it.id })
        assertEquals(listOf(1L), dropped)
        assertEquals(listOf(4L, 3L, 2L), db.readAll().map { it.id })
    }

    @Test
    fun `a list left in settings moves into the database once, then leaves settings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val key = stringPreferencesKey(DownloadHistoryRepository.BACKUP_KEY)
        context.dataStore.edit {
            it[key] = """[{"id":5,"url":"a","title":"old","completedAt":5,"hidden":true,"hiddenFrom":"Download/Hazel/Video/"},{"id":6,"url":"b","completedAt":6}]"""
        }
        val moved = DownloadHistoryRepository.getHistory(context).first()
        assertEquals(listOf(6L to false, 5L to true), moved.map { it.id to it.hidden })
        assertEquals("Download/Hazel/Video/", moved.last().hiddenFrom)
        assertEquals(true, DownloadHistoryRepository.backupJson(context).contains("\"hiddenFrom\""))
        assertNull(context.dataStore.data.first()[key])
    }

    @Test
    fun `archived entries are never trimmed and survive emptying the list`() {
        db.record(listOf(entry(1), entry(2)), limit = 5)
        db.setArchived(listOf(1L), archived = true)
        db.record(listOf(entry(3), entry(4)), limit = 2)
        assertEquals(listOf(4L, 3L, 1L), db.readAll().map { it.id })
        assertEquals(listOf(4L, 3L), db.clear(archived = false).sortedDescending())
        assertEquals(listOf(1L to true), db.readAll().map { it.id to it.archived })
    }

    @Test
    fun `hidden entries are never trimmed, and showing one clears where it came from`() {
        db.record(listOf(entry(1), entry(2)), limit = 5)
        db.setHidden(mapOf(1L to DownloadHistoryRepository.HiddenMove("content://media/1", "Download/Hazel/Hidden", "f1.mp4", "Download/Hazel/Video/")))
        db.record(listOf(entry(3), entry(4)), limit = 2)
        assertEquals(listOf(4L, 3L, 1L), db.readAll().map { it.id })
        assertEquals("Download/Hazel/Video/", db.readAll().last().hiddenFrom)
        db.setHidden(mapOf(1L to DownloadHistoryRepository.HiddenMove("content://media/1", "Download/Hazel/Video", "f1 (1).mp4", null)))
        val shown = db.readAll().last()
        assertEquals(Triple(false, null, "f1 (1).mp4"), Triple(shown.hidden, shown.hiddenFrom, shown.fileName))
    }

    @Test
    fun `tags are added, renamed into an existing tag, removed, and go with their entry`() {
        db.record(listOf(entry(1), entry(2), entry(3)), limit = 10)
        db.editTags(listOf(1L, 2L), add = listOf("Trip", "music"), remove = emptyList())
        db.editTags(listOf(3L), add = listOf("TRIP"), remove = emptyList())
        db.renameTag("music", "trip")
        assertEquals(mapOf(1L to listOf("Trip"), 2L to listOf("Trip"), 3L to listOf("TRIP")), db.readAll().associate { it.id to it.tags })
        db.editTags(listOf(2L), add = emptyList(), remove = listOf("trip"))
        db.remove(listOf(1L))
        db.addMissing(listOf(entry(3).copy(tags = listOf("Saved"))), limit = 10)
        assertEquals(mapOf(2L to emptyList(), 3L to listOf("Saved", "TRIP")), db.readAll().associate { it.id to it.tags })
        db.deleteTag("saved")
        assertEquals(listOf("TRIP"), db.readAll().single { it.id == 3L }.tags)
    }

    @Test
    fun `auto tags add only the rules turned on, without repeating a tag already there`() {
        val video = entry(1).copy(author = "  Some   Channel ", tags = listOf("youtube.com"), url = "https://www.youtube.com/watch?v=x")
        val text = { _: Int -> "Video" }
        assertEquals(listOf("youtube.com"), DownloadHistoryRepository.withAutoTags(video, AutoTagRules(), text))
        assertEquals(
            listOf("youtube.com", "Some Channel", "Video"),
            DownloadHistoryRepository.withAutoTags(video, AutoTagRules(author = true, site = true, type = true), text)
        )
        assertEquals(emptyList<String>(), DownloadHistoryRepository.withAutoTags(entry(2).copy(url = ""), AutoTagRules(author = true, site = true), text))
    }

    @Test
    fun `a version 1 database gains the newer columns and keeps its rows`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = context.getDatabasePath("history_v1.db").apply { parentFile?.mkdirs(); delete() }
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL(
                "CREATE TABLE entries (id INTEGER PRIMARY KEY, url TEXT NOT NULL, title TEXT NOT NULL, author TEXT NOT NULL, " +
                    "thumbnail TEXT, duration INTEGER NOT NULL, file_name TEXT NOT NULL, file_uri TEXT NOT NULL, " +
                    "saved_path TEXT NOT NULL, is_video INTEGER NOT NULL, size INTEGER NOT NULL, completed_at INTEGER NOT NULL, " +
                    "format_label TEXT NOT NULL, codec TEXT NOT NULL, bitrate REAL NOT NULL, embedded TEXT NOT NULL, " +
                    "is_image INTEGER NOT NULL, is_gallery INTEGER NOT NULL)"
            )
            old.execSQL("INSERT INTO entries VALUES (7,'u','t','',NULL,0,'f','c','p',1,0,7,'','',0,'',0,0)")
            old.version = 1
        }
        HistoryDatabase(context, "history_v1.db").use { upgraded ->
            assertEquals(listOf(Triple(7L, false, false)), upgraded.readAll().map { Triple(it.id, it.archived, it.hidden) })
        }
    }

    @Test
    fun `a merge keeps the stored entry, and a relocation points it at the new file`() {
        db.record(listOf(entry(1)), limit = 10)
        db.addMissing(listOf(entry(1).copy(title = "backup"), entry(2)), limit = 10)
        db.relocate(mapOf("content://media/1" to DownloadHistoryRepository.Relocation("content://media/42", "Download/Hazel/Video", "a (1).mp4")))
        val byId = db.readAll().associateBy { it.id }
        assertEquals(setOf(1L, 2L), byId.keys)
        assertEquals("t1", byId.getValue(1).title)
        assertEquals("content://media/42", byId.getValue(1).fileUri)
        assertEquals(entry(2), byId.getValue(2))
    }
}
