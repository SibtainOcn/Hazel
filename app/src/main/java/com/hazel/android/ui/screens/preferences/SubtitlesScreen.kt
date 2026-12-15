package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.download.BurnLanguagePref
import com.hazel.android.download.DownloadOptions
import com.hazel.android.download.SubBox
import com.hazel.android.download.SubColor
import com.hazel.android.download.SubLook
import com.hazel.android.download.SubSize
import com.hazel.android.download.languageLabel
import com.hazel.android.ui.components.FlatChip
import com.hazel.android.ui.components.SoftIconButton
import com.hazel.android.ui.screens.download.subLangMatches
import com.hazel.android.ui.screens.download.subLanguageKeys
import com.hazel.android.ui.theme.glassScreen

private enum class SubtitlesDialog { NONE, BURN_LANGUAGE, COLOR, BOX, SIZE, LANGUAGES }

/**
 * Every subtitle setting on one screen, opened from Processing and from the download sheets.
 * The settings are shared, so a change here is what both open with next. Burning is the one
 * per-download choice: [burn] and [onBurnChange] say whose it is; null [burn] (audio) hides it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubtitlesScreen(
    options: DownloadOptions,
    onUpdate: ((DownloadOptions) -> DownloadOptions) -> Unit,
    onDismiss: () -> Unit,
    burn: Boolean?,
    onBurnChange: (Boolean) -> Unit,
    burnLanguage: String,
    /** The sheet's own track picker; null picks the Burn language setting here. */
    onBurnLanguage: (() -> Unit)? = null,
    burnLanguageEnabled: Boolean = true,
    /** The link's uploaded subtitle keys, offered as chips when it has been read. */
    available: List<String> = emptyList(),
    /** Its spoken-language auto captions. */
    availableAuto: List<String> = emptyList()
) {
    var dialog by rememberSaveable { mutableStateOf(SubtitlesDialog.NONE) }
    val close = { dialog = SubtitlesDialog.NONE }
    val burning = burn == true && !options.splitByChapters
    val color = options.subColorPref
    val box = options.subBoxPref
    val size = options.subSizePref

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize().glassScreen(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Header(onDismiss)

                if (burn != null) {
                    SettingsSection(
                        title = stringResource(R.string.subtitles_section_burn),
                        rows = listOf(
                            {
                                SwitchSettingRow(
                                    icon = Icons.Filled.Layers,
                                    title = stringResource(R.string.options_subtitles_burn),
                                    summary = if (options.splitByChapters) stringResource(R.string.options_subtitles_burn_split)
                                    else stringResource(R.string.options_subtitles_burn_hint),
                                    checked = burning,
                                    enabled = !options.splitByChapters,
                                    onCheckedChange = onBurnChange
                                )
                            },
                            {
                                ValueSettingRow(
                                    icon = Icons.Filled.Translate,
                                    title = stringResource(R.string.burn_language_title),
                                    value = burnLanguage,
                                    enabled = burning && burnLanguageEnabled,
                                    onClick = onBurnLanguage ?: { dialog = SubtitlesDialog.BURN_LANGUAGE }
                                )
                            }
                        )
                    )

                    SettingsSection(
                        title = stringResource(R.string.subtitles_section_style),
                        rows = listOf(
                            { StylePreview(color, box, size) },
                            {
                                LookPicker(SubLook.of(color, box)) { look ->
                                    onUpdate { it.copy(subColor = look.color!!.name, subBox = look.box!!.name) }
                                }
                            },
                            {
                                ValueSettingRow(
                                    icon = Icons.Filled.FormatColorText,
                                    title = stringResource(R.string.subtitles_text_color),
                                    value = colorLabel(color),
                                    onClick = { dialog = SubtitlesDialog.COLOR },
                                    trailing = { Swatch(textColor(color)) }
                                )
                            },
                            {
                                ValueSettingRow(
                                    icon = Icons.Filled.FormatColorFill,
                                    title = stringResource(R.string.subtitles_background),
                                    value = boxLabel(box),
                                    onClick = { dialog = SubtitlesDialog.BOX },
                                    trailing = { Swatch(boxSwatch(box)) }
                                )
                            },
                            {
                                ValueSettingRow(
                                    icon = Icons.Filled.FormatSize,
                                    title = stringResource(R.string.subtitles_text_size),
                                    value = sizeLabel(size),
                                    onClick = { dialog = SubtitlesDialog.SIZE }
                                )
                            }
                        )
                    )
                }

                SettingsSection(
                    title = stringResource(R.string.subtitles_section_files),
                    rows = listOf(
                        {
                            SwitchSettingRow(
                                icon = Icons.Filled.ClosedCaption,
                                title = stringResource(R.string.options_subtitles_embed),
                                summary = stringResource(R.string.options_subtitles_embed_burning).takeIf { burning },
                                checked = options.embedSubs,
                                enabled = !burning,
                                onCheckedChange = { on -> onUpdate { it.copy(embedSubs = on) } }
                            )
                        },
                        {
                            SwitchSettingRow(
                                icon = Icons.Filled.Delete,
                                title = stringResource(R.string.processing_delete_subs),
                                summary = stringResource(R.string.processing_delete_subs_summary),
                                checked = options.deleteSubsAfterEmbed,
                                enabled = options.embedSubs && !burning && !options.writeSubs,
                                onCheckedChange = { on -> onUpdate { it.copy(deleteSubsAfterEmbed = on) } }
                            )
                        },
                        {
                            SwitchSettingRow(
                                icon = Icons.Filled.Save,
                                title = stringResource(R.string.options_subtitles_save),
                                checked = options.writeSubs,
                                onCheckedChange = { on -> onUpdate { it.copy(writeSubs = on) } }
                            )
                        },
                        {
                            SwitchSettingRow(
                                icon = Icons.Filled.Subtitles,
                                title = stringResource(R.string.options_subtitles_save_auto),
                                checked = options.writeAutoSubs,
                                onCheckedChange = { on -> onUpdate { it.copy(writeAutoSubs = on) } }
                            )
                        }
                    )
                )

                SettingsSection(
                    title = stringResource(R.string.subtitles_section_languages),
                    rows = buildList {
                        add {
                            ValueSettingRow(
                                icon = Icons.Filled.Language,
                                title = stringResource(R.string.options_subtitles_languages_title),
                                value = subtitleLanguagesLabel(options.subLanguages),
                                onClick = { dialog = SubtitlesDialog.LANGUAGES }
                            )
                        }
                        if (available.isNotEmpty() || availableAuto.isNotEmpty()) {
                            add { LinkLanguages(options.subLanguages, available, availableAuto) { next -> onUpdate { it.copy(subLanguages = next) } } }
                        }
                    }
                )
            }
        }
    }

    when (dialog) {
        SubtitlesDialog.NONE -> Unit
        SubtitlesDialog.BURN_LANGUAGE -> SingleChoiceDialog(
            title = stringResource(R.string.burn_language_title),
            choices = BurnLanguagePref.entries.map { it to burnLanguageLabel(it) },
            selected = options.burnLanguagePref,
            onSelect = { pref -> onUpdate { it.copy(burnLanguage = pref.name) }; close() },
            onDismiss = close
        )
        SubtitlesDialog.COLOR -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_text_color),
            choices = SubColor.entries.map { it to colorLabel(it) },
            selected = color,
            onSelect = { c -> onUpdate { it.copy(subColor = c.name) }; close() },
            onDismiss = close,
            leading = { Swatch(textColor(it)) }
        )
        SubtitlesDialog.BOX -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_background),
            choices = SubBox.entries.map { it to boxLabel(it) },
            selected = box,
            onSelect = { b -> onUpdate { it.copy(subBox = b.name) }; close() },
            onDismiss = close,
            leading = { Swatch(boxSwatch(it)) }
        )
        SubtitlesDialog.SIZE -> SingleChoiceDialog(
            title = stringResource(R.string.subtitles_text_size),
            choices = SubSize.entries.map { it to sizeLabel(it) },
            selected = size,
            onSelect = { s -> onUpdate { it.copy(subSize = s.name) }; close() },
            onDismiss = close
        )
        SubtitlesDialog.LANGUAGES -> {
            val (known, custom) = remember(options.subLanguages) { splitSubtitleSelector(options.subLanguages) }
            MultiChoiceDialog(
                title = stringResource(R.string.options_subtitles_languages_title),
                choices = subtitleChoices(stringResource(R.string.processing_sub_original)),
                selected = known,
                onConfirm = { ticked ->
                    val selector = buildSubtitleSelector(ticked, custom)
                    onUpdate { it.copy(subLanguages = selector) }
                    close()
                },
                onDismiss = close
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Header(onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        SoftIconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBackIos,
                contentDescription = stringResource(R.string.settings_back),
                modifier = Modifier.size(20.dp).padding(start = 4.dp)
            )
        }
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie7Sided.toShape())
                    .background(MaterialTheme.colorScheme.onSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                stringResource(R.string.options_subtitles_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** A frame with a line drawn the way a burn will draw it, sized as libass sizes it by height. */
@Composable
private fun StylePreview(color: SubColor, box: SubBox, size: SubSize) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3A6073), Color(0xFF16222A), Color(0xFF0B0F14)))),
        contentAlignment = Alignment.BottomCenter
    ) {
        val fontSize = with(LocalDensity.current) { (maxHeight * (16f * size.scale.toFloat() / 288f) * 0.82f).toSp() }
        SubtitleSample(
            text = stringResource(R.string.subtitles_preview_text),
            color = color,
            box = box,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize, lineHeight = fontSize * 1.15f),
            modifier = Modifier.padding(bottom = maxHeight * 0.06f, start = 12.dp, end = 12.dp)
        )
    }
}

