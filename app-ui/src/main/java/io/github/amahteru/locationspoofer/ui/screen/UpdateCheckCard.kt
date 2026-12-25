package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateCheckCard(
    newVersionName: String,
    onCheckClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onCheckClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            modifier = Modifier.padding(AppSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShapeBadge(
                icon = Icons.Rounded.SystemUpdateAlt,
                size = 48.dp,
                shape = MaterialShapes.SoftBurst,
                containerColor = MaterialTheme.colorScheme.primary,
            )
            Column {
                Text(
                    stringResource(R.string.new_version_found),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
                Text(
                    stringResource(R.string.build_ready_format, newVersionName),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
