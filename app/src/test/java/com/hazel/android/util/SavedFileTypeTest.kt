package com.hazel.android.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedFileTypeTest {

    @Test
    fun `images and text are saved under their own type, so a repeat name keeps its extension`() {
        assertEquals("image/png", MediaStoreHelper.mimeTypeOf("pin.png"))
        assertEquals("image/jpeg", MediaStoreHelper.mimeTypeOf("photo.JPG"))
        assertEquals("image/webp", MediaStoreHelper.mimeTypeOf("a.b.webp"))
        assertEquals("text/plain", MediaStoreHelper.mimeTypeOf("caption.txt"))
        assertEquals("video/mp4", MediaStoreHelper.mimeTypeOf("clip.mp4"))
    }

    @Test
    fun aRepeatedNameIsNumberedBeforeTheExtension() {
        val taken = setOf("Song.opus", "Song (1).opus", "README")
        assertEquals("Song (2).opus", MediaStoreHelper.freeName("Song.opus") { it in taken })
        assertEquals("a.b.webm", MediaStoreHelper.freeName("a.b.webm") { it in taken })
        assertEquals("README (1)", MediaStoreHelper.freeName("README") { it in taken })
    }
}
