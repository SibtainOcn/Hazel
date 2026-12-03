package com.hazel.android.ui.screens.preferences

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.StoragePaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a tool saves files of this kind: [folder] inside that kind's download folder; follows changes in Storage locations. */
@Composable
internal fun rememberSaveDirLabel(audio: Boolean, folder: String): State<String> {
    val context = LocalContext.current
    val fallback = StoragePaths.downloadsDisplay(isAudio = audio) + "/" + folder
    return produceState(fallback, audio, folder) {
        SettingsRepository.getSaveDirs(context).collect { dirs ->
            val tree = (if (audio) dirs.audio else dirs.video).uri.takeIf { it.isNotBlank() }
            value = if (tree == null) fallback
            else withContext(Dispatchers.IO) { runCatching { MediaStoreHelper.describeTree(Uri.parse(tree)) + "/" + folder }.getOrDefault(fallback) }
        }
    }
}

/** Says the folder rows above live inside the download folders, so a change there moves downloads too. */
@Composable
internal fun ToolsSaveHint() {
    Text(
        stringResource(R.string.tools_saved_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp)
    )
}
