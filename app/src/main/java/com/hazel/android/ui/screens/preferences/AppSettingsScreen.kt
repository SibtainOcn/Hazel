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
import com.hazel.android.ui.screens.download.GettingStartedDialog
import com.hazel.android.util.AppLocale

/** How the app looks and speaks: appearance, language and the first-launch guide. */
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
    if (guideOpen) {
        GettingStartedDialog(onOpenBatterySettings = onOpenBatterySettings, onDismiss = { guideOpen = false })
    }
}
