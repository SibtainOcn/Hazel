package com.hazel.android.download

import org.junit.Assert.assertEquals
import org.junit.Test

class CutTimeTest {

    private fun type(keys: String, from: String = ""): String =
        keys.fold(from) { text, key -> CutTime.display(CutTime.edit(text, text + key)) }

    @Test
    fun `digits fill from the right and backspace drops the last one`() {
        assertEquals("1:30", type("130"))
        assertEquals("1:29:45", type("12945"))
        assertEquals("12:94", CutTime.display(CutTime.edit("1:29:45", "1:29:4")))
        assertEquals("1:25", type("5", from = "0:12.266"))
        assertEquals("", CutTime.display(CutTime.edit("0:01", "0:0")))
    }

    @Test
    fun `leaving the field settles overflow and keeps within the length`() {
        assertEquals("13:34", CutTime.commit("12:94", 0.0))
        assertEquals("0:58.250", CutTime.commit("1:30", 58.25))
        assertEquals("0:12.266", CutTime.commit("0:12.266", 58.25))
    }
}
