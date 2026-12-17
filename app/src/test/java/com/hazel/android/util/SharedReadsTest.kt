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

package com.hazel.android.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SharedReadsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Test
    fun `rows asking for the same entry share one read and wait as long as it takes`() = runBlocking {
        val reads = SharedReads<String>(permits = 3, limitMs = 5_000, scope = scope)
        val calls = AtomicInteger()
        val read = { calls.incrementAndGet(); Thread.sleep(300); "ok" }
        val a = async { reads.get(1, {}, read) }
        val b = async { reads.get(1, {}, read) }
        assertEquals("ok" to "ok", a.await() to b.await())
        assertEquals(1, calls.get())
    }

    @Test
    fun `a stalled file gives its slot back at the limit and the next one still reads`() = runBlocking {
        val reads = SharedReads<String>(permits = 1, limitMs = 200, scope = scope)
        val never = CountDownLatch(1)
        val stalls = AtomicInteger()
        assertNull(reads.get(1, { stalls.incrementAndGet() }) { never.await(); "late" })
        assertEquals(1, stalls.get())
        assertEquals("next", reads.get(2, {}) { "next" })
        never.countDown()
    }

    @Test
    fun `a row that scrolls away before its turn never reads, one already reading finishes`() = runBlocking {
        val reads = SharedReads<String>(permits = 1, limitMs = 5_000, scope = scope)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val skipped = AtomicInteger()
        val first = launch { reads.get(1, {}) { release.await(); "first".also { finished.countDown() } } }
        delay(100)
        val queued = launch { reads.get(2, {}) { skipped.incrementAndGet(); "second" } }
        delay(100)
        queued.cancelAndJoin()
        first.cancelAndJoin()
        release.countDown()
        assertEquals(true, finished.await(2, TimeUnit.SECONDS))
        delay(200)
        assertEquals(0, skipped.get())
        assertEquals("again", reads.get(2, {}) { "again" })
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
