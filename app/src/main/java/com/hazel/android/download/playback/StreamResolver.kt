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

package com.hazel.android.download.playback

import com.hazel.android.HazelApp
import com.hazel.android.data.CookieRepository
import com.hazel.android.data.SettingsRepository
import com.hazel.android.runtime.EngineRuntime
import com.hazel.android.download.InfoCache
import com.hazel.android.download.MediaProbe
import com.hazel.android.download.extractor.ListingSource
import com.hazel.android.download.extractor.newpipe.NewPipeEngine
import com.hazel.android.util.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Where to play a piece of media from. [url] carries the picture, or everything; [audioUrl]
 * is a separate sound stream to play alongside it, when the site splits the two.
 */
data class PlayableStream(
    val url: String,
    val audioUrl: String? = null,
    val hasVideo: Boolean = true,
    val isHls: Boolean = false,
    /** A DASH manifest, which the player adapts across on its own. */
    val isDash: Boolean = false,
    /**
     * For a stream the player adapts across (a DASH manifest, an HLS master), the tallest
     * quality it may pick, on the picture's shorter side; 0 for no limit.
     */
    val adaptiveCap: Int = 0,
    /** Whether the picture is taller than wide, which decides which side [adaptiveCap] limits. */
    val portrait: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val audioHeaders: Map<String, String> = emptyMap(),
    val engine: ListingSource,
    /** Every picture quality this media can be played at, tallest first. */
    val heights: List<Int> = emptyList(),
    /** The sound tracks to choose from, when there is more than one; empty otherwise. */
    val audioTracks: List<AudioTrack> = emptyList(),
    /** Which of [audioTracks] is playing. */
    val audioTrackId: String? = null,
    /** The language asked for in settings, which a manifest starts on when it has it. */
    val preferredLanguage: String? = null,
    /** The caption tracks the source lists; empty when it has none. */
    val captions: List<CaptionTrack> = emptyList()
) {
    /** A manifest the player reads itself, holding any sound tracks inside it. */
    val isAdaptive: Boolean get() = audioUrl == null && (isHls || isDash)

    /** The same picture with [track] as its sound, or null when the sound cannot be swapped alone. */
    fun withAudio(track: AudioTrack): PlayableStream? = when {
        track.url.isBlank() -> null
        audioUrl != null -> copy(audioUrl = track.url, audioHeaders = track.headers, audioTrackId = track.id)
        !hasVideo && !isAdaptive -> copy(url = track.url, headers = track.headers, audioTrackId = track.id)
        else -> null
    }
}

/**
 * Finds a stream to play for a link, on any site either engine can read.
 *
 * NewPipe answers in about a second on the sites it knows, so it is asked first unless the
 * settings say otherwise, saved sign-ins included: a video that needs one fails there and
 * yt-dlp reads it with the cookies. yt-dlp answers for everything else,
 * reusing a recent read of the same link when there is one. Nothing found here is saved:
 * stream addresses expire within hours.
 */
object StreamResolver {

    /** Tries after the first; the last one reads the link again from scratch. */
    const val LAST_ATTEMPT = 2

    /**
     * @param attempt how many tries have already failed to play. Only the first may use
     *   NewPipe, and the last refuses a cached read whose addresses may have expired.
     * @param picked the sound track picked for this video, kept across reloads. Its language
     *   stands in when the other engine names its tracks differently.
     */
    suspend fun resolve(
        url: String,
        attempt: Int = 0,
        picked: AudioTrack? = null,
        processId: String = newReadId()
    ): PlayableStream =
        withContext(Dispatchers.IO) {
            val app = HazelApp.instance
            val engine = SettingsRepository.getPlayEngine(app).first()
            val maxHeight = SettingsRepository.getPlayQuality(app).first()
            val wish = AudioWish(
                trackId = picked?.id,
                language = picked?.language ?: wantedLanguage(SettingsRepository.getPlayAudioLanguage(app).first())
            )
            val access = CookieRepository.accessFor(app, url)

            if (attempt == 0 && engine == ListingSource.NEWPIPE) {
                NewPipeEngine.playable(url, maxHeight, wish)
                    ?.let { return@withContext it.copy(preferredLanguage = wish.language) }
            }
            if (attempt >= LAST_ATTEMPT) InfoCache.invalidate(url)

            val file = InfoCache.infoJsonFor(url) ?: run {
                MediaProbe.probe(
                    url,
                    File(app.cacheDir, "yt-dlp").apply { mkdirs() },
                    access,
                    SettingsRepository.getFetchMode(app).first(),
                    SettingsRepository.getForceIpv4(app).first(),
                    processId
                )
                InfoCache.infoJsonFor(url)
            }
            file?.let { pick(JSONObject(it.readText()), maxHeight, wish) }?.copy(preferredLanguage = wish.language)
                ?: error("Nothing to play")
        }

