package com.hazel.android.ui.screens.more

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.AdvancedSettingsStore
import com.hazel.android.runtime.JsRuntimes
import com.hazel.android.runtime.RuntimeInfo
import com.hazel.android.update.UpdateTokens
import com.hazel.android.update.UpdateTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The runtimes inside this build (Python, ffmpeg and the JavaScript runtimes), their sizes on the
 * phone, which JavaScript runtime YouTube's challenges get, and a check of their files.
 */
@Composable
fun RuntimesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runtimes by produceState<List<RuntimeInfo.Runtime>?>(null) {
        value = withContext(Dispatchers.IO) { RuntimeInfo.read(context) }
    }
    var check by remember { mutableStateOf<RuntimeInfo.Check?>(null) }
    LaunchedEffect(Unit) { check = withContext(Dispatchers.IO) { RuntimeInfo.lastCheck(context) } }
    var checking by remember { mutableStateOf(false) }
    val list = runtimes.orEmpty()

    Scaffold(
        topBar = { UpdateTopBar(title = stringResource(R.string.runtimes_title), onBack = onBack) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = UpdateTokens.Bg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            val total = list.sumOf { it.size }
            JoinedTiles(
                listOf(
                    (if (total > 0) Formatter.formatShortFileSize(context, total) else "–") to stringResource(R.string.runtimes_built_in),
                    stringResource(checkLabel(check, checking)) to stringResource(R.string.runtimes_files)
                )
            )

            Column {
                SettingsSection(
                    title = stringResource(R.string.runtimes_built_in),
                    rows = list.map { runtime ->
                        @Composable {
                            ValueSettingRow(
                                icon = runtime.kind.icon(),
                                title = runtime.kind.title,
                                value = listOfNotNull(
                                    runtime.version,
                                    runtime.size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
                                ).joinToString(" · "),
                                onClick = null
                            )
                        }
                    }
                )
                if (JsRuntimes.hasDeno(context)) {
                    SettingsSection(
                        title = stringResource(R.string.runtimes_javascript),
                        rows = listOf(@Composable { JsRuntimeRow(chevron = true) })
                    )
                }
                SettingsSection(
                    title = stringResource(R.string.runtimes_files),
                    rows = listOf(
                        @Composable {
                            ActionSettingRow(
                                icon = Icons.Filled.VerifiedUser,
                                title = stringResource(R.string.runtimes_check_files),
                                summary = stringResource(checkSummary(check, checking)),
                                enabled = !checking && runtimes != null,
                                onClick = {
                                    checking = true
                                    scope.launch {
                                        check = withContext(Dispatchers.IO) {
                                            RuntimeInfo.check(File(context.applicationInfo.nativeLibraryDir), list)
                                                .also { RuntimeInfo.saveCheck(context, it) }
                                        }
                                        checking = false
                                    }
                                }
                            )
                        }
                    )
                )
            }
        }
    }
}

/**
 * The JavaScript runtime choice, the same on the Runtimes screen and in Search options. Shown
 * only in builds that carry Deno; every other build has QuickJS alone.
 */
@Composable
internal fun JsRuntimeRow(chevron: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quickJsOnly = rememberQuickJsOnly()
    var open by remember { mutableStateOf(false) }
    ValueSettingRow(
        icon = Icons.Filled.Javascript,
        title = stringResource(R.string.js_runtime_title),
        value = stringResource(if (quickJsOnly) R.string.js_runtime_quickjs else R.string.js_runtime_auto),
        onClick = { open = true },
        trailing = if (chevron) {
            {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null
    )
    if (open) {
        SingleChoiceDialog(
            title = stringResource(R.string.js_runtime_title),
            choices = listOf(
                false to stringResource(R.string.js_runtime_auto),
                true to stringResource(R.string.js_runtime_quickjs)
            ),
            selected = quickJsOnly,
            onSelect = { on ->
                scope.launch { SettingsRepository.setQuickJsOnly(context, on) }
                open = false
            },
            onDismiss = { open = false },
            describe = { on -> stringResource(if (on) R.string.js_runtime_quickjs_hint else R.string.js_runtime_auto_hint) }
        )
    }
}

/** The saved choice, starting from the copy in memory so the row never opens on a stale value. */
@Composable
private fun rememberQuickJsOnly(): Boolean {
    val context = LocalContext.current
    val settings by remember(context) { SettingsRepository.getAdvancedSettings(context) }
        .collectAsState(initial = AdvancedSettingsStore.current)
    return settings.quickJsOnly
}

private fun RuntimeInfo.Kind.icon() = when (this) {
    RuntimeInfo.Kind.PYTHON -> Icons.Filled.Code
    RuntimeInfo.Kind.FFMPEG -> Icons.Filled.Movie
    RuntimeInfo.Kind.QUICKJS, RuntimeInfo.Kind.DENO -> Icons.Filled.Memory
}

private fun checkLabel(check: RuntimeInfo.Check?, checking: Boolean) = when {
    checking -> R.string.runtimes_checking
    check == RuntimeInfo.Check.Ok -> R.string.runtimes_files_ok
    check is RuntimeInfo.Check.Damaged -> R.string.runtimes_files_damaged
    else -> R.string.runtimes_files_not_checked
}

private fun checkSummary(check: RuntimeInfo.Check?, checking: Boolean) = when {
    checking -> R.string.runtimes_checking
    check == RuntimeInfo.Check.Ok -> R.string.runtimes_check_ok
    check is RuntimeInfo.Check.Damaged -> R.string.runtimes_check_damaged
    check == RuntimeInfo.Check.Unavailable -> R.string.runtimes_check_unavailable
    else -> R.string.runtimes_check_hint
}