@Composable
private fun SubtitleSample(text: String, color: SubColor, box: SubBox, style: TextStyle, modifier: Modifier = Modifier) {
    val fill = textColor(color)
    Box(
        modifier = modifier.then(
            if (box == SubBox.NONE) Modifier else Modifier.background(boxColor(box), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp)
        )
    ) {
        if (box == SubBox.NONE) {
            Text(text, style = style.copy(drawStyle = Stroke(width = 4f)), color = Color.Black, textAlign = TextAlign.Center)
        }
        Text(text, style = style, color = fill, textAlign = TextAlign.Center)
    }
}

/** The ready-made looks as small tiles, the one in use marked by the accent. */
@Composable
private fun LookPicker(current: SubLook, onPick: (SubLook) -> Unit) {
    val looks = remember { SubLook.entries.filter { it != SubLook.CUSTOM } }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
        val columns = if ((maxWidth - 24.dp) / looks.size >= 76.dp * fontScale.coerceAtLeast(1f)) looks.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            looks.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { look -> LookTile(look, look == current, { onPick(look) }, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

@Composable
private fun LookTile(look: SubLook, chosen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF263238))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            SubtitleSample("Aa", look.color!!, look.box!!, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            lookLabel(look),
            style = MaterialTheme.typography.labelMedium,
            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The link's own tracks as chips; a tap adds or removes that key in the languages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkLanguages(
    selector: String,
    available: List<String>,
    availableAuto: List<String>,
    onChange: (String) -> Unit
) {
    val resources = LocalResources.current
    val chips = remember(available, availableAuto, resources) {
        available.map { it to subtitleName(it) } +
            availableAuto.filterNot { it in available }.map {
                it to resources.getString(R.string.options_subtitles_auto_caption, subtitleName(it.removeSuffix("-orig")))
            }
    }
    val tokens = remember(selector) { subLanguageKeys(selector) }
    val chosen = remember(tokens, chips) { chips.map { it.first }.filter { key -> tokens.any { subLangMatches(it, key) } }.toSet() }
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            stringResource(R.string.subtitles_on_this_link),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { (key, label) ->
                FlatChip(
                    label = label,
                    selected = key in chosen,
                    compact = true,
                    onClick = {
                        val next = if (key in chosen) tokens.filterNot { subLangMatches(it, key) } else tokens + key
                        onChange(next.joinToString(",").ifBlank { DownloadOptions.DEFAULT_SUB_LANGUAGES })
                    }
                )
            }
        }
    }
}

