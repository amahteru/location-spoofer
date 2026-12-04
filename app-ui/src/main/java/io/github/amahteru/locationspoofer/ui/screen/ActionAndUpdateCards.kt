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
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R

@Composable
fun ActionButtons(
    uiState: AppState,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
) {
    val spoofing = uiState.isSpoofingActive
    val size = ButtonDefaults.MediumContainerHeight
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
    Button(
        onClick = { if (spoofing) onStopSpoofing() else onStartFixedSpoofing() },
        enabled = spoofing || !uiState.isSavingConfig,
        contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        modifier = Modifier.fillMaxWidth().heightIn(size),
    ) {
        when {
            spoofing ->
                Icon(
                    Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)),
                )
            uiState.isSavingConfig ->
                CircularProgressIndicator(
                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)),
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp,
                )
            else ->
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)),
                )
        }
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
        Text(
            text =
                stringResource(
                    if (spoofing) R.string.stop_simulation else R.string.fixed_simulation
                ),
            style = ButtonDefaults.textStyleFor(size),
        )
    }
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
