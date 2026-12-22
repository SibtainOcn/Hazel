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

import androidx.media3.common.PlaybackParameters
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.source.SilenceMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/** What an item of a player stands for: a clip, silence as long as [silenceUs], or both for a picture. It plays at [pace]. */
private class Played(val clip: Long, val silenceUs: Long = 0, val pace: PlaybackParameters = PlaybackParameters.DEFAULT)

private val MediaItem.played: Played? get() = localConfiguration?.tag as? Played

/**
 * Keeps each clip at its own pace. Where there is sound the renderer does so itself, from the first
 * sample on; this is for what has only a picture, and is of no effect else.
 */
internal fun ExoPlayer.pacing(): ExoPlayer = apply {
    addListener(object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            playbackParameters = mediaItem?.played?.pace ?: return
        }
    })
}

/** A player whose clips are each as loud as [gainOf] says for their id, from their first sample to their last. */
@UnstableApi
internal fun studioPlayer(context: Context, gainOf: (Long) -> Float): ExoPlayer.Builder = ExoPlayer.Builder(
    context,
    Renderers(context, gainOf).setEnableDecoderFallback(true),
    // Files without a seek table are seeked by their real frames, not guessed from the bitrate.
    Sources(DefaultMediaSourceFactory(context, DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)))
).setSeekParameters(SeekParameters.EXACT)

internal val MUSIC: AudioAttributes =
    AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build()

internal fun StudioClip.item(uriOf: (Int) -> Uri): MediaItem =
    if (still) silence(lengthUs, id) else MediaItem.Builder()
        .setUri(uriOf(source))
        .setTag(Played(id, pace = PlaybackParameters(speed / 100f, if (pitched) speed / 100f else 1f)))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(fromUs / 1000)
                // The file's real end can lie a little past its stated length.
                .setEndPositionMs(if (toFileEnd) C.TIME_END_OF_SOURCE else toUs / 1000)
                .build()
        )
        .build()

private fun silence(lengthUs: Long, clip: Long = 0): MediaItem = MediaItem.Builder().setUri(Uri.EMPTY).setTag(Played(clip, lengthUs)).build()

/** Pictures have no sound or time of their own, so silence as long as they are shown stands in for them. */
@UnstableApi
private class Sources(private val files: DefaultMediaSourceFactory) : MediaSource.Factory by files {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val lengthUs = mediaItem.played?.silenceUs ?: 0
        return if (lengthUs <= 0) files.createMediaSource(mediaItem)
        else SilenceMediaSource.Factory().setDurationUs(lengthUs).createMediaSource()
    }
}

@UnstableApi
private class Renderers(context: Context, private val gainOf: (Long) -> Float) : DefaultRenderersFactory(context) {
    /** The clip whose samples are on their way to the speaker; only the playing thread touches it. */
    private var clip = 0L

    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(Gain { gainOf(clip) }))
            .build()

    override fun buildAudioRenderers(
        context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>
    ) {
        out += object : MediaCodecAudioRenderer(
            context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink
        ) {
            /** Clips being read whose samples have not come out yet. */
            private val next = ArrayDeque<Played?>()
            private var known = false

            override fun onStreamChanged(formats: Array<out Format>, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId) {
                next.addLast(playedOf(timeline, mediaPeriodId))
                super.onStreamChanged(formats, startPositionUs, offsetUs, mediaPeriodId)
                if (!known) turn()
            }

            override fun onProcessedStreamChange() {
                super.onProcessedStreamChange()
                turn()
            }

            override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
                super.onPositionReset(positionUs, joining, sampleStreamIsResetToKeyFrame)
                while (next.isNotEmpty()) turn()
            }

            override fun onDisabled() {
                next.clear()
                known = false
                super.onDisabled()
            }

            private fun turn() {
                if (next.isEmpty()) return
                val now = next.removeFirst()
                clip = now?.clip ?: 0
                known = true
                // The sink changes pace between two samples, after what it already has.
                val pace = now?.pace ?: PlaybackParameters.DEFAULT
                if (audioSink.playbackParameters != pace) audioSink.playbackParameters = pace
            }

            /** The pace is each clip's own; the player and its clock are told of it instead. */
            override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit
        }
    }

    private fun playedOf(timeline: Timeline, id: MediaSource.MediaPeriodId): Played? {
        val period = timeline.getIndexOfPeriod(id.periodUid)
        if (period == C.INDEX_UNSET) return null
        val window = timeline.getPeriod(period, Timeline.Period()).windowIndex
        return timeline.getWindow(window, Timeline.Window()).mediaItem.played
    }
}

/** Makes 16-bit samples as loud as [gain] says; what is too loud is cut off, as in the saved file. */
@UnstableApi
private class Gain(private val gain: () -> Float) : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val by = gain()
        if (by == 1f) out.put(inputBuffer)
        else while (inputBuffer.remaining() >= 2) {
            out.putShort((inputBuffer.short * by).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        out.flip()
    }
}

/** Plays one row beside the main one, whose player leads: silence, clip, silence, clip. With [films] it shows its videos too. */
@UnstableApi
internal class StudioLane(context: Context, private val uriOf: (Int) -> Uri, gainOf: (Long) -> Float, films: Boolean = false, onFailed: () -> Unit) {

    private val player = studioPlayer(context, gainOf)
        .setAudioAttributes(MUSIC, false)
        // A few seconds are plenty for a file on the phone.
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(BUFFER_MS, BUFFER_MS, 250, 500).build())
        .build()
        .pacing()
        .apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !films).build()
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) = onFailed()
            })
        }
    private var clips = emptyList<StudioClip>()
    /** Where each item starts, and its clip where it is not silence. */
    private var starts = longArrayOf()
    private var items = emptyList<StudioClip?>()

    /** [next] from [atUs] on; the same clips go on untouched. */
    fun set(next: List<StudioClip>, atUs: Long) {
        val same = next.size == clips.size && next.indices.all { next[it].plays(clips[it]) }
        clips = next
        if (same) return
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
        this.items = whose
        player.setMediaItems(items, false)
        seek(atUs)
    }

    fun seek(us: Long) {
        if (starts.isEmpty()) return
        val i = starts.indexOfLast { it <= us }.coerceAtLeast(0)
        player.seekTo(i, (us - starts[i]).let { items[i]?.filed(it) ?: it } / 1000)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    fun show(on: Surface?) = if (on == null) player.clearVideoSurface() else player.setVideoSurface(on)

    /** Goes along with a finger, as far as the file can keep up. */
    fun scrub(us: Long) {
        if (player.playbackState == Player.STATE_READY) seek(us)
    }

    fun play(us: Long) {
        follow(us)
        player.play()
    }

    fun pause() = player.pause()

    /** Back to the main row's time where the two have come apart. */
    fun follow(us: Long) {
        if (player.playbackState != Player.STATE_READY) return
        val i = player.currentMediaItemIndex
        val at = starts.getOrElse(i) { return } + (player.currentPosition * 1000).let { items[i]?.played(it) ?: it }
        if (abs(at - us) > APART_US) seek(us)
    }

    fun release() = player.release()

    private companion object {
        const val BUFFER_MS = 5000
        const val APART_US = 80_000L
    }
}

/** The same file and cut at the same time, wherever its picture is placed and however loud it is. */
internal fun StudioClip.plays(other: StudioClip) = copy(place = other.place, muted = other.muted, volume = other.volume, look = other.look) == other

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
