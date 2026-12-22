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

import android.content.Context
import android.net.Uri
import com.hazel.android.trimmer.AudioConvert
import com.hazel.android.trimmer.CoverChoice
import com.hazel.android.trimmer.FileTrimmer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

/** All an edit needs to be built again. Waveforms and covers are read from the songs anew. */
data class StudioSnapshot(
    val past: List<StudioProject>,
    val now: StudioProject,
    val future: List<StudioProject>,
    val sources: Map<Int, StudioSource>,
    val selected: Long?,
    val positionUs: Long,
    /** Dp for one second; 0 when never set. */
    val zoom: Float,
    val edited: FileTrimmer.Details?,
    val cover: CoverChoice,
    val target: AudioConvert.Target,
    val quality: StudioQuality = StudioQuality(),
    val previewSide: Int = StudioState.AUTO
)

/** The unfinished edit on disk, kept until it is discarded or exported, whatever ends the app. */
object StudioStore {

    private const val VERSION = 2
    private const val NAME = "edit.json"
    private const val COPY = "media-"
    /** Points are kept as whole numbers, this many to the video's short side. */
    private const val POINT = 10_000f

    private fun folder(context: Context) = File(context.noBackupFilesDir, "studio")

    fun exists(context: Context) = File(folder(context), NAME).exists()

    /** Skipped when [unless] says so once it is this save's turn. */
    @Synchronized
    fun save(context: Context, edit: StudioSnapshot, unless: () -> Boolean = { false }) {
        if (unless()) return
        val folder = folder(context).apply { mkdirs() }
        try {
            val draft = File(folder, "$NAME.new")
            draft.writeText(encode(edit))
            if (!draft.renameTo(File(folder, NAME))) draft.delete()
        } catch (_: IOException) {
            // A full phone: the last good save stays.
        }
    }

    @Synchronized
    fun load(context: Context): StudioSnapshot? =
        runCatching { File(folder(context), NAME).readText() }.getOrNull()?.let(::decode)

    @Synchronized
    fun delete(context: Context) {
        folder(context).deleteRecursively()
    }

    /** Where a copy of a picked file goes, which lasts as long as the edit. */
    fun newCopy(context: Context, extension: String) = File(folder(context).apply { mkdirs() }, "$COPY${System.nanoTime()}.$extension")

    /** Clears the copies no file of the edit is read from. */
    @Synchronized
    fun sweep(context: Context, sources: Collection<StudioSource>) {
        val used = sources.mapTo(mutableSetOf()) { it.uri.path }
        folder(context).listFiles { f -> f.name.startsWith(COPY) && f.path !in used }?.forEach { it.delete() }
    }

    /** A copy of the picked cover, whose own link may not outlive the app; null when it cannot be read. */
    @Synchronized
    fun keepCover(context: Context, uri: Uri): Uri? {
        val folder = folder(context).apply { mkdirs() }
        val copy = File(folder, "cover-${System.nanoTime()}")
        val done = runCatching { context.contentResolver.openInputStream(uri)?.use { from -> copy.outputStream().use(from::copyTo) } }.getOrNull() != null
        if (!done) {
            copy.delete()
            return null
        }
        folder.listFiles { f -> f.name.startsWith("cover-") && f != copy }?.forEach { it.delete() }
        return Uri.fromFile(copy)
    }

    internal fun encode(edit: StudioSnapshot): String {
        val steps = edit.past + edit.now + edit.future
        val used = steps.flatMapTo(mutableSetOf()) { step -> step.sources }
        return JSONObject()
            .put("version", VERSION)
            .put("sources", JSONArray(edit.sources.values.filter { it.id in used }.map(::source)))
            .put("steps", JSONArray(steps.map(::project)))
            .put("now", edit.past.size)
            .put("selected", edit.selected ?: 0L)
            .put("position", edit.positionUs)
            .put("zoom", edit.zoom.toDouble())
            .put("target", edit.target.name)
            .put("cover", edit.cover.toText())
            .put("quality", JSONArray(listOf(edit.quality.side, edit.quality.rate, edit.quality.mbps)))
            .put("preview", edit.previewSide)
            .apply { edit.edited?.let { put("details", JSONArray(it.toList())) } }
            .toString()
    }

