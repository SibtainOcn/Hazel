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

package com.hazel.android.metadata

import android.app.ActivityManager
import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.data.SaveKind
import com.hazel.android.data.SettingsRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A picked file, its details once they are read, and what the user marked to remove. */
data class PickedFile(val uri: Uri, val item: MetadataCleaner.Item? = null, val marked: Set<DetailKey> = emptySet()) {
    /** What a save takes out: the marks, and whatever has to go with them. */
    val removed: Set<DetailKey> = item?.details?.removed(marked).orEmpty()
    val count: Int get() = item?.details?.keys?.size ?: 0
}

data class CleanState(
    val files: List<PickedFile> = emptyList(),
    val opened: Uri? = null,
    /** 0..1 while the picked files are read, null otherwise. */
    val reading: Float? = null,
    /** 0..1 while copies are made, null otherwise. */
    val progress: Float? = null,
    val result: CleanResult? = null
) {
    val details: Int = files.sumOf { it.count }
    val toSave: Int = files.count { it.removed.isNotEmpty() }
    val allMarked: Boolean = details > 0 && files.all { it.removed.size == it.count }
}

data class CleanResult(
    val saved: Int,
    val folders: List<String>,
    val failed: List<Pair<String, MetadataCleaner.Problem>>,
    val stopped: Boolean,
    /** The copies, while the app is open. */
    val files: List<HistoryEntry> = emptyList()
)

