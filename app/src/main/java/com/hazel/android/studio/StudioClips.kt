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

/** One kept stretch of a picked file, in whole microseconds of that file. */
data class StudioClip(
    val id: Long,
    /** [StudioSource.id] of the file it is cut from. */
    val source: Int,
    /** How long that file is, the furthest [toUs] can go; [ENDLESS] for a picture. */
    val sourceUs: Long,
    val fromUs: Long = 0,
    val toUs: Long = sourceUs,
    val muted: Boolean = false,
    /** When it plays, in a row whose clips are placed; 0 in the main row, where the clips before it decide. */
    val startUs: Long = 0,
    val place: StudioPlace = StudioPlace(),
    /** Percent of the file's own loudness, up to [LOUDEST]. */
    val volume: Int = 100,
    val look: StudioLook = StudioLook(),
    /** Words or a drawing, which come from no file. */
    val words: StudioWords? = null,
    val drawing: StudioDrawing? = null,
    /** Percent of the file's own pace, from [SLOWEST] to [FASTEST]. */
    val speed: Int = 100,
    /** The sound gets higher or lower along with the [speed]. */
    val pitched: Boolean = false,
    /** Those of a song, in a row of their own. */
    val lyrics: StudioLyrics? = null
) {
    val made: Boolean get() = words != null || drawing != null || lyrics != null
    /** How long it plays. [fromUs] and [toUs] are times of the file; [played] and [filed] lead from one to the other. */
    val lengthUs: Long get() = played(toUs - fromUs)
    val endUs: Long get() = startUs + lengthUs
    val toFileEnd: Boolean get() = toUs >= sourceUs
    /** A picture, which has no time of its own and can be shown for any. */
    val still: Boolean get() = sourceUs == ENDLESS
    /** The furthest [fromUs] can go back. */
    val floorUs: Long get() = if (still) -ENDLESS else 0

    /** How long this much of the file plays. Never more than it does, so that parts are never longer than their whole. */
    fun played(fileUs: Long): Long = if (speed == 100) fileUs else Math.floorDiv(fileUs * 100, speed.toLong())

    /** How much of the file is played in this long. */
    fun filed(playedUs: Long): Long = if (speed == 100) playedUs else Math.floorDiv(playedUs * speed, 100L)

    /** At [percent] of the file's pace, or as near to it as leaves something to see. */
    fun at(percent: Int, pitched: Boolean): StudioClip =
        if (still) this
        else copy(speed = percent.coerceAtMost(((toUs - fromUs) * 100 / StudioRow.MIN_US).coerceAtMost(FASTEST.toLong()).toInt()).coerceAtLeast(SLOWEST), pitched = pitched)

    companion object {
        const val ENDLESS = 1L shl 50
        /** How long a picture is shown when it is added. */
        const val STILL_US = 5_000_000L
        const val LOUDEST = 200
        const val SLOWEST = 25
        const val FASTEST = 400
        /** Stands for the file of what is [made] here. */
        const val NO_FILE = 0

        fun ofWords(id: Long, words: StudioWords) = StudioClip(id, NO_FILE, ENDLESS, toUs = MADE_US, words = words)

        fun ofDrawing(id: Long) = StudioClip(id, NO_FILE, ENDLESS, toUs = MADE_US, drawing = StudioDrawing())

        private const val MADE_US = 4_000_000L
    }
}

/** The main row plays back to back. Clips of the other rows are placed at any time: under it they only sound, over it they are seen in front of it, and lyrics are in front of all. */
enum class RowKind { MAIN, AUDIO, OVER, LYRICS }

/** One row of the timeline. Every change returns a new row. Finding, cutting and moving follow the main row's rules. */
data class StudioRow(val clips: List<StudioClip> = emptyList(), val kind: RowKind = RowKind.MAIN) {

    val lengthUs: Long = clips.sumOf { it.lengthUs }

    fun startOf(index: Int): Long {
        var at = 0L
        for (i in 0 until index.coerceAtMost(clips.size)) at += clips[i].lengthUs
        return at
    }

    /** The clip playing at [us]; the last one at the very end, -1 when empty. */
    fun clipAt(us: Long): Int {
        var at = 0L
        clips.forEachIndexed { i, c ->
            if (us < at + c.lengthUs) return i
            at += c.lengthUs
        }
        return clips.lastIndex
    }

