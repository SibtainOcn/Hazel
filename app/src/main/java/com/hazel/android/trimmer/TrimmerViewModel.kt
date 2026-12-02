package com.hazel.android.trimmer

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class TrimmerState(
    val uri: Uri? = null,
    val picked: FileTrimmer.Picked? = null,
    val reading: Boolean = false,
    /** 0..1 while exporting, null otherwise. */
    val progress: Float? = null,
    val saved: HistoryEntry? = null,
    val failed: Boolean = false,
    val unreadable: Boolean = false
)

class TrimmerViewModel : ViewModel() {

    private val _state = MutableStateFlow(TrimmerState())
    val state: StateFlow<TrimmerState> = _state.asStateFlow()
    private var job: Job? = null

    fun pick(context: Context, uri: Uri) {
        if (_state.value.progress != null) return
        val app = context.applicationContext
        _state.value = TrimmerState(reading = true)
        viewModelScope.launch {
            val picked = FileTrimmer.inspect(app, uri)
            _state.value = if (picked != null) TrimmerState(uri = uri, picked = picked) else TrimmerState(unreadable = true)
        }
    }

    fun export(context: Context, start: Double, end: Double) {
        val s = _state.value
        val uri = s.uri ?: return
        val picked = s.picked ?: return
        if (s.progress != null || FileTrimmer.running) return
        val app = context.applicationContext
        _state.update { it.copy(progress = 0f, failed = false) }
        job = viewModelScope.launch {
            val result = FileTrimmer.export(app, uri, picked, start, end) { p ->
                _state.update { if (it.progress != null) it.copy(progress = p) else it }
            }
            when (result) {
                is FileTrimmer.Result.Saved -> {
                    val entry = HistoryEntry(
                        id = System.currentTimeMillis(),
                        url = "",
                        title = result.fileName.substringBeforeLast('.'),
                        author = "",
                        thumbnail = null,
                        durationSeconds = (end - start).roundToInt().coerceAtLeast(1),
                        fileName = result.fileName,
                        fileUri = result.uri?.toString().orEmpty(),
                        savedPath = result.savedPath,
                        isVideo = result.isVideo,
                        sizeBytes = result.sizeBytes,
                        completedAt = System.currentTimeMillis()
                    )
                    if (!SettingsRepository.getIncognito(app).first()) DownloadHistoryRepository.record(app, entry)
                    _state.update { it.copy(progress = null, uri = null, picked = null, saved = entry) }
                }
                is FileTrimmer.Result.Failed -> _state.update { it.copy(progress = null, failed = true) }
                FileTrimmer.Result.Stopped -> _state.update { it.copy(progress = null) }
            }
        }
    }

    fun stop() {
        if (_state.value.progress != null) FileTrimmer.stop()
    }

    /** Leaves the editor; a running export is stopped first. */
    fun close() {
        stop()
        _state.update { it.copy(uri = null, picked = null) }
    }

    fun dismissMessages() {
        _state.update { it.copy(saved = null, failed = false, unreadable = false) }
    }

    override fun onCleared() {
        stop()
    }
}
