package com.hazel.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * No sheet or dialog is opened inside a bottom sheet's own window.
 *
 * A bottom sheet and a dialog each get a window of their own. One composed inside another's
 * content lives in that window, and closing it can leave the outer sheet ignoring every touch,
 * wholly or in part, until it is dragged away and opened again (#77, #118, and the Tags and
 * Hide chips in Adjust). The fix is always the same: keep what is open in the sheet's state
 * and compose the inner sheet or dialog beside the sheet, not inside it.
 *
 * This reads the source, so it needs no device: it finds every composable that opens a
 * window, directly or through any chain of calls, and fails when one is called inside the
 * content of a bottom sheet, or of a wrapper that puts its content in one. A dialog over a
 * full-screen Dialog screen is left alone: that is how such screens ask, and works. Anchored popups (DropdownMenu, Popup, tooltips) are left out:
 * they sit over their anchor and are dismissed with it.
 */
class SheetWindowsTest {

    /**
     * Places that knowingly compose a window inside another, each with why. Keep it short:
     * fix the place rather than adding to it. An entry that no longer matches fails too.
     */
    private val known = mapOf(
        // Hazel Gallery share fills one host sheet with the item or post sheet, which then
        // draws in place (LocalInHostSheet). Their own dialogs land in the host's window.
        "GalleryShareContent.kt: GalleryItemSheet" to "host sheet filled in place",
        "GalleryShareContent.kt: GalleryPostSheet" to "host sheet filled in place",
        // The offline player sheet holds the inline player, whose full screen and quality
        // dialogs open from inside the sheet.
        "OfflinePlayer.kt: InlinePlayer" to "player dialogs inside the player sheet",
    )

    @Test
    fun noWindowOpensInsideAnotherWindow() {
        val found = Scanner(sources()).nested()
        val keys = found.map { it.key }.toSet()

        val unexpected = found.filter { it.key !in known }
        if (unexpected.isNotEmpty()) {
            fail(
                "A sheet or dialog is composed inside a bottom sheet's window. Closing it " +
                    "can leave the outer sheet ignoring touches. Keep its open state in the sheet and " +
                    "compose it beside the sheet, as SheetPickWindows does:\n" +
                    unexpected.joinToString("\n") { "  ${it.where}: ${it.chain}" }
            )
        }
        val stale = known.keys - keys
        assertTrue("Fixed, so take them out of SheetWindowsTest.known: $stale", stale.isEmpty())
    }

    @Test
    fun scannerCatchesDirectAndIndirectNesting() {
        val src = mapOf(
            "A.kt" to """
                @Composable fun Ask(open: Boolean) { if (open) AlertDialog(onDismissRequest = {}, confirmButton = {}) }
                @Composable fun Chip() { Ask(true) } // a dialog two calls away
                @Composable fun Frame(content: @Composable () -> Unit) { ModalBottomSheet(onDismissRequest = {}, content = content) }
                @Composable fun Bad() {
                    ModalBottomSheet(onDismissRequest = {}) {
                        Text("AlertDialog(") /* AlertDialog( in a comment */
                        Chip()
                    }
                    Frame { com.x.Ask(true) }
                }
                @Composable fun Good(open: Boolean) {
                    ModalBottomSheet(onDismissRequest = {}) { Text("ok") }
                    if (open) Ask(true)
                }
            """.trimIndent()
        )
        val found = Scanner(src).nested().map { it.where + " " + it.chain }
        assertEquals(listOf("A.kt:7 Chip > Ask > AlertDialog", "A.kt:9 Ask > AlertDialog"), found)
    }

