package com.hazel.android.ui.screens.preferences

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.hazel.android.data.SettingsRepository
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.StoragePaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where files of this kind are saved, as Storage locations shows it; follows changes made there. */
@Composable
internal fun rememberSaveDirLabel(audio: Boolean): State<String> {
    val context = LocalContext.current
    val fallback = StoragePaths.downloadsDisplay(isAudio = audio)
    return produceState(fallback, audio) {
        SettingsRepository.getSaveDirs(context).collect { dirs ->
            val tree = (if (audio) dirs.audio else dirs.video).uri.takeIf { it.isNotBlank() }
            value = if (tree == null) fallback
            else withContext(Dispatchers.IO) { runCatching { MediaStoreHelper.describeTree(Uri.parse(tree)) }.getOrDefault(fallback) }
        }
    }
}
