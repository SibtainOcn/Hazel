package com.hazel.android.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CutTimeTest {

    private fun type(keys: String, from: String = ""): String =
        keys.fold(from) { text, key -> CutTime.display(CutTime.edit(text, text + key)) }

    private fun backspace(text: String): String = CutTime.display(CutTime.edit(text, text.dropLast(1)))

    @Test
    fun `digits fill from the right, one to ten of them`() {
        val expected = listOf("0:01", "0:12", "1:23", "12:34", "1:23:45", "12:34:56", "12:34:56", "12:34:56", "12:34:56", "12:34:56")
        expected.forEachIndexed { i, shown -> assertEquals(shown, type("1234567890".take(i + 1))) }
        assertEquals("12:34:56", CutTime.display(CutTime.edit("", "1234567890")))
        assertEquals("", type("000"))
        assertEquals("1:00", type("0100"))
    }

    @Test
    fun `backspace drops a fraction first, then the last digit`() {
        assertEquals("0:12", backspace("0:12.266"))
        assertEquals("12:94", backspace("1:29:45"))
        assertEquals("", backspace("0:01"))
        assertEquals("1:25", type("5", from = "0:12.266"))
    }

    @Test
    fun `leaving the field settles overflow, the length and an empty field`() {
        assertEquals("13:34", CutTime.commit("12:94", 0.0))
        assertEquals("100:40:39", CutTime.commit("99:99:99", 0.0))
        assertEquals("0:58.250", CutTime.commit("1:30", 58.25))
        assertEquals("0:12.266", CutTime.commit("0:12.266", 58.25))
        assertEquals("0:00", CutTime.commit("", 58.25, blank = 0.0))
        assertEquals("0:58.250", CutTime.commit("", 58.25, blank = 58.25))
        assertEquals("", CutTime.commit("", 0.0))
    }

    @Test
    fun `a full field and a time past the length are told apart`() {
        assertTrue(CutTime.isFull("12:34:56", "12:34:567"))
        assertFalse(CutTime.isFull("1:23:45", "1:23:456"))
        assertTrue(CutTime.pastLength("1:30", 58.25))
        assertTrue(CutTime.pastLength("12:94", 600.0))
        assertFalse(CutTime.pastLength("0:58.250", 58.25))
        assertFalse(CutTime.pastLength("9:99:99", 0.0))
    }
}
