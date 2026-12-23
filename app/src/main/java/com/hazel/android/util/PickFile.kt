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

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import com.hazel.android.R

/**
 * Picks one file through ACTION_GET_CONTENT, so the system picker lists apps that hand over
 * files (gallery, file managers, archive apps) next to storage and cloud roots. The link is
 * readable for the current task only, so the caller copies the file before working on it.
 */
class PickFile : ActivityResultContract<Array<String>, Uri?>() {

    // Hazel (com.hazel.android), created and maintained by SibtainOcn.

    override fun createIntent(context: Context, input: Array<String>): Intent =
        Intent(Intent.ACTION_GET_CONTENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.singleOrNull() ?: "*/*")
            .apply { if (input.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, input) }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}

/** [PickFile] for one or many files; empty when nothing was picked. */
class PickFiles : ActivityResultContract<Array<String>, List<Uri>>() {

    override fun createIntent(context: Context, input: Array<String>): Intent =
        PickFile().createIntent(context, input).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK) return emptyList()
        val clip = intent?.clipData ?: return listOfNotNull(intent?.data)
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }
}

/** What an app from [FileApps] handed over; empty when nothing was picked. */
class HandedFiles : ActivityResultContract<Intent, List<Uri>>() {

    override fun createIntent(context: Context, input: Intent): Intent = input

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> = PickFiles().parseResult(resultCode, intent)
}

/** An app that hands over files, and how it is asked to. [songs] is Files too, open on the songs of the phone. */
class FileApp(val packageName: String, val label: String, val intent: Intent, val songs: Boolean = false)

/**
 * The apps to pick a file from: the system's Files first, then every file explorer, and the
 * galleries or music apps with a library of their own. Android's chooser shows only two of those.
 * Most music apps hand nothing over, so for audio the phone's own library of songs is there as well.
 */
object FileApps {

    /** For files of all [types], which are of one [kind]. Call off the main thread. */
    fun of(context: Context, kind: DefaultPlayers.Kind, types: Array<String>, many: Boolean): List<FileApp> {
        val pm = context.packageManager
        fun Intent.lent() = putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        fun asked(intent: Intent) = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList()).map { it.activityInfo }
        // Android's photo sheet answers for pictures and videos like an app would.
        val sheets = asked(Intent("android.provider.action.PICK_IMAGES")).mapTo(mutableSetOf()) { it.packageName }
        fun answering(intent: Intent) = asked(intent)
            .filter { it.exported && it.permission == null && it.packageName != context.packageName }
            .filterNot { it.packageName in sheets }
            .map { FileApp(it.packageName, it.applicationInfo.loadLabel(pm).toString(), Intent(intent).setClassName(it.packageName, it.name).lent()) }

        // Unlike the others it gives lasting access.
        val documents = PickFile().createIntent(context, types).setAction(Intent.ACTION_OPEN_DOCUMENT)
        val files = answering(documents).take(1)
        val library = when (kind) {
            DefaultPlayers.Kind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            DefaultPlayers.Kind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            DefaultPlayers.Kind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val songs = if (kind != DefaultPlayers.Kind.AUDIO || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) emptyList()
        else files.map { FileApp(it.packageName, context.getString(R.string.studio_music), Intent(it.intent).putExtra(DocumentsContract.EXTRA_INITIAL_URI, SONGS), songs = true) }
        val others = answering(PickFile().createIntent(context, arrayOf(kind.wildcard))) +
            // Some apps do not say that what they give can be opened.
            answering(Intent(Intent.ACTION_GET_CONTENT).setType(kind.wildcard)) +
            answering(Intent(Intent.ACTION_PICK, library)) + answering(Intent(Intent.ACTION_PICK).setType(kind.wildcard))
        val listed = others.distinctBy { it.packageName }.filter { app -> files.none { it.packageName == app.packageName } }
        return files + songs + listed.sortedBy { it.label.lowercase() }
    }

    private val SONGS: Uri = DocumentsContract.buildRootUri("com.android.providers.media.documents", "audio_root")
}