@Composable
private fun Swatch(fill: Color) {
    Box(modifier = Modifier.size(22.dp).background(fill, CircleShape))
}

@Composable
private fun boxSwatch(box: SubBox): Color =
    if (box == SubBox.NONE) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else boxColor(box).compositeOver(VIDEO_TONE)

private val VIDEO_TONE = Color(0xFF6E7F8F)

private fun textColor(color: SubColor): Color = Color(0xFF000000 or color.rgb.toLong())

private fun boxColor(box: SubBox): Color =
    if (box == SubBox.NONE) Color.Transparent else Color((box.alpha.toLong() shl 24) or box.rgb.toLong())

private fun subtitleName(key: String): String =
    java.util.Locale.forLanguageTag(key).getDisplayName(java.util.Locale.getDefault())
        .takeIf { it.isNotBlank() && !it.equals(key, ignoreCase = true) } ?: key

@Composable
internal fun lookLabel(look: SubLook): String = stringResource(
    when (look) {
        SubLook.CYAN_BOX -> R.string.subtitles_color_cyan
        SubLook.WHITE_BOX -> R.string.subtitles_color_white
        SubLook.CLASSIC -> R.string.subtitles_look_classic
        SubLook.YELLOW -> R.string.subtitles_color_yellow
        SubLook.CUSTOM -> R.string.subtitles_look_custom
    }
)

@Composable
private fun colorLabel(color: SubColor): String = stringResource(
    when (color) {
        SubColor.WHITE -> R.string.subtitles_color_white
        SubColor.CYAN -> R.string.subtitles_color_cyan
        SubColor.YELLOW -> R.string.subtitles_color_yellow
        SubColor.GREEN -> R.string.subtitles_color_green
        SubColor.PINK -> R.string.subtitles_color_pink
    }
)

