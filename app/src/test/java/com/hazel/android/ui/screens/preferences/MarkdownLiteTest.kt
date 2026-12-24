package com.hazel.android.ui.screens.preferences

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The project's files as the docs screens read them. */
@RunWith(RobolectricTestRunner::class)
class MarkdownLiteTest {

    @Test
    fun listsNestAndWrappedLinesStayTogether() {
        val md = "# Title\npreface\n## [1.0]\n### Added\n- one\n  goes on\n  - inner\n- two\n1. first\n\nA line\nand more\n```\na  b\n```\n"
        val read = MarkdownLite.blocks(md).map { "${it.kind} ${it.depth} ${it.mark} ${it.text}" }
        assertEquals(
            listOf(
                "TITLE 0  [1.0]", "SECTION 0  Added", "ITEM 0 \u2022 one goes on", "ITEM 1 \u2022 inner", "ITEM 0 \u2022 two",
                "ITEM 0 1. first", "TEXT 0  A line and more", "CODE 0  a  b"
            ), read
        )
    }

    @Test
    fun marksBecomeStylesAndLinksOpen() {
        val words = docWords("**Bold** `a_b` <x> & [site](https://a.b/c_d?e=1&f=2)", Color.Red) {}
        assertEquals("Bold a_b <x> & site", words.text)
        assertTrue(words.spanStyles.any { it.item.fontFamily == FontFamily.Monospace && words.text.substring(it.start, it.end) == "a_b" })
        val link = words.getLinkAnnotations(0, words.length).single().item as androidx.compose.ui.text.LinkAnnotation.Url
        assertEquals("https://a.b/c_d?e=1&f=2", link.url)
    }

    /** Every entry of the real changelog is there, and none reads with its marks left in. */
    @Test
    fun theChangelogIsReadWhole() {
        val text = File("../CHANGELOG.md").readText()
        val blocks = MarkdownLite.blocks(text)
        val entries = text.lines().count { Regex("^\\s*([-*+]|\\d+[.)])\\s").containsMatchIn(it) }
        assertEquals(entries, blocks.count { it.kind == DocBlock.Kind.ITEM })
        assertEquals(text.lines().count { it.startsWith("## ") }, blocks.count { it.kind == DocBlock.Kind.TITLE })
        blocks.take(400).forEach { assertTrue(it.text, "**" !in docWords(it.text, Color.Red) {}.text) }
    }

    @Test
    fun theLicenceIsReflowed() {
        val blocks = MarkdownLite.plain(File("../LICENSE").readText())
        assertEquals(DocBlock.Kind.CENTRED, blocks.first().kind)
        assertTrue(blocks.any { it.kind == DocBlock.Kind.SECTION && it.text.startsWith("0. Definitions") })
    }
}
