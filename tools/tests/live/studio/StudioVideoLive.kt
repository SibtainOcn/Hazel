/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.studio

import com.hazel.android.trimmer.AudioConvert
import com.hazel.android.trimmer.FileTrimmer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlin.math.hypot

/** Makes real videos with Studio's own engine and looks where the pictures ended up. By hand only, see the README. */
class StudioVideoLive {

    private val folder = createTempDirectory("studio-live").toFile()
    private val work = File(folder, "work").apply { mkdirs() }

    @After fun clean() {
        folder.deleteRecursively()
    }

    private fun ffmpeg(vararg args: String): String {
        val process = ProcessBuilder(listOf("ffmpeg", "-hide_banner", "-nostdin", "-y") + args).redirectErrorStream(true).start()
        return process.inputStream.bufferedReader().readText().also { process.waitFor() }
    }

    private val corners = listOf(Color(0xD02020), Color(0x20B020), Color(0x2030D0), Color(0xD0D020))

    /** Four colours, so every place in the picture tells where it came from. */
    private fun sheet(name: String, w: Int, h: Int, clear: Boolean = false): File {
        val image = BufferedImage(w, h, if (clear) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        corners.forEachIndexed { i, c ->
            if (clear && i == 3) return@forEachIndexed
            g.color = c
            g.fillRect(if (i % 2 == 0) 0 else w / 2, if (i < 2) 0 else h / 2, w - w / 2, h - h / 2)
        }
        return File(folder, name).also { ImageIO.write(image, "png", it) }
    }

    private fun video(name: String, sheet: File, seconds: Int, vararg options: String): File = File(folder, name).also {
        val said = ffmpeg(
            "-loop", "1", "-t", "$seconds", "-i", sheet.path, "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=44100:duration=$seconds",
            "-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p", "-colorspace", "bt709", "-color_trc", "bt709", "-color_primaries", "bt709",
            "-c:v", "libx264", "-c:a", "aac", *options, it.path
        )
        assertTrue(said, it.length() > 0)
    }

    private class Item(val file: File, val clip: StudioClip, val still: Boolean, val listing: String) {
        val picture: StudioPicture = StudioPicture.parse(listing)!!.let { if (still) it.copy(rate = 0f) else it }
        val audio = StudioAudio.parse(FileTrimmer.audioLine(listing))
    }

    private var ids = 1L
    private fun item(file: File, seconds: Double, place: StudioPlace = StudioPlace(), from: Double = 0.0, muted: Boolean = false): Item {
        val still = file.extension == "png"
        val source = if (still) StudioClip.ENDLESS else (FileTrimmer.parseDuration(ffmpeg("-i", file.path)) * 1e6).toLong()
        val clip = StudioClip(ids, ids.toInt(), source, (from * 1e6).toLong(), ((from + seconds) * 1e6).toLong(), muted, place = place)
        ids++
        return Item(file, clip, still, ffmpeg("-i", file.path))
    }

    private fun export(items: List<Item>, canvas: StudioCanvas, look: StudioLook = StudioLook(), behind: File? = null): File {
        val out = File(folder, "out.mp4")
        fun of(clip: StudioClip) = items.first { it.clip.id == clip.id }
        val inputs = object : StudioInputs {
            override fun <T> use(clip: StudioClip, block: (StudioInput) -> T): T = block(StudioInput(listOf("-i", of(clip).file.path)) { it.start() })
        }
        var last = 0f
        val done = StudioEngine("ffmpeg", null, work, inputs) { 4 }.runVideo(
            items.map { it.clip }, canvas, { of(it).audio }, { of(it).picture }, { c -> of(c).file.takeIf { of(c).still } },
            out, listOf("-metadata", "title=Live"), look = look, behind = behind
        ) { f, _ ->
            assertTrue("progress goes on", f >= last)
            last = f
        }
        assertTrue(done)
        assertEquals("nothing is left behind", emptyList<String>(), work.list().orEmpty().toList())
        return out
    }

    private fun frame(video: File, seconds: Double): BufferedImage {
        val png = File(folder, "frame.png")
        ffmpeg("-ss", "$seconds", "-i", video.path, "-frames:v", "1", "-vf", "scale=in_color_matrix=bt709,format=rgb24", png.path)
        return ImageIO.read(png)
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 90

    /** Every place of the picture is where the shared maths puts it, up to four pixels, its own or the video's, from the seams. */
    private fun check(name: String, shown: BufferedImage, item: Item, canvas: StudioCanvas, clear: Boolean = false) {
        val spot = StudioFrame.spot(item.clip.place, item.picture.aspect, canvas.width.toFloat(), canvas.height.toFloat())
        val c = spot.crop
        val (ox, oy) = spot.at(0.5f, 0.5f)
        val slack = 4f * maxOf(1f, spot.width / (c.width * item.picture.width))
        var looked = 0
        for (i in 0..40) for (j in 0..40) {
            val u = i / 40f
            val v = j / 40f
            val (x, y) = spot.at(u, v)
            if (x < 3 || y < 3 || x > canvas.width - 4 || y > canvas.height - 4) continue
            val m = if (spot.mirrored) 1 - u else u
            if (m < c.left + 0.01f || m > 1 - c.right - 0.01f || v < c.top + 0.01f || v > 1 - c.bottom - 0.01f) continue
            if (u == 0.5f || v == 0.5f) continue
            val quarter = (if (u < 0.5f) 0 else 1) + if (v < 0.5f) 0 else 2
            val want = if (clear && quarter == 3) Color.BLACK else corners[quarter]
            assertTrue("$name: ${Color(shown.getRGB(x.toInt(), y.toInt()))} for $want at $u $v", near(Color(shown.getRGB(x.toInt(), y.toInt())), want))
            looked++
        }
        assertTrue("$name: looked at $looked", looked > 60)
        // Right beside the seams, where a shift of a few pixels shows.
        for ((u, v) in listOf(0.499f to 0.35f, 0.501f to 0.35f, 0.35f to 0.499f, 0.35f to 0.501f, 0.65f to 0.499f)) {
            val (x, y) = spot.at(u, v)
            val (sx, sy) = spot.at(if (abs(u - 0.5f) < 0.01f) 0.5f else u, if (abs(v - 0.5f) < 0.01f) 0.5f else v)
            val d = hypot(x - sx, y - sy).coerceAtLeast(0.01f)
            val px = sx + (x - sx) / d * slack
            val py = sy + (y - sy) / d * slack
            val m = if (spot.mirrored) 1 - u else u
            if (m < c.left || m > 1 - c.right || v < c.top || v > 1 - c.bottom || px < 2 || py < 2 || px > canvas.width - 3 || py > canvas.height - 3) continue
            val want = corners[(if (u < 0.5f) 0 else 1) + if (v < 0.5f) 0 else 2]
            assertTrue("$name: seam at $u $v, middle $ox $oy", near(Color(shown.getRGB(px.toInt(), py.toInt())), want))
        }
    }

    private val places = mapOf(
        "as it is" to StudioPlace(),
        "moved and small" to StudioPlace(x = 0.2f, y = -0.15f, zoom = 0.5f),
        "turned" to StudioPlace(x = 0.03f, zoom = 0.8f, turn = -14f),
        "zoomed far in" to StudioPlace(x = 0.4f, y = 0.9f, zoom = 5f),
        "zoomed in and turned" to StudioPlace(x = -0.3f, y = 0.2f, zoom = 3f, turn = 33f),
        "cropped" to StudioPlace(crop = StudioCrop(0.3f, 0.08f, 0.08f, 0.2f)),
        "mirrored and cropped" to StudioPlace(mirrored = true, crop = StudioCrop(0.3f, 0.1f, 0.05f, 0.25f)),
        "a quarter round" to StudioPlace(quarters = 1),
        "all at once" to StudioPlace(0.05f, -0.04f, 1.3f, 21f, 3, true, StudioCrop(0.1f, 0.2f, 0.25f, 0.05f))
    )

    @Test
    fun `clips land where the preview shows them`() {
        val wide = video("wide.mp4", sheet("wide.png", 1280, 720), 2)
        val flat = video("flat.mp4", sheet("flat.png", 1280, 720), 2)
        val upright = File(folder, "upright.mp4").also { ffmpeg("-display_rotation", "90", "-i", flat.path, "-c", "copy", it.path) }
        val picture = sheet("photo.png", 900, 700)
        for (canvas in listOf(StudioCanvas(1080, 1920, 30), StudioCanvas(1270, 540, 30))) {
            for ((name, place) in places) {
                for (file in listOf(wide, picture)) {
                    val item = item(file, 1.0, place)
                    check("$name ${file.name} ${canvas.width}", frame(export(listOf(item), canvas), 0.5), item, canvas)
                }
            }
        }
        val turned = item(upright, 1.0)
        assertEquals(720 to 1280, turned.picture.width to turned.picture.height)
        val shown = frame(export(listOf(turned), StudioCanvas(720, 1280, 30)), 0.5)
        val upCorners = listOf(shown.getRGB(100, 100), shown.getRGB(620, 100), shown.getRGB(100, 1180), shown.getRGB(620, 1180)).map(::Color)
        // Turned a quarter back, as a player shows it.
        listOf(1, 3, 0, 2).forEachIndexed { i, c -> assertTrue("$i ${upCorners[i]}", near(upCorners[i], corners[c])) }
    }

    @Test
    fun `clear pictures and blurred space keep what is behind`() {
        val clear = item(sheet("clear.png", 800, 800, clear = true), 1.0)
        val canvas = StudioCanvas(1080, 1920, 30)
        check("clear", frame(export(listOf(clear), canvas), 0.5), clear, canvas, clear = true)

        val wide = item(video("wide.mp4", sheet("wide.png", 1280, 720), 2), 1.0)
        val shown = frame(export(listOf(wide), canvas.copy(back = StudioBack(BackKind.BLUR))), 0.5)
        check("blurred", shown, wide, canvas)
        val above = Color(shown.getRGB(200, 200))
        assertTrue("$above", above.red in 60..160 && above.green < 60 && above.blue < 60)
    }

    @Test
    fun `a bright phone video is toned down to normal colours`() {
        val hdr = File(folder, "hdr.mp4").also {
            ffmpeg(
                "-f", "lavfi", "-i", "color=c=gray:s=1280x720:r=30:d=1", "-vf",
                "zscale=tin=bt709:min=bt709:pin=bt709:t=arib-std-b67:p=bt2020:m=bt2020nc:npl=203,format=yuv420p10le",
                "-c:v", "libx265", "-x265-params", "log-level=none:colorprim=bt2020:transfer=arib-std-b67:colormatrix=bt2020nc", it.path
            )
        }
        val item = item(hdr, 0.8, StudioPlace(turn = 10f))
        assertTrue(item.picture.hdr)
        val shown = Color(frame(export(listOf(item), StudioCanvas(1280, 720, 30, StudioBack(BackKind.BLUR))), 0.4).getRGB(640, 360))
        println("    LIVE hdr grey: $shown")
        assertTrue("$shown", shown.red in 105..150 && abs(shown.red - shown.blue) < 12)
    }

    /** How loud [file] is in the band of [tone], from [from] for [seconds]. */
    private fun loud(file: File, tone: Int, from: Double, seconds: Double): Double = Regex("""mean_volume: (-?[\d.]+)""")
        .find(ffmpeg("-ss", "$from", "-t", "$seconds", "-i", file.path, "-af", "bandpass=f=$tone:width_type=h:w=40,volumedetect", "-f", "null", "-"))!!.groupValues[1].toDouble()

    @Test
    fun `songs sound under the main row from their own time and as loud as asked`() {
        fun tone(name: String, hertz: Int) = File(folder, name).also { ffmpeg("-f", "lavfi", "-i", "sine=frequency=$hertz:sample_rate=44100:duration=8", "-ac", "2", it.path) }
        val files = mapOf(1 to video("wide.mp4", sheet("wide.png", 1280, 720), 6), 2 to tone("low.mp3", 1000), 3 to tone("high.flac", 3000))
        val told = files.mapValues { ffmpeg("-i", it.value.path) }
        fun audio(c: StudioClip) = StudioAudio.parse(FileTrimmer.audioLine(told.getValue(c.source)))
        val engine = StudioEngine("ffmpeg", null, work, object : StudioInputs {
            override fun <T> use(clip: StudioClip, block: (StudioInput) -> T): T = block(StudioInput(listOf("-i", files.getValue(clip.source).path)) { it.start() })
        }) { 2 }
        val second = 1_000_000L
        val main = listOf(StudioClip(1, 1, 6 * second, 0, 4 * second), StudioClip(2, 1, 6 * second, 0, 2 * second, volume = 50))
        // Both sound together from 2 to 3; the second one has less left in its file than its place asks for.
        val layers = listOf(
            StudioClip(3, 2, 8 * second, second, 3 * second, startUs = second),
            StudioClip(4, 3, 8 * second, 6 * second, 9 * second, startUs = 2 * second, volume = 200)
        )
        val film = File(folder, "film.mp4")
        assertTrue(engine.runVideo(main, StudioCanvas(640, 360, 30), ::audio, { StudioPicture.parse(told.getValue(1))!! }, { null }, film, emptyList(), layers) { _, _ -> })
        val songs = File(folder, "songs.m4a")
        val plan = StudioPlan.of(main, AudioConvert.Target.AAC, layers, ::audio)
        assertTrue(plan is StudioPlan.Encode)
        assertTrue(engine.run(main, plan, ::audio, songs, emptyList(), null, layers) { _, _ -> })
        assertEquals("nothing is left behind", emptyList<String>(), work.list().orEmpty().toList())
        for (out in listOf(film, songs)) {
            assertEquals(6.0, FileTrimmer.parseDuration(ffmpeg("-i", out.path)).toDouble(), 0.08)
            fun at(tone: Int, from: Double, seconds: Double = 0.6) = loud(out, tone, from, seconds)
            println("    LIVE ${out.name}: 440 ${at(440, 0.2)} ${at(440, 4.8)}, 1000 ${at(1000, 0.2)} ${at(1000, 1.3)} ${at(1000, 3.2)}, 3000 ${at(3000, 1.2)} ${at(3000, 2.6)} ${at(3000, 4.2)}")
            assertEquals("half as loud", -6.0, at(440, 4.8) - at(440, 0.2), 0.6)
            assertTrue(at(1000, 1.3) - at(1000, 0.2) > 25 && at(1000, 1.3) - at(1000, 3.2) > 25)
            assertTrue(at(3000, 2.6) - at(3000, 1.2) > 25 && at(3000, 2.6) - at(3000, 4.2) > 25)
            assertEquals("twice as loud", 6.0, at(3000, 2.6) - at(1000, 1.3), 1.0)
        }
    }

    @Test
    fun `a mixed project keeps sound and picture together`() {
        val wide = video("wide.mp4", sheet("wide.png", 1280, 720), 6, "-r", "25")
        val silent = File(folder, "silent.mp4").also { ffmpeg("-i", wide.path, "-an", "-c", "copy", it.path) }
        // Uneven times between its pictures, sound that starts half a second late.
        val uneven = File(folder, "uneven.mp4").also {
            ffmpeg("-i", wide.path, "-itsoffset", "0.5", "-i", wide.path, "-map", "0:v", "-map", "1:a", "-vf", "select='not(mod(n,3))+lt(random(0),0.4)'", "-fps_mode", "vfr", "-c:a", "copy", it.path)
        }
        val song = File(folder, "song.mp3").also { ffmpeg("-f", "lavfi", "-i", "sine=frequency=880:sample_rate=48000:duration=5", "-ac", "1", it.path) }
        val art = sheet("art.png", 500, 500)
        val items = listOf(item(wide, 2.3, from = 1.1), item(silent, 1.7), item(art, 3.0), item(uneven, 2.5), item(wide, 1.01, muted = true)) +
            StudioClip(99, 99, 5_000_000, 0, 1_500_000).let { Item(song, it, true, ffmpeg("-i", song.path) + "\n" + ffmpeg("-i", art.path)) }
        val canvas = StudioCanvas(1280, 720, 25)
        val out = File(folder, "out.mp4")
        val done = StudioEngine("ffmpeg", null, work, object : StudioInputs {
            override fun <T> use(clip: StudioClip, block: (StudioInput) -> T): T =
                block(StudioInput(listOf("-i", items.first { it.clip.id == clip.id }.file.path)) { it.start() })
        }) { 4 }.runVideo(
            items.map { it.clip }, canvas, { c -> items.first { it.clip.id == c.id }.audio }, { c -> items.first { it.clip.id == c.id }.picture },
            { c -> items.first { it.clip.id == c.id }.let { if (it.file == song) art else it.file.takeIf { _ -> it.still } } }, out, emptyList()
        ) { _, _ -> }
        assertTrue(done)
        val total = items.sumOf { it.clip.lengthUs } / 1e6
        val counted = ffmpeg("-i", out.path, "-map", "0:v", "-f", "null", "-")
        assertEquals(StudioCommands.frames((total * 1e6).toLong(), 25), Regex("""frame=\s*(\d+)""").findAll(counted).last().groupValues[1].toLong())
        val times = ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "packet=pts_time", "-of", "csv=p=0", out.path)
            .start().inputStream.bufferedReader().readLines().mapNotNull { it.trim(',').toDoubleOrNull() }.sorted()
        val steps = times.zipWithNext { a, b -> b - a }
        assertTrue("even steps ${steps.min()} ${steps.max()}", steps.all { abs(it - 0.04) < 0.002 })
        // Heard 0-2.3, silent to 7.0, heard again half a second into the uneven clip, silent, then the song.
        val quiet = ffmpeg("-i", out.path, "-af", "silencedetect=n=-45dB:d=0.3", "-f", "null", "-")
        val starts = Regex("""silence_start: ([\d.]+)""").findAll(quiet).map { it.groupValues[1].toDouble() }.toList()
        val ends = Regex("""silence_end: ([\d.]+)""").findAll(quiet).map { it.groupValues[1].toDouble() }.toList()
        println("    LIVE video: $total s, silence $starts to $ends, first picture ${times.first()}")
        assertEquals(2.3, starts[0], 0.06)
        assertEquals(7.5, ends[0], 0.08)
        assertEquals(9.5, starts[1], 0.06)
        assertEquals(10.51, ends[1], 0.06)
    }

    @Test
    fun `empty space has the colour or picture chosen, as the preview shows it`() {
        val wide = video("wide.mp4", sheet("wide.png", 1280, 720), 1)
        for (look in listOf(StudioLook(), StudioLook(saturation = -40, hue = 30))) for (color in listOf(StudioBack.BLACK, 0xFFFFD54A.toInt(), 0xFFEF5350.toInt(), 0xFF4FC3F7.toInt())) {
            val back = StudioBack(color = color)
            val shown = frame(export(listOf(item(wide, 1.0)), StudioCanvas(720, 1280, 30, back), look), 0.5)
            val want = Color(back.ground(StudioLook.of(look)))
            for ((x, y) in listOf(20 to 20, 700 to 100, 360 to 1260)) {
                val a = Color(shown.getRGB(x, y))
                assertTrue("$a for $want", abs(a.red - want.red) + abs(a.green - want.green) + abs(a.blue - want.blue) < 12)
            }
        }
        val canvas = StudioCanvas(720, 1280, 30, StudioBack(BackKind.IMAGE, image = 9))
        val shown = frame(export(listOf(item(wide, 1.0)), canvas, behind = sheet("behind.png", 720, 1280)), 0.5)
        for ((i, at) in listOf(20 to 20, 700 to 20, 20 to 1260, 700 to 1260).withIndex()) assertTrue("corner $i", near(Color(shown.getRGB(at.first, at.second)), corners[i]))
        check("over a picture", shown, item(wide, 1.0), canvas)
        // The stronger, the less is left of the edges in it.
        val edges = listOf(0, 50, 100).map { blur ->
            val soft = frame(export(listOf(item(wide, 1.0)), StudioCanvas(720, 1280, 30, StudioBack(BackKind.BLUR, blur = blur))), 0.5)
            abs(Color(soft.getRGB(330, 100)).red - Color(soft.getRGB(390, 100)).red)
        }
        assertTrue("$edges", edges[0] > edges[1] && edges[1] > edges[2])
    }

    /** Where the light and the tone of [flash] come in [file], in seconds, and how high the tones are. */
    private fun marks(file: File): Triple<List<Double>, List<Double>, List<Int>> {
        fun raw(vararg args: String) = ProcessBuilder(listOf("ffmpeg", "-nostdin", "-loglevel", "error", "-i", file.path) + args + "pipe:1").start().inputStream.readBytes()
        val light = raw("-vf", "scale=1:1,format=gray", "-f", "rawvideo")
        val lit = light.indices.filter { (light[it].toInt() and 255) > 128 && (it == 0 || (light[it - 1].toInt() and 255) <= 128) }.map { it / 30.0 }
        val sound = java.nio.ByteBuffer.wrap(raw("-ac", "1", "-ar", "48000", "-f", "s16le")).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samples = ShortArray(sound.remaining()).also(sound::get)
        val starts = mutableListOf<Double>()
        val heights = mutableListOf<Int>()
        var quiet = 48000
        for (i in samples.indices) if (abs(samples[i].toInt()) > 1500) {
            if (quiet > 4000) {
                starts += i / 48000.0
                val from = i + 400
                heights += (from until (from + 1200).coerceAtMost(samples.lastIndex)).count { samples[it] < 0 && samples[it + 1] >= 0 } * 40
            }
            quiet = 0
        } else quiet++
        return Triple(lit, starts, heights)
    }

    @Test
    fun `another pace keeps sound and picture together, clip after clip`() {
        // Light and a tone from 1.0 to 1.2 of two seconds. A little noise, as some ffmpeg builds never finish encoding perfectly pure tones.
        val flash = File(folder, "flash.mp4").also {
            val said = ffmpeg(
                "-f", "lavfi", "-i", "color=c=black:s=320x180:r=30:d=2,drawbox=c=white:t=fill:enable='between(t,0.99,1.19)'",
                "-f", "lavfi", "-i", "aevalsrc='0.5*sin(2*PI*1000*t)*between(t,1,1.2)+0.002*(random(0)-0.5)':s=44100:d=2",
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", it.path
            )
            assertTrue(said, it.length() > 0)
        }
        for (pitched in listOf(false, true)) {
            val speeds = List(3) { listOf(25, 50, 100, 200, 400, 135) }.flatten()
            val items = speeds.map { speed -> item(flash, 2.0).let { Item(it.file, it.clip.at(speed, pitched), false, it.listing) } }
            val out = export(items, StudioCanvas(320, 180, 30))
            val (lit, heard, heights) = marks(out)
            var at = 0.0
            val want = items.map { (at + it.clip.played(1_000_000) / 1e6).also { _ -> at += it.clip.lengthUs / 1e6 } }
            assertEquals("lights $lit", want.size, lit.size)
            assertEquals("tones $heard", want.size, heard.size)
            println("pitched $pitched: light off by at most ${want.indices.maxOf { abs(lit[it] - want[it]) }}, sound ${want.indices.maxOf { abs(heard[it] - want[it]) }}, tones $heights")
            for (i in want.indices) {
                assertEquals("light $i at ${speeds[i]}", want[i], lit[i], 0.05)
                // Sound put closer or farther apart begins a little early, the more so the slower it is.
                assertEquals("tone $i at ${speeds[i]}", want[i], heard[i], 0.03 + 0.025 * 100 / speeds[i])
                val high = if (pitched) 10 * speeds[i] else 1000
                assertEquals("height $i at ${speeds[i]}", high.toDouble(), heights[i].toDouble(), high * 0.08 + 45)
            }
            val said = ffmpeg("-i", out.path)
            assertEquals("whole length", at, FileTrimmer.parseDuration(said), 0.05)
        }
    }

    @Test
    fun `a slower clip sounds up to where the next one starts`() {
        val tone = video("tone.mp4", sheet("tone.png", 320, 180), 6)
        val items = listOf(25 to 1.0, 100 to 1.0, 400 to 4.0, 60 to 1.0, 100 to 1.0).map { (speed, seconds) ->
            item(tone, seconds, from = 0.5).let { Item(it.file, it.clip.at(speed, false), false, it.listing) }
        }
        val out = export(items, StudioCanvas(320, 180, 30))
        val said = ffmpeg("-i", out.path, "-af", "silencedetect=noise=-35dB:d=0.02", "-f", "null", "-")
        assertTrue(said, "silence_start" !in said)
    }

    @Test
    fun `layers lie in front at their own time and place, colours changed as the preview does`() {
        val wide = video("wide.mp4", sheet("wide.png", 1280, 720), 4)
        // Half a second of orange, then violet, so its own time can be seen.
        val film = File(folder, "film.mp4").also {
            ffmpeg(
                "-f", "lavfi", "-i", "color=c=0xE08020:s=640x360:r=30:d=0.5", "-f", "lavfi", "-i", "color=c=0x8020C0:s=640x360:r=30:d=3",
                "-filter_complex", "[0][1]concat,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p", "-colorspace", "bt709", it.path
            )
        }
        val orange = Color(0xE08020)
        val violet = Color(0x8020C0)
        val second = 1_000_000L
        for (look in listOf(StudioLook(), StudioLook(saturation = -60, brightness = 20, hue = 30))) for (blurred in listOf(false, true)) for (turn in listOf(0f, 20f)) {
            val main = listOf(item(wide, 2.0), item(wide, 2.0, from = 1.0))
            // From 1.6 to 3.4, over the seam of the main row at 2.
            val over = item(film, 1.8, StudioPlace(0.1f, 0.05f, 1.2f, turn)).let { Item(it.file, it.clip.copy(startUs = 1_600_000), false, it.listing) }
            val png = File(folder, "mark.png").also { f ->
                val image = BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB)
                image.createGraphics().apply { color = Color(0xF0F0F0) }.fillRect(0, 0, 30, 40)
                ImageIO.write(image, "png", f)
            }
            val mark = StudioOver(StudioClip.ofWords(77, StudioWords("x")).copy(startUs = second, toUs = second), png, 40, 20)
            val items = main + over
            val canvas = StudioCanvas(720, 900, 30, StudioBack(if (blurred) BackKind.BLUR else BackKind.COLOR))
            val out = File(folder, "out.mp4")
            fun of(c: StudioClip) = items.first { it.clip.id == c.id }
            val done = StudioEngine("ffmpeg", null, work, object : StudioInputs {
                override fun <T> use(clip: StudioClip, block: (StudioInput) -> T): T = block(StudioInput(listOf("-i", of(clip).file.path)) { it.start() })
            }) { 4 }.runVideo(
                main.map { it.clip }, canvas, { of(it).audio }, { of(it).picture }, { null }, out, emptyList(), emptyList(), listOf(StudioOver(over.clip), mark), look
            ) { _, _ -> }
            assertTrue(done)
            assertEquals("nothing is left behind", emptyList<String>(), work.list().orEmpty().toList())
            val counted = ffmpeg("-i", out.path, "-map", "0:v", "-f", "null", "-")
            assertEquals(120L, Regex("""frame=\s*(\d+)""").findAll(counted).last().groupValues[1].toLong())

            val matrix = StudioLook.of(look)
            fun seen(c: Color) = if (matrix == null) c else StudioLook.apply(matrix, c.red / 255f, c.green / 255f, c.blue / 255f).let { Color(it[0], it[1], it[2]) }
            val spot = StudioFrame.over(over.clip.place, over.picture.aspect, 720f, 900f)
            val under = StudioFrame.spot(main[0].clip.place, main[0].picture.aspect, 720f, 900f)
            fun at(shown: BufferedImage, s: StudioSpot, u: Float, v: Float) = s.at(u, v).let { (x, y) -> Color(shown.getRGB(x.toInt(), y.toInt())) }
            val name = "look ${!look.plain} blurred $blurred turned $turn"
            fun same(what: String, a: Color, b: Color) = assertTrue("$name, $what: $a for $b", abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 24)
            // On its first and last picture, on both sides of its own change and of the seam.
            for ((frame, want) in listOf(47 to null, 48 to orange, 59 to orange, 60 to orange, 62 to orange, 63 to violet, 101 to violet, 102 to null)) {
                val shown = frame(out, (frame - 0.5) / 30)
                for ((u, v) in listOf(0.5f to 0.5f, 0.04f to 0.05f, 0.96f to 0.95f)) {
                    if (want != null) same("picture $frame at $u $v", at(shown, spot, u, v), seen(want))
                    else {
                        val (x, y) = spot.at(u, v)
                        val a = Color(shown.getRGB(x.toInt(), y.toInt()))
                        assertTrue("$name: still there in $frame", !near(a, seen(orange)) && !near(a, seen(violet)))
                    }
                }
                same("main row in $frame", at(shown, under, 0.03f, 0.2f), seen(corners[0]))
            }
            val marked = frame(out, 1.5)
            assertTrue("$name: mark ${Color(marked.getRGB(50, 40))}", Color(marked.getRGB(50, 40)).green > 215)
            same("clear half", Color(marked.getRGB(90, 40)), Color(frame(out, 0.5).getRGB(90, 40)))
            if (!blurred) same("empty", Color(marked.getRGB(90, 40)), seen(Color.BLACK))
        }
    }