@Composable
private fun boxLabel(box: SubBox): String = stringResource(
    when (box) {
        SubBox.NONE -> R.string.subtitles_box_none
        SubBox.DARK -> R.string.subtitles_box_dark
        SubBox.BLACK -> R.string.subtitles_box_black
        SubBox.NAVY -> R.string.subtitles_box_navy
        SubBox.TEAL -> R.string.subtitles_box_teal
    }
)

@Composable
private fun sizeLabel(size: SubSize): String = stringResource(
    when (size) {
        SubSize.SMALL -> R.string.subtitles_size_small
        SubSize.MEDIUM -> R.string.subtitles_size_medium
        SubSize.LARGE -> R.string.subtitles_size_large
    }
)

/** One line for the Processing row: what happens to subtitles, burn first. */
@Composable
internal fun subtitlesSummary(options: DownloadOptions): String {
    val parts = buildList {
        if (options.burnsSubtitles) add(stringResource(R.string.subtitles_summary_burn, lookLabel(SubLook.of(options.subColorPref, options.subBoxPref))))
        if (options.embedsSubtitles) add(stringResource(R.string.subtitles_summary_embed))
        if (options.writeSubs || options.writeAutoSubs) add(stringResource(R.string.subtitles_summary_save))
    }
    return parts.joinToString(" · ").ifEmpty { stringResource(R.string.subtitles_summary_off) }
}

@Composable
internal fun burnLanguageLabel(pref: BurnLanguagePref): String = stringResource(
    when (pref) {
        BurnLanguagePref.ORIGINAL -> R.string.burn_language_original
        BurnLanguagePref.ENGLISH -> R.string.burn_language_english
        BurnLanguagePref.APP -> R.string.burn_language_app
    }
)

// ── Subtitle languages ──
//
// yt-dlp takes subtitle languages as a comma separated list of patterns, matched against
// whole track names without regard to case. A language is written as itself and its
// regional forms by name ("en", "en-US", "en-GB"). A wildcard such as "en-.*" cannot be used
// for those: YouTube names a machine translation "<from>-<to>", so "en-de" is English
// subtitles translated into German, and matching ignores case, so nothing but naming the
// regions tells the two apart. The original-language track of automatic captions is
// ".*-orig".

private const val ORIGINAL_TRACK = ".*-orig"

private fun subtitleChoices(originalLabel: String): List<Pair<String, String>> =
    listOf(ORIGINAL_TRACK to originalLabel) + COMMON_LANGUAGES.map { it to languageLabel(it) }

private fun patternsFor(code: String): List<String> =
    if (code == ORIGINAL_TRACK) listOf(code) else listOf(code) + (REGIONS[code] ?: emptyList()).map { "$code-$it" }

/** The regional forms sources use for a language, where it has any in common use. */
private val REGIONS = mapOf(
    "en" to listOf("US", "GB", "IN", "CA", "AU"),
    "es" to listOf("ES", "419", "MX", "US"),
    "pt" to listOf("BR", "PT"),
    "fr" to listOf("FR", "CA"),
    "de" to listOf("DE"),
    "zh" to listOf("Hans", "Hant", "CN", "TW", "HK"),
    "hi" to listOf("IN"),
    "ar" to listOf("SA", "EG")
)

/**
 * Reads a stored selector back into the languages this screen offers, and whatever else it
 * held (typed in the download sheet), which is kept as it is.
 */
private fun splitSubtitleSelector(selector: String): Pair<Set<String>, List<String>> {
    val parts = selector.split(',').map { it.trim() }.filter { it.isNotBlank() }
    val offered = subtitleChoices("").map { it.first }
    val known = offered.filter { code -> code in parts }.toSet()
    val covered = known.flatMap(::patternsFor).toSet()
    val custom = parts.filter { it !in covered && it !in offered }
    return known to custom
}

private fun buildSubtitleSelector(ticked: Set<String>, custom: List<String>): String {
    val offered = subtitleChoices("").map { it.first }
    val patterns = offered.filter { it in ticked }.flatMap(::patternsFor) + custom
    return patterns.distinct().joinToString(",").ifBlank { DownloadOptions.DEFAULT_SUB_LANGUAGES }
}

@Composable
private fun subtitleLanguagesLabel(selector: String): String {
    val (known, custom) = splitSubtitleSelector(selector)
    val original = stringResource(R.string.processing_sub_original)
    val names = subtitleChoices(original).filter { it.first in known }.map { it.second } + custom
    return names.joinToString(", ")
}
