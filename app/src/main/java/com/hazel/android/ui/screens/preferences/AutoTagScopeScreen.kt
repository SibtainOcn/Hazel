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

import com.hazel.android.ui.components.rememberHaptics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.data.AutoTagRules
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.HistoryEntry
import com.hazel.android.ui.components.Dialog
import com.hazel.android.ui.components.DialogSystemBars
import com.hazel.android.ui.components.ExpressiveTextField
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.screens.cookies.SignInBrowser
import com.hazel.android.ui.screens.download.SheetDownloadPill
import com.hazel.android.ui.screens.history.rowShape
import com.hazel.android.ui.theme.LocalDarkTheme
import com.hazel.android.ui.theme.glassScreen

internal enum class AutoTagScope { AUTHOR, SITE }

internal const val AUTO_TAG_SUGGESTIONS = 6

/** Sites seen in [history], most used first, then common sites, up to [AUTO_TAG_SUGGESTIONS]. */
internal fun siteSuggestions(history: List<HistoryEntry>): List<String> {
    val seen = history.mapNotNull { AutoTagRules.siteKey(it.site) }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val common = SignInBrowser.QUICK_SITES.mapNotNull { (_, home) -> AutoTagRules.siteKey(home) }
    return (seen + common).distinct().take(AUTO_TAG_SUGGESTIONS)
}

/** Authors seen in [history], most used first, up to [AUTO_TAG_SUGGESTIONS]; none for a new user. */
internal fun authorSuggestions(history: List<HistoryEntry>): List<String> {
    val counts = LinkedHashMap<String, Pair<String, Int>>()
    for (entry in history) {
        val name = DownloadHistoryRepository.cleanTag(entry.author) ?: continue
        val key = name.lowercase()
        counts[key] = (counts[key]?.first ?: name) to ((counts[key]?.second ?: 0) + 1)
    }
    return counts.values.sortedByDescending { it.second }.take(AUTO_TAG_SUGGESTIONS).map { it.first }
}

/** The picked-state blue of the auto tag label, the same whatever the accent. */
private object PickBlue {
    val fill: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFF1B2A3F) else Color(0xFFD6E3FF)
    val ink: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFFA9C7FF) else Color(0xFF2B5C9E)
}

/** What a rule applies to, under its switch; opens [AutoTagScopeScreen]. */
@Composable
internal fun AutoTagScopePill(text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PickBlue.fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = PickBlue.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = PickBlue.ink,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Whether a rule tags every author or site, or only the chosen ones, as a full screen: the
 * field stays above the list so the keyboard never covers it, and long names wrap. [onSave]
 * gets an empty set for all; back leaves the rule unchanged.
 */
@Composable
internal fun AutoTagScopeScreen(
    scope: AutoTagScope,
    chosen: Set<String>,
    suggestions: List<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val site = scope == AutoTagScope.SITE
    val keyOf: (String) -> String? = if (site) AutoTagRules::siteKey else AutoTagRules::authorKey
    var only by remember { mutableStateOf(chosen.isNotEmpty()) }
    val picked = remember { mutableStateListOf<String>().apply { addAll(chosen) } }
    val added = remember { mutableStateListOf<String>() }
    val shown by remember(suggestions) {
        derivedStateOf {
            val kept = (added + chosen).distinctBy(keyOf)
            kept + suggestions.filter { s -> kept.none { keyOf(it) == keyOf(s) } }
                .take((AUTO_TAG_SUGGESTIONS - kept.size).coerceAtLeast(0))
        }
    }
    var field by remember { mutableStateOf("") }
    var fieldError by remember { mutableStateOf(false) }
    val names = remember { SignInBrowser.QUICK_SITES.associate { (name, home) -> AutoTagRules.siteKey(home) to name } }

    fun pickedKeys() = picked.mapNotNull(keyOf).toSet()
    fun addField(): Boolean {
        if (field.isBlank()) return true
        val value = if (site) AutoTagRules.siteKey(field) else DownloadHistoryRepository.cleanTag(field)
        if (value == null) {
            fieldError = true
            return false
        }
        val key = keyOf(value)
        if (shown.none { keyOf(it) == key }) added.add(0, value)
        if (key !in pickedKeys()) picked += value
        field = ""
        return true
    }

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
                    Text(
                        stringResource(if (site) R.string.auto_tag_site_sheet_title else R.string.auto_tag_author_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                    )
                    SheetDownloadPill(
                        label = stringResource(R.string.language_confirm),
                        icon = Icons.Filled.Check,
                        enabled = true,
                        onClick = {
                            if (!only) {
                                onSave(emptySet())
                            } else if (addField()) {
                                onSave(picked.toSet())
                            }
                        }
                    )
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) {
                    ScopeToggle(
                        allLabel = stringResource(if (site) R.string.auto_tag_scope_all_sites else R.string.auto_tag_scope_all_authors),
                        only = only,
                        onChange = { only = it }
                    )
                    if (only) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveTextField(
                            value = field,
                            onValueChange = {
                                field = it
                                fieldError = false
                            },
                            placeholder = {
                                Text(stringResource(if (site) R.string.auto_tag_site_field else R.string.auto_tag_author_field))
                            },
                            isError = fieldError,
                            supportingText = if (fieldError) {
                                { Text(stringResource(R.string.auto_tag_site_invalid)) }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (site) KeyboardType.Uri else KeyboardType.Text,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { addField() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (only && shown.isNotEmpty()) {
                    val pickedNow = pickedKeys()
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        item(key = "caption") {
                            Text(
                                stringResource(if (site) R.string.auto_tag_your_sites else R.string.auto_tag_from_downloads),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 5.dp)
                            )
                        }
                        itemsIndexed(shown, key = { _, value -> keyOf(value) ?: value }) { index, value ->
                            val key = keyOf(value).orEmpty()
                            val name = if (site) names[key] else null
                            val isPicked = key in pickedNow
                            ChoiceRow(
                                label = name ?: value,
                                description = if (name != null) key else null,
                                chosen = isPicked,
                                role = Role.Checkbox,
                                shape = rowShape(index, shown.size),
                                onClick = {
                                    if (isPicked) picked.removeAll { keyOf(it) == key } else picked += value
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeToggle(allLabel: String, only: Boolean, onChange: (Boolean) -> Unit) {
    val selectedTab = if (LocalDarkTheme.current) Color(0xFF0D0D0D) else Color.White
    val haptics = rememberHaptics()
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(4.dp)
    ) {
        listOf(false to allLabel, true to stringResource(R.string.auto_tag_scope_only)).forEach { (value, label) ->
            val chosen = value == only
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (chosen) selectedTab else Color.Transparent)
                    .selectable(selected = chosen, role = Role.RadioButton) { onChange(value); if (!chosen) haptics.pick() }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            )
        }
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
