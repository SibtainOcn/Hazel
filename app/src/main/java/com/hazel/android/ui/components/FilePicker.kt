/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 */
package com.hazel.android.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.download.DownloadToasts
import com.hazel.android.util.DefaultPlayers
import com.hazel.android.util.FileApp
import com.hazel.android.util.FileApps
import com.hazel.android.util.HandedFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks for files of one kind, from any app on the phone that has some. */
class FilePicker internal constructor() {

    internal class Asked(val title: String, val kind: DefaultPlayers.Kind, val types: Array<String>, val many: Boolean)

    internal var asked by mutableStateOf<Asked?>(null)

    fun open(title: String, kind: DefaultPlayers.Kind, many: Boolean, types: Array<String> = arrayOf(kind.wildcard)) {
        asked = Asked(title, kind, types, many)
    }
}

/** [onPicked] gets no files when nothing was picked. It may come after Android ended the app behind the other one. */
@Composable
fun rememberFilePicker(onPicked: (List<android.net.Uri>) -> Unit): FilePicker {
    val context = LocalContext.current
    val picker = remember { FilePicker() }
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(HandedFiles()) { picked(it) }
    fun launch(app: FileApp?) {
        picker.asked = null
        if (app != null && runCatching { launcher.launch(app.intent) }.isSuccess) return
        DownloadToasts.say(context, R.string.save_location_error_no_picker, ok = false)
        picked(emptyList())
    }

    val asked = picker.asked ?: return picker
    var apps by remember(asked) { mutableStateOf<List<FileApp>?>(null) }
    LaunchedEffect(asked) {
        val found = withContext(Dispatchers.IO) { FileApps.of(context, asked.kind, asked.types, asked.many) }
        if (found.size < 2) launch(found.firstOrNull()) else apps = found
    }
    apps?.let { FileAppsSheet(asked.title, it, onPick = ::launch) {
        picker.asked = null
        picked(emptyList())
    } }
    return picker
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileAppsSheet(title: String, apps: List<FileApp>, onPick: (FileApp) -> Unit, onDismiss: () -> Unit) {
    val state = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Text(
            title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(84.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
        ) { items(apps, key = { it.packageName to it.songs }) { App(it) { onPick(it) } } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun App(app: FileApp, onClick: () -> Unit) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { ICON.roundToPx() }
    val icon by produceState<Bitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) { DefaultPlayers.iconOf(context, app.packageName, px) }
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(interaction, ripple(), role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    ) {
        Box(Modifier.size(ICON).pressScale(interaction, pressed = 0.92f)) {
            if (app.songs) Icon(
                Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(ICON).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), MaterialShapes.Cookie9Sided.toShape()).padding(12.dp)
            ) else icon?.let { Image(remember(it) { it.asImageBitmap() }, contentDescription = null, modifier = Modifier.size(ICON)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            app.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

private val ICON = 48.dp

// Written for Hazel · github.com/SibtainOcn/Hazel · GPL-3.0-or-later, terms in NOTICE.
