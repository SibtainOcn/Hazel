package com.hazel.android.ui.screens.download

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitMessageTest {

    @Test
    fun `the first sentence is the title`() {
        assertEquals("Restored" to "Waiting downloads stay paused.", splitMessage("Restored. Waiting downloads stay paused."))
        assertEquals("This backup is from Hazel 2.6.1" to "Update the app.", splitMessage("This backup is from Hazel 2.6.1. Update the app."))
        assertEquals("復元しました" to "待機中です。", splitMessage("復元しました。待機中です。"))
    }

    @Test
    fun `one sentence and quoted names stay whole`() {
        assertEquals("Only one sentence." to "", splitMessage("Only one sentence."))
        assertEquals("“Mr. Beast.mp4” could not be copied" to "", splitMessage("“Mr. Beast.mp4” could not be copied"))
        assertEquals("”Mr. Beast.mp4“ کاپی نہیں ہو سکی" to "", splitMessage("”Mr. Beast.mp4“ کاپی نہیں ہو سکی"))
    }
}
