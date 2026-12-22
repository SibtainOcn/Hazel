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

package com.hazel.android.ui.theme

import com.hazel.android.ui.components.ProvideLoadingClock
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import com.hazel.android.ui.components.HapticGate
import androidx.core.view.WindowCompat

@Composable
fun HazelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentName: String = "Cyan",
    glass: Boolean = false,
    glassStyle: GlassStyle = GlassStyle.DEFAULT,
    content: @Composable () -> Unit
) {
    val accent = AccentColors.find { it.name == accentName } ?: AccentColors.first()

    val baseScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent.dark,
            onPrimary = DarkBackground,
            primaryContainer = accent.containerDark,
            onPrimaryContainer = accent.dark,
            secondary = accent.dark.copy(alpha = 0.8f),
            // Every role a component may use is set; one left out shows Material's own violet.
            onSecondary = DarkBackground,
            secondaryContainer = accent.containerDark,
            onSecondaryContainer = accent.dark,
            tertiaryContainer = accent.containerDark,
            onTertiaryContainer = accent.dark,
            inversePrimary = accent.light,
            surfaceTint = accent.dark,
            tertiary = InfoBlue,
            background = DarkBackground,
            onBackground = DarkOnBackground,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            outlineVariant = DarkOutlineVariant,
            surfaceContainerLowest = DarkSurfaceContainerLowest,
            surfaceContainerLow = DarkSurfaceContainerLow,
            surfaceContainer = DarkSurfaceContainer,
            surfaceContainerHigh = DarkSurfaceContainerHigh,
            surfaceContainerHighest = DarkSurfaceContainerHighest,
            surfaceBright = DarkSurfaceContainerHighest,
            surfaceDim = DarkBackground,
            inverseSurface = DarkOnBackground,
            inverseOnSurface = DarkBackground,
            error = ErrorRed,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = accent.light,
            onPrimary = Color.White,
            primaryContainer = accent.containerLight,
            onPrimaryContainer = accent.light,
            secondary = accent.light.copy(alpha = 0.8f),
            onSecondary = Color.White,
            secondaryContainer = accent.containerLight,
            onSecondaryContainer = accent.light,
            tertiaryContainer = accent.containerLight,
            onTertiaryContainer = accent.light,
            inversePrimary = accent.dark,
            surfaceTint = accent.light,
            tertiary = InfoBlue,
            background = LightBackground,
            onBackground = LightOnBackground,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            outlineVariant = LightOutlineVariant,
            // Named one by one rather than left to Material's defaults, which derive their
            // light container tones from a violet neutral and pulled the search field and
            // the navigation bar away from the rest of the screen.
            surfaceContainerLowest = LightSurfaceContainerLowest,
            surfaceContainerLow = LightSurfaceContainerLow,
            surfaceContainer = LightSurfaceContainer,
            surfaceContainerHigh = LightSurfaceContainerHigh,
            surfaceContainerHighest = LightSurfaceContainerHighest,
            surfaceBright = LightSurfaceBright,
            surfaceDim = LightSurfaceDim,
            inverseSurface = LightInverseSurface,
            inverseOnSurface = LightInverseOnSurface,
            error = ErrorRedLight,
            onError = Color.White,
        )
    }

    val colorScheme = if (glass) baseScheme.toGlass(darkTheme) else baseScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val palette = glassPalette(glassStyle, darkTheme, if (darkTheme) accent.dark else accent.light)
    val context = androidx.compose.ui.platform.LocalContext.current
    val colourful by androidx.compose.runtime.remember(context) {
        com.hazel.android.data.SettingsRepository.isColourfulIcons(context)
    }.collectAsState(initial = false)
    CompositionLocalProvider(
        LocalColourfulIcons provides colourful,
        LocalGlass provides glass,
        LocalDarkTheme provides darkTheme,
        LocalGlassPalette provides palette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HazelTypography
        ) {
            // One loop for every loading placeholder under this theme, so a sheet and the
            // sheet it opens move together.
            HapticGate { ProvideLoadingClock(content) }
        }
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
