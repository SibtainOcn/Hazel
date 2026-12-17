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

package com.hazel.android.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import com.hazel.android.R
import com.hazel.android.download.DownloadToasts
import com.hazel.android.util.Processes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** How a downloaded Hazel update gets installed. Android's own installer unless the user picks another. */
enum class InstallMethod(val id: String, @StringRes val label: Int, val background: Boolean) {
    SYSTEM("system", R.string.install_method_system, false),
    SILENT("silent", R.string.install_method_silent, true),
    SHIZUKU("shizuku", R.string.install_method_shizuku, true),
    ROOT("root", R.string.install_method_root, true),
    APP("app", R.string.install_method_app, false);

    companion object {
        fun byId(id: String?): InstallMethod = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/** An app other than Android's installer that can install an APK. */
data class InstallerApp(val packageName: String, val label: String)

object ApkInstaller {

    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val PIPE_TIMEOUT_MIN = 3L
    private val SU_PATHS = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/debug_ramdisk/su", "/system_ext/bin/su"
    )

    sealed interface Outcome {
        /** Android's or another app's installer is open, or Android is installing; nothing more to do here. */
        data object Started : Outcome

        /** Nothing was installed; [reason] says why, in the user's words. */
        data class Failed(val reason: String) : Outcome
    }

    fun rootFound(): Boolean = SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }

    fun shizukuSupported(): Boolean = ShizukuInstall.SUPPORTED

    fun shizukuRunning(): Boolean = ShizukuInstall.running()

    suspend fun requestShizuku(): Boolean = ShizukuInstall.requestPermission()

    /** Apps besides Android's own installer that open APK files. */
    fun installerApps(context: Context): List<InstallerApp> {
        val probe = Intent(Intent.ACTION_VIEW).setDataAndType(
            android.net.Uri.parse("content://${context.packageName}.fileprovider/probe.apk"), APK_MIME
        )
        val pm = context.packageManager
        return runCatching { pm.queryIntentActivities(probe, 0) }.getOrDefault(emptyList())
            .mapNotNull { info ->
                val app = info.activityInfo?.applicationInfo ?: return@mapNotNull null
                if (app.packageName == context.packageName || app.flags and ApplicationInfo.FLAG_SYSTEM != 0) return@mapNotNull null
                InstallerApp(app.packageName, info.loadLabel(pm).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * Whether [method] can run on this phone now. A choice that cannot (restored from another
     * phone, Shizuku stopped, the installer app removed) installs with Android's installer instead.
     */
    fun usable(context: Context, method: InstallMethod, app: String?): Boolean = when (method) {
        InstallMethod.SYSTEM, InstallMethod.SILENT -> true
        InstallMethod.SHIZUKU -> ShizukuInstall.granted()
        InstallMethod.ROOT -> rootFound()
        InstallMethod.APP -> !app.isNullOrBlank() && runCatching {
            context.packageManager.getApplicationInfo(app, 0)
        }.isSuccess
    }

    /** Whether [method] can install with nobody there to tap: a silent session asks on Android 11 and older or without the permission. */
    fun unattended(context: Context, method: InstallMethod, app: String?): Boolean =
        method.background && usable(context, method, app) && (method != InstallMethod.SILENT ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && HazelUpdater.canInstallApks(context)))

    /** Whether installing with [method] now goes through Android's "install unknown apps" permission. */
    fun needsInstallPermission(context: Context, method: InstallMethod, app: String?): Boolean =
        if (usable(context, method, app)) method == InstallMethod.SYSTEM || method == InstallMethod.SILENT else true

    /** Installs [apk] with [method]; [app] is the installer app's package for [InstallMethod.APP]. */
    suspend fun install(context: Context, apk: File, method: InstallMethod, app: String?): Outcome {
        if (!apk.isFile) return Outcome.Failed(context.getString(R.string.upd_install_failed))
        val chosen = if (usable(context, method, app)) method else InstallMethod.SYSTEM
        return try {
            when (chosen) {
                InstallMethod.SYSTEM -> {
                    HazelUpdater.installApk(context, apk)
                    Outcome.Started
                }
                InstallMethod.APP -> openWith(context, apk, app!!)
                InstallMethod.SILENT -> withContext(Dispatchers.IO) { session(context, apk) }
                InstallMethod.SHIZUKU -> withContext(Dispatchers.IO) {
                    pipe(context, ShizukuInstall.newProcess(pmCommand(context, apk)), apk)
                }
                InstallMethod.ROOT -> withContext(Dispatchers.IO) {
                    val process = ProcessBuilder("su", "-c", pmCommand(context, apk).joinToString(" ")).start()
                    pipe(context, process, apk)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("Hazel", "Update install with ${chosen.id} failed: ${e.javaClass.simpleName}")
            Outcome.Failed(context.getString(R.string.upd_install_failed))
        }
    }

    private fun pmCommand(context: Context, apk: File) =
        arrayOf("pm", "install", "-r", "-i", context.packageName, "-S", apk.length().toString())

    /** Streams [apk] into `pm install -S` and reads its answer. */
    private fun pipe(context: Context, process: Process, apk: File): Outcome {
        try {
            process.outputStream.use { stdin -> apk.inputStream().use { it.copyTo(stdin) } }
            if (!Processes.waitFor(process, PIPE_TIMEOUT_MIN, TimeUnit.MINUTES)) {
                return Outcome.Failed(context.getString(R.string.upd_install_failed))
            }
            val out = process.inputStream.bufferedReader().use { it.readText().take(2_000) }
            val err = process.errorStream.bufferedReader().use { it.readText().take(2_000) }
            if (process.exitValue() == 0 && out.contains("Success")) return Outcome.Started
            val code = Regex("INSTALL_[A-Z_]+").find(err + out)?.value
            return Outcome.Failed(
                if (code != null) context.getString(R.string.install_failed_code, code)
                else context.getString(R.string.upd_install_failed)
            )
        } finally {
            Processes.kill(process)
        }
    }

    private fun openWith(context: Context, apk: File, app: String): Outcome {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            `package` = app
            setDataAndType(uri, APK_MIME)
            clipData = ClipData.newRawUri("APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.packageName)
        }
        context.grantUriPermission(app, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
        return Outcome.Started
    }

    /**
     * Android's package installer session. From Android 12 Hazel may update itself without a
     * prompt once it is the app that installed itself; otherwise Android asks once.
     */
    private fun session(context: Context, apk: File): Outcome {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("hazel.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val result = Intent(context, InstallResultReceiver::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(context, id, result, flags).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
        return Outcome.Started
    }
}

/** Hears how a session install ended; shows Android's prompt when it still wants one. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                // From the background Android drops the start without an error.
                val shown = confirm != null && DownloadToasts.inFront && runCatching {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                if (!shown) DownloadToasts.say(context, context.getString(R.string.upd_install_needs_you))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> {
                val text = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.let { Regex("INSTALL_[A-Z_]+").find(it)?.value }
                DownloadToasts.say(
                    context,
                    if (text != null) context.getString(R.string.install_failed_code, text)
                    else context.getString(R.string.upd_install_failed)
                )
            }
        }
    }
}

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
