package com.hazel.android.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EngineRuntimeTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `command keeps first-added option order, repeats, bare flags, then commands and links`() {
        val request = YtDlpRequest(listOf("u1", "u2"))
            .addOption("-f", "best")
            .addOption("--no-playlist")
            .addOption("--js-runtimes", "deno")
            .addOption("-f", "worst")
            .addOption("--retries", 3)
            .addCommands(listOf("--", "x"))
        assertEquals(
            listOf("-f", "best", "-f", "worst", "--no-playlist", "--js-runtimes", "deno", "--retries", "3", "--", "x", "u1", "u2"),
            request.buildCommand()
        )
        assertNull(request.getOption("--no-playlist"))
        assertEquals("best", request.getOption("-f"))
    }

    @Test
    fun `engine options add no-cache only without a cache dir`() {
        val js = File("/n/libqjs.so")
        val ff = File("/n/libffmpeg.so")
        val plain = YtDlpRequest("u").also { EngineRuntime.addEngineOptions(it, js, ff) }
        assertEquals(
            listOf("--no-cache-dir", "--js-runtimes", "quickjs:${js.absolutePath}", "--ffmpeg-location", ff.absolutePath, "u"),
            plain.buildCommand()
        )
        val cached = YtDlpRequest("u").addOption("--cache-dir", "/c").also { EngineRuntime.addEngineOptions(it, js, ff) }
        assertFalse(cached.hasOption("--no-cache-dir"))
    }

    @Test
    fun `deno goes first when the build has it, and not when QuickJS only is chosen`() {
        val js = File("/n/libqjs.so")
        val ff = File("/n/libffmpeg.so")
        val deno = File("/n/libdeno.so")
        val both = YtDlpRequest("u").also { EngineRuntime.addEngineOptions(it, js, ff, deno) }
        assertEquals(listOf("deno:${deno.absolutePath}", "quickjs:${js.absolutePath}"), both.getArguments("--js-runtimes"))
        val quickOnly = YtDlpRequest("u").also { EngineRuntime.addEngineOptions(it, js, ff, deno, quickJsOnly = true) }
        assertEquals(listOf("quickjs:${js.absolutePath}"), quickOnly.getArguments("--js-runtimes"))
    }

    @Test
    fun `check files finds changed and missing files, and needs a manifest`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            File(dir, "libqjs.so").writeText("abc")
            val abc = RuntimeInfo.FileEntry("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", 3)
            val ok = RuntimeInfo.Runtime(RuntimeInfo.Kind.QUICKJS, "1", mapOf("libqjs.so" to abc))
            assertEquals(RuntimeInfo.Check.Ok, RuntimeInfo.check(dir, listOf(ok)))
            File(dir, "libqjs.so").writeText("abd")
            val gone = RuntimeInfo.Runtime(RuntimeInfo.Kind.PYTHON, "1", mapOf("libpython.so" to abc))
            assertEquals(RuntimeInfo.Check.Damaged(listOf("libpython.so", "libqjs.so")), RuntimeInfo.check(dir, listOf(ok, gone)))
            val unknown = RuntimeInfo.Runtime(RuntimeInfo.Kind.FFMPEG, null, emptyMap())
            assertEquals(RuntimeInfo.Check.Unavailable, RuntimeInfo.check(dir, listOf(ok, unknown)))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `copied runtimes list every runtime with its version and the JavaScript one in use`() {
        fun rt(kind: RuntimeInfo.Kind, v: String) = RuntimeInfo.Runtime(kind, v, emptyMap())
        val base = listOf(rt(RuntimeInfo.Kind.PYTHON, "3.14.10"), rt(RuntimeInfo.Kind.FFMPEG, "9.1"), rt(RuntimeInfo.Kind.QUICKJS, "2026.06.04"))
        val withDeno = base + rt(RuntimeInfo.Kind.DENO, "2.9.8")
        assertEquals(
            "Python 3.14.10 · ffmpeg 9.1 · QuickJS 2026.06.04 · Deno 2.9.8 · JavaScript: Deno",
            RuntimeInfo.reportLine(withDeno, quickJsOnly = false)
        )
        assertEquals("JavaScript: QuickJS", RuntimeInfo.reportLine(withDeno, quickJsOnly = true).substringAfterLast(" · "))
        assertEquals(
            "Python 3.14.10 · ffmpeg 9.1 · QuickJS 2026.06.04 · JavaScript: QuickJS",
            RuntimeInfo.reportLine(base, quickJsOnly = false)
        )
    }

    @Test
    fun `progress reads percent and eta, keeps the last values, ffmpeg counts as 99`() {
        val parser = EngineRuntime.ProgressParser()
        val line = "[download]  42.5% of ~ 10.00MiB at 1.00MiB/s ETA 01:05"
        assertEquals(42.5f, parser.percent(line))
        assertEquals(65L, parser.eta(line))
        assertEquals(42.5f, parser.percent("[Merger] Merging formats"))
        assertEquals(99f, parser.percent("frame=10 size=    256kB time=00:00:01"))
    }

    @Test
    fun `symlink entries are found from the zip directory`() {
        val zip = temp.newFile("payload.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            for ((name, body) in listOf("usr/lib/libz.so.1.3.1" to "elf", "usr/lib/libz.so.1" to "libz.so.1.3.1")) {
                out.putNextEntry(ZipEntry(name))
                out.write(body.toByteArray())
                out.closeEntry()
            }
        }
        markSymlink(zip, "usr/lib/libz.so.1")
        assertEquals(setOf("usr/lib/libz.so.1"), PayloadZip.symlinkEntries(zip))
        assertTrue(PayloadZip.symlinkEntries(temp.newFile("plain.zip").also { writePlain(it) }).isEmpty())
    }

    /** Sets "made on Unix" and the symlink mode on [name]'s central directory record. */
    private fun markSymlink(zip: File, name: String) {
        val bytes = zip.readBytes()
        val wanted = name.toByteArray()
        var at = 0
        while (at < bytes.size - 46) {
            val isEntry = bytes[at] == 0x50.toByte() && bytes[at + 1] == 0x4B.toByte() &&
                bytes[at + 2] == 0x01.toByte() && bytes[at + 3] == 0x02.toByte()
            val nameLength = (bytes[at + 28].toInt() and 0xFF) or ((bytes[at + 29].toInt() and 0xFF) shl 8)
            if (isEntry && nameLength == wanted.size &&
                bytes.copyOfRange(at + 46, at + 46 + wanted.size).contentEquals(wanted)
            ) {
                bytes[at + 5] = 3
                bytes[at + 40] = 0xFF.toByte()
                bytes[at + 41] = 0xA1.toByte()
                zip.writeBytes(bytes)
                return
            }
            at++
        }
        error("entry $name not found")
    }

    private fun writePlain(file: File) = ZipOutputStream(file.outputStream()).use { out ->
        out.putNextEntry(ZipEntry("a.txt"))
        out.write(1)
        out.closeEntry()
    }
}