    /** Null for anything that would not open as a working edit. A setting that is missing, as in an older edit, takes its default. */
    internal fun decode(text: String): StudioSnapshot? = runCatching {
        val json = JSONObject(text)
        if (json.getInt("version") != VERSION) return null
        val sources = json.getJSONArray("sources").objects().map(::source).associateBy { it.id }
        val steps = json.getJSONArray("steps").objects().map { project(it, sources) }
        val now = json.getInt("now")
        StudioSnapshot(
            past = steps.take(now), now = steps[now], future = steps.drop(now + 1), sources = sources,
            selected = json.optLong("selected").takeIf { it != 0L },
            positionUs = json.optLong("position"),
            zoom = json.optDouble("zoom", 0.0).toFloat(),
            edited = json.optJSONArray("details")?.let { FileTrimmer.Details.ofList(it.strings()) },
            cover = CoverChoice.ofText(json.optString("cover", CoverChoice.Keep.toText())),
            target = if (json.has("target")) AudioConvert.Target.valueOf(json.getString("target")) else StudioPlan.OFFERED.first(),
            quality = json.optJSONArray("quality")?.let { StudioQuality(it.getInt(0), it.getInt(1), it.getInt(2)) } ?: StudioQuality(),
            previewSide = json.optInt("preview", StudioState.AUTO)
        )
    }.getOrNull()?.takeIf { it.now.main.clips.isNotEmpty() }

    private fun project(project: StudioProject) = JSONObject().put("rows", JSONArray(project.rows.map(::row)))
        .put("ratio", project.ratio.toDouble()).put("muted", project.muted)
        .apply {
            if (!project.look.plain) put("look", look(project.look))
            if (project.back != StudioBack()) project.back.let {
                put("back", JSONObject().put("kind", it.kind.name).put("color", it.color).put("image", it.image ?: JSONObject.NULL).put("blur", it.blur))
            }
        }

    private fun back(json: JSONObject, sources: Map<Int, StudioSource>) = StudioBack(
        BackKind.valueOf(json.getString("kind")), json.getInt("color"),
        json.optInt("image", StudioClip.NO_FILE).takeIf { it in sources }, json.getInt("blur")
    )

    private fun project(json: JSONObject, sources: Map<Int, StudioSource>) =
        StudioProject(
            json.getJSONArray("rows").objects().map { row(it, sources) },
            json.optDouble("ratio", 0.0).toFloat(), 
            // Edits from before the background had its own tool only say whether it is blurred.
            json.optJSONObject("back")?.let { back(it, sources) } ?: StudioBack(if (json.optBoolean("blurred")) BackKind.BLUR else BackKind.COLOR),
            json.optBoolean("muted"),
            json.optJSONArray("look")?.let(::look) ?: StudioLook()
        )

    private fun row(row: StudioRow) = JSONObject().put("kind", row.kind.name).put("clips", JSONArray(row.clips.map(::clip)))

    private fun row(json: JSONObject, sources: Map<Int, StudioSource>) =
        StudioRow(json.getJSONArray("clips").objects().map { clip(it, sources) }, RowKind.valueOf(json.getString("kind")))

    private fun clip(clip: StudioClip) = JSONObject()
        .put("id", clip.id).put("source", clip.source).put("from", clip.fromUs).put("to", clip.toUs)
        .apply {
            if (clip.muted) put("muted", true)
            if (clip.speed != 100) put("speed", clip.speed)
            if (clip.pitched) put("pitched", true)
            if (clip.startUs != 0L) put("start", clip.startUs)
            if (clip.volume != 100) put("volume", clip.volume)
            if (clip.place != StudioPlace()) put("place", place(clip.place))
            if (!clip.look.plain) put("look", look(clip.look))
            clip.words?.let {
                put("words", JSONObject().put("text", it.text).put("font", it.font.name).put("ink", it.ink).put("ground", it.ground ?: JSONObject.NULL).put("cover", it.cover))
            }
            clip.drawing?.let { put("strokes", JSONArray(it.strokes.map(::stroke))) }
        }

    private fun look(l: StudioLook) = JSONArray(listOf(l.brightness, l.contrast, l.saturation, l.warmth, l.hue, l.fade))

    private fun look(json: JSONArray) = StudioLook(json.getInt(0), json.getInt(1), json.getInt(2), json.getInt(3), json.getInt(4), json.getInt(5))

    private fun stroke(s: StudioStroke) = JSONObject().put("ink", s.color).put("width", s.width.toDouble()).put("erases", s.erases)
        .put("points", JSONArray(s.points.map { (it * POINT).roundToInt() }))

