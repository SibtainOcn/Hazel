/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.util

import androidx.test.core.app.ApplicationProvider
import com.hazel.android.data.HistoryEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FolderAccessTest {

    private fun entry(id: Long, uri: String, hidden: Boolean = false) = HistoryEntry(
        id = id, url = "u$id", title = "t$id", author = "", thumbnail = null, durationSeconds = 0,
        fileName = "f$id.mp4", fileUri = uri, savedPath = "", isVideo = true, sizeBytes = 0, completedAt = id,
        hidden = hidden
    )

    private val card = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AHazel/document/1A2B-3C4D%3AHazel%2FVideo%2Fa.mp4"

    // Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.

    @Test
    fun `missing files group by the folder to ask for, files still found and plain downloads ask nothing`() = runBlocking {
        val entries = listOf(
            entry(1, card),
            entry(2, card.replace("a.mp4", "b.mp4")),
            entry(3, "content://media/external/video/media/9", hidden = true),
            entry(4, "content://media/external/video/media/10"),
            entry(5, card.replace("a.mp4", "c.mp4"))
        )
        val needs = FolderAccess.needs(ApplicationProvider.getApplicationContext(), entries, setOf(1, 2, 3, 4))
        assertEquals(listOf(setOf(1L, 2L), setOf(3L)), needs.map { it.ids })
        assertEquals(FolderAccess.HIDDEN, needs.last().key)
    }

    @Test
    fun `a picked folder holds itself and what is inside it, never a sibling with a longer name`() {
        assertEquals(
            listOf(true, true, true, false, false),
            listOf(
                FolderAccess.holds("1A2B-3C4D:Hazel", "1A2B-3C4D:Hazel"),
                FolderAccess.holds("1A2B-3C4D:Hazel", "1A2B-3C4D:Hazel/Video/Hidden/a.mp4"),
                FolderAccess.holds("1A2B-3C4D:", "1A2B-3C4D:Hazel/a.mp4"),
                FolderAccess.holds("1A2B-3C4D:Hazel", "1A2B-3C4D:Hazel2/a.mp4"),
                FolderAccess.holds("1A2B-3C4D:Hazel/Video", "1A2B-3C4D:Hazel/a.mp4")
            )
        )
    }
}
