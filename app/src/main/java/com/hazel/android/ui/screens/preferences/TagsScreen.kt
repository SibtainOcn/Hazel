package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.AutoTagRules
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.DownloadToasts
import com.hazel.android.ui.screens.history.TagActions
import com.hazel.android.ui.screens.history.rememberFileDeleter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything about tags in one place: how All Downloads shows them, auto tags, and the tags themselves. */
@Composable
fun TagsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val history by remember(context) { DownloadHistoryRepository.getHistory(context) }.collectAsState(initial = emptyList())
    val tagOrder by remember(context) { DownloadHistoryRepository.tagOrder(context) }.collectAsState(initial = emptyList())
    val tags = remember(history, tagOrder) { DownloadHistoryRepository.tagCounts(history, tagOrder) }
    val groupByTag by remember(context) { SettingsRepository.getHistoryGroupByTag(context) }.collectAsState(initial = false)
    val autoTags by remember(context) { SettingsRepository.getAutoTagRules(context) }.collectAsState(initial = AutoTagRules())
    val setAutoTags: ((AutoTagRules) -> AutoTagRules) -> Unit = { change -> scope.launch { SettingsRepository.updateAutoTagRules(context, change) } }
    var tagMenu by remember { mutableStateOf<String?>(null) }
    var scopeSheet by remember { mutableStateOf<AutoTagScope?>(null) }
    val suggestions by produceState(emptyList<String>() to emptyList<String>(), history) {
        value = withContext(Dispatchers.Default) { authorSuggestions(history) to siteSuggestions(history) }
    }
    val hiding by remember(context) { DownloadHistoryRepository.hidingTags(context) }.collectAsState(initial = emptySet())
    val deleteFiles = rememberFileDeleter(emptyMap()) { text, _ -> DownloadToasts.say(context, text) }

    SettingsScreen(title = stringResource(R.string.history_tags_title), onBack = onBack) {
        ConnectedRows(listOf {
            SwitchSettingRow(
                icon = Icons.Filled.ViewCarousel,
                title = stringResource(R.string.history_group_by_tag),
                summary = stringResource(R.string.tags_group_by_description),
                checked = groupByTag,
                onCheckedChange = { on -> scope.launch { SettingsRepository.setHistoryGroupByTag(context, on) } }
            )
        })

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSection(
            title = stringResource(R.string.auto_tag_title),
            rows = listOf(
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Person,
                        title = stringResource(R.string.auto_tag_author),
                        summary = stringResource(R.string.auto_tag_author_description),
                        checked = autoTags.author,
                        onCheckedChange = { on -> setAutoTags { it.copy(author = on) } },
                        footer = if (autoTags.author) {
                            {
                                AutoTagScopePill(
                                    text = if (autoTags.authors.isEmpty()) stringResource(R.string.auto_tag_scope_all_authors)
                                    else pluralStringResource(R.plurals.auto_tag_scope_authors, autoTags.authors.size, autoTags.authors.size),
                                    onClick = { scopeSheet = AutoTagScope.AUTHOR }
                                )
                            }
                        } else null
                    )
                },
                {
                    SwitchSettingRow(
                        icon = Icons.Filled.Public,
                        title = stringResource(R.string.auto_tag_site),
                        summary = stringResource(R.string.auto_tag_site_description),
                        checked = autoTags.site,
                        onCheckedChange = { on -> setAutoTags { it.copy(site = on) } },
                        footer = if (autoTags.site) {
                            {
                                AutoTagScopePill(
                                    text = if (autoTags.sites.isEmpty()) stringResource(R.string.auto_tag_scope_all_sites)
                                    else pluralStringResource(R.plurals.auto_tag_scope_sites, autoTags.sites.size, autoTags.sites.size),
                                    onClick = { scopeSheet = AutoTagScope.SITE }
                                )
                            }
                        } else null
                    )
                }
            )
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (tags.isEmpty()) {
            Text(
                stringResource(R.string.tags_yours_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp, start = 4.dp)
            )
            Text(
                stringResource(R.string.tags_yours_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            SettingsSection(
                title = stringResource(R.string.tags_yours_title),
                rows = tags.map { (tag, count) ->
                    {
                        val hides = tag.lowercase() in hiding
                        val countText = pluralStringResource(R.plurals.history_group_count, count, count)
                        ActionSettingRow(
                            icon = if (hides) Icons.Filled.HideImage else Icons.Filled.Sell,
                            title = tag,
                            summary = if (hides) stringResource(R.string.tags_row_hides, countText) else countText,
                            onClick = { tagMenu = tag }
                        )
                    }
                }
            )
        }
    }

    scopeSheet?.let { scope ->
        val site = scope == AutoTagScope.SITE
        AutoTagScopeSheet(
            scope = scope,
            chosen = if (site) autoTags.sites else autoTags.authors,
            suggestions = if (site) suggestions.second else suggestions.first,
            onSave = { chosen ->
                setAutoTags { if (site) it.copy(sites = chosen) else it.copy(authors = chosen) }
                scopeSheet = null
            },
            onDismiss = { scopeSheet = null }
        )
    }

    tagMenu?.let { tag ->
        TagActions(
            tag = tag,
            history = history,
            presence = emptyMap(),
            scope = scope,
            deleteFiles = deleteFiles,
            onDismiss = { tagMenu = null }
        )
    }
}
