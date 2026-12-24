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

package com.hazel.android.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.hazel.android.R
import com.hazel.android.data.HistoryEntry
import com.hazel.android.gallery.GalleryZip
import com.hazel.android.util.HistoryThumbnails
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** False while a list is still arriving: pictures not shown before wait, so they don't all land in its first frames. */
internal val LocalPicturesReady = compositionLocalOf { true }

/** Whether [entry]'s picture already showed since the app was opened. */
internal fun hasShownPicture(entry: HistoryEntry): Boolean = shown[entry.id]?.let { it.thumbnail == entry.thumbnail } == true

/** Pictures that waited for the list come in one after another, a step apart. */
private val opening = Mutex()
private const val PICTURE_STEP_MS = 35L

private enum class Source { LOOKING, COPY, LINK, SYSTEM, NONE }

/** What last showed for an entry, kept for [thumbnail] only. */
private class Shown(val thumbnail: String?, val source: Source, val model: Any)

/**
 * Pictures that loaded, by entry. A tile made again (the grid re-breaking its rows, a filter
 * or sort) starts from here instead of blank. A file or address per entry, so it stays small;
 * one that stops loading falls back through [next] as before.
 */
private val shown = ConcurrentHashMap<Long, Shown>()

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.

/**
 * A row's picture: saved copy, then recorded link, then the system thumbnail for the file.
 * Each step is tried only when the previous one has nothing or fails to load. The file is
 * only read while it is present.
 */
@Composable
internal fun HistoryArtworkImage(
    entry: HistoryEntry,
    present: Boolean,
    modifier: Modifier,
    alpha: Float,
    colorFilter: ColorFilter?,
    onPicture: (Boolean) -> Unit = {}
) {
    if (entry.isZip) return ZipArtwork(modifier, alpha)
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    val last = remember(entry.id, entry.thumbnail) { shown[entry.id]?.takeIf { it.thumbnail == entry.thumbnail } }
    var source by remember(entry.id, entry.thumbnail) { mutableStateOf(last?.source ?: Source.LOOKING) }
    var model by remember(entry.id, entry.thumbnail) { mutableStateOf(last?.model) }

    fun next(from: Source) {
        when (from) {
            Source.LOOKING, Source.COPY ->
                if (entry.thumbnail != null) {
                    model = entry.thumbnail
                    source = Source.LINK
                } else {
                    model = null
                    source = Source.SYSTEM
                }
            Source.LINK -> {
                model = null
                source = Source.SYSTEM
            }
            Source.SYSTEM, Source.NONE -> {
                model = null
                source = Source.NONE
            }
        }
    }

    val ready = LocalPicturesReady.current
    val waited = remember(entry.id) { last == null && !ready }
    if (waited && !ready) return

    LaunchedEffect(entry.id, entry.thumbnail, present, source) {
        when (source) {
            Source.LOOKING -> {
                if (waited) opening.withLock { delay(PICTURE_STEP_MS) }
                val kept = HistoryThumbnails.cached(context, entry.id)
                if (kept != null) {
                    model = kept
                    source = Source.COPY
                } else next(Source.COPY)
            }
            Source.SYSTEM -> {
                if (!present) return@LaunchedEffect
                val found = HistoryThumbnails.fromSystem(context, entry.id, entry.fileUri, entry.isVideo)
                if (found != null) model = found else next(Source.SYSTEM)
            }
            else -> Unit
        }
    }

    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = alpha,
            colorFilter = colorFilter,
            onSuccess = {
                onPicture(true)
                // What the file gave is the saved copy by now.
                val kept = if (source == Source.SYSTEM) Source.COPY else source
                model?.let { shown[entry.id] = Shown(entry.thumbnail, kept, it) }
                // Keep it now, from Coil's bytes, before the link expires.
                if (source == Source.LINK) {
                    scope.launch { HistoryThumbnails.keepFromImageCache(context, entry.id, entry.thumbnail) }
                }
            },
            onError = {
                onPicture(false)
                shown.remove(entry.id)
                scope.launch {
                    if (source == Source.COPY || source == Source.SYSTEM) {
                        HistoryThumbnails.discard(context, entry.id)
                    }
                    if (source == Source.SYSTEM) next(Source.NONE) else next(source)
                }
            },
            modifier = modifier
        )
    }
}

internal const val ZIP_LABEL = "ZIP"

/** A zip has no picture of its own, so it says what it is, sized to the row, card or tile it is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ZipArtwork(modifier: Modifier, alpha: Float) {
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        val side = (minOf(maxWidth, maxHeight) * 0.66f).coerceAtMost(92.dp)
        Box(
            modifier = Modifier
                .size(side)
                .alpha(alpha)
                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie7Sided.toShape()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                ZIP_LABEL,
                fontSize = with(LocalDensity.current) { (side * 0.26f).toSp() },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

/** "10 files" for a zip that is still there, once read; null for anything else. */
@Composable
internal fun zipCount(entry: HistoryEntry, present: Boolean): String? {
    if (!entry.isZip || !present || entry.fileUri.isBlank()) return null
    val context = LocalContext.current.applicationContext
    val count by produceState(GalleryZip.knownCount(entry.fileUri), entry.fileUri) {
        value = GalleryZip.count(context, entry.fileUri)
    }
    return count?.let { pluralStringResource(R.plurals.saved_files, it, it) }
}
