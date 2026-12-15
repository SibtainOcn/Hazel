package com.hazel.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.hazel.android.ui.theme.LocalDarkTheme

/**
 * Inside a full-screen dialog: status and navigation bar icons dark on a light theme, as the
 * activity's are. A dialog has its own window, which would otherwise keep light icons.
 */
@Composable
fun DialogSystemBars() {
    val view = LocalView.current
    val dark = LocalDarkTheme.current
    SideEffect {
        val window = ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}
