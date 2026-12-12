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
        context.dataStore.edit { it[key] = """[{"id":5,"url":"a","title":"old","completedAt":5},{"id":6,"url":"b","completedAt":6}]""" }
        assertEquals(listOf(6L, 5L), DownloadHistoryRepository.getHistory(context).first().map { it.id })
        assertNull(context.dataStore.data.first()[key])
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
