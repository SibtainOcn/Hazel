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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.ui.components.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.data.PlayerCaptionPrefs
import com.hazel.android.data.PlayerCaptionSettings
import com.hazel.android.download.BurnLanguagePref
import com.hazel.android.ui.components.DialogSystemBars
import com.hazel.android.ui.theme.glassScreen
import kotlinx.coroutines.launch

/**
 * How the player shows captions: whether they start on, which language, and their look. Opened
 * from the Playback settings and from the player's captions sheet. Its own settings, apart
 * from the burned subtitle style.
 */
@Composable
internal fun PlayerCaptionsScreen(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by remember(context) { PlayerCaptionSettings.get(context) }.collectAsState(initial = PlayerCaptionPrefs())
    val update: ((PlayerCaptionPrefs) -> PlayerCaptionPrefs) -> Unit = { change ->
        scope.launch { PlayerCaptionSettings.update(context, change) }
    }
    var languageOpen by rememberSaveable { mutableStateOf(false) }
    var styleDialog by rememberSaveable { mutableStateOf(StyleDialog.NONE) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        DialogSystemBars()
        Surface(modifier = Modifier.fillMaxSize().glassScreen(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                SubtitleScreenHeader(stringResource(R.string.player_captions_title), onDismiss)

                SettingsSection(
                    title = stringResource(R.string.player_captions),
                    rows = listOf(
                        {
                            SwitchSettingRow(
                                icon = Icons.Filled.ClosedCaption,
                                title = stringResource(R.string.player_captions_show),
                                summary = stringResource(R.string.player_captions_show_hint),
                                checked = prefs.on,
                                onCheckedChange = { on -> update { it.copy(on = on) } }
                            )
                        },
                        {
                            ValueSettingRow(
                                icon = Icons.Filled.Translate,
                                title = stringResource(R.string.player_caption_language),
                                value = burnLanguageLabel(prefs.language),
                                onClick = { languageOpen = true },
                                trailing = { PreferencesChevron() }
                            )
                        }
                    )
                )

                SettingsSection(
                    title = stringResource(R.string.player_caption_style),
                    rows = styleRows(
                        prefs.color, prefs.box, prefs.size,
                        onLook = { c, b -> update { it.copy(color = c, box = b) } },
                        onOpen = { styleDialog = it }
                    )
                )
            }
        }
    }

    if (languageOpen) {
        SingleChoiceDialog(
            title = stringResource(R.string.player_caption_language),
            choices = BurnLanguagePref.entries.map { it to burnLanguageLabel(it) },
            selected = prefs.language,
            onSelect = { pref -> update { it.copy(language = pref) }; languageOpen = false },
            onDismiss = { languageOpen = false }
        )
    }
    StyleDialogs(
        open = styleDialog,
        color = prefs.color,
        box = prefs.box,
        size = prefs.size,
        onColor = { c -> update { it.copy(color = c) } },
        onBox = { b -> update { it.copy(box = b) } },
        onSize = { z -> update { it.copy(size = z) } },
        onClose = { styleDialog = StyleDialog.NONE }
    )
}

// Hazel by SibtainOcn · https://github.com/SibtainOcn/Hazel

/** One line for the Playback row: off, or on and in which language. */
@Composable
internal fun playerCaptionsSummary(prefs: PlayerCaptionPrefs): String =
    if (prefs.on) stringResource(R.string.player_captions_summary_on, burnLanguageLabel(prefs.language))
    else stringResource(R.string.player_captions_off)

// Hazel (com.hazel.android), created and maintained by SibtainOcn.
