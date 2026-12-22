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

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hazel.android.R
import com.hazel.android.studio.PreviewState
import com.hazel.android.studio.StudioClip
import com.hazel.android.studio.StudioCrop
import com.hazel.android.studio.StudioFrame
import com.hazel.android.studio.StudioPanel
import com.hazel.android.studio.StudioPictures
import com.hazel.android.studio.StudioPlace
import com.hazel.android.studio.StudioSpot
import com.hazel.android.studio.StudioState
import com.hazel.android.studio.StudioThumb
import com.hazel.android.studio.StudioVideoCommands
import com.hazel.android.studio.StudioViewModel
import com.hazel.android.ui.components.Haptics
import com.hazel.android.ui.components.heldScale
import com.hazel.android.ui.components.rememberHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt

/** What a finger is doing on the preview, kept out of the project until it lets go. */
@Stable
private class Touch {
    var clip by mutableStateOf<Long?>(null)
    var place by mutableStateOf<StudioPlace?>(null)
    var crop by mutableStateOf<StudioCrop?>(null)
    var centredX by mutableStateOf(false)
    var centredY by mutableStateOf(false)
    /** The round handle under the finger: the frame's one, or a corner of the crop; -1 for none. */
    var grip by mutableIntStateOf(-1)

    fun placeOf(c: StudioClip): StudioPlace = place?.takeIf { clip == c.id } ?: c.place

    fun clear() {
        clip = null
        place = null
        crop = null
        centredX = false
        centredY = false
    }
}

