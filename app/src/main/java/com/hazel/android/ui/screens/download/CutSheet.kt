package com.hazel.android.ui.screens.download

import com.hazel.android.ui.components.ActionsRow
import com.hazel.android.ui.components.EqualWidthActions
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Edit
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.hazel.android.R
import com.hazel.android.download.CutMode
import com.hazel.android.download.OneOffOptions
import com.hazel.android.download.formatTimestamp
import com.hazel.android.download.parseTimestamp
import com.hazel.android.download.playback.PlaybackController
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.theme.glassScreen
import com.hazel.android.ui.components.player.PlayQualityDialog
import com.hazel.android.ui.components.player.PlayerSurface
import com.hazel.android.ui.components.player.playHeights
import com.hazel.android.ui.components.player.rememberPlaybackController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.RangeSliderState

/**
 * A full screen that keeps only part of the media: a range picked on a slider over its length, or typed
 * exactly, and one of three ways to cut it ([CutModePicker]).
 *
 * A preview plays the range on a loop above the slider. Moving the start plays from the new
 * start; moving the end plays the last moments before it, so each cut can be judged by eye.
 *
 * The whole length picked is no cut at all, so it clears rather than asking yt-dlp to cut
 * out everything.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutSheet(
    url: String,
    thumbnail: String?,
    durationSeconds: Int,
    current: OneOffOptions,
    mode: CutMode,
    onModeChange: (CutMode) -> Unit,
    canTrimAfterDownload: Boolean = true,
    export: CutExport? = null,
    onApply: (start: Double, end: Double) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialStart = if (current.hasSection) current.sectionStart else 0.0
    val controller = rememberPlaybackController(url, startAtMs = (initialStart * 1000).toLong())
    val duration = durationSeconds.toDouble().takeIf { it > 0 }
        ?: (controller.durationMs / 1000.0).takeIf { it > 0 }
        ?: 0.0

    var startText by remember { mutableStateOf(formatTimestamp(initialStart)) }
    var endText by remember {
        mutableStateOf(
            when {
                current.hasSection -> formatTimestamp(current.sectionEnd)
                durationSeconds > 0 -> formatTimestamp(durationSeconds.toDouble())
                else -> ""
            }
        )
    }

    // Media whose length was unknown until the player read it gets its end filled in then.
    LaunchedEffect(duration) {
        if (endText.isBlank() && duration > 0) endText = formatTimestamp(duration)
    }

    val start = parseTimestamp(startText)
    val end = parseTimestamp(endText)
    val valid = start != null && end != null && end > start && (duration <= 0 || end <= duration + 0.5)

    // Playback stays inside the range: reaching the end goes back to the start.
    SideEffect {
        val from = start
        val to = end
        controller.onProgress = { position ->
            if (from != null && to != null && to > from && position >= (to * 1000).toLong()) {
                controller.seekTo((from * 1000).toLong())
            }
        }
    }
    LaunchedEffect(controller) {
        snapshotFlow { parseTimestamp(startText) }.distinctUntilChanged().drop(1).collect { from ->
            if (from != null) controller.seekTo((from * 1000).toLong())
        }
    }
    LaunchedEffect(controller) {
        snapshotFlow { parseTimestamp(endText) }.distinctUntilChanged().drop(1).collect { to ->
            if (to != null) {
                val from = parseTimestamp(startText) ?: 0.0
                controller.seekTo((maxOf(from, to - END_PREVIEW_SECONDS) * 1000).toLong())
            }
        }
    }

    // Full screen rather than a sheet: a sheet as tall as the screen fought the slider's drags.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize().glassScreen(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SoftIconButton(onClick = onDismiss, modifier = Modifier.padding(start = 8.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = stringResource(R.string.settings_back),
                            // The glyph sits left in its box; nudged so it reads centred.
                            modifier = Modifier.size(20.dp).padding(start = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        stringResource(if (export != null) R.string.trimmer_title else R.string.options_cut_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 16.dp)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    CutPreview(controller = controller, thumbnail = thumbnail)
                    if (export != null) ExportDetails(export) else Spacer(modifier = Modifier.height(6.dp))
                    PreviewControls(
                        controller = controller,
                        onJumpStart = { start?.let { controller.seekTo((it * 1000).toLong()) } },
                        onJumpEnd = {
                            end?.let { controller.seekTo((maxOf(start ?: 0.0, it - END_PREVIEW_SECONDS) * 1000).toLong()) }
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (duration > 0) {
                        val from = (start ?: 0.0).coerceIn(0.0, duration).toFloat()
                        val to = (end ?: duration).coerceIn(0.0, duration).toFloat()
                        RangeWithPlayhead(
                            range = minOf(from, to)..maxOf(from, to),
                            duration = duration,
                            positionSeconds = controller.positionMs / 1000.0,
                            onRangeChange = { range ->
                                startText = formatTimestamp(range.start.toDouble())
                                endText = formatTimestamp(range.endInclusive.toDouble())
                            },
                            onSeek = { seconds -> controller.seekTo((seconds * 1000).toLong()) }
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                formatTimestamp(0.0),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                formatTimestamp(duration),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        Text(
                            stringResource(R.string.options_cut_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Half the width each while both labels fit; one above the other when not.
                    EqualWidthActions(spacing = 8.dp) {
                        FlatChip(
                            label = stringResource(R.string.options_cut_start_here),
                            onClick = { startText = formatTimestamp(controller.positionMs / 1000.0) }
                        )
                        FlatChip(
                            label = stringResource(R.string.options_cut_end_here),
                            onClick = { endText = formatTimestamp(controller.positionMs / 1000.0) }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EditableField(
                            label = stringResource(R.string.options_cut_start),
                            value = startText,
                            onValueChange = { startText = it },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        EditableField(
                            label = stringResource(R.string.options_cut_end),
                            value = endText,
                            onValueChange = { endText = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!valid && startText.isNotBlank() && endText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.options_cut_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    // The saved mode; while trim after download can't run here the download cuts quickly instead.
                    if (export == null) CutModePicker(
                        selected = if (mode == CutMode.AFTER && !canTrimAfterDownload) CutMode.QUICK else mode,
                        afterAvailable = canTrimAfterDownload,
                        onSelect = onModeChange
                    )
                }
                val exporting = export?.progress
                if (export != null && exporting != null) {
                    ExportProgress(exporting, export.onStop)
                } else
                // Clear at the start, Cancel and Apply at the end; they move under Clear, and Apply
                // under Cancel, only when they do not fit one line.
                ActionsRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    spacing = 8.dp,
                    start = if (export == null && current.hasSection) {
                        { TextButton(onClick = onClear) { Text(stringResource(R.string.options_cut_clear)) } }
                    } else null
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.download_cancel)) }
                    Surface(
                        onClick = {
                            if (start != null && end != null) {
                                val whole = export == null && duration > 0 && start <= 0.05 && end >= duration - 0.05
                                if (whole) onClear() else onApply(start, end)
                            }
                        },
                        enabled = valid,
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (valid) 1f else 0.38f),
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (export != null) Icons.Filled.SaveAlt else Icons.Filled.ContentCut,
                                contentDescription = null, modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(if (export != null) R.string.trimmer_export else R.string.options_cut_apply),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Export mode for a file already on the phone: [progress] is 0..1 while exporting, null before. */