    fun indexOf(id: Long?): Int = if (id == null) -1 else clips.indexOfFirst { it.id == id }

    /** Whether the line at [us] is far enough inside its clip to cut there. */
    fun canCutAt(us: Long): Boolean = cutPoint(us) != null

    /** The clip under the line in two, the right part as [newId]. */
    fun split(us: Long, newId: Long): StudioRow? = cutPoint(us)?.let { (i, at) ->
        val c = clips[i]
        edit { set(i, c.copy(toUs = at)); add(i + 1, c.copy(id = newId, fromUs = at)) }
    }

    /** Removes the part of the clip left of the line. */
    fun splitLeft(us: Long): StudioRow? = cutPoint(us)?.let { (i, at) -> edit { set(i, clips[i].copy(fromUs = at)) } }

    /** Removes the part of the clip right of the line. */
    fun splitRight(us: Long): StudioRow? = cutPoint(us)?.let { (i, at) -> edit { set(i, clips[i].copy(toUs = at)) } }

    private fun cutPoint(us: Long): Pair<Int, Long>? {
        val i = clipAt(us)
        val c = clips.getOrNull(i) ?: return null
        val at = c.fromUs + c.filed(us - startOf(i))
        return if (c.played(at - c.fromUs) < MIN_US || c.played(c.toUs - at) < MIN_US) null else i to at
    }

    /** Null for the only clip of the main row, so that one never ends up empty. */
    fun delete(index: Int): StudioRow? =
        if ((kind == RowKind.MAIN && clips.size <= 1) || index !in clips.indices) null else edit { removeAt(index) }

    fun toggleMute(index: Int): StudioRow? =
        clips.getOrNull(index)?.let { c -> edit { set(index, c.copy(muted = !c.muted)) } }

    fun move(from: Int, to: Int): StudioRow =
        if (from !in clips.indices || to !in clips.indices || from == to) this else edit { add(to, removeAt(from)) }

    /** The clip once more, right behind itself. */
    fun duplicate(index: Int, newId: Long): StudioRow? =
        clips.getOrNull(index)?.let { c -> edit { add(index + 1, c.copy(id = newId)) } }

    fun trimStart(index: Int, fromUs: Long): StudioRow = clips[index].let { c ->
        edit { set(index, c.copy(fromUs = fromUs.coerceIn(c.floorUs, (c.toUs - c.filed(MIN_US)).coerceAtLeast(c.floorUs)))) }
    }

    fun trimEnd(index: Int, toUs: Long): StudioRow = clips[index].let { c ->
        edit { set(index, c.copy(toUs = toUs.coerceIn((c.fromUs + c.filed(MIN_US)).coerceAtMost(c.sourceUs), c.sourceUs))) }
    }

    fun add(more: List<StudioClip>): StudioRow = copy(clips = clips + more)

    /** What is played and saved: a split with nothing taken out is one part again, so it costs no join. */
    fun parts(): List<StudioClip> = buildList {
        for (c in clips) {
            val last = lastOrNull()
            if (last != null && last.source == c.source && last.toUs == c.fromUs && last.muted == c.muted && last.place == c.place && last.volume == c.volume && last.look == c.look &&
                last.speed == c.speed && last.pitched == c.pitched
            ) {
                set(lastIndex, last.copy(toUs = c.toUs))
            } else add(c)
        }
    }

    private inline fun edit(change: MutableList<StudioClip>.() -> Unit) = copy(clips = clips.toMutableList().apply(change))

    companion object {
        /** The shortest clip: a tenth of a second. */
        const val MIN_US = 100_000L
    }
}

