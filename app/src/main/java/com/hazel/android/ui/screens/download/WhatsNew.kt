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

package com.hazel.android.ui.screens.download

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.ui.components.Dialog
import com.hazel.android.ui.components.rememberAnimationsOn
import com.hazel.android.ui.theme.LocalGlass
import com.hazel.android.ui.theme.glassBackdrop
import kotlinx.coroutines.delay

enum class WhatsNewCard { THANKS, STUDIO }

/**
 * What's new, shown once to people who update into a release that has something to tell.
 *
 * To announce a release, give it a new [RELEASE_ID] and list its [cards]. A release with
 * nothing to tell keeps the previous id (nobody sees anything) or empties [cards]. Fresh
 * installs never see it: the getting-started guide records the id as seen when it closes.
 */
object WhatsNew {
    const val RELEASE_ID = "2.4.21-studio"
    val cards: List<WhatsNewCard> = listOf(WhatsNewCard.THANKS, WhatsNewCard.STUDIO)

    /** Null while either stored value is still loading, so nothing is decided early. */
    fun shouldShow(guideSeen: Boolean?, seenId: String?): Boolean? {
        if (guideSeen == null || seenId == null) return null
        return guideSeen && cards.isNotEmpty() && seenId != RELEASE_ID
    }
}

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
@Composable
fun WhatsNewDialog(onDismiss: () -> Unit) {
    var studio by rememberSaveable { mutableStateOf(false) }
    var toolsOpen by rememberSaveable { mutableStateOf(false) }
    val glass = LocalGlass.current
    val moving = rememberAnimationsOn()
    val scroll = rememberScrollState()
    val shape = RoundedCornerShape(32.dp)
    fun show(next: Boolean) {
        studio = next
        toolsOpen = false
    }
    LaunchedEffect(studio) { scroll.scrollTo(0) }
    LaunchedEffect(toolsOpen) {
        if (!toolsOpen) return@LaunchedEffect
        // Once the tiles have made room for themselves.
        delay(if (moving) 350L else 50L)
        scroll.animateScrollTo(scroll.maxValue)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // The window keeps its size while the card grows inside it: resizing a window on every frame stutters.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { } }
                    .glassBackdrop(shape),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = if (glass) 0.dp else 6.dp
            ) {
                Column(modifier = Modifier.verticalScroll(scroll).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)) {
                        Text(
                            stringResource(R.string.whats_new_tag), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { if (studio) onDismiss() else show(true) }) {
                            Text(stringResource(if (studio) R.string.whats_new_done else R.string.guide_next), fontWeight = FontWeight.Bold)
                        }
                    }
                    val back = stringResource(if (studio) R.string.guide_back else R.string.guide_next)
                    StarBanner(
                        studio,
                        Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = back, role = Role.Button) { show(!studio) }
                    )
                    AnimatedContent(
                        targetState = studio,
                        contentAlignment = Alignment.TopCenter,
                        transitionSpec = {
                            // What comes in springs in by itself, piece by piece.
                            if (moving) fadeIn(tween(60)) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false) { _, _ -> spring(0.78f, 260f) }
                            else EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> snap() }
                        },
                        label = "whatsNewStep"
                    ) { second ->
                        if (second) StudioStep(toolsOpen) { toolsOpen = it } else ThanksStep()
                    }
                }
            }
        }
    }
}
