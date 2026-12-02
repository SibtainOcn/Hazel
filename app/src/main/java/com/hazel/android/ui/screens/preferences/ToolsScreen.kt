package com.hazel.android.ui.screens.preferences

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazel.android.R

/** Standalone utilities that work on files already on the phone. */
@Composable
fun ToolsScreen(
    onBack: () -> Unit,
    onNavigateToConverter: () -> Unit
) {
    SettingsScreen(title = stringResource(R.string.tools_title), onBack = onBack) {
        ConnectedRows(listOf(
            {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.preferences_converter)) },
                    leadingContent = {
                        Icon(
                            painterResource(R.drawable.music), null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    trailingContent = { PreferencesChevron() },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onNavigateToConverter)
                )
            }
        ))
    }
}
