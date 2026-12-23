package com.hazel.android.ui.screens.download

import com.hazel.android.download.DownloadOptions
import kotlin.test.Test
import kotlin.test.assertEquals

class SheetOptionsTest {

    private val saved = DownloadOptions(videoContainer = "mp4")
    private val changed = saved.copy(videoContainer = "mkv")
    private val before = saved.copy(videoContainer = "webm")

    @Test
    fun `kept changes are read back from the saved settings`() {
        assertEquals(saved, sheetOptionsOf(keeps = true, saved = saved, own = changed, start = before))
    }

    @Test
    fun `changes that are not kept stay with their sheet`() {
        assertEquals(changed, sheetOptionsOf(keeps = false, saved = saved, own = changed, start = before))
        assertEquals(before, sheetOptionsOf(keeps = false, saved = saved, own = null, start = before))
        assertEquals(saved, sheetOptionsOf(keeps = false, saved = saved, own = null, start = null))
    }
}
