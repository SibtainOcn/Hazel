package com.hazel.android.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.download.DownloadViewModelHolder
import com.hazel.android.gallery.queue.GalleryQueue
import androidx.compose.ui.graphics.Color

/** What is downloading now, from either engine: its title and share done, null while unknown. */
internal data class ActiveDownload(val title: String, val progress: Float?, val bar: Float = progress ?: UNKNOWN_FLOOR)

private const val UNKNOWN_FLOOR = 0.04f

/**
 * The download in progress, at the top of the Downloads screen; a tap opens the Queue's
 * Running tab. Reads the run's state here only, so progress ticks redraw this card alone.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ActiveDownloadCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val state by DownloadViewModelHolder.get().state.collectAsState()
    val jobs by GalleryQueue.jobs.collectAsState()
    val active = state.active?.takeIf { state.isDownloading }?.let {
        ActiveDownload(it.title.ifBlank { it.url }, state.progress.takeUnless { state.unmeasured })
    } ?: jobs.firstOrNull { it.state == GalleryQueue.State.RUNNING }?.let { job ->
        val total = job.request.files?.size ?: job.request.indexes?.size ?: 0
        val title = job.request.title.ifBlank { job.request.url }
        if (total > 0) ActiveDownload(title, job.fetched.toFloat() / total)
        else ActiveDownload(title, null, (job.fetched.toFloat() / (job.fetched + 1)).coerceAtLeast(UNKNOWN_FLOOR))
    } ?: return
    val accent = MaterialTheme.colorScheme.primary
    val progress = active.progress?.coerceIn(0f, 1f)
    val shown by animateFloatAsState(active.bar.coerceIn(0f, 1f), tween(600), label = "activeProgress")
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                CircularWavyProgressIndicator(
                    progress = { shown },
                    modifier = Modifier.size(38.dp),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.2f),
                    amplitude = { if (progress == null) 1f else WavyProgressIndicatorDefaults.indicatorAmplitude(it) }
                )
                Icon(Icons.Filled.Download, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        active.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (progress != null) Text(
                        "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                LinearWavyProgressIndicator(
                    progress = { shown },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = track,
                    amplitude = { (if (progress == null) 1f else WavyProgressIndicatorDefaults.indicatorAmplitude(it)) * 0.6f },
                    wavelength = 48.dp,
                    waveSpeed = 12.dp
                )
            }
        }
    }
}

/** An entry's options button. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CookieMenuButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(CardOverlayFill)
            .clickable(onClick = onClick, onClickLabel = stringResource(R.string.history_card_options)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.history_card_options),
            modifier = Modifier.size(20.dp),
            tint = Color.White
        )
    }
}

private val CardOverlayFill = Color.Black.copy(alpha = 0.6f)

/** The card's audio, video or picture mark. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CardKindMark(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(CardOverlayFill, MaterialShapes.Cookie9Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
    }
}