    private fun sources(): Map<String, String> {
        val root = File("src/main/java")
        assertTrue("Run from the app module: ${root.absolutePath}", root.isDirectory)
        return root.walk().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(root).path.replace('\\', '/') to it.readText() }
    }

    private class Found(val file: String, val line: Int, val chain: String) {
        val key = "${file.substringAfterLast('/')}: ${chain.substringBefore(" >")}"
        val where = "$file:$line"
    }

    private class Scanner(raw: Map<String, String>) {
        private val files = raw.mapValues { blank(it.value) }

        /** A function's body and its composable lambda parameters. */
        private inner class Fn(val body: String, val slots: List<String>) {
            /** The calls in the body with the text of their arguments, read once. */
            val spans by lazy { callSpans(body).map { (callee, span) -> callee to body.substring(span) } }
        }

        private val fns: Map<String, List<Fn>> = buildMap<String, MutableList<Fn>> {
            for (text in files.values) {
                for (m in FUN.findAll(text)) {
                    val paramsEnd = close(text, m.range.last) ?: continue
                    val body = body(text, paramsEnd) ?: continue
                    val params = text.substring(m.range.last + 1, paramsEnd)
                    val slots = SLOT.findAll(params).map { it.groupValues[1] }.toList()
                    getOrPut(m.groupValues[1]) { mutableListOf() }.add(Fn(body, slots))
                }
            }
        }

        /** Each window-making function and the call it makes on the way to a window. */
        private val makers: Map<String, String?> = buildMap {
            WINDOWS.forEach { put(it, null) }
            var grew = true
            while (grew) {
                grew = false
                for ((name, list) in fns) {
                    if (name in this) continue
                    val via = list.firstNotNullOfOrNull { fn -> calls(fn.body).firstOrNull { it.first in this }?.first }
                    if (via != null) { put(name, via); grew = true }
                }
            }
        }

        /** Calls whose arguments are composed inside a bottom sheet: the sheets and wrappers passing content in. */
        private val hosts: Set<String> = buildSet {
            addAll(SHEETS)
            var grew = true
            while (grew) {
                grew = false
                for ((name, list) in fns) {
                    if (name in this) continue
                    val passes = list.any { fn ->
                        fn.slots.isNotEmpty() && fn.spans.any { (callee, args) ->
                            callee in this && fn.slots.any { Regex("\\b$it\\b").containsMatchIn(args) }
                        }
                    }
                    if (passes) { add(name); grew = true }
                }
            }
        }

        fun nested(): List<Found> = files.flatMap { (path, text) ->
            callSpans(text).filter { it.first in hosts }.flatMap { (_, span) ->
                calls(text.substring(span)).filter { it.first in makers }.map { (name, at) ->
                    val offset = span.first + at
                    Found(path, text.substring(0, offset).count { it == '\n' } + 1, chain(name))
                }
            }
        }.distinctBy { it.where + it.chain }.sortedBy { it.where }

        private fun chain(name: String): String =
            generateSequence(name) { makers[it] }.take(12).joinToString(" > ")

        /** Each call in [text] with the range of its arguments and trailing lambda. */
        private fun callSpans(text: String): List<Pair<String, IntRange>> = CALL.findAll(text).filterNot { declared(text, it) }.mapNotNull { m ->
            val open = m.range.last
            var end = (if (text[open] == '(') close(text, open) else closeBrace(text, open)) ?: return@mapNotNull null
            if (text[open] == '(') {
                var k = end + 1
                while (k < text.length && text[k] == ' ') k++
                if (k < text.length && text[k] == '{') end = closeBrace(text, k) ?: end
            }
            m.groupValues[1] to (open + 1 until end)
        }.toList()

        private fun calls(text: String): List<Pair<String, Int>> =
            CALL.findAll(text).filterNot { declared(text, it) }.map { it.groupValues[1] to it.range.first }.toList()

        /** Whether [m] names a function or class being declared rather than called. */
        private fun declared(text: String, m: MatchResult): Boolean =
            DECL.containsMatchIn(text.substring(maxOf(0, m.range.first - 120), m.range.first))

        /** The body after a parameter list closing at [paramsEnd]: a block, or an expression. */
        private fun body(text: String, paramsEnd: Int): String? {
            val head = HEAD.find(text, paramsEnd + 1)?.takeIf { it.range.first == paramsEnd + 1 } ?: return null
            val at = head.groups[2]!!.range.first
            if (text[at] == '{') return closeBrace(text, at)?.let { text.substring(at, it) }
            val call = CALL.find(text, at) ?: return null
            if (text.substring(at + 1, call.range.first).isNotBlank()) return null
            return callSpans(text.substring(call.range.first)).firstOrNull()?.let { (_, span) ->
                text.substring(call.range.first, call.range.first + span.last + 1)
            }
        }

        companion object {
            /** Bottom sheets: the windows that stop taking touches when one is opened inside them. */
            val SHEETS = setOf("ModalBottomSheet", "M3ModalBottomSheet")

            /** Composables that open a window of their own. */
            val WINDOWS = SHEETS + setOf("AlertDialog", "M3AlertDialog", "BasicAlertDialog", "Dialog", "DatePickerDialog", "TimePickerDialog")
            val FUN = Regex("""\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?([A-Z]\w*)\s*\(""")
            val CALL = Regex("""(?<![\w])([A-Z]\w*)\s*[({]""")
            val SLOT = Regex("""(\w+)\s*:\s*\(?\s*@Composable""")
            val DECL = Regex("""\b(fun|class|interface|object)\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?$""")
            val HEAD = Regex("""\s*(:[^{=\n]+)?\s*([{=])""")

            fun close(s: String, open: Int): Int? = match(s, open, '(', ')')
            fun closeBrace(s: String, open: Int): Int? = match(s, open, '{', '}')

            private fun match(s: String, open: Int, o: Char, c: Char): Int? {
                var depth = 0
                for (i in open until s.length) {
                    if (s[i] == o) depth++ else if (s[i] == c && --depth == 0) return i
                }
                return null
            }

            /** [s] with comments and string and char literals as spaces, lines kept. */
            fun blank(s: String): String {
                val out = StringBuilder(s)
                fun wipe(from: Int, to: Int) { for (k in from until minOf(to, s.length)) if (out[k] != '\n') out[k] = ' ' }
                var i = 0
                while (i < s.length) {
                    when {
                        s.startsWith("//", i) -> { val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }; wipe(i, e); i = e }
                        s.startsWith("/*", i) -> {
                            var depth = 0; var k = i
                            while (k < s.length) {
                                if (s.startsWith("/*", k)) { depth++; k += 2 } else if (s.startsWith("*/", k)) { depth--; k += 2; if (depth == 0) break } else k++
                            }
                            wipe(i, k); i = k
                        }
                        s.startsWith("\"\"\"", i) -> { val e = s.indexOf("\"\"\"", i + 3).let { if (it < 0) s.length else it + 3 }; wipe(i, e); i = e }
                        s[i] == '"' -> {
                            var k = i + 1
                            while (k < s.length && s[k] != '"' && s[k] != '\n') k += if (s[k] == '\\') 2 else 1
                            wipe(i, k + 1); i = k + 1
                        }
                        s[i] == '\'' && i + 2 < s.length && (s[i + 2] == '\'' || s[i + 1] == '\\') -> {
                            val e = s.indexOf('\'', i + 2).let { if (it < 0) s.length else it + 1 }
                            wipe(i, e); i = e
                        }
                        else -> i++
                    }
                }
                return out.toString()
            }
        }
    }
}
