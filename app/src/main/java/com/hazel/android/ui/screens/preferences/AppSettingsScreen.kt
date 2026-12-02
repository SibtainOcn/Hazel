package com.hazel.android.ui.screens.preferences

import android.app.Activity
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Movie
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import com.hazel.android.data.SettingsRepository
import com.hazel.android.util.DefaultPlayers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.hazel.android.ui.screens.download.GettingStartedDialog
import com.hazel.android.util.AppLocale

/** How the app looks and speaks: appearance, language, the players files open in and the first-launch guide. */
@Composable
fun AppSettingsScreen(
    onBack: () -> Unit,
    onNavigateToAppearance: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val context = LocalContext.current
    var languageOpen by remember { mutableStateOf(false) }
    // Saved, not remembered: on Android 13 and later the platform rebuilds the activity when
    // the language changes, and the note explaining the change must survive that.
    var languageChanged by rememberSaveable { mutableStateOf(false) }
    var languageTag by rememberSaveable { mutableStateOf(AppLocale.tag(context)) }
    val languageLabel = remember(languageTag) { AppLocale.label(context) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val audioPlayer by remember(context) { SettingsRepository.getDefaultPlayer(context, false) }.collectAsState(initial = "")
    val videoPlayer by remember(context) { SettingsRepository.getDefaultPlayer(context, true) }.collectAsState(initial = "")
    val builtIn = stringResource(R.string.default_player_builtin)
    val audioLabel by produceState(builtIn, audioPlayer, builtIn) {
        value = withContext(Dispatchers.IO) { DefaultPlayers.labelOf(context, audioPlayer) } ?: builtIn
    }
    val videoLabel by produceState(builtIn, videoPlayer, builtIn) {
        value = withContext(Dispatchers.IO) { DefaultPlayers.labelOf(context, videoPlayer) } ?: builtIn
    }
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }

    SettingsScreen(title = stringResource(R.string.preferences_app_settings), onBack = onBack) {
        ConnectedRows(listOf(
            { PreferenceRow(stringResource(R.string.preferences_appearance), Icons.Filled.Palette, onClick = onNavigateToAppearance) },
            {
                PreferenceRow(
                    stringResource(R.string.preferences_language),
                    Icons.Filled.Language,
                    supporting = languageLabel,
                    chevron = false,
                    onClick = { languageOpen = true }
                )
            },
            { ValueSettingRow(Icons.Filled.Headphones, stringResource(R.string.default_player_audio), audioLabel, onClick = { picking = false }) },
            { ValueSettingRow(Icons.Filled.Movie, stringResource(R.string.default_player_video), videoLabel, onClick = { picking = true }) },
            { PreferenceRow(stringResource(R.string.preferences_getting_started), Icons.Filled.Bolt, onClick = { guideOpen = true }) }
        ))
    }

    if (languageOpen) {
        LanguageSheet(
            current = languageTag,
            onConfirm = { tag ->
                languageOpen = false
                if (tag != languageTag) {
                    AppLocale.set(context, tag)
                    languageTag = tag
                    languageChanged = true
                }
            },
            onDismiss = { languageOpen = false }
        )
    }
    if (languageChanged) {
        LanguageChangedDialog(
            onDismiss = {
                languageChanged = false
                // Below Android 13 the new language takes effect on a rebuild.
                if (Build.VERSION.SDK_INT < 33) (context as? Activity)?.recreate()
            }
        )
    }
    picking?.let { video ->
        // Hazel is listed at once; the installed players join once the list is read.
        val apps by produceState(emptyList<DefaultPlayers.App>(), video) {
            value = withContext(Dispatchers.IO) { DefaultPlayers.installed(context, video) }
        }
        val current = if (video) videoPlayer else audioPlayer
        SingleChoiceDialog(
            title = stringResource(if (video) R.string.default_player_video else R.string.default_player_audio),
            choices = listOf("" to builtIn) + apps.map { it.packageName to it.label },
            selected = current.takeIf { pkg -> pkg.isEmpty() || apps.any { it.packageName == pkg } } ?: "",
            onSelect = { pkg ->
                picking = null
                scope.launch { SettingsRepository.setDefaultPlayer(context, video, pkg) }
            },
            onDismiss = { picking = null }
        )
    }
    if (guideOpen) {
        GettingStartedDialog(onOpenBatterySettings = onOpenBatterySettings, onDismiss = { guideOpen = false })
    }
}