/** Where the video sits on the stage, in its pixels. */
private data class Sheet(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * The video at the line, laid out by the same maths as the export. The clip can be moved, pinched
 * and turned on it, and while the crop panel is open its whole picture is shown with the crop on top.
 */
@Composable
internal fun StudioStage(vm: StudioViewModel, state: StudioState, timeline: TimelineState, played: PreviewState, modifier: Modifier) {
    val haptics = rememberHaptics()
    val touch = remember { Touch() }
    val texture = remember { VideoTexture(vm) }
    val made by vm.thumbs.made.collectAsState()

    val row by rememberUpdatedState(state.shown.main)
    val index by remember(timeline) { derivedStateOf { row.clipAt(timeline.lineUs) } }
    val clip = row.clips.getOrNull(index) ?: return
    val isVideo = { c: StudioClip -> state.sourceOf(c).let { it.picture != null && !it.still } }

    // Until a video's own picture is there, what was shown before stays as it was.
    val last = remember { arrayOf<Long?>(null) }
    val ready = !isVideo(clip) || played.rendered == clip.source
    val seen = if (ready) clip else state.shown.clip(last[0]) ?: clip
    if (ready) last[0] = clip.id

    val stills = listOfNotNull(seen, clip, row.clips.getOrNull(index + 1)).filterNot(isVideo).map { it.source }.distinct()
    LaunchedEffect(stills) { vm.thumbs.show(stills) }
    LaunchedEffect(seen.place, state.draft == null) { touch.clear() }

    val cropping = state.panel == StudioPanel.CROP
    val picture = state.pictureOf(seen)
    val still = remember(seen.source, made) { if (isVideo(seen)) null else vm.thumbs.large(seen.source) ?: vm.thumbs.small(StudioThumb(seen.source, 0)) }
    val label = stringResource(R.string.studio_preview)
    val handle = rememberVectorPainter(Icons.Filled.OpenInFull)
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.clip(RoundedCornerShape(22.dp)).background(Color.Black).semantics { contentDescription = label }
    ) {
        val onSide = seen.place.quarters % 2 != 0
        val aspect = if (cropping) (if (onSide) 1 / picture.aspect else picture.aspect) else state.aspect()
        val around = if (cropping) with(density) { CROP_ROOM.toPx() } else 0f
        val roomW = (constraints.maxWidth - 2 * around).coerceAtLeast(1f)
        val roomH = (constraints.maxHeight - 2 * around).coerceAtLeast(1f)
        val width = min(roomW, roomH * aspect)
        val height = width / aspect
        val sheet = Sheet((constraints.maxWidth - width) / 2, (constraints.maxHeight - height) / 2, width, height)
        val whole = StudioPlace(quarters = seen.place.quarters, mirrored = seen.place.mirrored)
        val resting = if (cropping) whole else seen.place.copy(x = 0f, y = 0f, zoom = 1f, turn = 0f)

        // Laid out in as many pixels as the file has and then enlarged, so it shows what the file will.
        val sharp = min(1f, (state.canvas()?.let { min(it.width, it.height) } ?: 0).coerceAtLeast(1) / min(width, height))
        val w = width * sharp
        val h = height * sharp
        val spot = StudioFrame.spot(resting, picture.aspect, w, h)
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints.fixed(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    this.clip = true
                    scaleX = width / size.width
                    scaleY = height / size.height
                    if (sharp < 1f) compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            if (state.shown.blurred && !cropping) Blurred(texture, still, picture.aspect)
            Box(
                Modifier
                    .layout { measurable, limits ->
                        val placeable = measurable.measure(Constraints.fixed(spot.width.roundToInt().coerceAtLeast(1), spot.height.roundToInt().coerceAtLeast(1)))
                        layout(limits.maxWidth, limits.maxHeight) {
                            placeable.place((limits.maxWidth - placeable.width) / 2, (limits.maxHeight - placeable.height) / 2)
                        }
                    }
                    .graphicsLayer {
                        this.clip = true
                        rotationZ = 90f * seen.place.quarters
                        if (!cropping) {
                            val at = touch.placeOf(seen)
                            translationX = at.x * w
                            translationY = at.y * h
                            scaleX = at.zoom
                            scaleY = at.zoom
                            rotationZ += at.turn
                        }
                    }
            ) {
                Box(
                    Modifier
                        .layout { measurable, limits ->
                            val wide = limits.maxWidth / spot.crop.width
                            val tall = limits.maxHeight / spot.crop.height
                            val placeable = measurable.measure(Constraints.fixed(wide.roundToInt().coerceAtLeast(1), tall.roundToInt().coerceAtLeast(1)))
                            layout(limits.maxWidth, limits.maxHeight) {
                                placeable.place(-(spot.crop.left * wide).roundToInt(), -(spot.crop.top * tall).roundToInt())
                            }
                        }
                        .graphicsLayer { scaleX = if (seen.place.mirrored) -1f else 1f }
                ) {
                    AndroidView(
                        factory = { context -> TextureView(context).also(texture::attach) },
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (isVideo(seen)) 1f else 0f }
                    )
                    if (still != null) Image(
                        remember(still) { still.asImageBitmap() }, contentDescription = null,
                        contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val seenWhole = StudioFrame.spot(resting, picture.aspect, width, height)
        val held = heldScale(touch.grip >= 0, 1.18f)
        val now by rememberUpdatedState(Now(state, seen, sheet, seenWhole, picture.aspect, cropping, played.playing))
        val reach = with(density) { REACH.toPx() }
        val margin = with(density) { MARGIN.toPx() }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val at = now
                    val view = Size(size.width.toFloat(), size.height.toFloat())
                    val on = if (at.cropping) StageCrop(at, touch, haptics, vm, reach) else StageMove(at, touch, haptics, vm, reach, margin, view)
                    on.begin(down.position)
                    try {
                        with(on) { follow(down.position) }
                    } finally {
                        touch.grip = -1
                    }
                }
            }
        ) {
            if (cropping) drawCrop(sheet, seenWhole, touch.crop ?: seen.place.crop, touch.grip, held.value)
            else if (!played.playing && state.selected == seen.id) {
                val at = StudioFrame.spot(touch.placeOf(seen), picture.aspect, sheet.width, sheet.height)
                drawFrame(sheet, at, seen.place.quarters, handle, held.value, margin, touch, accent)
            }
        }
    }
}

/** What a touch works on, as it was when the finger came down. */
private class Now(
    val state: StudioState, val clip: StudioClip, val sheet: Sheet, val whole: StudioSpot,
    val aspect: Float, val cropping: Boolean, val playing: Boolean
)

