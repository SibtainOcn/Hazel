package com.hazel.android.ui.player

import com.hazel.android.data.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerImagesTest {

    private fun entry(id: Long, uri: String, image: Boolean = true, archived: Boolean = false) =
        HistoryEntry(
            id = id, url = "", title = "", author = "", thumbnail = null, durationSeconds = 0,
            fileName = "$uri.jpg", fileUri = uri, savedPath = "", isVideo = !image, sizeBytes = 0,
            completedAt = id, isImage = image, archived = archived
        )

    @Test
    fun `pictures of the opened list in its order, else every picture not archived`() {
        val history = listOf(
            entry(1, "a"), entry(2, "v", image = false), entry(3, "b"),
            entry(4, "c", archived = true), entry(5, ""), entry(6, "a")
        )
        assertEquals(listOf("b", "a"), viewerImages(history, longArrayOf(3, 2, 1, 9), "a").map { it.fileUri })
        assertEquals(listOf("a", "b"), viewerImages(history, null, "b").map { it.fileUri })
        assertTrue(viewerImages(history, longArrayOf(3), "a").isEmpty())
    }
}
