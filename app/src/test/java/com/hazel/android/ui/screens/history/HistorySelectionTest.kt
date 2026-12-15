package com.hazel.android.ui.screens.history

import com.hazel.android.data.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistorySelectionTest {

    private fun entry(id: Long) = HistoryEntry(
        id = id, url = "https://example.com/$id", title = "t$id", author = "", thumbnail = null,
        durationSeconds = 0, fileName = "f$id.mp4", fileUri = "", savedPath = "", isVideo = true,
        sizeBytes = 0, completedAt = id
    )

    private val list = (1L..5L).map(::entry)







    @Test
    fun `targets are only picked rows still on the list`() {
        val shown = list.take(3)
        val targets = HistorySelection.targets(setOf(2L, 4L, 99L), shown)
        assertEquals(listOf(2L), targets.map { it.id })
    }

    @Test
    fun `a single pick never widens to the whole list`() {
        val targets = HistorySelection.targets(setOf(3L), list)
        assertEquals(listOf(3L), targets.map { it.id })
    }

    @Test
    fun `tag groups stand where their first download is and untagged ones keep their place`() {
        val tagged = { id: Long, tag: String -> entry(id).copy(tags = listOf(tag)) }
        val shown = listOf(entry(1), tagged(2, "a"), entry(3), entry(4), tagged(5, "b"), tagged(6, "a"))
        val lines = linesOf(shown, columns = 2).map { line ->
            when (line) {
                is HistoryLine.Group -> line.group.tag + line.group.entries.map { it.id }
                is HistoryLine.Entries -> line.entries.map { it.id }.toString()
            }
        }
        assertEquals(listOf("[1]", "a[2, 6]", "[3, 4]", "b[5]"), lines)
    }
}
