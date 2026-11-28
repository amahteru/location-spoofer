package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun ActionButtons(
    uiState: AppState,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit
) {
    val spoofing = uiState.isSpoofingActive
    val containerColor by animateColorAsState(
        if (spoofing) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
        AppMotion.defaultEffectsSpec()
    )
    val contentColor by animateColorAsState(
        if (spoofing) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary,
        AppMotion.defaultEffectsSpec()
    )
    Button(
        onClick = { if (spoofing) onStopSpoofing() else onStartFixedSpoofing() },
        enabled = spoofing || !uiState.isSavingConfig,
        modifier = Modifier
            .fillMaxWidth()
            .height(AppSpacing.actionButtonHeight),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor)
    ) {
        when {
            spoofing -> Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            uiState.isSavingConfig -> CircularProgressIndicator(
                modifier = Modifier.size(ButtonDefaults.IconSize),
                color = LocalContentColor.current,
                strokeWidth = 2.dp
            )
            else -> Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(if (spoofing) R.string.stop_simulation else R.string.fixed_simulation))
    }
}

@Composable
fun UpdateCheckCard(
    newVersionName: String,
    onCheckClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onCheckClick),
            leadingContent = { Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null) },
            headlineContent = { Text(stringResource(R.string.new_version_found)) },
            supportingContent = { Text(stringResource(R.string.build_ready_format, newVersionName)) },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = MaterialTheme.colorScheme.onPrimaryContainer,
                supportingColor = MaterialTheme.colorScheme.onPrimaryContainer,
                leadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        )
    }
}
