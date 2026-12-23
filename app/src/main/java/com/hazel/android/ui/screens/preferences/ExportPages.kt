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

package com.hazel.android.ui.screens.preferences

import android.text.format.Formatter
import androidx.compose.foundation.shape.CircleShape
import com.hazel.android.ui.components.AlertDialog
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.vectorResource
import com.hazel.android.ui.screens.studio.StudioHeader
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hazel.android.R
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.download.formatTimestamp
import com.hazel.android.studio.StudioExport
import com.hazel.android.ui.components.ShapeIconButton
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.update.UpdateWavyProgress
import com.hazel.android.ui.screens.history.DownloadPropertiesSheet
import com.hazel.android.util.MediaOpener
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether [running] has gone on for long enough to be shown: work over at once goes straight to its result. */
@Composable
internal fun rememberWorthShowing(running: Boolean): Boolean {
    var long by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (running) delay(SHOW_AFTER_MS)
        long = running
    }
    return running && long
}

/** The time left of work that began as this was first shown, as the page says it. */
@Composable
internal fun timeLeft(fraction: Float): String {
    val began = rememberSaveable { SystemClock.elapsedRealtime() }
    return timeLeftText(remember(fraction) { StudioExport.secondsLeft(SystemClock.elapsedRealtime() - began, fraction) })
}

@Composable
internal fun timeLeftText(seconds: Int?): String = seconds?.let { formatTimestamp(it.toDouble()) } ?: stringResource(R.string.studio_time_unknown)

/** The screen while a file is made: what it is, what is being [doing] and how far it is. [stat] is a value and its name, beside the [left] time. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExportingPage(name: String, cover: String?, fraction: Float, @StringRes doing: Int, stat: Pair<String, String>, left: String, onStop: () -> Unit) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler { leaving = true }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.studio_stop_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.studio_stop_body)) },
        confirmButton = { Button(onClick = { leaving = false }) { Text(stringResource(R.string.studio_stop_stay)) } },
        // The editor or list is shown again once it has stopped.
        dismissButton = {
            TextButton(onClick = {
                leaving = false
                onStop()
            }) { Text(stringResource(R.string.trimmer_stop)) }
        }
    )
    Page(
        title = stringResource(R.string.studio_exporting),
        onBack = { leaving = true },
        label = stringResource(R.string.trimmer_stop), icon = Icons.Filled.Close,
        onAction = onStop, tonal = true
    ) {
        val moves = rememberAnimationsOn()
        val turn = endless(moves, 360f, TURN_MS)
        Box(contentAlignment = Alignment.Center) {
            Picture(Color(0xFF241B2B), Modifier.graphicsLayer { rotationZ = turn.value }) {
                // Turned back, so that only the edge turns; a little larger, so that it still fills it.
                if (cover != null) Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        rotationZ = -turn.value
                        scaleX = 1.06f
                        scaleY = 1.06f
                    }
                ) {
                    AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)))
                }
            }
            Text(
                stringResource(R.string.studio_percent, (fraction * 100).toInt().coerceIn(0, 99)),
                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(Modifier.height(26.dp))
        Name(name)
        Spacer(Modifier.height(16.dp))
        Doing(doing, moves)
        Spacer(Modifier.height(28.dp))
        UpdateWavyProgress(fraction, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            Stat(stat.first, stat.second, RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 5.dp, bottomEnd = 5.dp), Modifier.weight(1f))
            Stat(left, stringResource(R.string.studio_time_left), RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 20.dp, bottomEnd = 20.dp), Modifier.weight(1f))
        }
    }
}

/** The finished file and what can be done with it. [note] is what did not go as asked. */
@Composable
internal fun SavedPage(entry: HistoryEntry, note: String? = null, onDone: () -> Unit) = SavedPage(
    entry.title, listOf(entry), onDone
) {
    if (note != null) {
        Spacer(Modifier.height(22.dp))
        Faint(note)
    }
}

/** What was saved: one of the [files] can be opened, several are shared together. Their size is under the [name], [more] goes under the buttons. */
@Composable
internal fun SavedPage(name: String, files: List<HistoryEntry>, onDone: () -> Unit, more: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var properties by rememberSaveable { mutableStateOf(false) }
    val one = files.singleOrNull()
    val there = files.any { it.fileUri.isNotBlank() }
    BackHandler(onBack = onDone)
    Page(
        title = stringResource(R.string.trimmer_saved_title),
        onBack = onDone,
        label = stringResource(R.string.batch_menu_done), icon = Icons.Filled.Check, onAction = onDone
    ) {
        Tick()
        Spacer(Modifier.height(26.dp))
        Name(name)
        val size = files.sumOf { it.sizeBytes }
        if (size > 0) {
            Spacer(Modifier.height(14.dp))
            Text(
                Formatter.formatShortFileSize(context, size),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.chip()
            )
        }
        if (files.isNotEmpty()) Spacer(Modifier.height(34.dp))
        if (files.isNotEmpty()) Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            val place = if (one != null) Modifier.weight(1f) else Modifier.width(96.dp)
            if (one?.isImage == true) Action(ImageVector.vectorResource(R.drawable.ic_open_app), stringResource(R.string.media_open_chooser), place, main = true, enabled = there) {
                MediaOpener.openWith(context, one.fileUri, one.mimeType)
            } else if (one != null) Action(Icons.Filled.PlayArrow, stringResource(R.string.player_play), place, main = true, enabled = there) {
                OfflinePlayback.play(context, one)
            }
            Action(Icons.Filled.Share, stringResource(R.string.properties_share), place, enabled = there) {
                if (one != null) MediaOpener.share(context, one.fileUri, one.mimeType)
                else MediaOpener.shareAll(context, files.map { it.fileUri }, files.map { it.mimeType })
            }
            Action(Icons.Filled.FolderOpen, stringResource(R.string.properties_show_file), place) {
                files.last().let { MediaOpener.showFile(context, it.fileUri, it.isVideo, it.isImage) }
            }
            if (one != null) Action(Icons.Filled.Info, stringResource(R.string.history_card_properties), place) { properties = true }
        }
        more()
    }
    if (properties && one != null) DownloadPropertiesSheet(
        entry = one,
        present = there,
        onDismiss = { properties = false },
        onRemove = {
            properties = false
            scope.launch { DownloadHistoryRepository.remove(context, one.id) }
        },
        onDelete = null
    )
}

