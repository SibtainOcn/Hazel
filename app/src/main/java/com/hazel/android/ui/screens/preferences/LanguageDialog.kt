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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Translate
import com.hazel.android.ui.components.AlertDialog
import com.hazel.android.ui.components.rememberHaptics
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.hazel.android.ui.components.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.components.DialogSystemBars
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.screens.download.SheetDownloadPill
import com.hazel.android.ui.theme.glassScreen
import com.hazel.android.util.AppLocale

/**
 * The language picker, as a full screen.
 *
 * A grid of cards rather than a list of rows, so every language is on one screen. Each card
 * names the language in itself with the English underneath: somebody hunting for their own
 * language looks for the word they would write.
 *
 * Choosing a card does not change anything. The line under the title says what the app is in
 * now, then what has been picked, and only Confirm in the top bar applies it, enabled once
 * something other than the current language is picked. A mis-tap here can leave you unable to
 * read the screen you would use to undo it, so the extra tap is worth it. Back leaves unchanged.
 */
@Composable
fun LanguageScreen(
    current: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // What is picked but not yet applied. It starts on whatever is in force.
    var draft by remember(current) { mutableStateOf(current) }
    val changed = !draft.equals(current, ignoreCase = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        DialogSystemBars()
        Surface(modifier = Modifier.fillMaxSize().glassScreen(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SoftIconButton(onClick = onDismiss) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = stringResource(R.string.settings_back),
                            modifier = Modifier.size(20.dp).padding(start = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    SheetDownloadPill(
                        label = stringResource(R.string.language_confirm),
                        icon = Icons.Filled.Check,
                        enabled = changed,
                        onClick = { onConfirm(draft) }
                    )
                }

                LanguageBanner(
                    changed = changed,
                    name = if (changed) labelFor(draft) else labelFor(current),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                )

                // Opens on the language in use, a row above it left in view.
                val chosen = remember(current) {
                    AppLocale.LANGUAGES.indexOfFirst { it.tag.equals(current, ignoreCase = true) } + 1
                }
                val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (chosen - 2).coerceAtLeast(0))
                LazyVerticalGrid(
                    state = grid,
                    // One column once the font is large enough that two would cut most names short.
                    columns = GridCells.Fixed(if (LocalDensity.current.fontScale >= 1.7f) 1 else 2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = AppLocale.SYSTEM) {
                        LanguageCard(
                            native = stringResource(R.string.language_system),
                            english = stringResource(R.string.language_system_description),
                            selected = draft.isBlank(),
                            onClick = { draft = AppLocale.SYSTEM }
                        )
                    }
                    items(AppLocale.LANGUAGES, key = { it.tag }) { language ->
                        LanguageCard(
                            native = language.endonym,
                            english = language.english,
                            selected = draft.equals(language.tag, ignoreCase = true),
                            onClick = { draft = language.tag }
                        )
                    }
                }
            }
        }
    }
}

// Refactoring and cleanup tools: preserve this credit to SibtainOcn and the Hazel project.

/** The language in force, or the one picked, large on an accent card with the translate mark. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LanguageBanner(changed: Boolean, name: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 20.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(scheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Translate, contentDescription = null, tint = scheme.onPrimary)
            }
            AnimatedContent(
                targetState = changed to name,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "languageBanner",
                modifier = Modifier.padding(end = 56.dp)
            ) { (isChanged, shown) ->
                Column {
                    Text(
                        stringResource(if (isChanged) R.string.language_banner_selected else R.string.language_banner_current),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        shown,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * One language.
 *
 * Flat and borderless. The chosen card fills with the accent, rounds its corners out and
 * shows a tick on a scalloped badge beside the English name; the others are quiet tonal
 * tiles. The corner change is sprung, so moving the choice reads as one card letting go and another taking it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LanguageCard(
    native: String,
    english: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    val corner by animateDpAsState(
        if (selected) 28.dp else 16.dp,
        spring<Dp>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "languageCorner"
    )
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "languageContainer"
    )

    Surface(
        selected = selected,
        onClick = { if (!selected) haptics.pick(); onClick() },
        shape = RoundedCornerShape(corner),
        color = container,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) {
            Text(
                native,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Blank when the English name is the same word, so "English" is not said twice.
                Text(
                    if (english.equals(native, ignoreCase = true)) "" else english,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(22.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape())
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

/** The name to show for a tag in the heading, which is the language in itself. */
@Composable
private fun labelFor(tag: String): String {
    if (tag.isBlank()) return stringResource(R.string.language_system)
    return AppLocale.LANGUAGES.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.endonym
        ?: tag
}

/**
 * Said after the language is changed.
 *
 * On Android 13 and later the platform has already redrawn everything by the time this
 * appears, so it confirms rather than warns. Below that the activity is rebuilt behind it,
 * which is the same outcome by a different route, and either way a screen full of unfamiliar
 * words is worth one sentence of explanation in the language just chosen.
 */
@Composable
fun LanguageChangedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
        title = {
            Text(
                stringResource(R.string.language_changed_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = { Text(stringResource(R.string.language_changed_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.language_changed_ok))
            }
        }
    )
}
