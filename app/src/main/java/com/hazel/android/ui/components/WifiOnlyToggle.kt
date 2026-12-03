package com.hazel.android.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.ui.screens.download.StatusToastState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The Wi-Fi only download setting, the same one as in Downloads settings; off unless turned on. */
@Composable
fun rememberWifiOnly(): State<Boolean> {
    val context = LocalContext.current
    return remember(context) { SettingsRepository.getWifiOnly(context) }.collectAsState(initial = false)
}

/** Flips Wi-Fi only and says which way it went in the screen's pill toast. */
fun toggleWifiOnly(context: Context, scope: CoroutineScope, on: Boolean, toast: StatusToastState) {
    val next = !on
    toast.show(context.getString(if (next) R.string.wifi_only_toast_on else R.string.wifi_only_toast_off))
    scope.launch { runCatching { SettingsRepository.setWifiOnly(context, next) } }
}
