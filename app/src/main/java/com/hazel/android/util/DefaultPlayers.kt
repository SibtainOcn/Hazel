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

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The app a downloaded file opens in: Hazel's own unless the user picked another app for
 * that kind. A picked app that is gone or refuses the file falls back to Hazel's own.
 */
object DefaultPlayers {
    enum class Kind(val wildcard: String) {
        AUDIO("audio/*"), VIDEO("video/*"), IMAGE("image/*");

        companion object {
            fun of(mimeType: String): Kind = when {
                mimeType.startsWith("video/") -> VIDEO
                mimeType.startsWith("image/") -> IMAGE
                else -> AUDIO
            }
        }
    }

    private val chosen = java.util.concurrent.ConcurrentHashMap<Kind, String>()

    /** Keeps the choices in memory for the app's lifetime, so a tap never waits on a disk read. */
    fun watch(context: Context, scope: CoroutineScope) {
        Kind.entries.forEach { kind ->
            scope.launch { SettingsRepository.getDefaultPlayer(context, kind).collect { chosen[kind] = it } }
        }
    }

    fun chosen(kind: Kind): String = chosen[kind].orEmpty()

    /**
     * Hands the file to [packageName]: with its exact type first, then the kind's wildcard for
     * an app that only claims any video, audio or image. False when it is empty, gone or refuses.
     */
    fun handOff(context: Context, fileUri: String, mimeType: String, packageName: String): Boolean {
        if (packageName.isBlank() || fileUri.isBlank()) return false
        val uri = Uri.parse(fileUri)
        val wildcard = mimeType.substringBefore('/', "").takeIf { it == "video" || it == "audio" || it == "image" }?.let { "$it/*" }
        return listOfNotNull(mimeType.takeIf { it.isNotBlank() }, wildcard).distinct().any { type ->
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, type)
                .setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.isSuccess
        }
    }

    /** Opens [fileUri] in the chosen app for its kind; false means Hazel should show it. */
    fun open(context: Context, fileUri: String, mimeType: String): Boolean =
        handOff(context, fileUri, mimeType, chosen(Kind.of(mimeType)))

    class App(val packageName: String, val label: String, val icon: Bitmap?)

    /** Apps that open this kind of file, by name, each with its icon at [iconPx]; Hazel itself left out. Call off the main thread. */
    fun installed(context: Context, kind: Kind, iconPx: Int): List<App> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://media/external/file/1"), kind.wildcard)
        val found = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(probe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrDefault(emptyList())
        return found
            .map { it.activityInfo.packageName to it }
            .filter { (pkg, _) -> pkg != context.packageName }
            .distinctBy { it.first }
            .map { (pkg, info) -> pkg to info.activityInfo.applicationInfo.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
            .map { (pkg, label) -> App(pkg, label, iconOf(context, pkg, iconPx)) }
    }

    /** The icon [packageName] shows on the launcher (its enabled alias), else its app icon. Call off the main thread. */
    fun iconOf(context: Context, packageName: String, px: Int): Bitmap? = runCatching {
        val pm = context.packageManager
        val drawable = pm.getLaunchIntentForPackage(packageName)?.let { pm.getActivityIcon(it) }
            ?: pm.getApplicationIcon(packageName)
        drawable.toBitmap(px, px)
    }.getOrNull()

    /** The name of [packageName] when it is still installed, else null. */
    fun labelOf(context: Context, packageName: String): String? {
        if (packageName.isBlank()) return null
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrNull()
    }
}

// Original source: github.com/SibtainOcn/Hazel. Forks keep this credit, see NOTICE.
