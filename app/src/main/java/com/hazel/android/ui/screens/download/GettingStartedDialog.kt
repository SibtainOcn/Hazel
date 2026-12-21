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

package com.hazel.android.ui.screens.download

import com.hazel.android.ui.components.rememberHaptics
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazel.android.ui.components.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.ui.components.AccentPickerDialog
import com.hazel.android.ui.components.ActionsRow
import com.hazel.android.ui.components.EqualWidthActions
import com.hazel.android.ui.components.GlassStylePickerDialog
import com.hazel.android.ui.components.GlassStyleSwatch
import com.hazel.android.ui.motion.M3Motion
import com.hazel.android.ui.theme.AccentColors
import com.hazel.android.ui.theme.GlassStyle
import com.hazel.android.ui.theme.LocalDarkTheme
import com.hazel.android.ui.theme.LocalGlass
import com.hazel.android.ui.theme.glassBackdrop
import com.hazel.android.update.HazelUpdater
import com.hazel.android.util.PermissionHelper
import android.app.Activity
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.text.style.TextOverflow
import com.hazel.android.ui.screens.preferences.LanguageScreen
import com.hazel.android.util.AppLocale
import kotlinx.coroutines.launch

/**
 * Getting-started onboarding stepper carousel, shown on first app launch.
 *
 * 8 slides introduce core capabilities:
 * 1. App language, picked in the language screen without leaving the guide
 * 2. Paste and Download
 * 3. Appearance (theme, accent, glass), saved as soon as it is picked
 * 4. Updates (notify, auto yt-dlp, auto Hazel, Wi-Fi only), saved as soon as switched
 * 5. Format Selection
 * 6. Share to Hazel
 * 7. Battery Optimization (Deny or Allow options of equal size)
 * 8. Notifications (Deny or Allow options of equal size)
 *
 * Follows the app theme: accent coloured Material 3 actions on the glass surface when glass is on.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GettingStartedDialog(
    onOpenBatterySettings: () -> Unit,
    onOpenShareMenu: () -> Unit,
    onOpenNotifications: () -> Unit,
    onDismiss: () -> Unit
) {
    // Saved, so coming back from Software update lands on the same step.
    var currentStep by rememberSaveable { mutableIntStateOf(1) }
    val totalSteps = TOTAL_STEPS
    val context = LocalContext.current
    val glass = LocalGlass.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    val slidePx = with(LocalDensity.current) { StepSlide.roundToPx() }
    val appearance = rememberAppearanceState()

    val dismissWithPermission: () -> Unit = {
        onDismiss()
        if (Build.VERSION.SDK_INT >= 33) {
            PermissionHelper.ensureNotificationPermission(context)
        }
    }
    val next: () -> Unit = { if (currentStep < totalSteps) currentStep++ }

    Dialog(
        onDismissRequest = dismissWithPermission,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .glassBackdrop(shape),
            shape = shape,
            color = colors.surfaceContainerHigh,
            shadowElevation = if (glass) 0.dp else 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ActionsRow(
                    modifier = Modifier.fillMaxWidth(),
                    start = {
                        Surface(shape = CircleShape, color = colors.primary.copy(alpha = 0.14f)) {
                            Text(
                                text = stringResource(R.string.guide_step_badge, currentStep, totalSteps),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = colors.primary
                            )
                        }
                    }
                ) {
                    TextButton(
                        onClick = dismissWithPermission,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                    ) {
                        Text(stringResource(R.string.guide_skip), fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                TallestStep(
                    sizers = listOf(
                        { AppearanceStep(appearance) },
                        { UpdatesStep() },
                        { ShareStep(onOpenShareMenu = {}) },
                        { LanguageStep() },
                        { NotificationsStep(onOpenNotifications = {}) },
                        { ToolsStep() },
                        { StepHeader(rememberVectorPainter(Icons.Rounded.BatteryChargingFull), MaterialShapes.Gem.toShape(), stringResource(R.string.guide_step4_title), stringResource(R.string.guide_step_battery_unrestricted)) }
                    )
                ) {
                AnimatedContent(
                    targetState = currentStep,
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(M3Motion.emphasized(StepMillis)) { dir * slidePx } +
                            fadeIn(tween(FadeInMillis, delayMillis = FadeOutMillis, easing = LinearOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(M3Motion.emphasized(StepMillis)) { -dir * slidePx } +
                                fadeOut(tween(FadeOutMillis, easing = FastOutLinearInEasing))) using
                            SizeTransform(clip = false) { _, _ -> snap() }
                    },
                    label = "guideStep"
                ) { step ->
                    if (step == APPEARANCE_STEP) {
                        AppearanceStep(appearance)
                    } else if (step == UPDATES_STEP) {
                        UpdatesStep()
                    } else if (step == SHARE_STEP) {
                        ShareStep(onOpenShareMenu)
                    } else if (step == LANGUAGE_STEP) {
                        LanguageStep()
                    } else if (step == NOTIFICATIONS_STEP) {
                        NotificationsStep(onOpenNotifications)
                    } else if (step == TOOLS_STEP) {
                        ToolsStep()
                    } else {
                        val data = stepData(step)
                        StepHeader(
                            icon = data.icon?.let { rememberVectorPainter(it) } ?: painterResource(data.iconRes),
                            shape = data.shape,
                            title = stringResource(data.titleRes),
                            description = stringResource(data.descRes)
                        )
                    }
                }
                }

                Spacer(modifier = Modifier.height(24.dp))

                StepDots(total = totalSteps, current = currentStep)

                Spacer(modifier = Modifier.height(20.dp))

                // layout-safe: an icon button beside one action that takes the rest of the row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = { if (currentStep > 1) currentStep-- },
                        enabled = currentStep > 1,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.surfaceContainerHighest,
                            contentColor = colors.onSurface
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.back),
                            contentDescription = stringResource(R.string.guide_back),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    when (currentStep) {
                        BATTERY_STEP -> DenyAllow(
                            modifier = Modifier.weight(1f),
                            onDeny = next,
                            onAllow = {
                                onOpenBatterySettings()
                                next()
                            }
                        )
                        totalSteps -> DenyAllow(
                            modifier = Modifier.weight(1f),
                            onDeny = onDismiss,
                            onAllow = dismissWithPermission
                        )
                        else -> Button(
                            onClick = next,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            contentPadding = ActionPadding
                        ) {
                            Text(
                                text = stringResource(R.string.guide_next),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                painter = painterResource(R.drawable.small_chevron),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StepDots(total: Int, current: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        for (i in 1..total) {
            val active = i == current
            val width by animateDpAsState(
                targetValue = if (active) 28.dp else 8.dp,
                animationSpec = M3Motion.emphasized(StepMillis),
                label = "dotWidth"
            )
            val dot by animateColorAsState(
                targetValue = if (active) colors.primary else colors.onSurface.copy(alpha = 0.16f),
                animationSpec = tween(StepMillis),
                label = "dotColor"
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(width)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
        }
    }
}

@Composable
private fun DenyAllow(modifier: Modifier, onDeny: () -> Unit, onAllow: () -> Unit) {
    EqualWidthActions(modifier = modifier, spacing = 10.dp) {
        OutlinedButton(
            onClick = onDeny,
            modifier = Modifier.height(48.dp),
            contentPadding = ActionPadding
        ) {
            Text(
                text = stringResource(R.string.guide_deny),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Button(
            onClick = onAllow,
            modifier = Modifier.height(48.dp),
            contentPadding = ActionPadding
        ) {
            Text(
                text = stringResource(R.string.guide_allow),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StepHeader(icon: Painter, shape: Shape, title: String, description: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        StepIcon(icon, shape)
        Spacer(modifier = Modifier.height(20.dp))
        StepTitle(title)
        Spacer(modifier = Modifier.height(8.dp))
        StepDescription(description, Modifier.heightIn(min = 50.dp))
    }
}

/** A step's icon on its M3 shape, which settles into place with a small turn. */
@Composable
private fun StepIcon(icon: Painter, shape: Shape, size: Dp = 96.dp) {
    val colors = MaterialTheme.colorScheme
    val settle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        settle.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    rotationZ = (1f - settle.value) * -60f
                    val s = 0.7f + 0.3f * settle.value
                    scaleX = s
                    scaleY = s
                }
                .clip(shape)
                .background(colors.primary.copy(alpha = 0.16f))
        )
        Icon(painter = icon, contentDescription = null, modifier = Modifier.size(size * 0.44f), tint = colors.primary)
    }
}