class CutExport(
    val progress: Float?,
    val onStop: () -> Unit,
    val title: String,
    val subtitle: String,
    /** Null when the file's format keeps no details. */
    val onDetails: (() -> Unit)?
)

/** The file's title and artist under the picture; a tap opens its details to edit. */
/**
 * The range slider with a playhead: a line on the track where playback is, and a knob above
 * it to drag or tap, which plays from that point. It stays between the start and the end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeWithPlayhead(
    range: ClosedFloatingPointRange<Float>,
    duration: Double,
    positionSeconds: Double,
    onRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onSeek: (Double) -> Unit
) {
    var laneLeft by remember { mutableFloatStateOf(0f) }
    var trackLeft by remember { mutableFloatStateOf(0f) }
    var trackWidth by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf<Double?>(null) }
    val shown = (dragging ?: positionSeconds).coerceIn(range.start.toDouble(), range.endInclusive.toDouble())
    val fraction = if (duration > 0) (shown / duration).toFloat().coerceIn(0f, 1f) else 0f
    val line = MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current

    fun secondsAt(x: Float): Double {
        if (trackWidth <= 0f) return range.start.toDouble()
        val at = ((x - (trackLeft - laneLeft)) / trackWidth).coerceIn(0f, 1f) * duration
        return at.coerceIn(range.start.toDouble(), range.endInclusive.toDouble())
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PLAYHEAD_LANE)
            .onGloballyPositioned { laneLeft = it.boundsInRoot().left }
            .pointerInput(range, duration) {
                detectTapGestures { onSeek(secondsAt(it.x)) }
            }
            .pointerInput(range, duration) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = secondsAt(it.x) },
                    onDragEnd = { dragging?.let(onSeek); dragging = null },
                    onDragCancel = { dragging = null }
                ) { change, _ ->
                    change.consume()
                    dragging = secondsAt(change.position.x).also(onSeek)
                }
            }
    ) {
        val knobX = with(density) { (trackLeft - laneLeft + fraction * trackWidth).toDp() } - PLAYHEAD_KNOB / 2
        Box(
            modifier = Modifier
                .padding(start = knobX.coerceAtLeast(0.dp))
                .align(Alignment.BottomStart)
                .size(width = PLAYHEAD_KNOB, height = PLAYHEAD_KNOB + 4.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(line)
        )
    }
    val sliderState = remember(duration) {
        RangeSliderState(range.start, range.endInclusive, 0, 0f..duration.toFloat())
    }
    SideEffect {
        if (sliderState.startValue != range.start) sliderState.startValue = range.start
        if (sliderState.endValue != range.endInclusive) sliderState.endValue = range.endInclusive
    }
    RangeSlider(
        state = sliderState,
        onValueChange = onRangeChange,
        track = { state: RangeSliderState ->
            SliderDefaults.Track(
                rangeSliderState = state,
                modifier = Modifier
                    .onGloballyPositioned {
                        val bounds = it.boundsInRoot()
                        trackLeft = bounds.left
                        trackWidth = bounds.width
                    }
                    .drawWithContent {
                        drawContent()
                        val x = fraction * size.width
                        drawLine(line, Offset(x, -size.height), Offset(x, size.height * 2), strokeWidth = 2.dp.toPx())
                    }
            )
        }
    )
}

private val PLAYHEAD_LANE = 18.dp
private val PLAYHEAD_KNOB = 12.dp

@Composable
private fun ExportDetails(export: CutExport) {
    val label = stringResource(R.string.trimmer_details)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = export.onDetails != null, onClickLabel = label) { export.onDetails?.invoke() }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                export.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (export.subtitle.isNotBlank()) {
                Text(
                    export.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (export.onDetails != null) Icon(
            Icons.Filled.Edit, contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 12.dp).size(20.dp)
        )
    }
}

/** The export's real percentage, with Stop. */
@Composable
private fun ExportProgress(progress: Float, onStop: () -> Unit) {
    val animated by animateFloatAsState(targetValue = progress, label = "exportProgress")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.trimmer_exporting, (progress * 100).toInt().coerceIn(0, 100)),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(modifier = Modifier.width(12.dp))
        TextButton(onClick = onStop) { Text(stringResource(R.string.trimmer_stop)) }
    }
}

