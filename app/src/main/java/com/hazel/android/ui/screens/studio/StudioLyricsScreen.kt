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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.lyrics.LrcText
import com.hazel.android.lyrics.Lyrics
import com.hazel.android.lyrics.LyricsLevel
import com.hazel.android.lyrics.LyricsLookup
import com.hazel.android.lyrics.LyricsPick
import com.hazel.android.lyrics.LyricsProvider
import com.hazel.android.lyrics.LyricsQuery
import com.hazel.android.studio.LyricLayout
import com.hazel.android.studio.LyricReveal
import com.hazel.android.studio.LyricSheet
import com.hazel.android.studio.StudioFont
import com.hazel.android.studio.StudioLyrics
import com.hazel.android.studio.StudioSource
import com.hazel.android.studio.StudioState
import com.hazel.android.studio.StudioViewModel
import com.hazel.android.studio.has
import com.hazel.android.studio.nextSung
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.components.pressCorner
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.screens.lyrics.Choice
import com.hazel.android.ui.screens.lyrics.FileState
import com.hazel.android.ui.screens.lyrics.LyricsChoice
import com.hazel.android.ui.screens.lyrics.LyricsEditor
import com.hazel.android.ui.screens.lyrics.LyricsFiles
import com.hazel.android.ui.screens.lyrics.LyricsSession
import com.hazel.android.ui.screens.lyrics.rememberLyricsSettings

/** The Lyrics screen for one of the files in the edit, closed with whether lyrics were chosen. [old] are the lyrics it has now, which are there without the internet. */
@Composable
internal fun StudioLyricsScreen(vm: StudioViewModel, source: StudioSource, old: StudioLyrics?, session: LyricsSession, onClose: (sung: Boolean) -> Unit) {
    val context = LocalContext.current
    val settings = rememberLyricsSettings()
    val kept = remember(old) {
        old?.sheet?.let { Lyrics(LyricsProvider.of(it.provider) ?: LyricsProvider.entries.first(), it.id, lines = it.lines) }?.also(session::keep)
    }
    val choice = remember(old) { Choice.entries.firstOrNull { it.name == old?.sheet?.choice } }
    val inFile by produceState<Pair<Boolean, Lyrics?>>(false to null, source.uri) {
        value = true to LyricsFiles.found(context, source.uri.toString())?.lyrics?.let { Lyrics(LyricsProvider.entries.first(), "", lines = it.lines, plain = if (it.lines.isEmpty()) it.text else "") }
    }
    val (read, own) = inFile
    val details = source.details
    val youtubeId = remember(details.link) { LyricsLookup.youtubeId(details.link) }
    val (artist, track) = remember(source) {
        if (details.title.isNotBlank()) details.artist to details.title
        else runCatching { LyricsLookup.parseTitle(source.title, details.artist) }.getOrDefault(details.artist to source.title)
    }
    val seconds = (source.durationUs / 1_000_000).toInt()
    LyricsEditor(
        playUrl = source.uri.toString(),
        local = true,
        title = source.title,
        artist = details.artist,
        durationSeconds = seconds,
        youtubeId = youtubeId,
        query = remember(read, source, youtubeId) {
            if (!read) null else LyricsQuery(track, artist, details.album, seconds, youtubeId, artistSure = artist.isNotBlank())
        },
        searchText = LyricsChoice.searchText(artist, track),
        settings = settings,
        // An automatic match is shown as what it found, so that it is not looked for again.
        initialChoice = if (choice == Choice.AUTO) Choice.PICKED else choice ?: Choice.AUTO,
        initialPick = if (choice == Choice.AUTO || choice == Choice.PICKED) LyricsPick(provider = kept!!.provider.key, id = kept.id) else null,
        initialOffset = old?.offsetMs ?: 0,
        initialEmbed = false,
        initialSaveLrc = false,
        file = FileState(reading = !read, gone = false, lyrics = own ?: kept.takeIf { choice == Choice.FILE }, canEmbed = false),
        busy = false,
        onConfirm = { result ->
            result.lyrics?.let { vm.sing(source.id, LyricSheet(it.lines, result.choice.name, it.provider.key, it.id), result.offsetMs) }
            onClose(result.lyrics != null)
        },
        onDismiss = { onClose(false) },
        initialOwn = if (choice == Choice.OWN) LrcText.render(kept!!, LyricsLevel.WORD) else "",
        session = session,
        shownOnly = true
    )
}