@Composable
internal fun StepTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        letterSpacing = (-0.5).sp
    )
}

@Composable
internal fun StepDescription(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        lineHeight = 18.sp,
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

internal const val StepMillis = 300
internal const val FadeOutMillis = 90
internal const val FadeInMillis = 210
internal val StepSlide = 30.dp
internal val ActionPadding = PaddingValues(horizontal = 16.dp)

/**
 * Appearance choices for the guide. Read once when the guide opens, and switches flip
 * at once on tap while the setting is saved in the background.
 */
internal class AppearanceState(
    dark: Boolean,
    glass: Boolean,
    val accent: () -> String,
    val styleKey: () -> String,
    val setDark: (Boolean) -> Unit,
    val setGlass: (Boolean) -> Unit,
    val setAccent: (String) -> Unit,
    val setStyle: (GlassStyle) -> Unit,
) {
    var dark by mutableStateOf(dark)
    var glass by mutableStateOf(glass)
}

@Composable
internal fun rememberAppearanceState(): AppearanceState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = LocalDarkTheme.current
    val glass = LocalGlass.current
    val accent by remember(context) { SettingsRepository.getAccentColor(context) }.collectAsState(initial = null)
    val styleKey by remember(context) { SettingsRepository.getGlassStyle(context) }.collectAsState(initial = null)
    val save: (suspend () -> Unit) -> Unit = { write -> scope.launch { runCatching { write() } } }
    return remember(context) {
        AppearanceState(
            dark = dark,
            glass = glass,
            accent = { accent ?: AccentColors.first().name },
            styleKey = { styleKey ?: GlassStyle.DEFAULT.key },
            setDark = { on -> save { SettingsRepository.setDarkTheme(context, on) } },
            setGlass = { on -> save { SettingsRepository.setGlassEnabled(context, on) } },
            setAccent = { name -> save { SettingsRepository.setAccentColor(context, name) } },
            setStyle = { style -> save { SettingsRepository.setGlassStyle(context, style.key) } },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun AppearanceStep(
    state: AppearanceState,
    title: String = stringResource(R.string.guide_step_appearance_title),
    description: String = "",
) {
    val colors = MaterialTheme.colorScheme
    val accent = state.accent()
    val style = GlassStyle.fromKey(state.styleKey())
    val accentColor = (AccentColors.find { it.name == accent } ?: AccentColors.first()).let {
        if (state.dark) it.dark else it.light
    }
    var accentPicker by remember { mutableStateOf(false) }
    var stylePicker by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(rememberVectorPainter(Icons.Rounded.Palette), MaterialShapes.Cookie9Sided.toShape(), size = 64.dp)
        Spacer(modifier = Modifier.height(12.dp))
        StepTitle(title)
        if (description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            StepDescription(description)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainerHighest)
        ) {
            ToggleRow(stringResource(R.string.appearance_dark_theme), Icons.Rounded.DarkMode, MaterialShapes.Cookie9Sided.toShape(), state.dark) { on ->
                state.dark = on
                state.setDark(on)
            }
            RowDivider()
            PickRow(stringResource(R.string.appearance_accent_color), Icons.Rounded.Palette, MaterialShapes.Clover4Leaf.toShape(),
                enabled = true, onClick = { accentPicker = true }) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(accentColor))
            }
            RowDivider()
            ToggleRow(stringResource(R.string.appearance_glass), Icons.Rounded.BlurOn, MaterialShapes.Sunny.toShape(), state.glass) { on ->
                state.glass = on
                state.setGlass(on)
            }
            RowDivider()
            PickRow(stringResource(R.string.glass_style_title), Icons.Rounded.AutoAwesome, MaterialShapes.Cookie6Sided.toShape(),
                enabled = state.glass, onClick = { stylePicker = true }) {
                GlassStyleSwatch(style, accent)
            }
        }
    }

    if (accentPicker) {
        AccentPickerDialog(
            accentName = accent,
            onAccentChanged = state.setAccent,
            onDismiss = { accentPicker = false }
        )
    }
    if (stylePicker) {
        GlassStylePickerDialog(
            current = style,
            accentName = accent,
            onPick = state.setStyle,
            onDismiss = { stylePicker = false }
        )
    }
}

