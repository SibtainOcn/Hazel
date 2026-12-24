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

import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.AutoAwesome
import com.hazel.android.ui.components.glassStyleLabel
import com.hazel.android.ui.components.GlassStyleSwatch
import com.hazel.android.ui.components.GlassStylePickerDialog
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.theme.GlassStyle
import androidx.compose.material.icons.outlined.BlurLinear
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.launch
import com.hazel.android.ui.components.AccentPickerDialog
import com.hazel.android.ui.theme.AccentColors
import com.hazel.android.download.DownloadTurn
import com.hazel.android.util.AppIcon
import com.hazel.android.util.RestartActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/**
 * Theme and accent color controls, moved off the top bar into their own screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    accentName: String,
    onAccentChanged: (String) -> Unit,
    glassEnabled: Boolean,
    onToggleGlass: () -> Unit,
    glassStyle: GlassStyle,
    onGlassStyleChanged: (GlassStyle) -> Unit,
    onBack: () -> Unit
) {
    var accentPickerVisible by remember { mutableStateOf(false) }
    var glassPickerVisible by remember { mutableStateOf(false) }
    var resetVisible by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var appIcon by remember { mutableStateOf(AppIcon.current(context)) }
    var iconPickerVisible by remember { mutableStateOf(false) }
    var pendingIcon by remember { mutableStateOf<AppIcon?>(null) }
    val currentAccent = AccentColors.find { it.name == accentName } ?: AccentColors.first()
    val colourful by remember(context) { SettingsRepository.isColourfulIcons(context) }.collectAsState(initial = false)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberHaptics()
    val setColourful = haptics.toggled { on -> scope.launch { SettingsRepository.setColourfulIcons(context, on) } }
    val tabBlurAvailable = glassEnabled && SettingsRepository.tabBlurSupported
    val tabBlur by remember(context) { SettingsRepository.isTabBlur(context) }.collectAsState(initial = SettingsRepository.tabBlurSupported)
    val setTabBlur = haptics.toggled { on -> scope.launch { SettingsRepository.setTabBlur(context, on) } }
    val toggleTheme = { onToggleTheme(); haptics.toggle(!isDarkTheme) }
    val toggleGlass = { onToggleGlass(); haptics.toggle(!glassEnabled) }

    SettingsScreen(title = stringResource(R.string.appearance_title), onBack = onBack) {
        AppearanceLooksRow(
            isDark = isDarkTheme,
            accentName = accentName,
            glassOn = glassEnabled,
            glassStyle = glassStyle,
            colourful = colourful,
            onApply = { look ->
                scope.launch {
                    SettingsRepository.applyAppearance(context, look.dark, look.accent, look.glass?.key, look.colourful)
                }
            }
        )

        ConnectedRows(listOf(
            {
                // Dark theme toggle
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_dark_theme)) },
                    supportingContent = {
                        Text(stringResource(if (isDarkTheme) R.string.appearance_on else R.string.appearance_off))
                    },
                    leadingContent = {
                        ShapedIcon(
                            if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            MaterialShapes.Cookie9Sided.toShape(), 40.dp
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = { toggleTheme() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { toggleTheme() }
                )
            },
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_glass)) },
                    supportingContent = {
                        Text(stringResource(if (glassEnabled) R.string.appearance_on else R.string.appearance_off))
                    },
                    leadingContent = {
                        ShapedIcon(Icons.Outlined.BlurOn, MaterialShapes.Sunny.toShape(), 40.dp)
                    },
                    trailingContent = {
                        Switch(
                            checked = glassEnabled,
                            onCheckedChange = { toggleGlass() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { toggleGlass() }
                )
            },
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.glass_style_title)) },
                    supportingContent = { Text(glassStyleLabel(glassStyle)) },
                    leadingContent = {
                        ShapedIcon(Icons.Outlined.AutoAwesome, MaterialShapes.Cookie6Sided.toShape(), 40.dp)
                    },
                    trailingContent = { GlassStyleSwatch(glassStyle, accentName) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clickable(enabled = glassEnabled) { glassPickerVisible = true }
                        .alpha(if (glassEnabled) 1f else 0.45f)
                )
            },
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_tab_blur)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                if (SettingsRepository.tabBlurSupported) R.string.appearance_tab_blur_summary
                                else R.string.appearance_tab_blur_unsupported
                            )
                        )
                    },
                    leadingContent = {
                        ShapedIcon(Icons.Outlined.BlurLinear, MaterialShapes.Pill.toShape(), 40.dp)
                    },
                    trailingContent = {
                        Switch(
                            checked = tabBlur,
                            onCheckedChange = setTabBlur,
                            enabled = tabBlurAvailable,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .clickable(enabled = tabBlurAvailable) { setTabBlur(!tabBlur) }
                        .alpha(if (tabBlurAvailable) 1f else 0.45f)
                )
            },
            {
                // Accent Color row — opens centered dialog
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_accent_color)) },
                    supportingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(currentAccent.dark)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(accentName)
                        }
                    },
                    leadingContent = {
                        ShapedIcon(Icons.Filled.Palette, MaterialShapes.Gem.toShape(), 40.dp)
                    },
                    trailingContent = {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { accentPickerVisible = true }
                )
            },
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.app_icon_title)) },
                    supportingContent = { Text(stringResource(appIcon.label)) },
                    leadingContent = {
                        ShapedIcon(Icons.Outlined.Apps, MaterialShapes.Pentagon.toShape(), 40.dp)
                    },
                    trailingContent = { AppIconPreview(appIcon, 28.dp) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { iconPickerVisible = true }
                )
            },
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.appearance_colourful_icons)) },
                    supportingContent = { Text(stringResource(R.string.appearance_colourful_icons_summary)) },
                    leadingContent = {
                        ShapedIcon(Icons.Outlined.ColorLens, MaterialShapes.Cookie7Sided.toShape(), 40.dp)
                    },
                    trailingContent = {
                        Switch(
                            checked = colourful,
                            onCheckedChange = setColourful,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { setColourful(!colourful) }
                )
            }
        ))

        FlatSettingButton(
            icon = Icons.Filled.RestartAlt,
            text = stringResource(R.string.appearance_reset),
            onClick = { resetVisible = true }
        )
    }

    if (resetVisible) {
        ConfirmSettingDialog(
            title = stringResource(R.string.appearance_reset_title),
            body = stringResource(R.string.appearance_reset_body),
            confirm = stringResource(R.string.format_sheet_reset),
            onConfirm = {
                scope.launch { SettingsRepository.resetAppearance(context) }
                resetVisible = false
            },
            onDismiss = { resetVisible = false }
        )
    }

    if (glassPickerVisible) {
        GlassStylePickerDialog(
            current = glassStyle,
            accentName = accentName,
            onPick = onGlassStyleChanged,
            onDismiss = { glassPickerVisible = false }
        )
    }

    if (iconPickerVisible) {
        SingleChoiceDialog(
            title = stringResource(R.string.app_icon_title),
            choices = AppIcon.entries.map { it to stringResource(it.label) },
            selected = appIcon,
            onSelect = { picked ->
                iconPickerVisible = false
                if (picked != appIcon) pendingIcon = picked
            },
            onDismiss = { iconPickerVisible = false },
            leading = { AppIconPreview(it, 36.dp) }
        )
    }

    pendingIcon?.let { picked ->
        // A restart ends the process, so it waits while a download of either engine runs.
        if (DownloadTurn.busy) {
            ConfirmSettingDialog(
                title = stringResource(R.string.app_icon_busy_title),
                body = stringResource(R.string.app_icon_busy_body),
                confirm = stringResource(R.string.format_sheet_ok),
                onConfirm = { pendingIcon = null },
                onDismiss = { pendingIcon = null }
            )
        } else {
            ConfirmSettingDialog(
                title = stringResource(R.string.app_icon_restart_title),
                body = stringResource(R.string.app_icon_restart_body),
                confirm = stringResource(R.string.app_icon_restart),
                onConfirm = {
                    pendingIcon = null
                    val activity = context.findActivity()
                    if (activity != null && !DownloadTurn.busy) {
                        appIcon = picked
                        RestartActivity.switchIcon(activity, picked)
                    }
                },
                onDismiss = { pendingIcon = null }
            )
        }
    }

    if (accentPickerVisible) {
        AccentPickerDialog(
            accentName = accentName,
            onAccentChanged = onAccentChanged,
            onDismiss = { accentPickerVisible = false }
        )
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.

/** The launcher icon itself, as the home screen draws it, for the App icon row and picker. */
@Composable
private fun AppIconPreview(icon: AppIcon, size: androidx.compose.ui.unit.Dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val image = remember(icon, px) {
        runCatching {
            androidx.core.content.ContextCompat.getDrawable(context, icon.icon)
                ?.toBitmap(px, px)?.asImageBitmap()
        }.getOrNull()
    }
    image?.let { androidx.compose.foundation.Image(it, null, Modifier.size(size).clip(CircleShape)) }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