/** Whose lyrics, where more than one file has sound. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioSongSheet(songs: List<StudioSource>, onPick: (Int) -> Unit, onDismiss: () -> Unit) = ModalBottomSheet(onDismissRequest = onDismiss) {
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 20.dp)
    ) {
        Text(
            stringResource(R.string.lyrics_tool_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp)
        )
        songs.forEach { song ->
            val press = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .springy(press, pressCorner(press, resting = 20.dp, pressed = 14.dp), scale = 0.98f)
                    .background(scheme.onSurface.copy(alpha = 0.08f))
                    .clickable(press, ripple(), role = Role.Button) { onPick(song.id) }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(if (song.picture != null) StudioIcons.Overlay else Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(22.dp))
                Column {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (song.details.artist.isNotBlank()) Text(
                        song.details.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private enum class LyricsPage(val label: Int) { STYLE(R.string.studio_lyrics_layout), FONT(R.string.studio_font), INK(R.string.studio_ink) }

private val LyricLayout.label
    get() = when (this) {
        LyricLayout.SCROLL -> R.string.studio_lyrics_scroll
        LyricLayout.ONE -> R.string.studio_lyrics_one
        LyricLayout.TWO -> R.string.studio_lyrics_two
    }

private val LyricReveal.label
    get() = when (this) {
        LyricReveal.FILL -> R.string.studio_lyrics_fill
        LyricReveal.SINGLE -> R.string.studio_lyrics_single
        LyricReveal.OFF -> R.string.lyrics_screen_off
    }

@Composable
internal fun StudioLyricsPanel(vm: StudioViewModel, state: StudioState, timeline: TimelineState, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val clip = state.shown.clip(state.selected) ?: return
    val of = clip.lyrics ?: return
    var page by rememberSaveable { mutableStateOf(LyricsPage.STYLE) }
    // A line to see what is changed on, where the video is between two.
    LaunchedEffect(Unit) {
        if (vm.art.lyrics.look(clip.copy(lyrics = of.copy(layout = LyricLayout.ONE)), timeline.lineUs) == null) clip.nextSung(timeline.lineUs)?.let(vm.preview::seek)
    }
    Panel(vm, stringResource(R.string.studio_lyrics_style), state.sources[of.song]?.title.orEmpty(), modifier, onReset = { vm.lyrics(StudioLyrics::plain) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            LyricsPage.entries.forEachIndexed { i, it ->
                Half(stringResource(it.label), null, page == it, first = i == 0, last = i == LyricsPage.entries.lastIndex) { interaction ->
                    Modifier.selectable(selected = page == it, interactionSource = interaction, indication = ripple(), role = Role.Tab) {
                        if (page != it) haptics.pick()
                        page = it
                    }
                }
            }
        }
        when (page) {
            LyricsPage.STYLE -> Style(vm, state, of)
            LyricsPage.FONT -> StudioChoices(StudioFont.entries, chosen = { it == of.font }) { font, placed ->
                StudioChip(font.label, chosen = font == of.font, placed, remember(font) { FontFamily(vm.art.typeface(font)) }) {
                    if (font != of.font) haptics.pick()
                    vm.lyrics { it.copy(font = font) }
                }
            }
            LyricsPage.INK -> {
                Name(R.string.studio_lyrics_sung)
                key("sung") { Colors(of.sung) { color -> if (color != null) vm.lyrics { it.copy(sung = color) } } }
                Name(R.string.studio_lyrics_rest)
                key("ink") { Colors(of.ink) { color -> if (color != null) vm.lyrics { it.copy(ink = color) } } }
                Name(R.string.subtitles_background)
                key("ground") { Colors(of.ground, canBeNone = true) { color -> vm.lyrics { it.copy(ground = color) } } }
                if (of.ground != null) Amount(stringResource(R.string.studio_text_opacity), of.cover, 0..100, rest = null) { cover -> vm.lyrics { it.copy(cover = cover) } }
            }
        }
    }
}

@Composable
private fun Style(vm: StudioViewModel, state: StudioState, of: StudioLyrics) {
    val haptics = rememberHaptics()
    StudioChoices(LyricLayout.entries, chosen = { it == of.layout }) { layout, placed ->
        StudioChip(stringResource(layout.label), chosen = layout == of.layout, placed) {
            if (layout != of.layout) haptics.pick()
            vm.lyrics { it.copy(layout = layout) }
        }
    }
    Name(R.string.studio_lyrics_words)
    if (of.sheet.song.worded) StudioChoices(LyricReveal.entries.filter { it != LyricReveal.SINGLE || of.layout != LyricLayout.SCROLL }, chosen = { it == of.revealed }) { reveal, placed ->
        StudioChip(stringResource(reveal.label), chosen = reveal == of.revealed, placed) {
            if (reveal != of.revealed) haptics.pick()
            vm.lyrics { it.copy(reveal = reveal) }
        }
    } else Text(
        stringResource(R.string.studio_lyrics_wordless), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 20.dp)
    )
    val there = state.shown.has(of.song)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(of.follow && there, enabled = there, role = Role.Switch) { on ->
                haptics.toggle(on)
                vm.lyrics { it.copy(follow = on) }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.studio_lyrics_follow), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(if (there) R.string.studio_lyrics_follow_hint else R.string.studio_lyrics_gone), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        Switch(checked = of.follow && there, onCheckedChange = null, enabled = there)
    }
}

@Composable
private fun Name(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 20.dp))

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
