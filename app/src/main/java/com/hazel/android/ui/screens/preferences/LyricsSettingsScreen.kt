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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.lyrics.LyricsLevel
import com.hazel.android.lyrics.LyricsProvider
import com.hazel.android.lyrics.LyricsSettings
import com.hazel.android.lyrics.LyricsSettingsStore
import kotlinx.coroutines.launch

@Composable
fun LyricsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by remember(context) { LyricsSettingsStore.flow(context) }.collectAsState(initial = LyricsSettings())
    var choosingLevel by remember { mutableStateOf(false) }

    fun save(change: (LyricsSettings) -> LyricsSettings) {
        scope.launch { LyricsSettingsStore.update(context, change) }
    }

    val levelLabels = listOf(
        LyricsLevel.PLAIN to stringResource(R.string.lyrics_settings_level_plain),
        LyricsLevel.LINE to stringResource(R.string.lyrics_settings_level_line),
        LyricsLevel.WORD to stringResource(R.string.lyrics_settings_level_word)
    )

    SettingsScreen(
        title = stringResource(R.string.lyrics_settings_title),
        onBack = onBack,
        description = stringResource(R.string.lyrics_settings_description)
    ) {
        SettingsSection(stringResource(R.string.lyrics_settings_section_downloads), listOf(
            {
                SwitchSettingRow(
                    icon = Icons.Filled.MusicNote,
                    title = stringResource(R.string.lyrics_settings_auto),
                    summary = stringResource(R.string.lyrics_settings_auto_summary),
                    checked = settings.enabled,
                    onCheckedChange = { on -> save { it.copy(enabled = on) } }
                )
            },
            {
                SwitchSettingRow(
                    icon = Icons.Filled.LibraryMusic,
                    title = stringResource(R.string.lyrics_settings_embed),
                    summary = stringResource(R.string.lyrics_settings_embed_summary),
                    checked = settings.embed,
                    onCheckedChange = { on -> save { it.copy(embed = on) } }
                )
            },
            {
                SwitchSettingRow(
                    icon = Icons.Filled.Save,
                    title = stringResource(R.string.lyrics_settings_lrc),
                    summary = stringResource(R.string.lyrics_settings_lrc_summary),
                    checked = settings.saveLrc,
                    onCheckedChange = { on -> save { it.copy(saveLrc = on) } }
                )
            },
            {
                ValueSettingRow(
                    icon = Icons.Filled.Tune,
                    title = stringResource(R.string.lyrics_settings_level),
                    value = levelLabels.first { it.first == settings.level }.second,
                    onClick = { choosingLevel = true }
                )
            }
        ))
        SettingsSection(
            stringResource(R.string.lyrics_settings_section_providers),
            lyricsProviderRows(settings.order, { order -> save { it.copy(order = order) } })
        )
        Text(
            stringResource(R.string.lyrics_settings_providers_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    if (choosingLevel) {
        SingleChoiceDialog(
            title = stringResource(R.string.lyrics_settings_level),
            choices = levelLabels,
            selected = settings.level,
            onSelect = { level -> save { it.copy(level = level) }; choosingLevel = false },
            onDismiss = { choosingLevel = false },
            describe = { level -> if (level == LyricsLevel.WORD) stringResource(R.string.lyrics_settings_level_word_hint) else null }
        )
    }
}

/**
 * One row per provider, shared by this screen and the Lyrics screen's Sources tab, writing the
 * same setting. [editing]: hold the handle and drag to move a provider, the switch turns it on
 * or off. Rows sit in clipped cards, so a held row is lit and moves when the finger lifts, by as
 * many rows as it was dragged; that is also the one write. Not [editing]: a tap on a provider
 * picks it ([onPick]), [chosen] is ticked, and providers that are off or [unusable] are dimmed.
 */
@Composable
internal fun lyricsProviderRows(
    saved: List<LyricsProvider.Entry>,
    onChange: (List<LyricsProvider.Entry>) -> Unit,
    editing: Boolean = true,
    chosen: LyricsProvider? = null,
    unusable: (LyricsProvider) -> Boolean = { false },
    onPick: (LyricsProvider) -> Unit = {},
    onRefused: (LyricsProvider) -> Unit = {},
    onLastOn: () -> Unit = {}
): List<@Composable () -> Unit> {
    var order by remember { mutableStateOf(saved) }
    var dragging by remember { mutableStateOf<LyricsProvider?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(saved) { if (dragging == null) order = saved }

    return order.map { entry ->
        @Composable {
            val provider = entry.provider
            val lifted = dragging == provider
            val usable = entry.enabled && !unusable(provider)
            val dim = if (editing) !entry.enabled else !usable
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowHeight = it.height.toFloat() }
                    .then(
                        if (editing) Modifier
                        else Modifier.clickable { if (usable) onPick(provider) else onRefused(provider) }
                    )
                    .alpha(if (dim) 0.45f else 1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editing) {
                    Icon(
                        Icons.Filled.DragHandle,
                        contentDescription = stringResource(R.string.lyrics_settings_move, provider.label),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .size(24.dp)
                            .pointerInput(provider) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragging = provider; dragOffset = 0f },
                                    onDragEnd = {
                                        val at = order.indexOfFirst { it.provider == provider }
                                        val steps = if (rowHeight > 0f) Math.round(dragOffset / rowHeight) else 0
                                        val target = (at + steps).coerceIn(0, order.size - 1)
                                        dragging = null
                                        dragOffset = 0f
                                        if (at >= 0 && target != at) {
                                            order = order.toMutableList().apply { add(target, removeAt(at)) }
                                            onChange(order)
                                        }
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    }
                                )
                            }
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        provider.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (lifted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        when {
                            !editing && !entry.enabled -> stringResource(R.string.lyrics_screen_source_off)
                            !editing && unusable(provider) -> stringResource(R.string.lyrics_screen_needs_youtube)
                            else -> stringResource(
                                when (provider.best) {
                                    LyricsLevel.WORD -> R.string.lyrics_settings_level_word
                                    LyricsLevel.LINE -> R.string.lyrics_settings_level_line
                                    LyricsLevel.PLAIN -> R.string.lyrics_settings_level_plain
                                }
                            ) + if (provider.needsYoutubeId) " · " + stringResource(R.string.lyrics_settings_youtube_only) else ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (editing) {
                    Switch(
                        checked = entry.enabled,
                        onCheckedChange = { on ->
                            val next = order.map { if (it.provider == provider) it.copy(enabled = on) else it }
                            // One provider stays on, so matching always has somewhere to look.
                            if (next.any { it.enabled }) {
                                order = next
                                onChange(next)
                            } else onLastOn()
                        }
                    )
                } else if (provider == chosen && usable) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = stringResource(R.string.lyrics_screen_source_chosen),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