/** How Hazel keeps itself current, the same two switches as on the Hazel update screen. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun UpdatesStep() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notify by remember(context) { com.hazel.android.update.UpdateNotice.HAZEL_NEW.flow(context) }.collectAsState(initial = false)
    val autoHazel by remember(context) { SettingsRepository.getHazelUpdateAutoDownload(context) }.collectAsState(initial = false)
    val autoYtDlp by remember(context) { SettingsRepository.getUpdateAutoDownload(context) }.collectAsState(initial = true)
    val wifiYtDlp by remember(context) { SettingsRepository.getUpdateWifiOnly(context) }.collectAsState(initial = false)
    val wifiHazel by remember(context) { SettingsRepository.getHazelUpdateWifiOnly(context) }.collectAsState(initial = false)
    val save: (suspend () -> Unit) -> Unit = { write -> scope.launch { runCatching { write() } } }
    val fdroid = remember { HazelUpdater.isFdroid() }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(rememberVectorPainter(Icons.Rounded.SystemUpdate), MaterialShapes.Cookie12Sided.toShape(), size = 64.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Spacer(modifier = Modifier.height(12.dp))
        StepTitle(stringResource(R.string.guide_step_updates_title))
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            ToggleRow(
                stringResource(R.string.guide_updates_notify), Icons.Rounded.NotificationsActive,
                MaterialShapes.Cookie9Sided.toShape(), notify
            ) { on ->
                if (on) PermissionHelper.ensureNotificationPermission(context)
                save { com.hazel.android.update.UpdateNotice.HAZEL_NEW.set(context, on) }
            }
            RowDivider()
            ToggleRow(
                stringResource(R.string.guide_updates_ytdlp), Icons.Rounded.CloudDownload,
                MaterialShapes.Cookie7Sided.toShape(), autoYtDlp
            ) { on -> save { SettingsRepository.setUpdateAutoDownload(context, on) } }
            // F-Droid installs are updated by F-Droid.
            if (!fdroid) {
                RowDivider()
                ToggleRow(
                    stringResource(R.string.guide_updates_hazel), Icons.Rounded.SystemUpdate,
                    MaterialShapes.Cookie6Sided.toShape(), autoHazel
                ) { on -> save { SettingsRepository.setHazelUpdateAutoDownload(context, on) } }
            }
            RowDivider()
            // One switch for both downloads; each screen still has its own.
            ToggleRow(
                stringResource(R.string.guide_updates_wifi), Icons.Rounded.Wifi,
                MaterialShapes.Cookie4Sided.toShape(), wifiYtDlp && (fdroid || wifiHazel)
            ) { on ->
                save {
                    SettingsRepository.setUpdateWifiOnly(context, on)
                    if (!fdroid) SettingsRepository.setHazelUpdateWifiOnly(context, on)
                }
            }
        }
    }
}

/** The tools for files already on the phone, as Preferences > Tools lists them. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ToolsStep() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(rememberVectorPainter(Icons.Rounded.Handyman), MaterialShapes.Flower.toShape(), size = 64.dp)
        Spacer(modifier = Modifier.height(16.dp))
        StepTitle(stringResource(R.string.tools_title))
        Spacer(modifier = Modifier.height(6.dp))
        StepDescription(stringResource(R.string.guide_tools_desc))
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            InfoRow(stringResource(R.string.preferences_converter), ImageVector.vectorResource(R.drawable.music), MaterialShapes.Cookie9Sided.toShape())
            RowDivider()
            InfoRow(stringResource(R.string.trimmer_row_title), Icons.Rounded.ContentCut, MaterialShapes.Cookie7Sided.toShape())
            RowDivider()
            InfoRow(stringResource(R.string.lyrics_tool_row), Icons.Rounded.Lyrics, MaterialShapes.Cookie6Sided.toShape())
        }
    }
}

/** Sharing into Hazel: its mark, what sharing does, and the way to the Share Menu screen. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ShareStep(onOpenShareMenu: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(painterResource(R.drawable.ic_hazel_bolt), MaterialShapes.Sunny.toShape(), size = 88.dp)
        Spacer(modifier = Modifier.height(16.dp))
        StepTitle(stringResource(R.string.guide_step_share_title))
        Spacer(modifier = Modifier.height(6.dp))
        StepDescription(stringResource(R.string.guide_share_from_apps))
        Spacer(modifier = Modifier.height(12.dp))
        StepDescription(stringResource(R.string.guide_share_customize))
        Spacer(modifier = Modifier.height(18.dp))
        StepPillButton(rememberVectorPainter(Icons.Rounded.Share), stringResource(R.string.preferences_share_menu), onOpenShareMenu)
    }
}

/** The welcome step: what Hazel is for, the language in use, and the language screen opened on top of the guide. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun LanguageStep() {
    val context = LocalContext.current
    var tag by rememberSaveable { mutableStateOf(AppLocale.tag(context)) }
    val label = remember(tag) { AppLocale.label(context) }
    var open by rememberSaveable { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(painterResource(R.drawable.ic_hazel_bolt), MaterialShapes.Cookie9Sided.toShape(), size = 88.dp)
        Spacer(modifier = Modifier.height(16.dp))
        StepTitle(stringResource(R.string.guide_welcome_title))
        Spacer(modifier = Modifier.height(6.dp))
        StepDescription(stringResource(R.string.guide_language_desc))
        Spacer(modifier = Modifier.height(18.dp))
        StepPillButton(rememberVectorPainter(Icons.Rounded.Translate), label) { open = true }
    }

    if (open) {
        LanguageScreen(
            current = tag,
            onConfirm = { picked ->
                open = false
                if (picked != tag) {
                    AppLocale.set(context, picked)
                    tag = picked
                    // Android 13 and later redraw in the new language by themselves.
                    if (Build.VERSION.SDK_INT < 33) (context as? Activity)?.recreate()
                }
            },
            onDismiss = { open = false }
        )
    }
}

/** Notifications: what Hazel tells you in the background, and the way to choose each kind. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun NotificationsStep(onOpenNotifications: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        StepIcon(rememberVectorPainter(Icons.Rounded.NotificationsActive), MaterialShapes.Cookie4Sided.toShape(), size = 88.dp)
        Spacer(modifier = Modifier.height(16.dp))
        StepTitle(stringResource(R.string.guide_step5_title))
        Spacer(modifier = Modifier.height(6.dp))
        StepDescription(stringResource(R.string.guide_step_notifications))
        Spacer(modifier = Modifier.height(18.dp))
        StepPillButton(rememberVectorPainter(Icons.Rounded.Tune), stringResource(R.string.guide_notifications_button), onOpenNotifications)
    }
}

/** A step's way to a screen or sheet: an accent-tinted pill with an icon, a label and a chevron. */
@Composable
private fun StepPillButton(icon: Painter, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = ActionPadding,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.primary.copy(alpha = 0.16f),
            contentColor = colors.primary
        )
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.width(6.dp))
        Icon(painterResource(R.drawable.small_chevron), contentDescription = null, modifier = Modifier.size(16.dp))
    }
}