private abstract class StageTouch(protected val now: Now, protected val touch: Touch, protected val haptics: Haptics, protected val vm: StudioViewModel) {
    private var moved = false

    protected abstract val takesOneFinger: Boolean

    abstract fun begin(at: Offset)

    /** The fingers are at [at]; what is done until now is where it goes on from. */
    abstract fun rest(at: List<Offset>)
    abstract fun move(at: List<Offset>)
    abstract fun tap()
    abstract fun done()

    suspend fun AwaitPointerEventScope.follow(start: Offset) {
        val slop = viewConfiguration.touchSlop
        var fingers = 1
        var far = false
        rest(listOf(start))
        var cut = false
        try {
            while (true) {
                val changes = awaitPointerEvent().changes
                val at = changes.filter { it.pressed }.map { it.position }
                if (at.isEmpty()) {
                    // Taken away by the system, a touch ends as one that is used up already.
                    cut = changes.all { it.isConsumed }
                    break
                }
                if (at.size != fingers) {
                    fingers = at.size
                    rest(at)
                    far = far || fingers > 1
                    continue
                }
                if (!far && (at[0] - start).getDistance() > slop) far = true
                if (!far || fingers == 1 && !takesOneFinger) continue
                if (!moved) {
                    moved = true
                    vm.preview.pause()
                    rest(at)
                }
                move(at)
                changes.forEach { it.consume() }
            }
        } catch (e: CancellationException) {
            touch.clear()
            throw e
        }
        if (cut) touch.clear() else if (moved) done() else if (!far) tap()
    }
}

private class StageMove(
    now: Now, touch: Touch, haptics: Haptics, vm: StudioViewModel, private val reach: Float, private val margin: Float, private val view: Size
) : StageTouch(now, touch, haptics, vm) {
    private val sheet = now.sheet
    private var place = now.clip.place
    private var from = place
    private var fingers = listOf<Offset>()
    private var grip = false
    private var inside = false

    override val takesOneFinger get() = inside

    private val spot get() = StudioFrame.spot(place, now.aspect, sheet.width, sheet.height)

    override fun begin(at: Offset) {
        val s = spot
        grip = now.state.selected == now.clip.id && !now.playing && (at - handleOf(sheet, s, place.quarters, view, margin)).getDistance() <= reach
        if (grip) touch.grip = 0
        inside = grip || s.holds(at.x - sheet.left, at.y - sheet.top)
    }

    override fun rest(at: List<Offset>) {
        from = place
        fingers = at
    }

    override fun move(at: List<Offset>) {
        if (touch.clip != now.clip.id) {
            touch.clip = now.clip.id
            if (now.state.selected != now.clip.id) vm.select(now.clip.id)
        }
        val middle = Offset(sheet.left + sheet.width * (0.5f + from.x), sheet.top + sheet.height * (0.5f + from.y))
        if (grip) turn(middle, fingers[0], middle, at[0])
        else if (at.size > 1) turn(fingers[0], fingers[1], at[0], at[1])
        else {
            val x = from.x + (at[0].x - fingers[0].x) / sheet.width
            val y = from.y + (at[0].y - fingers[0].y) / sheet.height
            val centredX = abs(x) < NEAR_MIDDLE
            val centredY = abs(y) < NEAR_MIDDLE
            if (centredX && !touch.centredX || centredY && !touch.centredY) haptics.threshold()
            touch.centredX = centredX
            touch.centredY = centredY
            place = from.copy(x = if (centredX) 0f else x.coerceIn(-FARTHEST, FARTHEST), y = if (centredY) 0f else y.coerceIn(-FARTHEST, FARTHEST))
        }
        touch.place = place
    }

    /** The line from [a] to [b] became the one from [c] to [d]. */
    private fun turn(a: Offset, b: Offset, c: Offset, d: Offset) {
        val was = b - a
        val now = d - c
        val zoom = from.zoom * now.getDistance() / was.getDistance().coerceAtLeast(8f)
        val by = Math.toDegrees((atan2(now.y, now.x) - atan2(was.y, was.x)).toDouble()).toFloat()
        val turn = (from.turn + by + 180f).mod(360f) - 180f
        val straight = abs(turn) < NEAR_STRAIGHT
        if (straight && place.turn != 0f) haptics.threshold()
        place = place.copy(zoom = zoom.coerceIn(StudioPlace.LEAST_ZOOM, StudioPlace.MOST_ZOOM), turn = if (straight) 0f else turn)
    }

    override fun tap() = vm.select(if (inside) now.clip.id else null)

    override fun done() {
        touch.centredX = false
        touch.centredY = false
        if (place == now.clip.place) touch.clear() else vm.place(now.clip.id, place)
    }
}

