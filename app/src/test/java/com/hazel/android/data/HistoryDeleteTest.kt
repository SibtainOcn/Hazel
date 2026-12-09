package com.hazel.android.data

import com.hazel.android.util.MediaDeleter.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryDeleteTest {

    private fun entry(id: Long) = HistoryEntry(
        id = id, url = "https://example.com/$id", title = "t$id", author = "", thumbnail = null,
        durationSeconds = 0, fileName = "f$id.mp4", fileUri = "", savedPath = "", isVideo = true,
        sizeBytes = 0, completedAt = id
    )

    @Test
    fun `only deleted or already gone files lose their record`() {
        val outcome = DeleteOutcome.of(
            mapOf(1L to Result.DELETED, 2L to Result.GONE, 3L to Result.FAILED, 4L to Result.NEEDS_CONSENT)
        )
        assertEquals(setOf(1L, 2L), outcome.removedIds)
        assertEquals(setOf(4L), outcome.consentIds)
        assertEquals(1, outcome.deleted)
        assertEquals(1, outcome.failed)
    }

    @Test
    fun `a failed delete keeps every record`() {
        val outcome = DeleteOutcome.of(mapOf(1L to Result.FAILED, 2L to Result.FAILED))
        assertTrue(outcome.removedIds.isEmpty())
        assertEquals(2, outcome.failed)
    }



    @Test
    fun `repeated ids in older records become unique, the same way every read`() {
        val stored = listOf(entry(7L), entry(7L), entry(3L), entry(7L))
        val first = DownloadHistoryRepository.uniqueIds(stored).map { it.id }
        assertEquals(first.size, first.toSet().size)
        assertEquals(7L, first[0])
        assertEquals(first, DownloadHistoryRepository.uniqueIds(stored).map { it.id })
    }

    @Test
    fun `a kept file moved to Downloads keeps its record and points at the new place`() {
        val kept = entry(1L).copy(fileUri = "content://hazel/kept/a.mp4", savedPath = "Android/data/x/files/Kept")
        val other = entry(2L).copy(fileUri = "content://media/9")
        val moved = DownloadHistoryRepository.relocated(
            listOf(kept, other),
            mapOf(kept.fileUri to DownloadHistoryRepository.Relocation("content://media/42", "Download/Hazel/Video", "a (1).mp4"))
        )
        assertEquals(listOf(1L, 2L), moved.map { it.id })
        assertEquals("content://media/42", moved[0].fileUri)
        assertEquals("Download/Hazel/Video", moved[0].savedPath)
        assertEquals("a (1).mp4", moved[0].fileName)
        assertEquals(other, moved[1])
    }

    @Test
    fun `keeping a file moves it beside the work folder under a free name`() {
        val root = java.nio.file.Files.createTempDirectory("kept").toFile()
        try {
            val work = java.io.File(root, "Hazel/dl_0123456789abcdef").apply { mkdirs() }
            val keptDir = com.hazel.android.util.KeptDownloads.dirBeside(work.parentFile!!)
            java.io.File(keptDir.apply { mkdirs() }, "clip.mp4").writeText("old")
            val file = java.io.File(work, "clip.mp4").apply { writeText("new") }
            val kept = com.hazel.android.util.KeptDownloads.keep(file, keptDir)!!
            assertEquals(java.io.File(root, "Kept"), kept.parentFile)
            assertEquals("clip (1).mp4", kept.name)
            assertEquals("new", kept.readText())
            assertTrue(!file.exists())
        } finally {
            root.deleteRecursively()
        }
    }


}
