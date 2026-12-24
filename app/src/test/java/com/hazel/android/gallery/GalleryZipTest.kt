package com.hazel.android.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream

class GalleryZipTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun count(file: File) = FileInputStream(file).use { GalleryZip.count(it.channel) }

    @Test
    fun `a packed post says how many files it holds`() {
        val work = temp.newFolder()
        repeat(12) { File(work, "photo $it.jpg").writeBytes(ByteArray(300) { b -> b.toByte() }) }
        assertTrue(GalleryZip.pack(work, "post"))
        assertEquals(12, count(File(work, "post.zip")))
    }

    @Test
    fun `a file that is no whole zip says nothing`() {
        assertNull(count(temp.newFile().apply { writeBytes(ByteArray(5)) }))
        assertNull(count(temp.newFile().apply { writeBytes(ByteArray(500)) }))
    }
}
