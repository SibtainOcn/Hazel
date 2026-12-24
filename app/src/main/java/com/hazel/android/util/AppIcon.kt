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

package com.hazel.android.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.hazel.android.R

/**
 * Which icon Hazel shows on the home screen and in the share menu. Each icon has its own
 * launcher entry and its own share entries in the manifest; exactly one set is on, and
 * the package manager's own state is the only record of which one, so nothing needs saving or
 * backing up. The same holds for share entries the user hid: a hidden entry is simply off,
 * and changing the icon carries that over.
 */
enum class AppIcon(private val suffix: String, private val launcher: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    CLASSIC("", "MainActivity", R.string.app_icon_classic, R.mipmap.ic_launcher),
    WHITE("White", "LauncherWhite", R.string.app_icon_white, R.mipmap.ic_launcher_white),
    GLASS("Glass", "LauncherGlass", R.string.app_icon_glass, R.mipmap.ic_launcher_glass);

    /** The launcher entry this icon uses, for shortcuts that must belong to the shown one. */
    fun launcherComponent(context: Context) = component(context, launcher)

    /** This icon's entry for one share target ([SHARE_TARGETS]). */
    fun shareComponent(context: Context, target: String) = component(context, target + suffix)

    private fun components(context: Context) =
        listOf(launcherComponent(context)) + SHARE_TARGETS.map { shareComponent(context, it) }

    /** Whether this icon's entry for [target] is on; classic entries are on unless turned off, except those outside [DEFAULT_SHOWN]. */
    private fun isOn(context: Context, target: String) =
        isOn(context.packageManager.getComponentEnabledSetting(shareComponent(context, target)), this == CLASSIC && target in DEFAULT_SHOWN)

    // Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.

    companion object {
        /** Component classes live under the code's package, which is not the app id on every build. */
        private const val NAMESPACE = "com.hazel.android"

        const val VIDEO = "VideoShareActivity"
        const val INSTANT = "InstantShareActivity"
        const val INSTANT_AUDIO = "InstantAudioShareActivity"
        const val GALLERY = "GalleryShareActivity"
        const val INSTANT_GALLERY = "InstantGalleryShareActivity"
        const val ADAPTIVE = "AdaptiveShareActivity"
        const val SAVE = "SaveShareActivity"
        val SHARE_TARGETS = listOf(VIDEO, INSTANT, INSTANT_AUDIO, GALLERY, INSTANT_GALLERY, ADAPTIVE, SAVE)

        /** What shows on a fresh install: every entry but Instant Audio, Adaptive and Save to Hazel, which are turned on by hand. */
        private val DEFAULT_SHOWN = setOf(VIDEO, INSTANT, GALLERY, INSTANT_GALLERY)

        /** A component state read as on or off; the default is what the manifest says. */
        internal fun isOn(state: Int, onByDefault: Boolean) = when (state) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> onByDefault
            else -> false
        }

        private fun set(context: Context, component: ComponentName, on: Boolean) =
            context.packageManager.setComponentEnabledSetting(
                component,
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )

        /** The share entries that show in the share menu now. */
        fun shownTargets(context: Context): Set<String> {
            val icon = current(context)
            return SHARE_TARGETS.filterTo(mutableSetOf()) { icon.isOn(context, it) }
        }

        /**
         * Shows or hides one share entry. The last shown one is never hidden, so Hazel always
         * stays in the share menu. Returns whether the entry is now as asked.
         */
        fun setShown(context: Context, target: String, shown: Boolean): Boolean {
            if (target !in SHARE_TARGETS) return false
            if (!shown && shownTargets(context) == setOf(target)) return false
            return runCatching { set(context, current(context).shareComponent(context, target), shown) }.isSuccess
        }

        private fun component(context: Context, name: String) = ComponentName(context.packageName, "$NAMESPACE.$name")

        /** A share entry's base name, whichever icon it belongs to. */
        fun baseName(className: String): String {
            val name = className.substringAfterLast('.')
            return entries.firstNotNullOfOrNull { icon ->
                icon.suffix.takeIf { it.isNotEmpty() && name.endsWith(it) }?.let { name.removeSuffix(it) }
            } ?: name
        }

        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull { icon ->
                isOn(pm.getComponentEnabledSetting(icon.launcherComponent(context)), icon == CLASSIC)
            } ?: CLASSIC
        }

        /**
         * Shows [icon] and hides the others. The new set is turned on before the old one is
         * turned off, so there is never a moment without a launcher entry; share entries the
         * user hid stay hidden. The app is not stopped here; [RestartActivity] restarts it.
         */
        fun apply(context: Context, icon: AppIcon) {
            val shown = shownTargets(context).ifEmpty { DEFAULT_SHOWN }
            set(context, icon.launcherComponent(context), true)
            SHARE_TARGETS.forEach { set(context, icon.shareComponent(context, it), it in shown) }
            entries.filter { it != icon }.forEach { other -> other.components(context).forEach { set(context, it, false) } }
        }
    }
}
