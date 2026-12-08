package com.hazel.android.ui.components.player

import com.hazel.android.download.MediaInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object PlayRequests {
    private val pending = MutableStateFlow<MediaInfo?>(null)
    val next: StateFlow<MediaInfo?> = pending

    fun play(info: MediaInfo) {
        pending.value = info
    }

    fun consumed() {
        pending.value = null
    }
}

/** A video the player can stream: not a premiere yet to start, and not read as audio only. */
internal val MediaInfo.canStream: Boolean
    get() = !isUpcoming && (!hasResolvedFormats || videoFormats.isNotEmpty())
