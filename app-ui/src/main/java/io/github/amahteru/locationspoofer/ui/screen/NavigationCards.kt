package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.NavigationListItem
import io.github.amahteru.locationspoofer.ui.components.appCardColors
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun SectionHeader(icon: ImageVector, title: String, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(AppSpacing.sm))
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LocalDataGroupCard(
    uiState: AppState,
    onScannerClick: () -> Unit,
    onManageDataClick: () -> Unit
) {
    val scanStatus = if (uiState.isContinuousScanning) {
        stringResource(R.string.scanning_reference_points, uiState.scannedPointCount)
    } else null
    Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
        NavigationListItem(
            icon = Icons.Rounded.Map,
            title = stringResource(R.string.env_map_scan),
            summary = scanStatus,
            onClick = onScannerClick,
            trailing = if (uiState.isContinuousScanning) {
                { Badge(containerColor = MaterialTheme.colorScheme.primary) }
            } else null
        )
        NavigationListItem(
            icon = Icons.Rounded.FolderShared,
            title = stringResource(R.string.title_manage_data),
            onClick = onManageDataClick
        )
    }
}

@Composable
fun ImportExportDataCard(onImportClick: () -> Unit, onExportClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
        ListItem(
            leadingContent = {
                Icon(Icons.Rounded.ImportExport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        ) {
            Text(stringResource(R.string.env_data_sharing))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm, Alignment.End)
        ) {
            OutlinedButton(onClick = onImportClick, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.import_data))
            }
            FilledTonalButton(onClick = onExportClick, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.export_data))
            }
        }
    }
}
