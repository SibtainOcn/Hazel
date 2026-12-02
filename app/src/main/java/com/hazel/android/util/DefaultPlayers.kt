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
 * The player a downloaded file opens in: Hazel's own unless the user picked another app for
 * that kind. A picked app that is gone or refuses the file falls back to Hazel's player.
 */
object DefaultPlayers {
    @Volatile private var audio = ""
    @Volatile private var video = ""

    /** Keeps the choices in memory for the app's lifetime, so a tap never waits on a disk read. */
    fun watch(context: Context, scope: CoroutineScope) {
        scope.launch { SettingsRepository.getDefaultPlayer(context, false).collect { audio = it } }
        scope.launch { SettingsRepository.getDefaultPlayer(context, true).collect { video = it } }
    }

    fun chosen(isVideo: Boolean): String = if (isVideo) video else audio

    /**
     * Hands the file to [packageName]: with its exact type first, then the kind's wildcard for
     * an app that only claims any video or any audio. False when it is empty, gone or refuses.
     */
    fun handOff(context: Context, fileUri: String, mimeType: String, packageName: String): Boolean {
        if (packageName.isBlank() || fileUri.isBlank()) return false
        val uri = Uri.parse(fileUri)
        val wildcard = mimeType.substringBefore('/', "").takeIf { it == "video" || it == "audio" }?.let { "$it/*" }
        return listOfNotNull(mimeType.takeIf { it.isNotBlank() }, wildcard).distinct().any { type ->
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, type)
                .setPackage(packageName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.isSuccess
        }
    }

    /** Opens [fileUri] in the chosen app for its kind; false means Hazel should play it. */
    fun open(context: Context, fileUri: String, mimeType: String, isVideo: Boolean): Boolean =
        handOff(context, fileUri, mimeType, chosen(isVideo))

    class App(val packageName: String, val label: String, val icon: Bitmap?)

    /** Apps that play this kind of file, by name, each with its icon at [iconPx]; Hazel itself left out. Call off the main thread. */
    fun installed(context: Context, isVideo: Boolean, iconPx: Int): List<App> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://media/external/file/1"), if (isVideo) "video/*" else "audio/*")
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
