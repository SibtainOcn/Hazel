package com.hazel.android.ui.screens.download

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hazel.android.R
import com.hazel.android.download.CutMode

/** The cut mode as one row that opens its choices below it; the chosen mode and its hint stay in view. */
@Composable
internal fun CutModePicker(
    selected: CutMode,
    afterAvailable: Boolean,
    onSelect: (CutMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var picked by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) { picked = selected }
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "methodArrow")
    val colors = MaterialTheme.colorScheme
    val fill = defaultFieldColor()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(fill)
                .clickable(onClickLabel = stringResource(R.string.options_cut_mode)) { open = !open }
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(modeLabel(picked)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(R.string.options_cut_method_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurface.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 96.dp)
                        .clip(CircleShape)
                        .background(colors.onSurface.copy(alpha = 0.08f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp).rotate(turn)
                )
            }
            Text(
                stringResource(modeHint(picked, afterAvailable)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, end = 28.dp)
            )
        }
        AnimatedVisibility(visible = open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(fill)
                    .padding(6.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                CutMode.entries.forEach { mode ->
                    val enabled = mode != CutMode.AFTER || afterAvailable
                    val chosen = mode == picked
                    val alpha = if (enabled) 1f else 0.38f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (chosen) colors.primaryContainer else colors.surface.copy(alpha = 0f))
                            .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) {
                                picked = mode
                                open = false
                                onSelect(mode)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            stringResource(modeLabel(mode)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                            color = (if (chosen) colors.onPrimaryContainer else colors.onSurface).copy(alpha = alpha)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            stringResource(modeHint(mode, afterAvailable)),
                            style = MaterialTheme.typography.bodySmall,
                            color = (if (chosen) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant).copy(alpha = alpha)
                        )
                    }
                }
            }
        }
    }
}

private fun modeLabel(mode: CutMode): Int = when (mode) {
    CutMode.QUICK -> R.string.options_cut_quick
    CutMode.AFTER -> R.string.options_cut_local
}

private fun modeHint(mode: CutMode, afterAvailable: Boolean): Int = when (mode) {
    CutMode.QUICK -> R.string.options_cut_quick_summary
    CutMode.AFTER -> if (afterAvailable) R.string.options_cut_local_summary else R.string.options_cut_local_unavailable
}
