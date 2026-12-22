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

package com.hazel.android.ui.screens.studio

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.hazel.android.studio.StudioNotifications
import com.hazel.android.ui.components.ShapeIconButton
import com.hazel.android.ui.components.player.OfflinePlayback
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.update.UpdateWavyProgress
import com.hazel.android.ui.screens.history.DownloadPropertiesSheet
import com.hazel.android.util.MediaOpener
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The screen while the export runs: the clip being worked on, how far it is and what is left. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StudioExporting(state: StudioExport.State.Running) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler { leaving = true }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.studio_stop_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.studio_stop_body)) },
        confirmButton = { Button(onClick = { leaving = false }) { Text(stringResource(R.string.studio_stop_stay)) } },
        // Studio shows the edit again once it has stopped.
        dismissButton = {
            TextButton(onClick = {
                leaving = false
                StudioExport.stop()
            }) { Text(stringResource(R.string.trimmer_stop)) }
        }
    )
    Page(
        title = stringResource(R.string.studio_exporting),
        onBack = { leaving = true },
        label = stringResource(R.string.trimmer_stop), icon = Icons.Filled.Close,
        onAction = StudioExport::stop, tonal = true
    ) {
        Picture(Color(0xFF241B2B)) {
            if (state.cover != null) {
                AsyncImage(state.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)))
            }
            Text(
                stringResource(R.string.studio_percent, state.percent),
                style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(Modifier.height(26.dp))
        Name(state.title)
        Spacer(Modifier.height(26.dp))
        UpdateWavyProgress(state.fraction, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            Stat(
                stringResource(R.string.studio_clip_of, state.clip, state.clips), stringResource(R.string.studio_clip),
                RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 5.dp, bottomEnd = 5.dp), Modifier.weight(1f)
            )
            Stat(
                state.secondsLeft?.let { formatTimestamp(it.toDouble()) } ?: stringResource(R.string.studio_time_unknown),
                stringResource(R.string.studio_time_left),
                RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 20.dp, bottomEnd = 20.dp), Modifier.weight(1f)
            )
        }
    }
}

/** The finished file and what can be done with it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StudioSaved(entry: HistoryEntry, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var properties by rememberSaveable { mutableStateOf(false) }
    Page(
        title = stringResource(R.string.trimmer_saved_title),
        onBack = onDone,
        label = stringResource(R.string.batch_menu_done), icon = Icons.Filled.Check, onAction = onDone
    ) {
        Tick()
        Spacer(Modifier.height(26.dp))
        Name(entry.title)
        Spacer(Modifier.height(3.dp))
        Faint(StudioNotifications.savedLine(context, entry.savedPath, entry.sizeBytes))
        Spacer(Modifier.height(34.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Action(Icons.Filled.PlayArrow, stringResource(R.string.player_play), Modifier.weight(1f), main = true) {
                OfflinePlayback.play(context, entry)
            }
            Action(Icons.Filled.Share, stringResource(R.string.properties_share), Modifier.weight(1f)) {
                MediaOpener.share(context, entry.fileUri, entry.isVideo)
            }
            Action(Icons.Filled.FolderOpen, stringResource(R.string.properties_show_file), Modifier.weight(1f)) {
                MediaOpener.showFile(context, entry.fileUri, entry.isVideo)
            }
            Action(Icons.Filled.Info, stringResource(R.string.history_card_properties), Modifier.weight(1f)) { properties = true }
        }
    }
    if (properties) DownloadPropertiesSheet(
        entry = entry,
        present = true,
        onDismiss = { properties = false },
        onRemove = {
            properties = false
            scope.launch { DownloadHistoryRepository.remove(context, entry.id) }
        },
        onDelete = null
    )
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
private fun Action(icon: ImageVector, label: String, modifier: Modifier, main: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        ShapeIconButton(onClick = onClick, filled = main, size = 60.dp, shape = MaterialShapes.Cookie7Sided.toShape()) {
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
