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

package com.hazel.android.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hazel.android.download.DownloadOptions
import com.hazel.android.download.workDirName
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class QueueEntryIdTest {

    private val url = "https://example.com/watch?v=123"

    private fun entry(formatId: String = "137", id: String = QueueIds.next()) = QueuedDownload(
        url = url, title = "T", author = "A", thumbnail = null, durationSeconds = 60,
        formatId = formatId, selector = formatId, formatLabel = formatId, ext = "mp4",
        hasVideo = true, hasAudio = true, isGeneric = false, fileSizeBytes = 10,
        mergeAudioSelector = null, mergeAudioSizeBytes = 0, treeUri = "",
        options = DownloadOptions(), id = id
    )

    private fun withoutIds(items: List<QueuedDownload>): String {
        val array = JSONArray(DownloadQueueRepository.encode(items))
        for (i in 0 until array.length()) array.getJSONObject(i).remove("id")
        return array.toString()
    }

    @Test
    fun everyNewEntryGetsItsOwnValidId() {
        val ids = List(200) { QueueIds.next() }
        assertTrue(ids.all(QueueIds::isValid))
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun oneLinkAskedForTwiceKeepsBothEntriesAcrossARestart() {
        val video = entry("137")
        val audio = entry("140")
        val again = entry("137")
        val back = DownloadQueueRepository.decode(DownloadQueueRepository.encode(listOf(video, audio, again)))
        assertEquals(listOf(video, audio, again), back)
        assertEquals(3, back.map { it.id }.toSet().size)
    }

    @Test
    fun addingKeepsARepeatOfTheSameLinkAndChoice() {
        val first = entry("137")
        val repeat = entry("137")
        assertEquals(listOf(first, repeat), DownloadQueueRepository.appending(listOf(first), listOf(repeat)))
        assertEquals(listOf(first), DownloadQueueRepository.appending(listOf(first), listOf(first)))
    }

    @Test
    fun anEntrySavedBeforeIdsKeepsItsWorkFolder() {
        val back = DownloadQueueRepository.decode(withoutIds(listOf(entry()))).single()
        assertEquals(QueueIds.legacy(url), back.id)
        assertEquals("dl_71102f62b01ac1d5", workDirName(back.id))
        assertEquals(back.id, DownloadQueueRepository.decode(withoutIds(listOf(entry()))).single().id)
    }

    @Test
    fun aRepeatedIdIsMadeDistinctTheSameWayEachRead() {
        val raw = withoutIds(listOf(entry("137"), entry("140")))
        val first = DownloadQueueRepository.decode(raw)
        val second = DownloadQueueRepository.decode(raw)
        assertNotEquals(first[0].id, first[1].id)
        assertTrue(first.all { QueueIds.isValid(it.id) })
        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun aMalformedIdIsReplacedWithTheLinksOwn() {
        val array = JSONArray(DownloadQueueRepository.encode(listOf(entry())))
        array.getJSONObject(0).put("id", "../x")
        assertEquals(QueueIds.legacy(url), DownloadQueueRepository.decode(array.toString()).single().id)
    }

    // ── backup restore ──

    private fun restore(device: String?, backup: String): JSONArray {
        val key = stringPreferencesKey("download_queue")
        val source = mutablePreferencesOf(key to backup)
        val target = if (device == null) mutablePreferencesOf() else mutablePreferencesOf(key to device)
        val contents = BackupRepository.parse(BackupRepository.export(source, setOf(BackupCategory.QUEUE)).toString())
        BackupRepository.apply(target, contents, setOf(BackupCategory.QUEUE))
        return JSONArray(target[key])
    }

    private fun ids(array: JSONArray) = (0 until array.length()).map { array.getJSONObject(it).getString("id") }

    @Test
    fun aBackupKeepsEveryEntryForOneLink() {
        val video = entry("137")
        val audio = entry("140")
        val restored = restore(null, DownloadQueueRepository.encode(listOf(video, audio)))
        assertEquals(listOf(video.id, audio.id), ids(restored))
    }

    @Test
    fun restoringTheSameBackupTwiceAddsNothing() {
        val backup = DownloadQueueRepository.encode(listOf(entry("137"), entry("140")))
        val once = restore(null, backup)
        assertEquals(ids(once), ids(restore(once.toString(), backup)))
    }

    @Test
    fun aBackupFromBeforeIdsMatchesTheDevicesOldCopy() {
        val old = withoutIds(listOf(entry()))
        assertEquals(listOf(QueueIds.legacy(url)), ids(restore(old, old)))
        assertEquals(listOf(QueueIds.legacy(url)), ids(restore(DownloadQueueRepository.encode(DownloadQueueRepository.decode(old)), old)))
    }

    @Test
    fun aRestoredEntryStillWaitsToBeResumed() {
        val item: JSONObject = restore(null, withoutIds(listOf(entry()))).getJSONObject(0)
        assertTrue(item.getBoolean("paused"))
        assertEquals("", item.getString("treeUri"))
    }
}

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