/** All rows, one of them the main row. This is what undo keeps, what is saved and what is exported. */
data class StudioProject(
    val rows: List<StudioRow> = listOf(StudioRow()),
    /** Width by height of the video; 0 takes the shape of its first video or picture. */
    val ratio: Float = 0f,
    /** What is seen where the clips leave space. */
    val back: StudioBack = StudioBack(),
    /** Every clip is silent, whatever its own setting. */
    val muted: Boolean = false,
    /** The colours of the whole video, on top of those of its clips. */
    val look: StudioLook = StudioLook()
) {

    val main: StudioRow = rows.first { it.kind == RowKind.MAIN }
    val clips: List<StudioClip> get() = rows.flatMap { it.clips }
    /** Every file it is made of. */
    val sources: Set<Int> get() = clips.mapTo(linkedSetOf()) { it.source }.also { all -> back.image?.let(all::add) }

    /** With [row] as the main row; what sounds beside it moves along. */
    fun withMain(row: StudioRow): StudioProject =
        copy(rows = rows.map { if (it.kind == RowKind.MAIN) row else it }).let { if (row == main) it else it.settled(main) }

    /** What is played and saved, in the order it comes. */
    fun parts(): List<StudioClip> = (if (muted) main.copy(clips = main.clips.map { it.copy(muted = true) }) else main).parts()

    /** The clip called [id], in whichever row it is. */
    fun clip(id: Long?): StudioClip? = if (id == null) null else rows.firstNotNullOfOrNull { row -> row.clips.find { it.id == id } }

    fun canDelete(id: Long?): Boolean = clip(id) != null && (main.clips.size > 1 || main.indexOf(id) < 0)

    /** Another row goes with its last clip; the main row keeps its last one. */
    fun delete(id: Long?): StudioProject? = change(id) { delete(it) }

    fun toggleMute(id: Long?): StudioProject? = change(id) { toggleMute(it) }

    fun place(id: Long?, place: StudioPlace): StudioProject? = changeClip(id) { it.copy(place = place) }

    fun volume(id: Long?, percent: Int): StudioProject? = changeClip(id) { it.copy(volume = percent.coerceIn(0, StudioClip.LOUDEST)) }

    /** The colours of the clip called [id], or of the whole video for null. */
    fun look(id: Long?, look: StudioLook): StudioProject? = if (id == null) copy(look = look) else changeClip(id) { it.copy(look = look) }

    /** Another file in the clip's place, as long as it was or as long as the file is; the crop was for the old picture. */
    fun replace(id: Long?, source: Int, sourceUs: Long): StudioProject? = changeClip(id) {
        val timed = !it.still && sourceUs != StudioClip.ENDLESS
        it.copy(
            source = source, sourceUs = sourceUs, fromUs = 0, toUs = (if (timed) it.toUs - it.fromUs else it.lengthUs).coerceAtMost(sourceUs),
            place = it.place.copy(crop = StudioCrop()), speed = if (timed) it.speed else 100, pitched = timed && it.pitched
        )
    }

    internal inline fun changeClip(id: Long?, change: (StudioClip) -> StudioClip): StudioProject? = change(id) { i ->
        copy(clips = clips.toMutableList().apply { set(i, change(get(i))) })
    }

    internal inline fun change(id: Long?, change: StudioRow.(index: Int) -> StudioRow?): StudioProject? {
        val at = rows.indexOfFirst { it.indexOf(id) >= 0 }
        val next = rows.getOrNull(at)?.let { it.change(it.indexOf(id)) } ?: return null
        if (next.kind == RowKind.MAIN) return withMain(next)
        return copy(rows = rows.toMutableList().apply { if (next.clips.isEmpty()) removeAt(at) else set(at, next) })
    }
}

/** Undo and redo over whole projects. */
class StudioHistory(
    first: StudioProject = StudioProject(),
    past: List<StudioProject> = emptyList(),
    future: List<StudioProject> = emptyList()
) {
    var now: StudioProject = first
        private set
    private val past = ArrayDeque(past)
    private val future = ArrayDeque(future.asReversed())

    /** Oldest first. */
    val undoable: List<StudioProject> get() = past.toList()
    /** The next one to redo first. */
    val redoable: List<StudioProject> get() = future.asReversed().toList()

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun push(next: StudioProject): Boolean {
        if (next == now) return false
        // The first files picked are where the edit starts, not a step to take back.
        if (now.main.clips.isNotEmpty()) past.addLast(now)
        if (past.size > LIMIT) past.removeFirst()
        future.clear()
        now = next
        return true
    }

    fun undo(): Boolean {
        val previous = past.removeLastOrNull() ?: return false
        future.addLast(now)
        now = previous
        return true
    }

    fun redo(): Boolean {
        val next = future.removeLastOrNull() ?: return false
        past.addLast(now)
        now = next
        return true
    }

    private companion object {
        const val LIMIT = 100
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
