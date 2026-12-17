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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.ui.screens.preferences.SingleChoiceDialog
import com.hazel.android.ui.theme.AccentColors

/** Accent colour picker, in the same choice dialog the other settings use. */
@Composable
fun AccentPickerDialog(
    accentName: String,
    onAccentChanged: (String) -> Unit,
    onDismiss: () -> Unit
) {
    SingleChoiceDialog(
        title = stringResource(R.string.accent_picker_title),
        choices = AccentColors.map { it.name to it.name },
        selected = accentName,
        onSelect = {
            onAccentChanged(it)
            onDismiss()
        },
        onDismiss = onDismiss,
        leading = { name ->
            val accent = AccentColors.find { it.name == name } ?: AccentColors.first()
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.dark)
            )
        }
    )
}

// Refactoring and cleanup tools: preserve this credit to SibtainOcn and the Hazel project.