/**
 * Sizes [content] to the tallest of [sizers], so every step uses the same card height. The
 * sizers are measured once per width, never drawn or touched, and dropped once measured.
 */
@Composable
private fun TallestStep(sizers: List<@Composable () -> Unit>, content: @Composable () -> Unit) {
    val measured = remember { IntArray(2) { -1 } }
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minHeight = 0)
        if (measured[0] != constraints.maxWidth) {
            measured[1] = sizers.mapIndexed { i, sizer ->
                subcompose("sizer$i", sizer).maxOfOrNull { it.measure(loose).height } ?: 0
            }.maxOrNull() ?: 0
            measured[0] = constraints.maxWidth
        }
        val tallest = measured[1]
        val placeables = subcompose("content", content).map { it.measure(loose) }
        val height = maxOf(tallest, placeables.maxOfOrNull { it.height } ?: 0)
        layout(constraints.maxWidth, height) {
            placeables.forEach { it.place(0, (height - it.height) / 2) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, icon: ImageVector, shape: Shape, checked: Boolean, onChange: (Boolean) -> Unit) {
    val toggle = rememberHaptics().toggled(onChange)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = toggle)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, shape)
        RowLabel(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun InfoRow(label: String, icon: ImageVector, shape: Shape) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, shape)
        RowLabel(label, Modifier.weight(1f))
    }
}

