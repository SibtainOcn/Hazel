package com.hazel.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagOrderTest {

    @Test
    fun `moving a tag in a narrower view keeps the places of tags it does not list`() {
        val saved = listOf("music", "news", "clips", "travel")
        val moved = DownloadHistoryRepository.movedOrder(listOf("Music", "Clips", "Fresh"), saved, "Clips", -1)

        assertEquals(listOf("clips", "news", "music", "travel", "fresh"), moved)
        assertNull(DownloadHistoryRepository.movedOrder(listOf("Music"), saved, "Music", -1))
    }
}