    /** A clip made in pieces shows the same picture at the same moment as one made in one go. */
    @Test
    fun piecesJoinWithoutASeam() {
        val moving = File(folder, "moving.mp4")
        ffmpeg("-f", "lavfi", "-i", "testsrc2=s=640x360:r=24:d=9", "-c:v", "libx264", "-crf", "12", "-g", "50", moving.path)
        val picture = StudioPicture.parse(ffmpeg("-i", moving.path))!!
        val inputs = object : StudioInputs {
            override fun <T> use(clip: StudioClip, block: (StudioInput) -> T): T = block(StudioInput(listOf("-i", moving.path)) { it.start() })
        }
        for (speed in listOf(100, 60, 175)) for (light in listOf(false, true)) {
            // Never halfway between two pictures, where either is right.
            val clip = StudioClip(1, 1, 9_000_000, 704_321, 7_304_321, speed = speed)
            val film = StudioClip(2, 1, 9_000_000, 0, 1_500_000, startUs = 500_000, place = StudioPlace(0.2f, 0.2f, 0.5f))
            val (whole, cut) = listOf(1000, 1).map { seconds ->
                File(folder, "pieces-$seconds.mp4").also { out ->
                    assertTrue(StudioEngine("ffmpeg", null, work, inputs, light, seconds) { 4 }.runVideo(
                        listOf(clip), StudioCanvas(640, 360, 30), { null }, { picture }, { null }, out, emptyList(), overs = listOf(StudioOver(film))
                    ) { _, _ -> })
                }
            }
            val told = File(folder, "psnr.txt")
            ffmpeg("-i", whole.path, "-i", cut.path, "-filter_complex", "[0:v][1:v]psnr=stats_file='${told.path.replace('\\', '/').replace(":", "\\:")}'", "-f", "null", "-")
            val each = Regex("""psnr_avg:([\d.]+|inf)""").findAll(told.readText()).map { it.groupValues[1].toDoubleOrNull() ?: 99.0 }.toList()
            assertEquals("pictures at $speed", StudioCommands.frames(clip.lengthUs, 30).toInt(), each.size)
            println("pieces at $speed %, light $light: worst ${each.min()} dB of ${each.size}")
            assertTrue("a picture out of place at $speed: ${each.min()} at ${each.indexOf(each.min())}", each.min() > 28)
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
