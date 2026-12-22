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

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs

/** What the players of one editor may take of this phone together, whatever is in the edit. */
internal class StudioRation(context: Context) {
    private val activity = context.getSystemService(ActivityManager::class.java)
    private val low = activity.isLowRamDevice
    /** What Android gives the app, in megabytes. */
    private val heap = activity.memoryClass

    /** Bytes of its files the main player keeps, one with videos in front, and one that only sounds. */
    val main = (heap / 12).coerceIn(8, 32) * MB
    val film = (heap / 32).coerceIn(4, 12) * MB
    val song = 3 * MB / 2
    /** Videos in front that play at once, and how many pixels of them. The others show a still picture. */
    val films = if (low) 2 else if (heap < 256) 4 else if (heap < 512) 6 else 8
    val pixels = (if (low) 1 else if (heap < 256) 4 else if (heap < 512) 8 else 16) * 1920 * 1088

    private companion object {
        const val MB = 1024 * 1024
    }
}

/**
 * Plays one row beside the main one, whose player leads: silence, clip, silence, clip. With [films] it shows
 * its videos too. It has a player only between [open] and [close].
 */
@UnstableApi
internal class StudioLane(
    private val context: Context, private val uriOf: (Int) -> Uri, private val gainOf: (Long) -> Float,
    private val films: Boolean, private val bytes: Int, private val onFailed: () -> Unit
) {
    private var player: ExoPlayer? = null
    private var surface: Surface? = null
    private var playing = false
    private var clips = emptyList<StudioClip>()
    /** Where each item starts, and its clip where it is not silence. */
    private var starts = longArrayOf()
    private var whose = emptyList<StudioClip?>()
    private var items = emptyList<MediaItem>()

    val isOpen: Boolean get() = player != null

    /** This phone could not play it beside the others, so it is not tried again until its clips change. */
    var broken = false
        private set

    /** Its clips at [us] or soon after. */
    fun near(us: Long): List<StudioClip> = clips.filter { us >= it.startUs - AHEAD_US && us < it.endUs + BEHIND_US }

    fun open(us: Long) {
        if (player != null || broken) return
        player = studioPlayer(context, gainOf, bytes, BUFFER_MS)
            .setAudioAttributes(MUSIC, false)
            .build()
            .pacing()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !films).build()
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        giveUp()
                        onFailed()
                    }
                })
                surface?.let(::setVideoSurface)
                setMediaItems(items, false)
            }
        seek(us)
        if (playing) player?.play()
    }

    fun close() {
        player?.release()
        player = null
    }

    fun giveUp() {
        broken = true
        close()
    }

    /** [next] from [atUs] on; the same clips go on untouched. */
    fun set(next: List<StudioClip>, atUs: Long) {
        val same = next.size == clips.size && next.indices.all { next[it].plays(clips[it]) }
        clips = next
        if (same) return
        broken = false
        val items = mutableListOf<MediaItem>()
        val begins = mutableListOf<Long>()
        val whose = mutableListOf<StudioClip?>()
        var end = 0L
        for (clip in next) {
            if (clip.startUs > end) {
                items += silence(clip.startUs - end)
                begins += end
                whose += null
            }
            items += clip.item(uriOf)
            begins += clip.startUs
            whose += clip
            end = clip.endUs
        }
        starts = begins.toLongArray()
        this.whose = whose
        this.items = items
        player?.setMediaItems(items, false)
        seek(atUs)
    }

    fun seek(us: Long) {
        val p = player ?: return
        if (starts.isEmpty()) return
        val i = starts.indexOfLast { it <= us }.coerceAtLeast(0)
        p.seekTo(i, (us - starts[i]).let { whose[i]?.filed(it) ?: it } / 1000)
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
    }

    fun show(on: Surface?) {
        surface = on
        if (on == null) player?.clearVideoSurface() else player?.setVideoSurface(on)
    }

    /** Goes along with a finger, as far as the file can keep up. */
    fun scrub(us: Long) {
        if (player?.playbackState == Player.STATE_READY) seek(us)
    }

    fun play(us: Long) {
        playing = true
        follow(us)
        player?.play()
    }

    fun pause() {
        playing = false
        player?.pause()
    }

    /** Back to the main row's time where the two have come apart. */
    fun follow(us: Long) {
        val p = player?.takeIf { it.playbackState == Player.STATE_READY } ?: return
        val i = p.currentMediaItemIndex
        val at = starts.getOrElse(i) { return } + (p.currentPosition * 1000).let { whose[i]?.played(it) ?: it }
        if (abs(at - us) > APART_US) seek(us)
    }

    private companion object {
        const val BUFFER_MS = 5000
        const val APART_US = 80_000L
        const val AHEAD_US = 3_000_000L
        const val BEHIND_US = 500_000L
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