@Composable
private fun PickRow(
    label: String,
    icon: ImageVector,
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, shape)
        RowLabel(label, Modifier.weight(1f))
        trailing()
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            painter = painterResource(R.drawable.small_chevron),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RowIcon(icon: ImageVector, shape: Shape) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(end = 12.dp)
            .size(34.dp)
            .clip(shape)
            .background(colors.primary.copy(alpha = 0.16f))
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.primary)
    }
}

@Composable
private fun RowLabel(text: String, modifier: Modifier) {
    Text(
        text = text,
        // At the largest font a long word breaks at a syllable, not at whatever letter fits.
        style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

private data class StepInfo(
    val titleRes: Int,
    val descRes: Int,
    val shape: Shape,
    val icon: ImageVector? = null,
    val iconRes: Int = 0
)

private const val LANGUAGE_STEP = 1
private const val APPEARANCE_STEP = 3
private const val UPDATES_STEP = 4
private const val SHARE_STEP = 6
private const val TOOLS_STEP = 7
private const val BATTERY_STEP = 8
private const val NOTIFICATIONS_STEP = 9
private const val TOTAL_STEPS = 9

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun stepData(step: Int): StepInfo = when (step) {
    2 -> StepInfo(
        titleRes = R.string.guide_step1_title,
        descRes = R.string.guide_step_paste_link,
        shape = MaterialShapes.Cookie7Sided.toShape(),
        icon = Icons.Rounded.Link
    )
    5 -> StepInfo(
        titleRes = R.string.guide_step2_title,
        descRes = R.string.guide_step_pick_format,
        shape = MaterialShapes.Clover4Leaf.toShape(),
        icon = Icons.Rounded.VideoSettings
    )
    BATTERY_STEP -> StepInfo(
        titleRes = R.string.guide_step4_title,
        descRes = R.string.guide_step_battery_unrestricted,
        shape = MaterialShapes.Gem.toShape(),
        icon = Icons.Rounded.BatteryChargingFull
    )
    else -> stepData(2)
}

/**
 * Whether Android is already leaving this app alone in the background.
 *
 * A download is a long running network job, and outside this exemption the system stops it
 * shortly after the app loses the foreground, which the user experiences as downloads that
 * never finish.
 */
fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    return runCatching {
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
}

/**
 * Direct request to ignore battery optimizations, triggering the system grant dialog
 * directly on top of the app.
 *
 * Tested across min to max SDK. On devices that reject the direct prompt, falls back
 * gracefully to battery optimization settings and app details.
 */
fun openBatterySettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = android.net.Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = android.net.Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    for (intent in listOf(direct, fallback, appDetails)) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
