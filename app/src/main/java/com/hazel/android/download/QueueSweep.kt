package com.hazel.android.download

import com.hazel.android.data.QueuedDownload

/** What a sweep of the written-down queue keeps and gives up, from what [saved] holds. */
internal object QueueSweep {

    data class Sweep(val written: List<QueuedDownload>, val givenUp: List<String>)

    /**
     * A run ending. Cancelled, everything written down is given up. Otherwise a pause written
     * down by an earlier session stays beside what is still in [queue].
     */
    fun afterRun(saved: List<QueuedDownload>, queue: List<QueuedDownload>, cancelled: Boolean): Sweep {
        if (cancelled) return Sweep(emptyList(), saved.map { it.id })
        val inHand = queue.mapTo(HashSet()) { it.id }
        return Sweep(saved.filter { it.paused && it.id !in inHand } + queue, emptyList())
    }

    /** Cancel all, after the queue was emptied: only entries in [added] since then stay. */
    fun afterCancelAll(saved: List<QueuedDownload>, added: Set<String>): Sweep =
        Sweep(saved.filter { it.id in added }, saved.map { it.id }.filterNot { it in added })

    /** Clear waiting: the ids of waiting entries written down, other than those in [kept]. */
    fun clearedOnDisk(saved: List<QueuedDownload>, kept: Set<String>): List<String> =
        saved.filter { !it.paused && it.id !in kept }.map { it.id }
}