    /** The language a stored preference asks for, or null for the original. */
    internal fun wantedLanguage(preference: String): String? = when (preference) {
        AudioTracks.ORIGINAL -> null
        AudioTracks.APP -> AppLocale.tag(HazelApp.instance).ifBlank { Locale.getDefault().toLanguageTag() }
        else -> preference
    }

    /**
     * Chooses from yt-dlp's reading of a link: the tallest file holding both streams within
     * [maxHeight], a taller picture paired with the best sound, or sound alone.
     */
    internal fun pick(root: JSONObject, maxHeight: Int, wish: AudioWish = AudioWish()): PlayableStream? {
        // A post holding several items reads as a list; its first item is the one shown.
        val media = root.optJSONArray("entries")?.optJSONObject(0) ?: root
        val formats = media.optJSONArray("formats")
            ?: return media.takeIf { it.isPlayable() }?.let { single(it) }

        val usable = (0 until formats.length()).mapNotNull { formats.optJSONObject(it) }
            .filter { it.isPlayable() }
        val fits = { f: JSONObject -> f.height() <= maxHeight }
        val videoOrder = compareBy<JSONObject>({ it.height() }, { it.optString("ext") == "mp4" }, { it.optDouble("tbr", 0.0) })

        val both = usable.filter { it.hasVideo() && it.hasAudio() && fits(it) }.maxWithOrNull(videoOrder)
        // Nothing within the cap means the smallest picture there is, not sound alone.
        val picture = usable.filter { it.hasVideo() && !it.hasAudio() && fits(it) }.maxWithOrNull(videoOrder)
            ?: usable.filter { it.hasVideo() && !it.hasAudio() && it.height() > 0 }
                .takeIf { both == null }
                ?.minByOrNull { it.height() }
        val smallestBoth = if (both == null) {
            usable.filter { it.hasVideo() && it.hasAudio() && it.height() > 0 }.minByOrNull { it.height() }
        } else null
        val sounds = usable.filter { it.hasAudio() && !it.hasVideo() }
        val soundOrder = compareBy<JSONObject>(
            { it.optInt("language_preference", -1) }, { it.optString("ext") == "m4a" }, { it.optDouble("abr", 0.0) }
        )
        // One best stream per language; more than one means the listener can choose.
        val byLanguage = sounds.groupBy { it.optString("language").ifBlank { null } }
            .mapNotNull { (_, group) -> group.maxWithOrNull(soundOrder) }
        val tracks = if (byLanguage.size > 1) byLanguage.map { it.toAudioTrack() } else emptyList()
        val track = AudioTracks.choose(tracks, wish)
        val sound = track?.let { t -> byLanguage.firstOrNull { it.optString("url") == t.url } }
            ?: sounds.maxWithOrNull(soundOrder)

        // DASH formats come as segments of one manifest, which the player reads itself.
        val all = (0 until formats.length()).mapNotNull { formats.optJSONObject(it) }
        val dashFormats = all.filter {
            it.optString("protocol") == "http_dash_segments" && it.optString("manifest_url").startsWith("http")
        }
        val dashHasVideo = dashFormats.any { it.hasVideo() && it.optString("vcodec").isNotBlank() }
        val dash = dashFormats.firstOrNull()?.let { f ->
            PlayableStream(
                url = f.optString("manifest_url"),
                hasVideo = dashHasVideo,
                isDash = true,
                headers = f.headers(),
                engine = ListingSource.YT_DLP,
                adaptiveCap = maxHeight,
                portrait = dashFormats.any { it.optInt("height", 0) > it.optInt("width", Int.MAX_VALUE) }
            )
        }

        val heights = (usable + dashFormats).filter { it.hasVideo() && it.height() > 0 }
            .map { it.height() }.distinct().sortedDescending()

        val chosen = when {
            // With several languages the sound is kept apart, so it can be swapped alone.
            picture != null && sound != null &&
                (both == null || picture.height() > both.height() || tracks.isNotEmpty()) ->
                PlayableStream(
                    url = picture.optString("url"),
                    audioUrl = sound.optString("url"),
                    isHls = picture.isHls(),
                    headers = picture.headers(),
                    audioHeaders = sound.headers(),
                    engine = ListingSource.YT_DLP
                )
            both != null -> single(both)
            smallestBoth != null -> single(smallestBoth)
            sound != null -> single(sound).copy(hasVideo = false)
            // Nothing within the cap: the smallest picture is still better than none.
            else -> usable.filter { it.hasVideo() }.minByOrNull { it.height() }?.let { single(it) }
                ?: media.takeIf { it.isPlayable() }?.let { single(it) }
        }
        // DASH stands in when nothing else plays, or when only sound plays and it has the picture.
        val result = when {
            chosen == null -> dash
            !chosen.hasVideo && dashHasVideo -> dash
            else -> chosen
        }
        val playingTrack = track?.takeIf { result != null && (result.audioUrl ?: result.url) == it.url }
        return result?.copy(
            heights = heights,
            audioTracks = if (playingTrack != null) tracks else emptyList(),
            audioTrackId = playingTrack?.id,
            captions = Captions.fromYtDlp(media)
        )
    }