private class StageCrop(now: Now, touch: Touch, haptics: Haptics, vm: StudioViewModel, private val reach: Float) : StageTouch(now, touch, haptics, vm) {
    private val sheet = now.sheet
    private var crop = now.clip.place.crop
    private var from = crop
    private var finger = Offset.Zero
    private var corner = -1
    private val shape = now.state.lock.let { if (it <= 0f) 0f else (if (now.clip.place.quarters % 2 == 0) it else 1 / it) / now.aspect }

    override val takesOneFinger get() = true

    override fun begin(at: Offset) {
        val near = cornersOf(sheet, now.whole, crop).map { (it - at).getDistance() }
        corner = near.indices.minBy { near[it] }.takeIf { near[it] <= reach } ?: -1
        touch.grip = corner
    }

    override fun rest(at: List<Offset>) {
        from = crop
        finger = at[0]
    }

    override fun move(at: List<Offset>) {
        val (u, v) = now.whole.shares(at[0].x - sheet.left, at[0].y - sheet.top)
        val (u0, v0) = now.whole.shares(finger.x - sheet.left, finger.y - sheet.top)
        crop = from.dragged(corner, u - u0, v - v0, shape)
        touch.crop = crop
    }

    override fun tap() = Unit

    override fun done() {
        if (crop == now.clip.place.crop) touch.clear()
        else vm.draft { it.place(now.clip.id, now.clip.place.copy(crop = crop)) }
    }
}

private fun Sheet.on(spot: StudioSpot, u: Float, v: Float): Offset = spot.on(u, v).let { (x, y) -> Offset(left + x, top + y) }

/** Top left, top right, bottom left and bottom right of the crop, as the picture itself has them. */
private fun cornersOf(sheet: Sheet, whole: StudioSpot, crop: StudioCrop): List<Offset> = listOf(
    sheet.on(whole, crop.left, crop.top), sheet.on(whole, 1 - crop.right, crop.top),
    sheet.on(whole, crop.left, 1 - crop.bottom), sheet.on(whole, 1 - crop.right, 1 - crop.bottom)
)

/** The round handle sits on the lower right corner, however often the clip was rotated, or as near to it as the stage goes. */
private fun handleOf(sheet: Sheet, spot: StudioSpot, quarters: Int, view: Size, margin: Float): Offset = sheet.on(spot, if (quarters < 2) 1f else 0f, if (quarters % 3 == 0) 1f else 0f).let {
    Offset(it.x.coerceIn(margin, (view.width - margin).coerceAtLeast(margin)), it.y.coerceIn(margin, (view.height - margin).coerceAtLeast(margin)))
}

private fun outline(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    lineTo(d.x, d.y)
    close()
}