    private fun stroke(json: JSONObject) = json.getJSONArray("points").let { p ->
        StudioStroke(List(p.length()) { p.getInt(it) / POINT }, json.getInt("ink"), json.getDouble("width").toFloat(), json.optBoolean("erases"))
    }

    private fun words(json: JSONObject) = StudioWords(
        json.getString("text"), StudioFont.valueOf(json.getString("font")), json.getInt("ink"),
        if (json.isNull("ground")) null else json.getInt("ground"), json.getInt("cover")
    )

    private fun clip(json: JSONObject, sources: Map<Int, StudioSource>): StudioClip {
        val words = json.optJSONObject("words")?.let(::words)
        val drawing = json.optJSONArray("strokes")?.let { StudioDrawing(it.objects().map(::stroke)) }
        val source = if (words != null || drawing != null) null else sources.getValue(json.getInt("source"))
        return StudioClip(
            json.getLong("id"), source?.id ?: StudioClip.NO_FILE, source?.durationUs ?: StudioClip.ENDLESS, json.getLong("from"), json.getLong("to"),
            muted = json.optBoolean("muted"), startUs = json.optLong("start"),
            place = json.optJSONObject("place")?.let(::place) ?: StudioPlace(), volume = json.optInt("volume", 100),
            look = json.optJSONArray("look")?.let(::look) ?: StudioLook(), words = words, drawing = drawing,
            speed = json.optInt("speed", 100), pitched = json.optBoolean("pitched")
        )
    }

    private fun place(p: StudioPlace) = JSONObject()
        .put("x", p.x.toDouble()).put("y", p.y.toDouble()).put("zoom", p.zoom.toDouble()).put("turn", p.turn.toDouble())
        .put("quarters", p.quarters).put("mirrored", p.mirrored)
        .put("crop", JSONArray(listOf(p.crop.left, p.crop.top, p.crop.right, p.crop.bottom).map { it.toDouble() }))

    private fun place(json: JSONObject): StudioPlace {
        fun of(name: String, otherwise: Double = 0.0) = json.optDouble(name, otherwise).toFloat()
        val crop = json.optJSONArray("crop")?.let { c -> List(4) { c.getDouble(it).toFloat() } }
        return StudioPlace(
            of("x"), of("y"), of("zoom", 1.0), of("turn"), json.optInt("quarters"), json.optBoolean("mirrored"),
            crop?.let { StudioCrop(it[0], it[1], it[2], it[3]) } ?: StudioCrop()
        )
    }

    private fun source(s: StudioSource) = JSONObject()
        .put("id", s.id).put("uri", s.uri.toString()).put("name", s.name).put("size", s.sizeBytes).put("length", s.durationUs)
        .put("details", JSONArray(s.details.toList()))
        .apply {
            s.entry?.let { put("entry", it) }
            s.audio?.let { a ->
                put("stream", a.index).put("codec", a.codec).put("profile", a.profile)
                put("rate", a.rate).put("channels", a.channels).put("deep", a.deep)
                a.setup?.let { put("setup", it) }
            }
            s.picture?.let { p ->
                put("picture", JSONObject().put("index", p.index).put("width", p.width).put("height", p.height)
                    .put("rate", p.rate.toDouble()).put("hdr", p.hdr).put("coloured", p.coloured))
            }
        }

    private fun source(json: JSONObject) = StudioSource(
        json.getInt("id"), Uri.parse(json.getString("uri")), json.getString("name"), json.getLong("size"), json.getLong("length"),
        if (!json.has("codec")) null else StudioAudio(
            json.getInt("stream"), json.getString("codec"), json.getString("profile"), json.getInt("rate"),
            json.getInt("channels"), json.getBoolean("deep"), if (json.has("setup")) json.getString("setup") else null
        ),
        FileTrimmer.Details.ofList(json.getJSONArray("details").strings()), cover = null,
        picture = json.optJSONObject("picture")?.let {
            StudioPicture(
                it.getInt("index"), it.getInt("width"), it.getInt("height"), it.getDouble("rate").toFloat(),
                it.getBoolean("hdr"), it.getBoolean("coloured")
            )
        },
        entry = if (json.has("entry")) json.getLong("entry") else null
    )

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
    private fun JSONArray.strings() = List(length()) { getString(it) }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
