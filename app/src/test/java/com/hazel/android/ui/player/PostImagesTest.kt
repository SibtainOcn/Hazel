package com.hazel.android.ui.player

import com.hazel.android.data.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostImagesTest {

    private fun entry(id: Long, url: String, uri: String, gallery: Boolean = true, image: Boolean = true, at: Long = id) =
        HistoryEntry(
            id = id, url = url, title = "", author = "", thumbnail = null, durationSeconds = 0,
            fileName = "$uri.jpg", fileUri = uri, savedPath = "", isVideo = !image, sizeBytes = 0,
            completedAt = at, isImage = image, isGallery = gallery
        )

    @Test
    fun `only images of the same gallery post, in download order`() {
        val post = "https://example.com/p/1"
        val history = listOf(
            entry(5, post, "c", at = 30),
            entry(1, post, "a", at = 10),
            entry(2, post, "v", image = false),
            entry(3, "https://example.com/p/2", "x"),
            entry(4, post, "b", at = 20),
            entry(6, post, "", at = 40),
            entry(7, post, "a", at = 50)
        )
        assertEquals(listOf("a", "b", "c"), postImages(history, "b").map { it.fileUri })
        assertTrue(postImages(history + entry(8, post, "y", gallery = false), "y").isEmpty())
    }
}
