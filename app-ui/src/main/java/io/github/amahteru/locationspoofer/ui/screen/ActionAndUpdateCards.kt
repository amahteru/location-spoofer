package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.MapSheetActionPosition
import io.github.amahteru.locationspoofer.ui.components.MapSheetButton

@Composable
fun ActionButtons(
    uiState: AppState,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoofing = uiState.isSpoofingActive
    val containerColor by
        animateColorAsState(
            if (spoofing) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.primary,
            MaterialTheme.motionScheme.defaultEffectsSpec(),
        )
    val contentColor by
        animateColorAsState(
            if (spoofing) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.onPrimary,
            MaterialTheme.motionScheme.defaultEffectsSpec(),
        )
    MapSheetButton(
        text =
            stringResource(
                if (spoofing) R.string.stop_simulation else R.string.fixed_simulation
            ),
        icon = if (spoofing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
        onClick = { if (spoofing) onStopSpoofing() else onStartFixedSpoofing() },
        position = MapSheetActionPosition.First,
        enabled = spoofing || !uiState.isSavingConfig,
        loading = !spoofing && uiState.isSavingConfig,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        modifier = modifier,
    )
}

@Composable
fun UpdateCheckCard(
    newVersionName: String,
    onCheckClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
    ) {
        ListItem(
            onClick = onCheckClick,
            leadingContent = { Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null) },
            supportingContent = {
                Text(stringResource(R.string.build_ready_format, newVersionName))
            },
            colors =
                ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    supportingContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    leadingContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
        ) {
            Text(stringResource(R.string.new_version_found))
        }
    }
}
