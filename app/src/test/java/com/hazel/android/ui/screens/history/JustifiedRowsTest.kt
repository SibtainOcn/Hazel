package com.hazel.android.ui.screens.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class JustifiedRowsTest {

    @Test
    fun `rows fill the width, keep every item in order, and the last row is not stretched`() {
        val random = Random(7)
        val ratios = FloatArray(500) { listOf(0.2f, 0.56f, 0.75f, 1f, 1.33f, 1.78f, 4f)[random.nextInt(7)] }
        val width = 384f
        val target = 160f
        val gap = 4f
        val rows = justify(ratios.size, { ratios[it] }, width, target, gap)

        assertEquals(0, rows.first().start)
        assertEquals(ratios.size, rows.last().end)
        rows.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start) }
        rows.dropLast(1).forEach { row ->
            assertTrue(row.full && row.end > row.start)
            val drawn = (row.start until row.end).sumOf { (clampRatio(ratios[it]) * row.height).toDouble() } + gap * (row.end - row.start - 1)
            assertEquals(width.toDouble(), drawn, 0.01)
            assertTrue(row.height in 0.5f * target..2f * target)
        }
        val last = rows.last()
        assertFalse(last.full)
        assertEquals(target, last.height)
        assertTrue((last.start until last.end).sumOf { (clampRatio(ratios[it]) * target).toDouble() } <= width)
    }

    @Test
    fun `landscape videos pair up on a phone instead of each filling a row`() {
        for (width in listOf(296f, 336f, 387f, 576f)) {
            val target = (width * 0.42f).coerceIn(140f, 240f)
            val rows = justify(6, { if (it == 5) 2.4f else 16f / 9f }, width, target, 6f)
            rows.dropLast(1).forEach { assertTrue(it.end - it.start >= 2) }
        }
        assertEquals(1.8f, clampRatio(2.4f))
    }

    @Test
    fun `wide items crop so three share a phone row and tall items keep their shape`() {
        for (width in listOf(296f, 336f, 360f, 387f, 411f)) {
            val target = (width * 0.42f).coerceIn(140f, 240f)
            val cap = wideCap(width, target, 6f)
            assertTrue(cap in 0.85f..1f)
            val rows = justify(9, { minOf(16f / 9f, cap) }, width, target, 6f)
            rows.forEach { assertEquals(3, it.end - it.start) }
        }
        assertEquals(0.56f, minOf(clampRatio(0.56f), wideCap(387f, 162.5f, 6f)))
    }
}
