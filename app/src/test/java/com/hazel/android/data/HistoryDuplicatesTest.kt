package com.hazel.android.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryDuplicatesTest {

    private fun entry(id: Long, url: String, key: String?, clip: Boolean = false) = HistoryEntry(
        id, url, "", "", null, 0, "$id.mp4", "content://$id", "", true, 1, id, mediaKey = key, clip = clip
    )

    @Test
    fun `a record from before media ids pairs with a newer one of the same link`() {
        val entries = listOf(entry(1, "https://youtu.be/abc", null), entry(2, "https://www.youtube.com/watch?v=abc", "youtube/abc"))
        assertEquals(setOf(1L), DownloadHistoryRepository.duplicatesIn(entries))
    }

    @Test
    fun `two media of one page and clips stay`() {
        val tweet = "https://x.com/u/status/1"
        val entries = listOf(
            entry(1, tweet, "twitter/10"),
            entry(2, tweet, "twitter/11"),
            entry(3, "https://vimeo.com/5", "vimeo/5", clip = true),
            entry(4, "https://vimeo.com/5", "vimeo/5"),
            entry(5, "https://player.vimeo.com/video/5", "vimeo/5")
        )
        assertEquals(setOf(4L), DownloadHistoryRepository.duplicatesIn(entries))
    }
}
