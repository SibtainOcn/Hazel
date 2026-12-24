package com.hazel.android.download

import com.hazel.android.download.ExtraArguments.Problem
import com.hazel.android.runtime.YtDlpRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraArgumentsTest {

    private fun one(line: String) = ExtraArguments.split(line).single()

    private fun problem(line: String) = ExtraArguments.problemOf(one(line))

    @Test
    fun `a line splits into options with their values and joins back to the same download`() {
        val line = """--retries 20  -o "%(uploader)s/%(title)s" -N4 --replace-in-metadata title "a b" c --referer='https://x.y/' --hls-use-mpegts --ppa "Merger:-vf \"x\"""""
        val items = ExtraArguments.split(line)
        assertEquals(listOf("--retries", "-o", "-N", "--replace-in-metadata", "--referer", "--hls-use-mpegts", "--ppa"), items.map { it.name })
        assertEquals(AdvancedSettings.splitArguments(line), items.flatMap { it.words })
        assertEquals(AdvancedSettings.splitArguments(line), AdvancedSettings.splitArguments(ExtraArguments.join(items)))
    }

    @Test
    fun `mistakes are named`() {
        assertEquals(Problem.NONE, problem("--retries 20"))
        assertEquals(Problem.NONE, problem("-N 4"))
        assertEquals(Problem.NONE, problem("--compat-options -multistreams"))
        assertEquals(Problem.UNKNOWN, problem("--retrys 5"))
        assertEquals("--retries", YtDlpOptions.nearest("--retrys"))
        assertNull(YtDlpOptions.nearest("--something-else"))
        assertEquals(Problem.NEEDS_VALUE, problem("--retries"))
        assertEquals(Problem.PRINTS_ONLY, problem("--list-formats"))
        assertEquals(Problem.NOT_AN_OPTION, problem("video"))
        assertEquals(Problem.OPEN_QUOTE, problem("""--referer "https"""))
        assertEquals(Problem.SKIPPED, problem("--cookies file.txt"))
        assertEquals(Problem.SKIPPED, problem("-P /sdcard"))
    }

    @Test
    fun `a name of one's own is taken unless it leaves the folder`() {
        assertEquals(Problem.NONE, problem("""-o "%(uploader)s/%(title)s""""))
        assertEquals(Problem.UNSAFE_NAME, problem("-o ../%(title)s"))
        assertEquals(Problem.UNSAFE_NAME, problem("-o /sdcard/x"))
        assertEquals("Mark/Clip.mp4", ExtraArguments.sampleName("%(uploader)s/%(title)s", mapOf("uploader" to "Mark", "title" to "Clip", "ext" to "mp4")))
    }

    @Test
    fun `only options that add up are kept twice`() {
        assertTrue(ExtraArguments.replaces(one("--retries 5"), one("--retries 20")))
        assertTrue(ExtraArguments.replaces(one("--output a"), one("-o b")))
        assertFalse(ExtraArguments.replaces(one("--add-headers A:1"), one("--add-headers B:2")))
    }

    private fun request(line: String) = YtDlpRequest(emptyList()).addOption("--retries", "10")
        .apply { applyExtraDownloadArguments(AdvancedSettings(downloadExtraArgs = line)) }

    @Test
    fun `options with several values stay in order when given twice`() {
        val twice = "--replace-in-metadata title a b --replace-in-metadata uploader c d"
        assertEquals("--retries 10 --retries 3 $twice".split(' '), request("$twice --retries 3").buildCommand())
    }

    @Test
    fun `a retry without what a site refused leaves out typed options too`() {
        assertTrue(request("--sponsorblock-remove=all").hasOption("--sponsorblock-remove"))
        val refused = RunFaults.withoutSubtitles(request("--embed-subs --sub-langs en,de"), listOf("de"))
        assertEquals("--retries 10 --embed-subs --sub-langs en,de,-de".split(' '), refused.buildCommand())
    }

    @Test
    fun `odd input never throws`() {
        listOf("-", "--", "=", "--=", "-o", "-o \"", "\\", "''", "--sub-langs ''", "--replace-in-metadata a", "\u202e --x", "%( --o %(", "a".repeat(50_000), "--a ".repeat(3_000)).forEach { line ->
            ExtraArguments.split(line).forEach { item ->
                ExtraArguments.problemOf(item)
                YtDlpOptions.nearest(item.name)
                item.value?.let { ExtraArguments.sampleName(it, emptyMap()) }
            }
            request(line).buildCommand()
        }
    }
}
