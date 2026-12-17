package com.hazel.android.ui.screens.history

import com.hazel.android.data.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorySearchTest {

    private val entry = HistoryEntry(
        id = 1, url = "https://www.youtube.com/watch?v=x", title = "Lofi Beats", author = "Chill Room", thumbnail = null,
        durationSeconds = 0, fileName = "Lofi Beats.m4a", fileUri = "", savedPath = "", isVideo = false,
        sizeBytes = 0, completedAt = 1, formatLabel = "High 256k", tags = listOf("Study")
    )

    private fun finds(query: String) = HistorySearch.matches(entry, HistorySearch.words(query))

    @Test
    fun `every word must turn up in title, author, tags, file name, quality or site`() {
        listOf("lofi", "  chill  ", "study", ".m4a", "256k", "youtube", "lofi youtube").forEach {
            assertEquals(it, true, finds(it))
        }
        assertEquals(false, finds("lofi vimeo"))
        assertEquals(emptyList<String>(), HistorySearch.words("   "))
    }
}
