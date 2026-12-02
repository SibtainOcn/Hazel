package com.hazel.android.download

import org.junit.Assert.assertEquals
import org.junit.Test

class ProcessingResetTest {

    @Test
    fun `reset restores processing options and keeps what the sheet saved`() {
        val changed = DownloadOptions(
            embedThumbnail = !DownloadOptions().embedThumbnail,
            videoQuality = 480,
            filenameTemplate = "%(uploader)s - %(title)s.%(ext)s",
            splitByChapters = true
        )
        val reset = changed.processingReset()
        assertEquals(DownloadOptions(filenameTemplate = changed.filenameTemplate, splitByChapters = true), reset)
    }
}