/** Preferences > Tools > Clean metadata: reads the picked files, then saves a copy of each one with marked details. */
class CleanMetadataViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(CleanState())
    val state: StateFlow<CleanState> = _state.asStateFlow()

    private val cleaner = MetadataCleaner(application)
    private var job: Job? = null
    private var lastUpdate = 0L

    init {
        viewModelScope.launch { MetadataCleaner.clearLeftovers() }
        saved.get<ArrayList<String>>(RESULT)?.let(SavedPicks::result)?.let { result -> _state.update { it.copy(result = result) } }
        val files = SavedPicks.read(saved.get<ArrayList<String>>(FILES).orEmpty()).map { (link, marks) -> PickedFile(Uri.parse(link), marked = marks) }
        if (files.isNotEmpty()) load(files, saved.get<String>(OPENED)?.let(Uri::parse))
    }

    fun pick(uris: List<Uri>) {
        if (job?.isActive == true || uris.isEmpty()) return
        val files = uris.distinct().map { PickedFile(it) }
        load(files, files.first().uri)
        remember()
    }

    private fun load(files: List<PickedFile>, opened: Uri?) {
        _state.update { it.copy(files = files, opened = opened, reading = 0f) }
        val lowRam = getApplication<Application>().getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        val turns = Semaphore(if (lowRam) 1 else 2)
        val before = job
        job = viewModelScope.launch {
            // Work the user left may still be ending, and has to see that it was stopped.
            before?.join()
            cleaner.ready()
            coroutineScope {
                files.forEach { file ->
                    launch {
                        val item = turns.withPermit { cleaner.read(file.uri) } ?: return@launch
                        _state.update { state ->
                            val read = state.files.map { if (it.uri == file.uri) it.copy(item = item) else it }
                            state.copy(files = read, reading = read.count { it.item != null }.toFloat() / files.size)
                        }
                    }
                }
            }
            _state.update { state -> state.copy(files = state.files.filter { it.item != null }, reading = null) }
            remember()
        }
    }

    fun open(uri: Uri?) {
        _state.update { it.copy(opened = uri) }
        remember()
    }

    /** Marks a detail, or takes the mark back; returns whether it is marked now. */
    fun toggle(uri: Uri, key: DetailKey): Boolean {
        var on = false
        mark { file ->
            if (file.uri != uri) file else {
                on = key !in file.marked
                file.copy(marked = if (on) file.marked + key else file.marked - key)
            }
        }
        return on
    }

    fun toggleAll(): Boolean {
        val on = !_state.value.allMarked
        mark { it.copy(marked = if (on) it.item?.details?.keys.orEmpty().toSet() else emptySet()) }
        return on
    }

    private fun mark(change: (PickedFile) -> PickedFile) {
        if (_state.value.progress != null) return
        _state.update { state -> state.copy(files = state.files.map(change)) }
        remember()
    }

    fun clean() {
        val files = _state.value.files.filter { it.removed.isNotEmpty() }
        if (job?.isActive == true || files.isEmpty()) return
        cleaner.ready()
        _state.update { it.copy(progress = 0f) }
        job = viewModelScope.launch {
            val record = !SettingsRepository.getIncognito(getApplication()).first()
            val folders = LinkedHashSet<String>()
            val failed = ArrayList<Pair<String, MetadataCleaner.Problem>>()
            val done = HashSet<Uri>()
            val copies = ArrayList<HistoryEntry>()
            var stopped = false
            var lastId = 0L
            for ((i, file) in files.withIndex()) {
                val item = file.item ?: continue
                when (val result = cleaner.clean(item, file.removed) { part -> progress((i + part) / files.size) }) {
                    is MetadataCleaner.Result.Saved -> {
                        done += file.uri
                        // Forgotten at once, so a save cut short by Android never writes this copy twice.
                        remember(without = done)
                        folders += result.savedPath
                        // Small pictures are saved within one millisecond of each other.
                        lastId = maxOf(System.currentTimeMillis(), lastId + 1)
                        val copy = entry(lastId, item, result)
                        copies += copy
                        if (record) DownloadHistoryRepository.record(getApplication(), copy)
                    }
                    is MetadataCleaner.Result.Failed -> failed += item.name to result.problem
                    MetadataCleaner.Result.Stopped -> stopped = true
                }
                if (stopped) break
            }
            _state.update { state ->
                val left = state.files.filter { it.uri !in done }
                state.copy(
                    files = if (left.any { it.item?.problem == null }) left else emptyList(),
                    progress = null,
                    result = if (stopped && done.isEmpty() && failed.isEmpty()) null else CleanResult(done.size, folders.toList(), failed, stopped, copies)
                )
            }
            remember()
        }
    }

    private fun progress(value: Float) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUpdate < UPDATE_MS) return
        lastUpdate = now
        _state.update { if (it.progress == null) it else it.copy(progress = value) }
    }

    private fun remember(without: Set<Uri> = emptySet()) {
        val state = _state.value
        saved[FILES] = SavedPicks.write(state.files.filter { it.uri !in without }.map { it.uri.toString() to it.marked })
        saved[OPENED] = state.opened?.toString()
        saved[RESULT] = state.result?.let(SavedPicks::write)
    }

    private fun entry(id: Long, item: MetadataCleaner.Item, saved: MetadataCleaner.Result.Saved) = HistoryEntry(
        id = id,
        url = "",
        title = saved.fileName.substringBeforeLast('.'),
        author = "",
        thumbnail = null,
        durationSeconds = item.durationSeconds.roundToInt(),
        fileName = saved.fileName,
        fileUri = saved.uri?.toString().orEmpty(),
        savedPath = saved.savedPath,
        isVideo = item.kind == SaveKind.VIDEO,
        sizeBytes = saved.sizeBytes,
        completedAt = System.currentTimeMillis(),
        isImage = item.kind == SaveKind.GALLERY
    )

    fun stop() = cleaner.stop()

    /** Leaves the list; work still running ends first. */
    fun close() {
        stopWork()
        _state.value = CleanState()
        remember()
    }

    fun dismissResult() {
        _state.update { it.copy(result = null) }
        remember()
    }

    private fun stopWork() {
        cleaner.stop()
        job?.cancel()
    }

    override fun onCleared() = stopWork()

    private companion object {
        const val FILES = "files"
        const val OPENED = "opened"
        const val RESULT = "result"
        const val UPDATE_MS = 250L
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