/** The picture, with the artwork standing in until it arrives. A tap pauses or plays. */
@Composable
private fun CutPreview(controller: PlaybackController, thumbnail: String?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = controller::toggle
            ),
        contentAlignment = Alignment.Center
    ) {
        val ready = controller.phase == PlaybackController.Phase.READY
        if (thumbnail != null && (!ready || !controller.hasVideo)) {
            AsyncImage(
                model = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (controller.hasVideo) {
            PlayerSurface(player = controller.player, modifier = Modifier.fillMaxSize())
        }
        if (controller.hasVideo && playHeights(controller).size > 1) {
            PreviewQuality(controller, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        when {
            controller.phase == PlaybackController.Phase.FAILED -> Text(
                stringResource(R.string.player_failed),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
            !ready || controller.isBuffering -> CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

/** The preview's quality, over the picture's corner; it changes what plays here, not the download. */
@Composable
private fun PreviewQuality(controller: PlaybackController, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.options_cut_preview_quality)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClickLabel = label) { open = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.HighQuality, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
        if (controller.videoHeight > 0) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                stringResource(R.string.player_quality_value, controller.videoHeight),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
    if (open) PlayQualityDialog(controller = controller, title = label, onDismiss = { open = false })
}

/** Jump to the start, play or pause, jump to the end, the time now, and sound on or off. */
@Composable
private fun PreviewControls(
    controller: PlaybackController,
    onJumpStart: () -> Unit,
    onJumpEnd: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onJumpStart) {
            Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.options_cut_jump_start))
        }
        IconButton(onClick = controller::toggle) {
            Icon(
                if (controller.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (controller.isPlaying) R.string.player_pause else R.string.player_play
                )
            )
        }
        IconButton(onClick = onJumpEnd) {
            Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.options_cut_jump_end))
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            formatTimestamp(controller.positionMs / 1000.0).substringBefore('.'),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        IconButton(onClick = { controller.mute(!controller.isMuted) }) {
            Icon(
                if (controller.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = stringResource(
                    if (controller.isMuted) R.string.player_unmute else R.string.player_mute
                )
            )
        }
    }
}

/** How much of the range's end is played when the end moves. */
private const val END_PREVIEW_SECONDS = 1.5
