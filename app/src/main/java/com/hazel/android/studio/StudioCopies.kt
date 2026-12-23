/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 */
package com.hazel.android.studio

import android.content.Context
import android.net.Uri
import android.os.Process
import android.webkit.MimeTypeMap
import com.hazel.android.util.StorageSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext

/**
 * Copies of the files other apps lend only while Hazel is open, one at a time and in the
 * background, next to the kept edit. They outlive the editor, since an export may wait for them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object StudioCopies {

    private const val BUFFER = 256 * 1024
    private const val LOOK_AGAIN_MS = 250L

    private val scope = CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor {
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            it.run()
        }, "studio-copies")
    }.asCoroutineDispatcher())

    private val running = mutableMapOf<Uri, Deferred<Uri?>>()
    /** What came of the ones made since the app started. */
    private val made = mutableMapOf<Uri, Uri>()

    /** The copy of [source], started now unless it is on its way. Ends in null when it cannot be made. */
    @Synchronized
    fun of(context: Context, source: StudioSource): Deferred<Uri?> = running[source.uri] ?: scope.async {
        copy(context.applicationContext, source)
    }.also { job ->
        running[source.uri] = job
        job.invokeOnCompletion { forget(source.uri, job) }
    }

    @Synchronized
    private fun forget(uri: Uri, job: Deferred<Uri?>) {
        if (running[uri] !== job) return
        running -= uri
        if (!job.isCancelled) job.getCompleted()?.let { made[uri] = it }
    }

    @Synchronized
    private fun running(uri: Uri): Deferred<Uri?>? = running[uri]

    @Synchronized
    private fun made(uri: Uri): Uri? = made[uri]

    val busy: Boolean @Synchronized get() = running.isNotEmpty()

    /** [sources] read from their copies, once those on their way are there. [stopped] ends the wait. */
    suspend fun settled(sources: Map<Int, StudioSource>, stopped: () -> Boolean = { false }): Map<Int, StudioSource> = sources.mapValues { (_, source) ->
        if (!source.lent) return@mapValues source
        val job = running(source.uri)
        while (job?.isActive == true && !stopped()) withTimeoutOrNull(LOOK_AGAIN_MS) { job.join() }
        made(source.uri)?.takeIf { File(it.path.orEmpty()).exists() }?.let { source.copy(uri = it, lent = false) } ?: source
    }

    @Synchronized
    fun cancel(uri: Uri) {
        running.remove(uri)?.cancel()
    }

    @Synchronized
    fun cancelAll() {
        running.values.forEach { it.cancel() }
        running.clear()
    }

    private suspend fun copy(context: Context, source: StudioSource): Uri? {
        val resolver = context.contentResolver
        val end = source.name.substringAfterLast('.', "").takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(runCatching { resolver.getType(source.uri) }.getOrNull()) ?: "media"
        val to = StudioStore.newCopy(context, end)
        var done = false
        try {
            val size = maxOf(source.sizeBytes, resolver.openFileDescriptor(source.uri, "r")?.use { it.statSize } ?: 0)
            val free = StorageSpace.of(to.parentFile!!)?.freeBytes
            if (free != null && free < size + SPARE_BYTES) return null
            val from = resolver.openInputStream(source.uri) ?: return null
            from.use {
                to.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = it.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                    }
                }
            }
            done = true
            return Uri.fromFile(to)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        } finally {
            if (!done) to.delete()
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
