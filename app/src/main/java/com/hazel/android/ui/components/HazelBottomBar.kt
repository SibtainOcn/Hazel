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

package com.hazel.android.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.theme.GlassDarkBase
import com.hazel.android.ui.theme.GlassLightBase
import com.hazel.android.ui.theme.LightSurface
import com.hazel.android.ui.theme.LocalDarkTheme
import com.hazel.android.ui.theme.LocalGlass
import com.hazel.android.ui.theme.accentInk
import com.hazel.android.ui.theme.glassBackdrop
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** One destination on the bottom bar. */
data class BottomBarItem(
    val route: String,
    @param:DrawableRes val icon: Int,
    /** The same mark filled in, shown while the tab is chosen. */
    @param:DrawableRes val filledIcon: Int,
    @param:StringRes val label: Int,
    /** Draws the red dot that says something is happening there. */
    val showDot: Boolean = false,
    /** Runs when the tab is held while chosen, with [holdLabel] saying what it does. */
    val onHold: (() -> Unit)? = null,
    @param:StringRes val holdLabel: Int? = null
)

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.

/**
 * The app's bottom bar: a pill of icons that floats over the screen, which scrolls on under it.
 *
 * A second pill marks the chosen tab. Its two ends run on their own springs, the one ahead quicker
 * than the one behind, so it stretches towards a new tab and gathers itself there. All of it is
 * read while drawing, so a tap never recomposes the bar for its animation.
 *
 * [blur] is the screen behind, given when the bar is to show it frosted; without it the bar is a
 * plain fill.
 */