    /**
     * A yt-dlp sound format as a track. YouTube marks the original 10 and audio description
     * -10 in `language_preference`, and tags description with a "-desc" language.
     */
    private fun JSONObject.toAudioTrack(): AudioTrack {
        val raw = optString("language").ifBlank { null }
        val preference = optInt("language_preference", -1)
        val descriptive = preference <= -10 || raw?.endsWith("-desc") == true
        val language = raw?.removeSuffix("-desc")
        return AudioTrack(
            id = raw ?: optString("format_id"),
            language = language,
            original = preference >= 10 || optString("format_note").contains("original", ignoreCase = true),
            descriptive = descriptive,
            url = optString("url"),
            headers = headers()
        )
    }

    private fun single(format: JSONObject) = PlayableStream(
        url = format.optString("url"),
        hasVideo = format.hasVideo(),
        isHls = format.isHls(),
        headers = format.headers(),
        engine = ListingSource.YT_DLP
    )

    /**
     * The picture's quality in lines: its shorter side, so a 1080 by 1920 short counts as
     * 1080p the way the sites label it.
     */
    private fun JSONObject.height(): Int {
        val h = optInt("height", 0)
        val w = optInt("width", 0)
        return if (h > 0 && w > 0) minOf(h, w) else h
    }

    /**
     * Many sites leave codecs out. A stream is taken to hold a picture unless it says it has
     * none, or everything about it says sound.
     */
    private fun JSONObject.hasVideo(): Boolean {
        val codec = optString("vcodec")
        if (codec == "none") return false
        if (codec.isNotBlank() || height() > 0 || optInt("width", 0) > 0) return true
        return optString("ext").lowercase() !in AUDIO_EXTENSIONS
    }

    private fun JSONObject.hasAudio() = optString("acodec") != "none"

    private fun JSONObject.isPlayable(): Boolean {
        val protocol = optString("protocol")
        return optString("url").startsWith("http") && !has("fragments") &&
            (protocol.isBlank() || protocol in PLAYABLE_PROTOCOLS)
    }

    private fun JSONObject.isHls() = optString("protocol").startsWith("m3u8")

    /** The headers the site asked for, plus any cookies the read was given for the stream. */
    private fun JSONObject.headers(): Map<String, String> {
        val headers = optJSONObject("http_headers")?.let { json ->
            json.keys().asSequence().associateWith { json.optString(it) }
        }.orEmpty().toMutableMap()
        cookieHeader(optString("cookies"))?.let { headers["Cookie"] = it }
        return headers
    }

    /** Turns yt-dlp's cookie string into a request header, dropping the attributes. */
    internal fun cookieHeader(raw: String): String? =
        raw.split(";")
            .map { it.trim() }
            .filter { part ->
                val name = part.substringBefore('=', "").trim()
                name.isNotEmpty() && name.lowercase() !in COOKIE_ATTRIBUTES
            }
            .joinToString("; ")
            .takeIf { it.isNotBlank() }

    private val PLAYABLE_PROTOCOLS = setOf("https", "http", "m3u8", "m3u8_native")
    private val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "aac", "opus", "ogg", "oga", "flac", "wav", "weba")
    private val COOKIE_ATTRIBUTES = setOf("domain", "path", "expires", "max-age", "samesite", "secure", "httponly")
    const val PLAY_PROCESS_ID = "hazel_play"
    private val readCount = java.util.concurrent.atomic.AtomicInteger()

    /**
     * A process id of its own for each read: a stopped read's yt-dlp keeps running until it is
     * killed, and the library refuses a second run under an id still in use.
     */
    fun newReadId(): String = "${PLAY_PROCESS_ID}_${readCount.incrementAndGet()}"

    /** Kills the yt-dlp read under [processId], if it is still running. */
    fun stopRead(processId: String) {
        runCatching { EngineRuntime.stop(processId) }
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