/** From 0 to [end] again and again, or always 0 where nothing [moves]. Only read while drawing. */
@Composable
private fun endless(moves: Boolean, end: Float, ms: Int): State<Float> =
    if (moves) rememberInfiniteTransition("working").animateFloat(0f, end, infiniteRepeatable(tween(ms, easing = LinearEasing)), "at") else remember { mutableFloatStateOf(0f) }

/** The ground of a short label. */
@Composable
private fun Modifier.chip() = clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 8.dp)

/** What is being done, with a light that passes over the words. */
@Composable
private fun Doing(@StringRes step: Int, moves: Boolean) {
    val pass = endless(moves, 1f, PASS_MS)
    val ink = MaterialTheme.colorScheme.onSurface
    AnimatedContent(
        targetState = step,
        transitionSpec = {
            if (moves) fadeIn(tween(220, delayMillis = 90)) + slideInVertically(tween(220, delayMillis = 90)) { it / 4 } togetherWith fadeOut(tween(120))
            else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        },
        contentAlignment = Alignment.Center,
        label = "step",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.chip()
    ) { now ->
        Text(
            stringResource(now),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = ink.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = if (!moves) Modifier else Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val wide = 90.dp.toPx()
                    val light = Brush.horizontalGradient(listOf(Color.Transparent, ink, Color.Transparent), 0f, wide)
                    onDrawWithContent {
                        drawContent()
                        // Past both ends, which leaves a pause between two passes.
                        translate(left = -wide + pass.value * (size.width + wide * 2.5f)) {
                            drawRect(light, size = Size(wide, size.height), blendMode = BlendMode.SrcAtop)
                        }
                    }
                }
        )
    }
}

@Composable
private fun Page(
    title: String, onBack: () -> Unit, label: String, icon: ImageVector, onAction: () -> Unit,
    tonal: Boolean = false, content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        StudioHeader(title, onBack, label, icon, onAction, tonal = tonal)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 480.dp)) { content() }
        }
    }
}

/** Springs in and draws its tick, once. */
@Composable
private fun Tick() {
    val moves = rememberAnimationsOn()
    var seen by rememberSaveable { mutableStateOf(!moves) }
    val pop = remember { Animatable(if (seen) 1f else 0f) }
    val drawn = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        launch { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f)) }
        delay(220)
        drawn.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        seen = true
    }
    val ink = MaterialTheme.colorScheme.onPrimary
    Picture(MaterialTheme.colorScheme.primary, Modifier.graphicsLayer {
        scaleX = pop.value
        scaleY = pop.value
        rotationZ = (pop.value - 1) * 80f
        alpha = (pop.value * 3).coerceIn(0f, 1f)
    }) {
        Canvas(Modifier.size(92.dp)) {
            if (drawn.value <= 0f) return@Canvas
            val from = Offset(size.width * 0.18f, size.height * 0.52f)
            val low = Offset(size.width * 0.40f, size.height * 0.73f)
            val to = Offset(size.width * 0.83f, size.height * 0.29f)
            val short = (low - from).getDistance()
            val far = drawn.value * (short + (to - low).getDistance())
            val line = Path().apply {
                moveTo(from.x, from.y)
                val bend = lerp(from, low, (far / short).coerceAtMost(1f))
                lineTo(bend.x, bend.y)
                if (far > short) lerp(low, to, (far - short) / (to - low).getDistance()).let { lineTo(it.x, it.y) }
            }
            drawPath(line, ink, style = Stroke(size.width * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Picture(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(236.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(color)
    ) { content() }
}

private const val SHOW_AFTER_MS = 600L
private const val TURN_MS = 24_000
private const val PASS_MS = 2_600

@Composable
private fun Name(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun Faint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun Stat(value: String, label: String, shape: RoundedCornerShape, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodySmall.fontSize),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        ShapeIconButton(onClick = onClick, filled = main, enabled = enabled, size = 60.dp, shape = MaterialShapes.Cookie7Sided.toShape()) {
            Icon(icon, contentDescription = label)
        }
        Spacer(Modifier.height(7.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            // The button already says it.
            modifier = Modifier.padding(horizontal = 2.dp).clearAndSetSemantics { }
        )
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
