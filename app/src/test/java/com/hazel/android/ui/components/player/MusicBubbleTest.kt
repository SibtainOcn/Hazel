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

package com.hazel.android.ui.components.player

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.test.core.app.ApplicationProvider
import com.hazel.android.download.playback.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MusicBubbleTest {

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val controllers = mutableListOf<PlaybackController>()

    private fun media(name: String, video: Boolean = false) =
        OfflineMedia("file:///gone/$name", name, "", null, video, if (video) "video/mp4" else "audio/mpeg")

    private fun screen(media: OfflineMedia, playing: Boolean = true) =
        PlaybackController(ApplicationProvider.getApplicationContext<Context>(), scope, media.uri).also {
            it.start(playWhenReady = playing)
            controllers += it
            OfflinePlayback.attach(it)
        }

    @After
    fun tearDown() {
        OfflinePlayback.close()
        controllers.forEach { OfflinePlayback.detach(it); it.release() }
        scope.cancel()
    }

    @Test
    fun restsAtTheNearerSideAndKeepsItsPlaceWhenTheScreenTurns() {
        val bubble = Size(72f, 80f)
        val upright = Size(400f, 800f)
        assertEquals(Offset(12f, 708f), BubbleSpot().at(upright, bubble, 12f))

        val spot = BubbleSpot.nearest(Offset(250f, 360f), upright, bubble, 12f)
        assertEquals(Offset(316f, 360f), spot.at(upright, bubble, 12f))
        assertEquals(Offset(716f, 160f), spot.at(Size(800f, 400f), bubble, 12f))
        assertEquals(Offset(12f, 12f), BubbleSpot().at(Size(60f, 40f), bubble, 12f))
    }

    @Test
    fun aMinimizedSongOpensAgainWithoutStartingOver() {
        val song = media("a.mp3")
        OfflinePlayback.play(song)
        screen(song)
        OfflinePlayback.minimize()
        assertTrue(OfflinePlayback.minimized)

        val first = OfflinePlayback.playId
        OfflinePlayback.play(song)
        assertFalse(OfflinePlayback.minimized)
        assertEquals(first, OfflinePlayback.playId)

        OfflinePlayback.minimize()
        OfflinePlayback.play(media("b.mp3"))
        assertFalse(OfflinePlayback.minimized)
        assertNotEquals(first, OfflinePlayback.playId)

        OfflinePlayback.play(media("c.mp4", video = true))
        OfflinePlayback.minimize()
        assertFalse(OfflinePlayback.minimized)
    }

    @Test
    fun aScreenMadeAnewGoesOnWithItsSong() {
        val song = media("a.mp3")
        OfflinePlayback.play(song)
        OfflinePlayback.detach(screen(song))
        assertTrue(OfflinePlayback.takeResume(song)!!.playing)
        assertNull(OfflinePlayback.takeResume(song))

        OfflinePlayback.onScreenDestroyed(finishing = false, recreating = false)
        OfflinePlayback.detach(screen(song))
        assertFalse(OfflinePlayback.takeResume(song)!!.playing)

        val last = screen(song)
        OfflinePlayback.onScreenDestroyed(finishing = true, recreating = false)
        OfflinePlayback.detach(last)
        assertNull(OfflinePlayback.media.value)
        assertNull(OfflinePlayback.takeResume(song))
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