private fun DrawScope.drawFrame(sheet: Sheet, spot: StudioSpot, quarters: Int, handle: Painter, size: Float, margin: Float, touch: Touch, accent: Color) {
    val line = 1.5.dp.toPx()
    val middle = Offset(sheet.left + sheet.width / 2, sheet.top + sheet.height / 2)
    if (touch.centredX) drawLine(accent, Offset(middle.x, sheet.top), Offset(middle.x, sheet.top + sheet.height), line)
    if (touch.centredY) drawLine(accent, Offset(sheet.left, middle.y), Offset(sheet.left + sheet.width, middle.y), line)
    val box = outline(sheet.on(spot, 0f, 0f), sheet.on(spot, 1f, 0f), sheet.on(spot, 1f, 1f), sheet.on(spot, 0f, 1f))
    drawPath(box, SHADE, style = Stroke(4.dp.toPx()))
    drawPath(box, Color.White, style = Stroke(2.dp.toPx()))
    val at = handleOf(sheet, spot, quarters, this.size, margin)
    drawKnob(14.dp.toPx() * size, at)
    val icon = 16.dp.toPx() * size
    // Turned to point out of the corner it sits on.
    withTransform({
        rotate(90f, at)
        translate(at.x - icon / 2, at.y - icon / 2)
    }) { with(handle) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(Color.Black)) } }
}

/** White in every theme, as it lies on the video; the shade keeps it in sight on a white one. */
private fun DrawScope.drawKnob(radius: Float, at: Offset) {
    drawCircle(SHADE, radius + 1.5.dp.toPx(), at)
    drawCircle(Color.White, radius, at)
}

private val SHADE = Color.Black.copy(alpha = 0.45f)

private fun DrawScope.drawCrop(sheet: Sheet, whole: StudioSpot, crop: StudioCrop, grip: Int, size: Float) {
    val (a, b, c, d) = cornersOf(sheet, whole, crop)
    val box = outline(a, b, d, c)
    clipPath(box, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.62f)) }
    val thin = 1.dp.toPx()
    for (i in 1..2) {
        val share = i / 3f
        val faint = Color.White.copy(alpha = 0.4f)
        drawLine(faint, a + (b - a) * share, c + (d - c) * share, thin)
        drawLine(faint, a + (c - a) * share, b + (d - b) * share, thin)
    }
    listOf(a, b, c, d).forEachIndexed { i, corner -> drawKnob(10.dp.toPx() * if (i == grip) size else 1f, corner) }
}

/** The empty space filled with the clip itself, made the way the export makes it. */
@Composable
private fun Blurred(texture: VideoTexture, still: Bitmap?, aspect: Float) {
    var ground by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(texture, still, aspect) {
        if (still != null) {
            ground = withContext(Dispatchers.Default) { StudioPictures.blurred(still, aspect).asImageBitmap() }
            return@LaunchedEffect
        }
        texture.drawn.trySend(Unit)
        for (picture in texture.drawn) {
            val small = StudioPictures.blurSize(aspect).let { (w, h) -> texture.view?.takeIf { it.isAvailable }?.getBitmap(w, h) }
            if (small != null) ground = withContext(Dispatchers.Default) { StudioPictures.blurred(small, aspect).asImageBitmap() }
            delay(BLUR_EVERY_MS)
        }
    }
    val dim = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(StudioVideoCommands.DIM, StudioVideoCommands.DIM, StudioVideoCommands.DIM, 1f) }) }
    ground?.let {
        Image(
            it, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = dim,
            filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize()
        )
    }
}

/** The view videos are drawn in, handed to the player for as long as it can be drawn on. */
private class VideoTexture(private val vm: StudioViewModel) : TextureView.SurfaceTextureListener {
    var view: TextureView? = null
        private set
    /** Told of each new picture; one is enough however many came. */
    val drawn = Channel<Unit>(Channel.CONFLATED)
    private var surface: Surface? = null

    fun attach(to: TextureView) {
        view = to
        to.surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(texture).also(vm.preview::show)
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        surface?.let {
            vm.preview.hide(it)
            it.release()
        }
        surface = null
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        drawn.trySend(Unit)
    }
}

private val CROP_ROOM = 18.dp
/** How near a finger has to be to a round handle. */
private val REACH = 28.dp
private val MARGIN = 20.dp
private const val NEAR_MIDDLE = 0.025f
private const val NEAR_STRAIGHT = 4f
/** A clip can be moved out of sight, but not so far that it is lost. */
private const val FARTHEST = 1f
private const val BLUR_EVERY_MS = 100L

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