@Composable
fun HazelBottomBar(
    items: List<BottomBarItem>,
    selectedRoute: String?,
    blur: HazeState?,
    onSelect: (BottomBarItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = LocalDarkTheme.current
    val glass = LocalGlass.current
    val scheme = MaterialTheme.colorScheme

    // A place without a tab of its own keeps the pill where it was, faded out.
    val chosen = items.indexOfFirst { it.route == selectedRoute }
    val last = remember { IntArray(1) { chosen.coerceAtLeast(0) } }
    val index = if (chosen >= 0) chosen else last[0]
    val forward = index >= last[0]
    SideEffect { last[0] = index }
    val start = animateFloatAsState(index.toFloat(), if (forward) TrailingEnd else LeadingEnd, STEP, label = "tabStart")
    val end = animateFloatAsState(index + 1f, if (forward) LeadingEnd else TrailingEnd, STEP, label = "tabEnd")

    // How far the chosen tab's pill has filled while it is held, in step with the system's own hold time.
    val touches = remember(items.size) { List(items.size) { MutableInteractionSource() } }
    val pressed = key(index) { touches[index].collectIsPressedAsState() }
    val holding = pressed.value && items.getOrNull(chosen)?.onHold != null
    val hold = remember { Animatable(0f) }
    val holdPath = remember { Path() }
    val holdTime = LocalViewConfiguration.current.longPressTimeoutMillis
    LaunchedEffect(holding) {
        if (holding) {
            // A tap is over before the pill starts to fill.
            delay(HOLD_WAIT_MS)
            hold.animateTo(1f, tween((holdTime - HOLD_WAIT_MS).coerceAtLeast(0L).toInt(), easing = LinearEasing))
        }
        hold.animateTo(0f, tween(HOLD_FADE_MS))
    }

    val shown = animateFloatAsState(if (chosen >= 0) 1f else 0f, label = "tabShown")

    val pill = when {
        glass && dark -> scheme.primary.copy(alpha = 0.36f).compositeOver(Color.White.copy(alpha = 0.2f))
        glass -> scheme.primary.copy(alpha = 0.26f).compositeOver(Color.White.copy(alpha = 0.6f))
        dark -> scheme.primary.copy(alpha = 0.24f).compositeOver(PillDarkBase)
        else -> scheme.primary.copy(alpha = 0.22f).compositeOver(LightSurface)
    }
    val chosenInk = if (glass && dark) lerp(scheme.primary, Color.White, 0.7f) else accentInk()
    val restInk = scheme.onSurface.copy(alpha = if (glass) 0.85f else 0.66f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 30.dp, end = 30.dp, bottom = BAR_GAP)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = BAR_MAX_WIDTH)
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .clip(CircleShape)
                .barFill(glass, dark, blur)
                // A tap that misses the icons stays on the bar.
                .pointerInput(Unit) {}
                .drawBehind {
                    val inset = BAR_INSET.toPx()
                    val tab = (size.width - inset * 2) / items.size
                    val width = ((end.value - start.value) * tab).coerceAtLeast(0f)
                    val height = size.height - inset * 2 - ((width - tab) * SQUEEZE).coerceIn(0f, inset * 1.5f)
                    val left = inset + start.value * tab
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val corner = Offset(if (rtl) size.width - left - width else left, (size.height - height) / 2f)
                    drawRoundRect(
                        color = pill,
                        topLeft = corner,
                        size = Size(width, height),
                        cornerRadius = CornerRadius(height / 2f),
                        alpha = shown.value
                    )
                    val held = hold.value
                    if (held > 0f) {
                        holdPath.rewind()
                        holdPath.addRoundRect(RoundRect(Rect(corner, Size(width, height)), CornerRadius(height / 2f)))
                        clipPath(holdPath) {
                            drawRect(
                                color = scheme.primary,
                                topLeft = if (rtl) corner.copy(x = corner.x + width * (1f - held)) else corner,
                                size = Size(width * held, height)
                            )
                        }
                    }
                }
                .padding(horizontal = BAR_INSET)
                .selectableGroup()
        ) {
            items.forEachIndexed { position, item ->
                val selected = item.route == selectedRoute
                val fill = animateFloatAsState(if (selected) 1f else 0f, IconFill, label = "tabFill")
                val interaction = touches[position]
                val onHold = item.onHold.takeIf { selected }
                val name = stringResource(item.label)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // Named here, as the outlined icon fades out on the chosen tab and takes its name with it.
                        .semantics {
                            this.selected = selected
                            contentDescription = name
                        }
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onLongClickLabel = item.holdLabel?.takeIf { onHold != null }?.let { stringResource(it) },
                            onLongClick = onHold,
                            onClick = { onSelect(item) }
                        )
                ) {
                    Box(Modifier.pressScale(interaction, pressed = TAB_PRESSED)) {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = null,
                            modifier = Modifier.size(ICON_SIZE).graphicsLayer { alpha = 1f - fill.value },
                            tint = restInk
                        )
                        Icon(
                            painter = painterResource(item.filledIcon),
                            contentDescription = null,
                            modifier = Modifier.size(ICON_SIZE).graphicsLayer { alpha = fill.value },
                            tint = chosenInk
                        )
                        if (selected) {
                            Icon(
                                painter = painterResource(item.filledIcon),
                                contentDescription = null,
                                modifier = Modifier.size(ICON_SIZE).graphicsLayer { alpha = hold.value },
                                tint = scheme.onPrimary
                            )
                        }
                        if (item.showDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-2).dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(scheme.error)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A few words in a small pill over tab [index] of [count], as wide apart as [HazelBottomBar] has them. */
@Composable
fun TabTip(visible: Boolean, text: String, index: Int, count: Int, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier.fillMaxWidth().padding(horizontal = 30.dp)
    ) {
        Box(
            Modifier
                .widthIn(max = BAR_MAX_WIDTH)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val tip = measurable.measure(constraints.copy(minWidth = 0))
                    val inset = BAR_INSET.roundToPx()
                    val room = constraints.maxWidth
                    val centre = inset + (room - inset * 2) * (index + 0.5f) / count.coerceAtLeast(1)
                    layout(room, tip.height) {
                        tip.placeRelative((centre - tip.width / 2f).roundToInt().coerceIn(0, (room - tip.width).coerceAtLeast(0)), 0)
                    }
                }
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f)
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .clip(CircleShape)
                        .glassBackdrop(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Frosted over [blur] on the glass theme, else a fill nothing shows through enough to disturb the icons. */
@Composable
private fun Modifier.barFill(glass: Boolean, dark: Boolean, blur: HazeState?): Modifier {
    val scheme = MaterialTheme.colorScheme
    val solid = when {
        glass -> if (dark) SolidGlassDark else SolidGlassLight
        else -> if (dark) scheme.surfaceContainerHighest else scheme.surfaceVariant
    }
    return frosted(blur, solid)
}

/** What scrolls on under a floating bar, frosted; a plain [solid] fill without [blur]. */
@Composable
internal fun Modifier.frosted(blur: HazeState?, solid: Color): Modifier {
    if (blur == null) return background(solid)
    val dark = LocalDarkTheme.current
    val glass = LocalGlass.current
    val base = if (glass) (if (dark) GlassDarkBase else GlassLightBase) else MaterialTheme.colorScheme.background
    val tint = when {
        glass -> if (dark) FrostDark else FrostLight
        else -> solid.copy(alpha = if (dark) FROST_DARK_ALPHA else FROST_LIGHT_ALPHA)
    }
    val style = remember(base, tint, solid) {
        HazeBlurStyle {
            blurRadius(20.dp)
            noiseFactor(0f)
            backgroundColor(base)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
            fallbackColorEffect(HazeColorEffect.tint(solid))
        }
    }
    return hazeBlur(input = remember(blur) { HazeInput.Sources(blur) }, style = style)
}

private val BAR_HEIGHT = 62.dp
private val BAR_GAP = 8.dp
private val BAR_INSET = 6.dp
private val BAR_MAX_WIDTH = 400.dp
private val ICON_SIZE = 24.dp

/** What the bar takes up above the navigation bar, its gap to it included. */
val HazelBottomBarRoom = BAR_HEIGHT + BAR_GAP

/**
 * What a tab keeps clear at its foot, the navigation bar included, so its last item and its buttons
 * rest above the bar while its list scrolls on under it. Zero away from the tabs.
 */
val LocalBottomBarRoom = staticCompositionLocalOf { 0.dp }

internal val LeadingEnd = spring<Float>(dampingRatio = 0.86f, stiffness = 760f)
internal val TrailingEnd = spring<Float>(dampingRatio = 0.9f, stiffness = 230f)
private val IconFill = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)

/** Where the ends come to rest, in tabs: well under a pixel. */
private const val STEP = 0.002f

/** How much the pill thins for each pixel it stretches. */
private const val SQUEEZE = 0.09f
private const val TAB_PRESSED = 0.86f

private const val HOLD_WAIT_MS = 120L
private const val HOLD_FADE_MS = 200

private val PillDarkBase = Color(0xFF2A2A2A)
private val FrostDark = Color(0x70181614)
private val FrostLight = Color(0x9EF8F4EC)

/** How much of the bar's own colour lies over the blur outside the glass theme. */
private const val FROST_DARK_ALPHA = 0.72f
private const val FROST_LIGHT_ALPHA = 0.74f
private val SolidGlassDark = Color(0xF01C1916)
private val SolidGlassLight = Color(0xF2ECE4D6)
